const { createPublicKey, verify, randomBytes } = require('node:crypto');
const { spawnSync } = require('node:child_process');
const { readFileSync, writeFileSync } = require('node:fs');
const { join } = require('node:path');
const { parseEnv } = require('node:util');

const origin = 'http://localhost:8180';
const realm = 'ebanking-realm';
const issuer = origin + '/realms/' + realm;
const clientId = 'ebanking-telegram-service';
const audience = 'ebanking-credit-delegation';
const roleName = 'TELEGRAM_CREDIT_DELEGATE';
const secretKey = 'TELEGRAM_KEYCLOAK_CLIENT_SECRET';
const marker = 'Managed by provision-telegram.cjs';
const envFile = join(__dirname, '..', '.env');
const tokenPath = '/protocol/openid-connect/token';
const clientSettings = {
  clientId, description: marker, protocol: 'openid-connect', clientAuthenticatorType: 'client-secret',
  publicClient: false, bearerOnly: false, serviceAccountsEnabled: true, fullScopeAllowed: false,
  standardFlowEnabled: false, implicitFlowEnabled: false, directAccessGrantsEnabled: false,
  authorizationServicesEnabled: false, frontchannelLogout: false, redirectUris: [], webOrigins: [],
  attributes: {
    'oauth2.device.authorization.grant.enabled': 'false',
    'oidc.ciba.grant.enabled': 'false',
    'standard.token.exchange.enabled': 'false',
    'use.refresh.tokens.for.client.credentials.grant': 'false'
  }
};
const mappers = [
  {
    name: 'telegram-credit-audience', protocol: 'openid-connect', protocolMapper: 'oidc-audience-mapper',
    config: { 'included.custom.audience': audience, 'access.token.claim': 'true', 'id.token.claim': 'false' }
  },
  {
    name: 'telegram-credit-realm-role', protocol: 'openid-connect', protocolMapper: 'oidc-usermodel-realm-role-mapper',
    config: { 'claim.name': 'realm_access.roles', multivalued: 'true', 'jsonType.label': 'String',
      'access.token.claim': 'true', 'id.token.claim': 'false', 'userinfo.token.claim': 'false' }
  }
];

class ProvisionError extends Error {}
function requireThat(condition, message) {
  if (!condition) throw new ProvisionError(message);
}

async function request(url, label, options = {}, allowMissing = false) {
  const response = await fetch(url, { redirect: 'error', signal: AbortSignal.timeout(15000), ...options });
  if (allowMissing && response.status === 404) return null;
  requireThat(response.ok, label + ' HTTP ' + response.status);
  return response.headers.get('content-type')?.includes('application/json') ? response.json() : undefined;
}

function token(base, fields, authorization) {
  return request(base + tokenPath, 'Obtention du jeton Keycloak', {
    method: 'POST', body: new URLSearchParams(fields), headers: authorization ? { Authorization: authorization } : {}
  });
}

async function run() {
  const git = (args) => spawnSync('git', args, { cwd: __dirname, encoding: 'utf8', windowsHide: true });
  const tracked = git(['ls-files', '--', '../.env']);
  requireThat(tracked.status === 0 && !tracked.stdout.trim()
    && git(['check-ignore', '-q', '--', '../.env']).status === 0, '.env doit être ignoré et non suivi par Git');
  const envContents = readFileSync(envFile, 'utf8');
  const env = parseEnv(envContents);
  requireThat([...envContents.matchAll(/^[ \t]*(?:export[ \t]+)?TELEGRAM_KEYCLOAK_CLIENT_SECRET[ \t]*=/gm)].length <= 1,
    'Variable TELEGRAM_KEYCLOAK_CLIENT_SECRET dupliquée dans .env');
  requireThat(env.KEYCLOAK_ADMIN && env.KEYCLOAK_ADMIN_PASSWORD, 'Identifiants administrateur manquants dans .env');
  const admin = await token(origin + '/realms/master', {
    grant_type: 'password', client_id: 'admin-cli', username: env.KEYCLOAK_ADMIN, password: env.KEYCLOAK_ADMIN_PASSWORD
  });
  const api = (path, method = 'GET', body, allowMissing = false) => request(
    origin + '/admin/realms/' + realm + path, method + ' ' + path, {
      method, headers: { Authorization: 'Bearer ' + admin.access_token, 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body)
    }, allowMissing);

  const findClient = async () => (await api('/clients?clientId=' + clientId)).find(item => item.clientId === clientId);
  let client = await findClient();
  requireThat(!client || client.description === marker, 'Client homonyme préexistant non géré');
  const rolePath = '/roles/' + roleName;
  let role = await api(rolePath, 'GET', undefined, true);
  if (!role) {
    await api('/roles', 'POST', { name: roleName, description: marker });
    role = await api(rolePath);
  }
  requireThat(role.description === marker && role.composite === false && role.clientRole === false,
    'Rôle homonyme incompatible avec la délégation');

  if (!client) {
    await api('/clients', 'POST', { ...clientSettings, enabled: false });
    client = await findClient();
  }
  const clientPath = '/clients/' + client.id;
  await api(clientPath, 'PUT', { ...clientSettings, enabled: client.enabled });
  for (const kind of ['default', 'optional']) {
    const path = clientPath + '/' + kind + '-client-scopes';
    for (const scope of await api(path)) await api(path + '/' + scope.id, 'DELETE');
  }
  const mapperPath = clientPath + '/protocol-mappers/models';
  const existingMappers = await api(mapperPath);
  for (const existing of existingMappers) {
    if (!mappers.some(mapper => mapper.name === existing.name)) await api(mapperPath + '/' + existing.id, 'DELETE');
  }
  for (const mapper of mappers) {
    const existing = existingMappers.find(item => item.name === mapper.name);
    if (!existing) await api(mapperPath, 'POST', mapper);
    else await api(mapperPath + '/' + existing.id, 'PUT', { ...mapper, id: existing.id });
  }

  const account = await api(clientPath + '/service-account-user');
  const roleMapping = '/users/' + account.id + '/role-mappings';
  await restrictRoles(api, roleMapping, role);
  await restrictRoles(api, clientPath + '/scope-mappings', role);
  await api(clientPath, 'PUT', { ...clientSettings, enabled: true });
  const { value: secret } = await api(clientPath + '/client-secret');
  requireThat(typeof secret === 'string' && /^[A-Za-z0-9_-]+$/.test(secret), 'Secret de service absent ou invalide');
  const result = await token(issuer, { grant_type: 'client_credentials' },
    'Basic ' + Buffer.from(clientId + ':' + secret).toString('base64'));
  await verifyToken(result, account.id);

  const proof = env.TELEGRAM_PROOF_KEY || randomBytes(32).toString('hex');
  requireThat(/^[a-f0-9]{64}$/.test(proof), 'Clé de preuve invalide');
  let updated = envContents;
  for (const [key, value] of Object.entries({ [secretKey]: secret, TELEGRAM_SERVICE_SUB: account.id, TELEGRAM_PROOF_KEY: proof })) {
    if (env[key] === value) continue;
    const line = key + '=' + value;
    const pattern = new RegExp('^[ \\t]*(?:export[ \\t]+)?' + key + '[ \\t]*=[^\\r\\n]*', 'm');
    const newline = envContents.includes('\r\n') ? '\r\n' : '\n';
    updated = pattern.test(updated) ? updated.replace(pattern, line)
      : updated + (updated.endsWith('\n') ? '' : newline) + line + newline;
  }
  if (updated !== envContents) writeFileSync(envFile, updated);
  console.log('PASS — client confidentiel et rôle dédiés. JWT réel signé, issuer, audience, azp, sujet et rôle vérifiés.');
}

async function restrictRoles(api, path, role) {
  const mappings = await api(path);
  const realmRoles = mappings.realmMappings || [];
  const extra = realmRoles.filter(item => item.id !== role.id);
  if (extra.length) await api(path + '/realm', 'DELETE', extra);
  for (const mapping of Object.values(mappings.clientMappings || {})) {
    await api(path + '/clients/' + mapping.id, 'DELETE', mapping.mappings);
  }
  if (!realmRoles.some(item => item.id === role.id)) await api(path + '/realm', 'POST', [role]);
}

async function verifyToken(result, subject) {
  requireThat(typeof result.access_token === 'string' && !result.refresh_token, 'Réponse client credentials invalide');
  const parts = result.access_token.split('.');
  requireThat(parts.length === 3, 'Format JWT invalide');
  const [header, claims] = parts.slice(0, 2).map(part => JSON.parse(Buffer.from(part, 'base64url')));
  const jwks = await request(issuer + '/protocol/openid-connect/certs', 'JWKS');
  const key = jwks.keys.find(item => item.kid === header.kid && item.kty === 'RSA' && item.use === 'sig');
  requireThat(header.alg === 'RS256' && key && verify('RSA-SHA256', Buffer.from(parts.slice(0, 2).join('.')),
    createPublicKey({ key, format: 'jwk' }), Buffer.from(parts[2], 'base64url')), 'Signature RS256 invalide');
  const audiences = Array.isArray(claims.aud) ? claims.aud : [claims.aud];
  const roles = claims.realm_access?.roles;
  requireThat(claims.iss === issuer && claims.azp === clientId && claims.sub === subject
    && Number.isInteger(claims.exp) && claims.exp > Date.now() / 1000
    && audiences.length === 1 && audiences[0] === audience
    && Array.isArray(roles) && roles.length === 1 && roles[0] === roleName
    && Object.keys(claims.resource_access || {}).length === 0, 'Claims de délégation invalides');
}

run().catch(error => {
  console.error(error instanceof ProvisionError ? 'FAIL — ' + error.message : 'FAIL — accès local ou réponse Keycloak invalide.');
  process.exitCode = 1;
});

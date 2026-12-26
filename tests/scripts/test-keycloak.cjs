const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawnSync } = require('node:child_process');
const { observeCallback } = require('./pkce-callback.cjs');
const { GatewayCustomerCampaign } = require('./gateway-customer-e2e.cjs');
const { EbankCampaign } = require('./ebank-e2e.cjs');
const { ChatbotMcpCampaign } = require('./chatbot-mcp-e2e.cjs');

delete process.env.DEBUG;
delete process.env.PWDEBUG;
delete process.env.NODE_DEBUG;
const { chromium } = require('playwright-core');

const root = path.resolve(__dirname, '../..');
const environment = require('../postman/keycloak-local.postman_environment.json');
const config = Object.fromEntries(environment.values.map(({ key, value }) => [key, value]));
const users = [['client1', 'CLIENT'], ['client2', 'CLIENT'], ['advisor1', 'ADVISOR']];
const args = process.argv.slice(2);
const timeoutIndex = args.indexOf('--login-timeout');
const loginTimeout = Number(timeoutIndex >= 0 ? args[timeoutIndex + 1] : 180) * 1000;
const skipLogin = args.includes('--skip-login');
const publicOnly = args.includes('--public-only');
const skipExpired = args.includes('--skip-expired');
const apiSmoke = args.includes('--api-smoke');
const gatewayCustomer = args.includes('--gateway-customer');
const ebank = args.includes('--ebank');
const circuit = args.includes('--ebank-circuit-breaker');
const chatbotMcp = args.includes('--chatbot-mcp');
const chatbotRetry = args.includes('--chatbot-mcp-retry');
const deploymentBefore = args.includes('--deployment-before');
const deploymentAfter = args.includes('--deployment-after');
if ((deploymentBefore || deploymentAfter) && (!chatbotMcp || !chatbotRetry || deploymentBefore && deploymentAfter)) throw new Error('Options de déploiement incompatibles');
const snapshotPath = path.join(root, 'tests', 'deployment-snapshot.tmp');
if (gatewayCustomer && (ebank || circuit || chatbotMcp) || circuit && !ebank || chatbotMcp && ebank || chatbotRetry && !chatbotMcp || publicOnly && (gatewayCustomer || ebank || chatbotMcp || apiSmoke)) throw new Error('Options de campagne incompatibles');
const report = path.join(root, 'docs', chatbotMcp ? 'CHATBOT_MCP_E2E_REPORT.md' : ebank ? 'EBANK_E2E_REPORT.md' : gatewayCustomer ? 'GATEWAY_CUSTOMER_E2E_REPORT.md' : 'KEYCLOAK_TEST_REPORT.md');
const historical = fs.existsSync(report) ? fs.readFileSync(report, 'utf8').trimEnd()
    : chatbotMcp ? '# Tests de sécurité réels Chatbot et MCP' : ebank ? '# Tests de sécurité réels Ebank et OpenFeign' : gatewayCustomer ? '# Tests de sécurité réels Gateway et Customer' : '# Tests Keycloak';
const started = new Date().toISOString();
const results = [];
let finished = false;

function writeReport() {
    if (publicOnly) return;
    const counts = ['PASS', 'FAIL', 'BLOCKED'].map(status => status + ' ' + results.filter(r => r.status === status).length);
    const state = !finished ? 'EN COURS' : results.some(r => r.status === 'BLOCKED') ? 'INCOMPLÈTE'
        : results.some(r => r.status === 'FAIL') ? 'ÉCHEC' : 'RÉUSSIE';
    const rows = results.map(r => '| ' + [r.scope, r.test, r.status, r.detail].join(' | ') + ' |');
    fs.writeFileSync(report, [historical, '', '---', '', chatbotMcp ? '## Mission 4.9.8 — Chatbot / MCP' + (chatbotRetry ? ' (reprise ciblée)' : '') : ebank ? '## Mission 4.9.7 — ' + (circuit ? 'Circuit Breaker (campagne séparée)' : 'Ebank / OpenFeign') : gatewayCustomer ? '## Mission 4.9.6 — Campagne Gateway/Customer' : '## Mission 4.9.5 — Campagne JWT réels',
        '', 'Exécution UTC : ' + started, '', '**' + state + ' — ' + counts.join(' · ') + '**', '',
        'Les tests dépendant d’un token absent sont BLOCKED. Un échec de connexion ou de validation obligatoire est FAIL.',
        '', '| Périmètre | Test | Résultat | Détail |', '|---|---|---|---|', ...rows, '',
        'Les contrôles publics utilisent Node fetch. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.',
        '', 'Reproduction depuis la racine du dépôt :', '', '```powershell',
        'powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300' + (chatbotMcp ? ' -ChatbotMcp' + (chatbotRetry ? ' -ChatbotMcpRetry' : '') : ebank ? ' -Ebank' + (circuit ? ' -EbankCircuitBreaker' : '') : gatewayCustomer ? ' -GatewayCustomer' : ''),
        '```', '', chatbotMcp ? 'Les contrôles MCP directs utilisent curl dans le conteneur existant, avec JWT en mémoire via stdin. Les appels Gemini sont limités à quatre requêtes Chatbot, ou une seule en reprise ciblée. Les réponses et les JWT ne sont pas journalisés.' : ebank ? (circuit ? 'Campagne de panne autorisée : arrêt du seul conteneur Customer après vérification du seed H2, restauration en finally et contrôle des associations et inventaires. Cette campagne dédiée ne répète pas l’expiration déjà vérifiée.' : 'Les comptes temporaires sont repérés par des montants entiers pseudo-aléatoires et les identifiants découverts. Inventaire initial et final comparés. Le test de panne Customer est une campagne séparée (-Ebank -EbankCircuitBreaker), nécessitant une autorisation explicite.') : gatewayCustomer ? 'Les écritures portent uniquement sur des clients fictifs identifiés par le marqueur unique de la campagne. Le nettoyage est exécuté avant l’attente d’expiration (60 secondes de tolérance Spring Security).' : 'Ajouter -ApiSmoke pour les consultations HTTP Gateway en lecture seule, pendant que chaque token est encore valide.', ''
    ].join('\n'), 'utf8');
}

function record(scope, test, status, detail = '') {
    results.push({ scope, test, status, detail });
    console.log([status, scope, test, detail].filter(Boolean).join(' | '));
    writeReport();
}

function check(scope, test, ok, detail = '') {
    record(scope, test, ok ? 'PASS' : 'FAIL', detail);
    return ok;
}

function blockUser(username, reason) {
    record(username, 'Capture OAuth et state', 'BLOCKED', reason);
    record(username, 'Échange du code PKCE', 'BLOCKED', reason);
    record(username, 'Signature, claims et UserInfo', 'BLOCKED', reason);
    if (apiSmoke) record(username, 'HTTP Gateway authentifié', 'BLOCKED', reason);
}

async function runPublicCollection() {
    async function probe(url, options) {
        try {
            const response = await localFetch(url, options);
            let data;
            try { data = await response.json(); } catch (_) {}
            return { status: response.status, data };
        } catch (_) { return {}; }
    }
    const issuer = config.issuer;
    const oidc = issuer + '/protocol/openid-connect';
    const discovery = await probe(issuer + '/.well-known/openid-configuration');
    const d = discovery.data;
    check('Public', 'Discovery HTTP 200', discovery.status === 200);
    check('Public', 'Discovery issuer and local endpoints', d?.issuer === issuer
        && d.authorization_endpoint === oidc + '/auth' && d.token_endpoint === oidc + '/token'
        && d.userinfo_endpoint === oidc + '/userinfo' && d.jwks_uri === oidc + '/certs');
    check('Public', 'Authorization Code and PKCE S256 advertised',
        Array.isArray(d?.response_types_supported) && d.response_types_supported.includes('code')
        && Array.isArray(d.code_challenge_methods_supported) && d.code_challenge_methods_supported.includes('S256')
        && Array.isArray(d.id_token_signing_alg_values_supported) && d.id_token_signing_alg_values_supported.includes('RS256'));
    const jwks = await probe(oidc + '/certs');
    check('Public', 'JWKS HTTP 200', jwks.status === 200);
    check('Public', 'RSA signing key for RS256', Array.isArray(jwks.data?.keys)
        && jwks.data.keys.some(k => k?.kty === 'RSA' && k.use === 'sig' && k.alg === 'RS256' && k.kid && k.n && k.e));
    check('Public', 'Missing token HTTP 401', (await probe(oidc + '/userinfo')).status === 401);
    check('Public', 'Invalid token HTTP 401', (await probe(oidc + '/userinfo', { headers: { Authorization: 'Bearer invalid-token' } })).status === 401);
}

function localFetch(url, options = {}) {
    return fetch(url, { ...options, redirect: 'error', signal: AbortSignal.timeout(10000) });
}

async function localJson(url) {
    const response = await localFetch(url);
    if (!response.ok) throw new Error('Réponse HTTP non valide');
    return response.json();
}

function decodeJwt(token) {
    const parts = token.split('.');
    if (parts.length !== 3 || parts.some(part => !/^[A-Za-z0-9_-]+$/.test(part))) throw new Error('JWT invalide');
    return {
        header: JSON.parse(Buffer.from(parts[0], 'base64url')),
        claims: JSON.parse(Buffer.from(parts[1], 'base64url')),
        message: Buffer.from(parts[0] + '.' + parts[1]),
        signature: Buffer.from(parts[2], 'base64url')
    };
}

function verifySignature(jwt, jwks) {
    if (jwt.header.alg !== 'RS256' || !jwt.header.kid) return false;
    const key = jwks.keys.find(k => k.kid === jwt.header.kid && k.kty === 'RSA' && k.alg === 'RS256' && k.use === 'sig');
    return !!key && crypto.verify('RSA-SHA256', jwt.message, crypto.createPublicKey({ key, format: 'jwk' }), jwt.signature);
}

function readAssociations() {
    // Read only the single effective variable inside the deployed Customer container.
    const result = spawnSync('docker', ['exec', 'ebanking-customer', 'printenv', 'CUSTOMER_KEYCLOAK_ASSOCIATIONS'],
        { encoding: 'utf8', windowsHide: true, timeout: 10000 });
    if (result.status !== 0 || !result.stdout.trim()) return null;
    const entries = new Map();
    const ids = new Set();
    for (const entry of result.stdout.trim().split(';')) {
        const match = /^(\d+)=([^;=\s]+)$/.exec(entry);
        if (!match || Number(match[1]) <= 0 || ids.has(match[1]) || entries.has(match[2])) return null;
        entries.set(match[2], Number(match[1]));
        ids.add(match[1]);
    }
    return entries;
}

async function acquireToken(browser, username) {
    const verifier = crypto.randomBytes(32).toString('base64url');
    const challenge = crypto.createHash('sha256').update(verifier).digest('base64url');
    const state = crypto.randomBytes(32).toString('base64url');
    const callback = new URL(config.redirect_uri);
    const url = new URL(config.issuer + '/protocol/openid-connect/auth');
    url.search = new URLSearchParams({
        client_id: config.client_id, redirect_uri: callback.href,
        response_type: 'code', response_mode: 'fragment', scope: 'openid',
        code_challenge: challenge, code_challenge_method: 'S256', state, prompt: 'login', login_hint: username
    });
    let captured;
    const context = await browser.newContext({ serviceWorkers: 'block' });
    try {
        const page = await context.newPage();
        const observer = observeCallback(page, callback, state, config.issuer, loginTimeout);
        console.log('Connexion requise pour ' + username + ' dans la fenêtre Chrome ouverte par le runner.');
        try {
            const navigation = await page.goto(url.href, { timeout: 15000, waitUntil: 'domcontentloaded' });
            if (navigation && navigation.status() >= 400) observer.finish({ error: 'Page d’autorisation HTTP ' + navigation.status() });
            await page.bringToFront();
        } catch (_) {
            observer.finish({ error: 'Navigation initiale échouée ou fenêtre fermée' });
        }
        captured = await observer.result;
    } finally {
        await context.close();
    }

    if (!captured || captured.error) {
        record(username, 'Capture OAuth et state', 'FAIL', captured?.error || 'Retour OAuth absent');
        record(username, 'Échange du code PKCE', 'BLOCKED', 'Code et state validés requis');
        return null;
    }
    record(username, 'Capture OAuth et state', 'PASS', captured.source);
    try {
        const response = await localFetch(config.issuer + '/protocol/openid-connect/token', {
            method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
            body: new URLSearchParams({ grant_type: 'authorization_code', client_id: config.client_id,
                redirect_uri: callback.href, code: captured.code, code_verifier: verifier })
        });
        if (!response.ok) {
            let oauthError;
            try { oauthError = (await response.json()).error; } catch (_) {}
            const known = ['invalid_grant', 'invalid_client', 'invalid_request', 'unauthorized_client', 'unsupported_grant_type'];
            record(username, 'Échange du code PKCE', 'FAIL', 'HTTP ' + response.status + (known.includes(oauthError) ? ' (' + oauthError + ')' : ''));
            return null;
        }
        const payload = await response.json();
        if (typeof payload.access_token !== 'string' || payload.token_type?.toLowerCase() !== 'bearer') {
            record(username, 'Échange du code PKCE', 'FAIL', 'Access token Bearer absent');
            return null;
        }
        record(username, 'Échange du code PKCE', 'PASS');
        return { token: payload.access_token, refreshToken: (gatewayCustomer || ebank) && username === 'advisor1' ? payload.refresh_token : undefined };
    } catch (_) {
        record(username, 'Échange du code PKCE', 'FAIL', 'Endpoint token inaccessible ou réponse invalide');
        return null;
    }
}

async function authenticatedRequest(url, token) {
    return localFetch(url, { headers: { Authorization: 'Bearer ' + token } });
}

async function validateUser(username, role, token, jwks, associations) {
    let jwt;
    try {
        jwt = decodeJwt(token);
        if (!check(username, 'Signature JWT RS256 via JWKS', verifySignature(jwt, jwks))) {
            record(username, 'Claims et UserInfo', 'BLOCKED', 'Signature valide requise');
            return null;
        }
    } catch (_) {
        record(username, 'Signature JWT RS256 via JWKS', 'FAIL', 'JWT ou clé non valide');
        record(username, 'Claims et UserInfo', 'BLOCKED', 'Signature valide requise');
        return null;
    }
    const claims = jwt.claims;
    const now = Math.floor(Date.now() / 1000);
    const roles = claims.realm_access?.roles;
    const checks = [
        check(username, 'Issuer exact', claims.iss === config.issuer),
        check(username, 'Audience ebanking-api', [].concat(claims.aud || []).includes(config.audience)),
        check(username, 'exp obligatoire, iat et durée 300 s', Number.isInteger(claims.exp) && Number.isInteger(claims.iat)
            && claims.exp - claims.iat === 300 && claims.iat <= now && claims.exp > now),
        check(username, 'nbf facultatif et valide', claims.nbf === undefined || (Number.isInteger(claims.nbf) && claims.nbf <= now)),
        check(username, 'sub non vide et compte attendu', typeof claims.sub === 'string' && claims.sub.trim().length > 0
            && claims.preferred_username === username),
        check(username, 'Rôle realm attendu', Array.isArray(roles) && roles.every(r => typeof r === 'string')
            && roles.includes(role) && !roles.includes(role === 'CLIENT' ? 'ADVISOR' : 'CLIENT'))
    ];
    if (!checks.every(Boolean)) {
        record(username, 'UserInfo authentifié', 'BLOCKED', 'Claims obligatoires valides requis');
        return null;
    }
    const customerId = role === 'CLIENT' ? associations?.get(claims.sub) : undefined;
    if (role === 'CLIENT') {
        check(username, 'Association sub effective Customer', customerId !== undefined, customerId === undefined ? 'Association absente' : 'Association confirmée (sub masqué)');
    }
    try {
        const response = await authenticatedRequest(config.issuer + '/protocol/openid-connect/userinfo', token);
        const statusOk = check(username, 'UserInfo HTTP 200', response.status === 200, 'HTTP ' + response.status);
        if (statusOk) {
            const info = await response.json();
            if (!check(username, 'UserInfo sub cohérent', info.sub === claims.sub)) return null;
        } else {
            record(username, 'UserInfo sub cohérent', 'BLOCKED', 'UserInfo HTTP 200 requis');
            return null;
        }
    } catch (_) {
        record(username, 'UserInfo authentifié', 'FAIL', 'Requête ou réponse invalide');
        return null;
    }

    if (apiSmoke) {
        if (role === 'CLIENT' && customerId === undefined) {
            record(username, 'HTTP Gateway authentifié', 'BLOCKED', 'Association requise');
        } else {
            try {
                const endpoint = role === 'CLIENT' ? '/customers/me' : '/customers';
                const response = await authenticatedRequest('http://localhost:8080' + endpoint, token);
                const payload = response.ok ? await response.json() : null;
                check(username, 'HTTP Gateway authentifié', response.status === 200
                    && (role === 'CLIENT' ? payload?.id === customerId : Array.isArray(payload)), 'HTTP ' + response.status);
            } catch (_) {
                record(username, 'HTTP Gateway authentifié', 'FAIL', 'Gateway inaccessible ou réponse invalide');
            }
        }
    }
    return { username, token, claims, customerId };
}

async function main() {
    if (publicOnly) { await runPublicCollection(); return; }
    const branch = spawnSync('git', ['branch', '--show-current'], { cwd: root, encoding: 'utf8' });
    check('Git', 'Branche feature/ebanking-v2', branch.status === 0 && branch.stdout.trim() === 'feature/ebanking-v2');
    const docker = spawnSync('docker', ['ps', '--filter', 'name=ebanking-keycloak', '--format', '{{.Names}} {{.Status}}'], { cwd: root, encoding: 'utf8' });
    if (docker.status !== 0) record('Docker', 'Keycloak et sa base sains', 'BLOCKED', 'Docker inaccessible');
    else check('Docker', 'Keycloak et sa base sains', ['ebanking-keycloak', 'ebanking-keycloak-db'].every(name => docker.stdout.split(/\r?\n/).some(line => line.startsWith(name + ' ') && line.includes('(healthy)'))));
    await runPublicCollection();

    let jwks;
    try {
        jwks = await localJson(config.issuer + '/protocol/openid-connect/certs');
        if (!Array.isArray(jwks.keys)) throw new Error('JWKS invalide');
    } catch (_) {
        record('Public', 'Chargement du JWKS', 'FAIL');
    }
    const associations = readAssociations();
    check('Associations', 'Configuration Customer déployée disponible', associations !== null && associations.size >= 2);

    const campaign = chatbotMcp ? new ChatbotMcpCampaign(record, localFetch, chatbotRetry) : ebank ? new EbankCampaign(record, localFetch, circuit) : gatewayCustomer ? new GatewayCustomerCampaign(record, localFetch) : null;
    if (campaign) {
        if (!chatbotMcp) record('Exécution', 'Marqueur fictif de la campagne', 'PASS', campaign.marker);
        await campaign.publicChecks();
    }

    let browser;
    const acquired = [];
    let advisorSession;
    let blocker = skipLogin ? 'Option -SkipLogin : campagne publique uniquement' : !jwks ? 'JWKS indisponible' : '';
    if (!blocker) {
        try { browser = await chromium.launch({ channel: 'chrome', headless: false }); }
        catch (_) { blocker = 'Chrome/Playwright indisponible'; record('Navigateur', 'Lancement Chrome', 'FAIL', blocker); }
    }
    async function getAdvisor() {
        if (!advisorSession) return null;
        if (advisorSession.claims.exp * 1000 > Date.now() + 15000) return advisorSession;
        const previous = advisorSession;
        if (previous.refreshToken) {
            try {
                const response = await localFetch(config.issuer + '/protocol/openid-connect/token', {
                    method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
                    body: new URLSearchParams({ grant_type: 'refresh_token', client_id: config.client_id,
                        refresh_token: previous.refreshToken })
                });
                if (response.ok) {
                    const payload = await response.json();
                    const jwt = decodeJwt(payload.access_token);
                    const claims = jwt.claims;
                    const now = Math.floor(Date.now() / 1000);
                    if (payload.token_type?.toLowerCase() === 'bearer' && verifySignature(jwt, jwks)
                            && claims.iss === config.issuer && [].concat(claims.aud || []).includes(config.audience)
                            && claims.sub === previous.claims.sub && claims.preferred_username === 'advisor1'
                            && Number.isInteger(claims.exp) && claims.exp > now && Number.isInteger(claims.iat)
                            && claims.exp - claims.iat === 300 && claims.iat <= now
                            && (claims.nbf === undefined || (Number.isInteger(claims.nbf) && claims.nbf <= now))
                            && Array.isArray(claims.realm_access?.roles) && claims.realm_access.roles.every(r => typeof r === 'string')
                            && claims.realm_access.roles.includes('ADVISOR') && !claims.realm_access.roles.includes('CLIENT')) {
                        advisorSession = { ...previous, token: payload.access_token, claims,
                            refreshToken: payload.refresh_token || previous.refreshToken };
                        record('Nettoyage', 'Renouvellement ADVISOR dans la session OAuth existante', 'PASS');
                        return advisorSession;
                    }
                }
            } catch (_) { /* One interactive recovery is available below. */ }
        }
        record('Nettoyage', 'Renouvellement ADVISOR', 'FAIL', 'Jeton renouvelé indisponible ; récupération interactive nécessaire');
        if (browser) {
            try {
                const recovery = await acquireToken(browser, 'advisor1');
                if (recovery) {
                    const verified = await validateUser('advisor1', 'ADVISOR', recovery.token, jwks, associations);
                    if (verified && verified.claims.sub === previous.claims.sub) {
                        advisorSession = { ...verified, refreshToken: recovery.refreshToken };
                        return advisorSession;
                    }
                }
            } catch (_) { /* Cleanup will explicitly report the blocker. */ }
        }
        advisorSession = null;
        return null;
    }

    async function runUserCampaign(username, validated) {
        if (!campaign) return;
        await campaign.reads(username, validated);
        if ((deploymentBefore || deploymentAfter) && username === 'advisor1' && validated) {
            const customers = campaign.customers;
            const accounts = campaign.accounts;
            const hash = value => crypto.createHash('sha256').update(JSON.stringify(value)).digest('hex');
            const seed = [[1,'Mohamed','mohamed@gmail.com'],[2,'Ahmed','ahmed@gmail.com'],[3,'Sara','sara@gmail.com']];
            const seedOk = customers.length === 3 && seed.every(([id,name,email]) => customers.some(c => c.id === id && c.name === name && c.email === email));
            const seedAccounts = accounts.length === 15 && seed.every(([id]) => accounts.filter(a => a.customerId === id).length === 5)
                && new Set(accounts.map(a => a.id)).size === 15 && accounts.every(a => Number.isFinite(a.balance) && a.balance >= 1000 && a.balance < 91000);
            const current = { customers: hash(customers.slice().sort((a,b)=>a.id-b.id)), accounts: hash(accounts.slice().sort((a,b)=>a.id.localeCompare(b.id))), associations: associations ? hash([...associations].sort()) : null, count: accounts.length };
            check('Déploiement', 'Inventaire H2 conforme au seed', seedOk && seedAccounts && !!current.associations, 'Clients '+customers.length+' ; comptes '+accounts.length);
            if (deploymentBefore && seedOk && seedAccounts && current.associations) fs.writeFileSync(snapshotPath, JSON.stringify(current));
            if (deploymentAfter) {
                const before = JSON.parse(fs.readFileSync(snapshotPath,'utf8'));
                check('Déploiement', 'Profils Customer identiques', before.customers === current.customers);
                check('Déploiement', 'Associations Keycloak identiques', before.associations === current.associations);
                check('Déploiement', 'Nombre de comptes préservé', before.count === current.count, '15 comptes de démonstration attendus');
                record('Déploiement', 'Empreinte comptes H2', 'PASS', before.accounts === current.accounts ? 'Identique' : 'Seed régénéré : IDs et soldes aléatoires');
            }
        }
        if (deploymentAfter && username !== 'advisor1' && validated) {
            for (const destination of [{name:'Gateway',url:'http://localhost:8080'},{name:'Customer direct',url:'http://localhost:8081'}]) {
                await campaign.request(destination, 'Déploiement / '+username, 'GET', '/customers/me', 200,
                    {user:validated, validate:c=>campaign.profile(c,validated.customerId)});
            }
            for (const destination of [{name:'Gateway',url:'http://localhost:8080'},{name:'Ebank direct',url:'http://localhost:8082'}]) {
                await campaign.request(destination, 'Déploiement / '+username, 'GET', '/accounts/customer/'+validated.customerId, 200,
                    {user:validated, validate:a=>campaign.accountList(a,validated.customerId)});
                const foreign=campaign.accounts.find(a=>a.customerId!==validated.customerId);
                if(foreign) await campaign.request(destination, 'Déploiement / '+username, 'GET', '/accounts/'+foreign.id+'/details', 403, {user:validated});
            }
        }
        if (circuit || chatbotMcp) return;
        if (username === 'advisor1') await campaign.prepareAdvisor(validated);
        else {
            await campaign.clientWrites(username, validated);
            if (gatewayCustomer && username === 'client1') await campaign.identityTamper(validated ? await getAdvisor() : null, validated);
        }
    }

    try {
        const order = deploymentBefore ? [users[2]] : campaign ? [users[2], users[0], users[1]] : users;
        for (const [username, role] of order) {
            if (!browser || blocker) {
                blockUser(username, blocker);
                await runUserCampaign(username, null);
                continue;
            }
            let tokenResult;
            try { tokenResult = await acquireToken(browser, username); }
            catch (_) { record(username, 'Acquisition OAuth', 'FAIL', 'Contexte navigateur ou transport échoué'); }
            if (!tokenResult) {
                record(username, 'Signature, claims et UserInfo', 'BLOCKED', 'Access token réel requis');
                if (apiSmoke) record(username, 'HTTP Gateway authentifié', 'BLOCKED', 'Access token réel requis');
                blocker = 'Campagne interrompue après un échec de connexion';
                await runUserCampaign(username, null);
                continue;
            }
            const validated = await validateUser(username, role, tokenResult.token, jwks, associations);
            if (validated) acquired.push(validated);
            if (campaign && username === 'advisor1' && validated) {
                advisorSession = { ...validated, refreshToken: tokenResult.refreshToken };
            }
            await runUserCampaign(username, validated);
        }
        if (chatbotMcp && !deploymentBefore) await campaign.complete();
        if (ebank) {
            if (circuit) await campaign.circuit(getAdvisor, readAssociations, associations);
            else {
                await campaign.concurrent();
                record('Circuit Breaker', 'HTTP 503 sans fuite lors de la panne Customer', 'BLOCKED', 'Campagne séparée : arrêt Customer non autorisé');
            }
        }
    } finally {
        if (campaign) {
            try { await campaign.cleanup(getAdvisor); }
            catch (_) { record('Nettoyage', 'Nettoyage des données temporaires', 'FAIL', 'Nettoyage interrompu, vérifier le marqueur de campagne'); }
        }
        if (browser) await browser.close();
    }

    if (deploymentBefore) return;
    if (acquired.length === users.length) {
        check('Identités', 'Trois sub distincts', new Set(acquired.map(item => item.claims.sub)).size === users.length);
        const clients = acquired.filter(item => item.username !== 'advisor1');
        check('Associations', 'Deux CLIENT associés à des IDs distincts', clients.every(item => item.customerId !== undefined)
            && new Set(clients.map(item => item.customerId)).size === 2);
    } else {
        record('Identités', 'Trois sub distincts', 'BLOCKED', 'Trois tokens validés requis');
        record('Associations', 'Deux CLIENT associés à des IDs distincts', 'BLOCKED', 'Tokens validés requis');
    }

    if (circuit || chatbotRetry) return;
    const expirable = acquired.sort((a, b) => a.claims.exp - b.claims.exp)[0];
    if (skipExpired || !expirable) {
        record('Expiration', 'UserInfo avec token expiré', 'BLOCKED', skipExpired ? 'Option -SkipExpired' : 'Aucun token vérifié');
        if (campaign) await campaign.expired(null);
    } else {
        const delay = Math.max(0, expirable.claims.exp * 1000 - Date.now() + (campaign ? 65000 : 2000));
        if (delay > (campaign ? 367000 : 305000)) {
            record('Expiration', 'UserInfo avec token expiré', 'FAIL', 'Expiration au-delà du délai maximal');
            if (campaign) await campaign.expired(null);
        } else {
            console.log('Attente expiration naturelle (' + Math.ceil(delay / 1000) + ' s).');
            await new Promise(resolve => setTimeout(resolve, delay));
            try {
                const response = await authenticatedRequest(config.issuer + '/protocol/openid-connect/userinfo', expirable.token);
                check('Expiration', 'UserInfo avec token expiré HTTP 401', Date.now() >= expirable.claims.exp * 1000 && response.status === 401, 'HTTP ' + response.status);
            } catch (_) {
                record('Expiration', 'UserInfo avec token expiré', 'FAIL', 'Requête échouée');
            }
            if (campaign) await campaign.expired(expirable);
        }
    }
}

main().catch(() => record('Exécution', 'Suite interrompue', 'FAIL', 'Erreur inattendue')).finally(() => {
    finished = true;
    writeReport();
    const failed = results.some(r => r.status === 'FAIL');
    const blocked = results.some(r => r.status === 'BLOCKED');
    console.log('Campagne ' + (blocked ? 'INCOMPLÈTE' : failed ? 'ÉCHEC' : 'RÉUSSIE'));
    process.exitCode = failed ? 1 : blocked ? 2 : 0;
});

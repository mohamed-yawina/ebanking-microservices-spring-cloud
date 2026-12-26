// Run against the local Angular development server at http://localhost:4200.
// Browser contexts and JWTs are ephemeral; credentials are entered manually in Chrome.
const crypto = require('node:crypto');
const { chromium } = require('../../tests/node_modules/playwright-core');
const { observeCallback } = require('../../tests/scripts/pkce-callback.cjs');

const origin = 'http://localhost:4200';
const issuer = 'http://localhost:8180/realms/ebanking-realm';
const oidc = issuer + '/protocol/openid-connect';
const users = [['client1', 'CLIENT'], ['client2', 'CLIENT'], ['advisor1', 'ADVISOR']];
const sessionOnly = process.argv.includes('--session');
const httpOnly = process.argv.includes('--http');
const rbacOnly = process.argv.includes('--rbac');
const interfacesOnly = process.argv.includes('--interfaces');
const apiOnly = process.argv.includes('--api');
const deployedOnly = process.argv.includes('--deployed');
const creditsOnly = process.argv.includes('--credits');
const { observeApi, deployedLifecycle } = require('./deployed-e2e.cjs');
const apiUser = process.argv.find(arg => arg.startsWith('--api-user='))?.slice('--api-user='.length);
if (apiUser && (!apiOnly || !users.some(([name]) => name === apiUser))) throw new Error('Invalid API user selection');
const { apiLifecycle } = require('./api-e2e.cjs');
const timeout = 300000;
const results = [];

function check(user, label, ok) {
  results.push(Boolean(ok));
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${user} | ${label}`);
  return Boolean(ok);
}

async function validateJwt(requestedUser, token, jwks) {
  const parts = token.split('.');
  if (parts.length !== 3) throw new Error('JWT format');
  const header = JSON.parse(Buffer.from(parts[0], 'base64url'));
  const claims = JSON.parse(Buffer.from(parts[1], 'base64url'));
  const key = jwks.keys.find(k => k.kid === header.kid && k.kty === 'RSA' && k.alg === 'RS256' && k.use === 'sig');
  const signature = header.alg === 'RS256' && key && crypto.verify('RSA-SHA256', Buffer.from(parts[0] + '.' + parts[1]),
    crypto.createPublicKey({ key, format: 'jwk' }), Buffer.from(parts[2], 'base64url'));
  const now = Math.floor(Date.now() / 1000);
  const roles = claims.realm_access?.roles;
  const identity = signature && users.find(([name]) => name === claims.preferred_username);
  const [username, role] = identity || [requestedUser, undefined];
  if (identity) console.log(`Compte authentifié vérifié : ${username}`);
  const checks = [
    check(username, 'Signature RS256 / JWKS', signature),
    check(username, 'Issuer exact', claims.iss === issuer),
    check(username, 'Audience ebanking-api', [].concat(claims.aud || []).includes('ebanking-api')),
    check(username, 'Expiration et durée 300 s', Number.isInteger(claims.exp) && Number.isInteger(claims.iat) && claims.exp > now && claims.iat <= now && claims.exp - claims.iat === 300),
    check(username, 'Subject et compte de démonstration attendu', Boolean(identity) && typeof claims.sub === 'string' && claims.sub.trim()),
    check(username, 'Rôle realm attendu', Boolean(identity) && Array.isArray(roles) && roles.includes(role) && !roles.includes(role === 'CLIENT' ? 'ADVISOR' : 'CLIENT'))
  ];
  return checks.every(Boolean) ? { claims, username, role } : null;
}

async function inspectSession(page, subject, expectedRole, credentials, renew = false) {
    // Angular development-only debug injector. Read booleans and a one-way digest, not credentials.
    return page.evaluate(async ({ subject, expectedRole, credentials, renew }) => {
      const root = document.querySelector('app-root');
      const view = globalThis.ng?.getInjector(root)?._lView;
      let service;
      // Angular's root view can use a ChainedInjector wrapping the environment injector.
      // Follow only injector links; never serialize its records or credentials.
      const injectors = (view || []).filter(value => value?.records instanceof Map || value?.parentInjector);
      const visited = new Set();
      while (injectors.length && !service) {
        const injector = injectors.shift();
        if (!injector || visited.has(injector)) continue;
        visited.add(injector);
        if (injector.records instanceof Map) {
          service = [...injector.records.values()].map(record => record?.value).find(value =>
            typeof value?.getAccessToken === 'function' && typeof value?.getRoles === 'function' && typeof value?.getSubject === 'function');
        }
        injectors.push(injector.injector, injector.parentInjector, injector.parent);
      }
      let sharedRefresh = false;
      let renewalSucceeded = false;
      if (renew && service) {
        const first = service.refreshToken(301);
        const second = service.refreshToken(301);
        sharedRefresh = first === second;
        renewalSucceeded = (await first) && (await second);
      }
      const token = service?.getAccessToken();
      const digest = token ? Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(token))))
        .map(value => value.toString(16).padStart(2, '0')).join('') : null;
      const persisted = [localStorage, sessionStorage].some(storage => Array.from({ length: storage.length }, (_, i) => storage.getItem(storage.key(i)) || '')
        .some(value => credentials.some(credential => credential && value.includes(credential))));
      return { serviceFound: Boolean(service), authenticated: service?.status() === 'authenticated' && service.isAuthenticated(),
        identity: service?.getSubject() === subject && JSON.stringify(service?.getRoles()) === JSON.stringify([expectedRole]),
        navbarIdentity: Boolean(service?.getDisplayName()) && document.querySelector('app-navbar .session-identity')?.textContent?.includes(service.getDisplayName())
          && document.querySelector('app-navbar .session-identity')?.textContent?.includes(expectedRole),
        sharedRefresh, renewalSucceeded, digest, persisted, cleanedUrl: !location.hash.includes('code=') && !location.search.includes('code=') };
    }, { subject, expectedRole, credentials, renew });
}

function tokenReply(page, grant, wait = timeout) {
  const pending = page.waitForResponse(response => response.url() === oidc + '/token'
    && response.request().method() === 'POST'
    && new URLSearchParams(response.request().postData() || '').get('grant_type') === grant, { timeout: wait });
  pending.catch(() => {});
  return pending;
}

function credentials(payload) { return [payload.access_token, payload.refresh_token, payload.id_token]; }
function digest(token) { return crypto.createHash('sha256').update(token).digest('hex'); }

async function angularHttp(page, urls, simulateExpiry = false) {
  return page.evaluate(async ({ urls, simulateExpiry }) => {
    const view = globalThis.ng?.getInjector(document.querySelector('app-root'))?._lView;
    const injectors = (view || []).filter(value => value?.records instanceof Map || value?.parentInjector);
    const visited = new Set();
    let service;
    let http;
    while (injectors.length && (!http || !service)) {
      const injector = injectors.shift();
      if (!injector || visited.has(injector)) continue;
      visited.add(injector);
      if (injector.records instanceof Map) {
        const values = [...injector.records.values()].map(record => record?.value);
        service ??= values.find(value => typeof value?.getAccessToken === 'function' && typeof value?.getRoles === 'function');
        http ??= values.find(value => typeof value?.request === 'function' && typeof value?.get === 'function'
          && typeof value?.post === 'function' && typeof value?.delete === 'function');
      }
      injectors.push(injector.injector, injector.parentInjector, injector.parent);
    }
    if (!http || !service) throw new Error('Angular services not resolved');
    const adapter = service.keycloak;
    const originalSkew = adapter.timeSkew;
    // Test-only local clock simulation: the browser considers its access token expired.
    // The refresh and subsequent API calls still use real Keycloak/Gateway endpoints.
    if (simulateExpiry) adapter.timeSkew = -600;
    const expiredBefore = simulateExpiry && !service.getAccessToken();
    try {
      const statuses = await Promise.all(urls.map(url => new Promise(resolve => {
        http.get(url, { observe: 'response' }).subscribe({ next: response => resolve(response.status), error: error => resolve(error.status) });
      })));
      return { statuses, expiredBefore, authenticated: service.isAuthenticated(), subjectPresent: Boolean(service.getSubject()) };
    } finally {
      if (simulateExpiry && adapter.timeSkew === -600) adapter.timeSkew = originalSkew;
    }
  }, { urls, simulateExpiry });
}

async function requestBearerMatches(request, token) {
  return (await request.allHeaders()).authorization === `Bearer ${token}`;
}

function apiRequest(page, relativePath) {
  const pending = page.waitForRequest(request => request.url() === origin + relativePath, { timeout: 20000 });
  pending.catch(() => {});
  return pending;
}

async function httpLifecycle(page, identity, payload, jwks) {
  const { username, role, claims } = identity;
  const ownCustomerId = username === 'client2' ? 2 : 1;
  const profile = role === 'ADVISOR' ? '/api/customers/1' : '/api/customers/me';
  const request = apiRequest(page, profile);
  const allowed = await angularHttp(page, [profile]);
  check(username, 'Gateway réel : consultation autorisée HTTP 200 avec Bearer', allowed.statuses[0] === 200
    && await requestBearerMatches(await request, payload.access_token));

  if (role === 'CLIENT') {
    let refreshRequests = 0;
    const countRefresh = request => {
      if (request.url() === oidc + '/token' && new URLSearchParams(request.postData() || '').get('grant_type') === 'refresh_token') refreshRequests++;
    };
    page.on('request', countRefresh);
    const forbidden = await angularHttp(page, [`/api/customers/${ownCustomerId === 1 ? 2 : 1}`]);
    check(username, 'Ownership HTTP 403 sans renouvellement ni déconnexion', forbidden.statuses[0] === 403
      && forbidden.authenticated && refreshRequests === 0);

    const accounts = `/api/accounts/customer/${ownCustomerId}`;
    const renewal = tokenReply(page, 'refresh_token', 20000);
    const first = apiRequest(page, profile);
    const second = apiRequest(page, accounts);
    const refreshed = await angularHttp(page, [profile, accounts], true);
    const renewedResponse = await renewal;
    const renewedPayload = await renewedResponse.json();
    const renewedIdentity = renewedResponse.ok() ? await validateJwt(username, renewedPayload.access_token, jwks) : null;
    check(username, 'Expiration simulée : deux requêtes HTTP attendent un seul refresh réel', refreshed.expiredBefore
      && refreshRequests === 1 && refreshed.statuses.every(status => status === 200)
      && renewedIdentity?.claims.sub === claims.sub
      && await requestBearerMatches(await first, renewedPayload.access_token)
      && await requestBearerMatches(await second, renewedPayload.access_token));
    page.off('request', countRefresh);
  }

  // The synthetic external destination is intercepted locally; no data leaves the browser.
  let externalRequests = 0;
  let leaked = false;
  const external = 'https://untrusted.example/api/customers';
  await page.route('https://untrusted.example/**', async route => {
    externalRequests++;
    const headers = await route.request().allHeaders();
    leaked ||= Boolean(headers.authorization) || /\bauthorization\b/i.test(headers['access-control-request-headers'] || '');
    await route.fulfill({ status: route.request().method() === 'OPTIONS' ? 204 : 200,
      headers: { 'access-control-allow-origin': origin, 'access-control-allow-headers': 'authorization', 'access-control-allow-methods': 'GET, OPTIONS' },
      contentType: 'application/json', body: route.request().method() === 'OPTIONS' ? '' : '{}' });
  });
  const externalResult = await angularHttp(page, [external]);
  check(username, 'Domaine externe simulé : aucun Bearer ni preflight Authorization', externalRequests > 0 && !leaked && externalResult.statuses[0] === 200);
}

async function sessionLifecycle(page, identity, initialPayload, jwks) {
  const { claims, username, role } = identity;
  const before = await inspectSession(page, claims.sub, role, credentials(initialPayload));
  check(username, 'Nom et rôle visibles dans la navbar', before.navbarIdentity);
  let refreshRequests = 0;
  page.on('request', request => {
    if (request.url() === oidc + '/token' && new URLSearchParams(request.postData() || '').get('grant_type') === 'refresh_token') refreshRequests++;
  });
  const refreshReply = tokenReply(page, 'refresh_token', 20000);
  const renewedState = await inspectSession(page, claims.sub, role, credentials(initialPayload), true);
  const response = await refreshReply;
  const renewed = await response.json();
  const refreshedIdentity = response.ok() ? await validateJwt(username, renewed.access_token, jwks) : null;
  check(username, 'Deux appels refresh simultanés, une requête réelle', renewedState.sharedRefresh && renewedState.renewalSucceeded && refreshRequests === 1);
  check(username, 'JWT renouvelé reçu et subject préservé', refreshedIdentity?.claims.sub === claims.sub
    && renewedState.authenticated && renewedState.identity && renewedState.digest === digest(renewed.access_token));
  const afterRefresh = await inspectSession(page, claims.sub, role, credentials(renewed));
  check(username, 'JWT renouvelé uniquement en mémoire', !afterRefresh.persisted);

  const restoredReply = tokenReply(page, 'authorization_code', 30000);
  await page.reload({ waitUntil: 'domcontentloaded' });
  const restoredResponse = await restoredReply;
  const restored = await restoredResponse.json();
  await page.getByRole('button', { name: 'Déconnexion', exact: true }).waitFor({ timeout: 20000 });
  const restoredIdentity = restoredResponse.ok() ? await validateJwt(username, restored.access_token, jwks) : null;
  const restoredState = await inspectSession(page, claims.sub, role, credentials(restored));
  check(username, 'Session SSO restaurée après rechargement sans saisie de credentials', restoredIdentity?.claims.sub === claims.sub
    && restoredState.authenticated && restoredState.identity && restoredState.navbarIdentity && restoredState.digest === digest(restored.access_token) && !restoredState.persisted);

  const logoutRequest = page.waitForRequest(request => request.url().startsWith(oidc + '/logout'), { timeout: 20000 });
  logoutRequest.catch(() => {});
  await page.getByRole('button', { name: 'Déconnexion', exact: true }).click();
  await logoutRequest;
  await page.getByRole('button', { name: 'Connexion', exact: true }).waitFor({ timeout: 30000 });
  const loggedOut = await inspectSession(page, claims.sub, role, credentials(restored));
  check(username, 'Déconnexion Keycloak et absence de session après check-sso', loggedOut.serviceFound && !loggedOut.authenticated
    && !loggedOut.digest && !loggedOut.persisted && await page.locator('.session-identity').count() === 0);
}

async function navigateAngular(page, target) {
  return page.evaluate(async path => {
    const view = globalThis.ng?.getInjector(document.querySelector('app-root'))?._lView;
    const injectors = (view || []).filter(value => value?.records instanceof Map || value?.parentInjector);
    const visited = new Set();
    while (injectors.length) {
      const injector = injectors.shift();
      if (!injector || visited.has(injector)) continue;
      visited.add(injector);
      if (injector.records instanceof Map) {
        const router = [...injector.records.values()].map(record => record?.value).find(value =>
          typeof value?.navigateByUrl === 'function' && typeof value?.createUrlTree === 'function');
        if (router) {
          await router.navigateByUrl(path);
          return location.pathname;
        }
      }
      injectors.push(injector.injector, injector.parentInjector, injector.parent);
    }
    throw new Error('Angular router not resolved');
  }, target);
}

async function rbacLifecycle(page, identity, payload, jwks) {
  const { username, role, claims } = identity;
  const advisor = role === 'ADVISOR';
  const forbiddenPage = page.locator('app-access h2');
  const directAllowed = advisor ? '/customers' : '/403';
  await page.waitForURL(origin + directAllowed, { timeout: 10000 });
  await page.waitForSelector(advisor ? 'app-customers' : 'app-access', { timeout: 10000 });
  check(username, 'Retour OAuth vers URL directe Customers / application du RBAC', new URL(page.url()).pathname === directAllowed
    && (advisor || (await forbiddenPage.textContent())?.includes('403')));

  for (const path of ['/dashboard', '/customers', '/accounts', '/chatbot', '/profile']) {
    const allowed = advisor ? path !== '/profile' : path !== '/customers';
    let requests = 0;
    const countRequests = request => {
      if (request.url().startsWith(origin + '/api/')) requests++;
    };
    page.on('request', countRequests);
    const destination = await navigateAngular(page, path);
    const correct = destination === (allowed ? path : '/403');
    if (correct) await page.waitForSelector(allowed ? `app-${path.slice(1)}` : 'app-access', { timeout: 10000 });
    const body = allowed ? await page.locator('main app-access').count() === 0
      : (await forbiddenPage.textContent())?.includes('403') && requests === 0;
    page.off('request', countRequests);
    check(username, `Navigation ${path} ${allowed ? 'autorisée' : 'refusée sans appel métier'}`, correct && body);
  }

  const home = '/dashboard';
  check(username, 'Accueil adapté au rôle', await navigateAngular(page, '/') === home);
  const restoredReply = tokenReply(page, 'authorization_code', 30000);
  await page.reload({ waitUntil: 'domcontentloaded' });
  const restoredResponse = await restoredReply;
  const restored = await restoredResponse.json();
  await page.getByRole('button', { name: 'Déconnexion', exact: true }).waitFor({ timeout: 20000 });
  const restoredIdentity = restoredResponse.ok() ? await validateJwt(username, restored.access_token, jwks) : null;
  const state = await inspectSession(page, claims.sub, role, credentials(restored));
  check(username, 'Rechargement direct avec restauration SSO et rôle conservé', restoredIdentity?.claims.sub === claims.sub
    && state.authenticated && state.identity && state.digest === digest(restored.access_token)
    && new URL(page.url()).pathname === home);
}

async function interfacesLifecycle(page, identity) {
  const { username, role } = identity;
  const advisor = role === 'ADVISOR';
  const traffic = new Map();
  const requests = [];
  page.on('request', request => {
    if (request.url().startsWith(origin + '/api/')) requests.push(new URL(request.url()).pathname);
  });
  page.on('response', async response => {
    if (response.ok() && response.url().startsWith(origin + '/api/')) {
      try { traffic.set(new URL(response.url()).pathname, await response.json()); } catch {}
    }
  });
  async function visit(path, selector) {
    await navigateAngular(page, '/403');
    const destination = await navigateAngular(page, path);
    if (destination !== path) throw new Error('Route unavailable');
    await page.locator(selector).first().waitFor({ timeout: 15000 });
  }
  await visit('/dashboard', '.stats-grid');
  const nav = await page.locator('app-sidebar nav a').evaluateAll(nodes => nodes.map(node => node.getAttribute('href')));
  check(username, 'Navigation role-specific', nav.includes('/dashboard') && nav.includes('/accounts') && nav.includes('/chatbot')
    && nav.includes(advisor ? '/customers' : '/profile') && !nav.includes(advisor ? '/profile' : '/customers'));
  let profileId, accountIds = [];
  if (advisor) {
    check(username, 'Dashboard global via Gateway', Array.isArray(traffic.get('/api/customers')) && Array.isArray(traffic.get('/api/accounts')));
    await visit('/customers', 'app-customers table');
    check(username, 'Customer management visible', await page.getByRole('button', { name: /Ajouter/ }).count() > 0);
  } else {
    const profile = traffic.get('/api/customers/me');
    profileId = profile?.id;
    check(username, 'Personal dashboard profile', profileId === (username === 'client1' ? 1 : 2)
      && (await page.locator('.stats-grid').innerText()).includes(profile.name));
    await visit('/profile', 'app-profile .stats-grid');
    check(username, 'Personal profile rendered', (await page.locator('app-profile .stats-grid').innerText()).includes(profile.name));
  }
  await visit('/accounts', 'app-accounts table');
  const accounts = traffic.get(advisor ? '/api/accounts' : '/api/accounts/customer/' + profileId);
  const table = await page.locator('app-accounts .account-id').evaluateAll(nodes => nodes.map(node => node.title));
  check(username, 'Account list matches API', Array.isArray(accounts) && accounts.every(account => table.includes(account.id)));
  const management = await page.getByRole('button', { name: /Ajouter|Modifier|Supprimer/ }).count();
  check(username, 'Account management only for ADVISOR', advisor ? management > 0 : management === 0);
  if (!advisor) {
    accountIds = accounts?.map(account => account.id) || [];
    check(username, 'Only own accounts and no global requests', Array.isArray(accounts) && accounts.every(account => account.customerId === profileId)
      && !requests.includes('/api/customers') && !requests.includes('/api/accounts'));
    check(username, 'Customers route forbidden', await navigateAngular(page, '/customers') === '/403');
  }
  await visit('/chatbot', 'app-chatbot .chat-container');
  check(username, 'Protected chatbot interface', await page.locator('app-chatbot .chat-container').isVisible());
  await page.setViewportSize({ width: 390, height: 844 });
  await visit('/dashboard', '.stats-grid');
  check(username, 'Mobile navigation and dashboard visible', await page.locator('app-sidebar nav').isVisible()
    && await page.locator('.stats-grid').isVisible());
  return { profileId, accountIds };
}

async function creditsLifecycle(page, identity, traffic, check) {
  const { username, role } = identity;
  const advisor = role === 'ADVISOR';
  const link = page.locator('app-sidebar nav a[href="/credits"]');
  check(username, 'Lien Crédit visible pour le rôle autorisé', await link.count() === 1);
  await link.click();
  await page.waitForURL(origin + '/credits');
  const element = page.locator('app-credits');
  await element.waitFor({ timeout: 20000 });
  const expectedPath = advisor ? '/api/credits' : '/api/credits/me';
  const response = await (async () => {
    const deadline = Date.now() + 20000;
    while (Date.now() < deadline) {
      const found = traffic.entries.find(item => item.path === expectedPath);
      if (found) return found;
      await new Promise(resolve => setTimeout(resolve, 100));
    }
    throw new Error('Credit API response not observed');
  })();
  check(username, 'Historique Crédit réel rendu via Gateway et JWT', response.status === 200
    && response.authorization?.startsWith('Bearer ') && Array.isArray(response.data?.content));
  if (advisor) {
    check(username, 'Filtres ADVISOR visibles', await page.locator('app-credits select[name="status"]').count() === 1
      && await page.locator('app-credits select[name="channel"]').count() === 1
      && await page.locator('app-credits input[name="from"]').count() === 1
      && await page.locator('app-credits input[name="to"]').count() === 1);
    const first = response.data.content[0];
    if (first) {
      const row = page.locator('app-credits tbody tr').filter({ hasText: first.reference });
      await row.getByRole('button', { name: 'Détails' }).click();
      const detailPath = '/api/credits/' + encodeURIComponent(first.reference);
      const detail = await (async () => {
        const end = Date.now() + 15000;
        while (Date.now() < end) { const found = traffic.entries.find(item => item.path === detailPath); if (found) return found; await new Promise(resolve => setTimeout(resolve, 100)); }
        throw new Error('Credit detail response not observed');
      })();
      check(username, 'Détail Crédit ADVISOR authentifié', detail.status === 200 && detail.data?.reference === first.reference);
      if (first.status === 'PENDING') check(username, 'Motif exigé avant refus ADVISOR',
        await page.getByRole('button', { name: 'Refuser' }).isDisabled());
    } else check(username, 'État vide ADVISOR', (await element.innerText()).includes('Aucune demande'));
  } else {
    check(username, 'Création réservée au CLIENT / identité non saisie',
      await page.locator('app-credits input[name="amount"]').count() === 1
      && await page.locator('app-credits input[name="durationMonths"]').count() === 1
      && await page.locator('app-credits input[name="customerId"], app-credits input[name="channel"]').count() === 0);
    check(username, 'Historique personnel et absence de filtres globaux',
      await page.locator('app-credits select[name="status"]').count() === 0
      && await page.locator('app-credits textarea[name="decisionReason"]').count() === 0);
  }
}

function safeBrowserError(error) {
  const value = error instanceof Error ? `${error.name}: ${error.message}\n${error.stack || ''}` : String(error);
  return value
    .replace(/\beyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\b/g, '[JWT REDACTED]')
    .replace(/\bBearer\s+\S+/gi, 'Bearer [REDACTED]')
    .replace(/(access_token|refresh_token|id_token|code_verifier|password|client_secret|authorization|code)=([^&\s]+)/gi, '$1=[REDACTED]')
    .slice(0, 1800);
}

async function runUser(browser, username, jwks) {
  const context = await browser.newContext({ serviceWorkers: 'block' });
  let observer;
  try {
    const page = await context.newPage();
    const traffic = (deployedOnly || creditsOnly) ? observeApi(page) : null;
    let authorization;
    let apiBeforeAuthentication = 0;
    let tokenReceived = false;
    if (rbacOnly || deployedOnly || creditsOnly) {
      page.on('request', request => { if (!tokenReceived && request.url().startsWith(origin + '/api/')) apiBeforeAuthentication++; });
      page.on('response', response => {
        if (response.url() === oidc + '/token' && response.ok()) tokenReceived = true;
      });
    }
    page.on('request', request => {
      const url = new URL(request.url());
      // The initial anonymous check-sso request is not the interactive login.
      if (url.href.startsWith(oidc + '/auth?') && url.searchParams.get('prompt') !== 'none' && !authorization) {
        authorization = url.searchParams;
        const redirect = authorization.get('redirect_uri');
        if (redirect && authorization.get('state')) observer = observeCallback(page, new URL(redirect), authorization.get('state'), issuer, timeout);
      }
    });
    let tokenResponse;
    if (rbacOnly || deployedOnly || creditsOnly) {
      tokenResponse = tokenReply(page, 'authorization_code');
      console.log(`Connexion manuelle requise via URL protégée : ${username}`);
      await page.goto(origin + ((deployedOnly || creditsOnly) ? '/accounts' : '/customers'), { waitUntil: 'domcontentloaded', timeout: 30000 });
    } else {
      await page.goto(origin, { waitUntil: 'domcontentloaded', timeout: 30000 });
      const login = page.getByRole('button', { name: 'Connexion', exact: true });
      await login.waitFor({ timeout: 20000 });
      if (httpOnly) {
        const anonymousPath = '/api/customers/1';
        const anonymousRequest = apiRequest(page, anonymousPath);
        const anonymous = await angularHttp(page, [anonymousPath]);
        check(username, 'Gateway réel : requête anonyme 401 sans Bearer', anonymous.statuses[0] === 401
          && !(await (await anonymousRequest).allHeaders()).authorization);
      }
      tokenResponse = tokenReply(page, 'authorization_code');
      console.log(`Connexion manuelle requise : ${username}`);
      await login.click();
    }
    await page.bringToFront();
    const response = await tokenResponse;
    const form = new URLSearchParams(response.request().postData() || '');
    const callback = observer ? await observer.result : null;
    const challenge = authorization?.get('code_challenge');
    const verifier = form.get('code_verifier');
    if (rbacOnly) check(username, 'Anonyme : redirection Keycloak automatique avec URL cible et aucun appel métier prématuré',
      authorization?.get('redirect_uri') === origin + '/customers' && apiBeforeAuthentication === 0);
    if (deployedOnly || creditsOnly) check(username, 'Protected deep link / no premature API request', authorization?.get('redirect_uri') === origin + '/accounts' && apiBeforeAuthentication === 0);
    check(username, 'Authorization Code / client public / PKCE S256', authorization?.get('response_type') === 'code'
      && authorization.get('client_id') === 'ebanking-angular' && authorization.get('response_mode') === 'fragment'
      && authorization.get('code_challenge_method') === 'S256' && Boolean(challenge) && !form.has('client_secret'));
    check(username, 'Callback state et code', callback?.code && callback.code === form.get('code'));
    check(username, 'Échange code et code_verifier S256', response.status() === 200 && form.get('grant_type') === 'authorization_code'
      && form.get('client_id') === 'ebanking-angular' && form.get('redirect_uri') === authorization?.get('redirect_uri')
      && verifier && crypto.createHash('sha256').update(verifier).digest('base64url') === challenge);
    if (response.status() !== 200) throw new Error('Token endpoint rejected');
    const payload = await response.json();
    const identity = await validateJwt(username, payload.access_token, jwks);
    if (!identity) return null;
    const { claims, username: authenticatedUser, role: authenticatedRole } = identity;
    if (deployedOnly || creditsOnly) {
      check(username, 'Requested account authenticated', authenticatedUser === username);
      const deployed = creditsOnly ? (await creditsLifecycle(page, identity, traffic, check), {})
        : await deployedLifecycle(page, identity, payload, traffic, check, validateJwt, tokenReply, jwks);
      return { username: authenticatedUser, subject: claims.sub, role: authenticatedRole, ...deployed };
    }

    await page.waitForSelector('app-root app-navbar', { timeout: 20000 });
    const state = await inspectSession(page, claims.sub, authenticatedRole, credentials(payload));
    if (!state.serviceFound) console.log(`Diagnostic | ${authenticatedUser} | Injecteur de service non résolu`);
    check(authenticatedUser, 'AuthService authentifié / JWT original en mémoire', state.authenticated && state.digest === crypto.createHash('sha256').update(payload.access_token).digest('hex'));
    check(authenticatedUser, 'Identité et rôles exposés par AuthService', state.identity);
    check(authenticatedUser, 'Aucun JWT dans localStorage/sessionStorage', !state.persisted);
    check(authenticatedUser, 'URL nettoyée et application Angular initialisée', state.cleanedUrl);
    if (sessionOnly) await sessionLifecycle(page, identity, payload, jwks);
    if (httpOnly) await httpLifecycle(page, identity, payload, jwks);
    if (rbacOnly) await rbacLifecycle(page, identity, payload, jwks);
    const interfaces = interfacesOnly ? await interfacesLifecycle(page, identity) : apiOnly ? await apiLifecycle(page, identity, payload, navigateAngular, check) : {};
    return { username: authenticatedUser, subject: claims.sub, role: authenticatedRole, ...interfaces };
  } catch (error) {
    console.log(`Diagnostic | ${username} | ${safeBrowserError(error)}`);
    check(username, 'Campagne navigateur complète', false);
    return null;
  } finally {
    observer?.finish({ error: 'Campagne terminée' });
    await context.close();
  }
}

(async () => {
  const jwksResponse = await fetch(oidc + '/certs', { redirect: 'error', signal: AbortSignal.timeout(10000) });
  if (!jwksResponse.ok) throw new Error('JWKS indisponible');
  const jwks = await jwksResponse.json();
  if (apiOnly || deployedOnly) {
    for (const path of ['/customers/me', '/chat?message=verification']) {
      const response = await fetch(origin + '/api' + path, { redirect: 'error', signal: AbortSignal.timeout(15000) });
      const body = await response.text();
      check('Anonyme', 'Proxy API HTTP 401 sans donn?es bancaires', response.status === 401 && !/\"(?:email|balance|customerId|access_token)\"\s*:/i.test(body));
    }
  }
  const browser = await chromium.launch({ channel: 'chrome', headless: false });
  try {
    const identities = [];
    const selected = apiUser ? users.filter(([name]) => name === apiUser) : (interfacesOnly || apiOnly || deployedOnly || creditsOnly) ? [users[2], users[0], users[1]] : httpOnly ? [users[2], users[0]] : sessionOnly ? users.slice(0, 1) : users;
    for (const [username] of selected) identities.push(await runUser(browser, username, jwks));
    if (apiUser) check('Identités', 'Compte ciblé authentifié', identities.length === 1 && identities[0]?.username === apiUser);
    else if (httpOnly) check('Identités', 'CLIENT et ADVISOR distincts testés', identities.every(Boolean)
      && new Set(identities.map(identity => identity.role)).size === 2 && new Set(identities.map(identity => identity.subject)).size === 2);
    else if (!sessionOnly) check('Identités', 'Trois comptes attendus et subjects distincts', identities.every(Boolean)
      && new Set(identities.map(identity => identity.username)).size === users.length
      && new Set(identities.map(identity => identity.subject)).size === users.length);
    if (deployedOnly || interfacesOnly || (apiOnly && !apiUser)) {
      const first = identities.find(identity => identity?.username === 'client1');
      const second = identities.find(identity => identity?.username === 'client2');
      check('CLIENT', 'Distinct profiles and disjoint account IDs', first && second && first.profileId === 1 && second.profileId === 2
        && first.accountIds.every(id => !second.accountIds.includes(id)));
    }
  } finally {
    await browser.close();
  }
})().catch(() => check('Campagne', 'Transport local et navigateur', false)).finally(() => {
  const pass = results.filter(Boolean).length;
  const fail = results.length - pass;
  console.log(`PASS ${pass} | FAIL ${fail}`);
  process.exitCode = fail ? 1 : 0;
});

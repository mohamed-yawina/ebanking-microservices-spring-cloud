// Read-only Gateway smoke test with real Keycloak PKCE and the existing callback observer.
const crypto = require('node:crypto');
const { observeCallback } = require('./pkce-callback.cjs');
delete process.env.DEBUG;
delete process.env.PWDEBUG;
delete process.env.NODE_DEBUG;
const { chromium } = require('playwright-core');
const config = Object.fromEntries(require('../postman/keycloak-local.postman_environment.json').values.map(({ key, value }) => [key, value]));
const oidc = config.issuer + '/protocol/openid-connect';
const gateway = 'http://localhost:8080';
const missing = `/credits/CR-${crypto.randomUUID()}`;
const results = [];
const check = (label, ok) => { results.push(Boolean(ok)); console.log(`${ok ? 'PASS' : 'FAIL'} | ${label}`); };
async function request(url, options = {}) { return fetch(url, { ...options, redirect: 'error', signal: AbortSignal.timeout(15000) }); }

async function acquire(browser, username, role, jwks, report = check) {
    const verifier = crypto.randomBytes(32).toString('base64url');
    const challenge = crypto.createHash('sha256').update(verifier).digest('base64url');
    const state = crypto.randomBytes(32).toString('base64url');
    const callback = new URL(config.redirect_uri);
    const auth = new URL(oidc + '/auth');
    auth.search = new URLSearchParams({ client_id: config.client_id, redirect_uri: callback.href,
        response_type: 'code', response_mode: 'fragment', scope: 'openid', code_challenge: challenge,
        code_challenge_method: 'S256', state, prompt: 'login', login_hint: username });
    const context = await browser.newContext({ serviceWorkers: 'block' });
    let captured;
    try {
        const page = await context.newPage();
        const observer = observeCallback(page, callback, state, config.issuer, 300000);
        console.log(`Connexion manuelle requise : ${username}`);
        try { await page.goto(auth.href, { timeout: 15000, waitUntil: 'domcontentloaded' }); await page.bringToFront(); }
        catch { observer.finish({ error: 'Navigation failed' }); }
        captured = await observer.result;
    } finally { await context.close(); }
    if (!captured?.code || captured.error) throw Error('OAuth callback unavailable');
    const response = await request(oidc + '/token', { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: new URLSearchParams({ grant_type: 'authorization_code', client_id: config.client_id,
            redirect_uri: callback.href, code: captured.code, code_verifier: verifier }) });
    if (!response.ok) throw Error('Token exchange failed');
    const payload = await response.json();
    const token = payload.access_token;
    const claims = validateToken(token, username, role, jwks);
    report(`${username} PKCE et JWT RS256 verifie`, Boolean(claims));
    if (!claims) throw Error('Unexpected authenticated identity');
    return { token, claims, refreshToken: payload.refresh_token };
}

function validateToken(token, username, role, jwks) {
    const [h, p, signature] = token.split('.');
    const header = JSON.parse(Buffer.from(h, 'base64url'));
    const claims = JSON.parse(Buffer.from(p, 'base64url'));
    const key = jwks.keys.find(k => k.kid === header.kid && k.kty === 'RSA' && k.alg === 'RS256' && k.use === 'sig');
    const roles = claims.realm_access?.roles;
    const valid = header.alg === 'RS256' && key && crypto.verify('RSA-SHA256', Buffer.from(`${h}.${p}`), crypto.createPublicKey({ key, format: 'jwk' }), Buffer.from(signature, 'base64url'))
        && claims.iss === config.issuer && [].concat(claims.aud || []).includes(config.audience) && claims.exp > Date.now()/1000
        && (claims.nbf === undefined || claims.nbf <= Date.now()/1000)
        && typeof claims.sub === 'string' && claims.sub.trim() && claims.preferred_username === username && Array.isArray(roles) && roles.includes(role);
    return valid ? claims : null;
}

async function verify(token, method, path, expected, body, headers = {}) {
    const response = await request(gateway + path, { method, headers: { ...(token ? {Authorization: `Bearer ${token}`} : {}),
        ...(body === undefined ? {} : {'Content-Type':'application/json'}), ...headers }, body: body === undefined ? undefined : JSON.stringify(body) });
    const content = await response.text();
    const data = (() => { try { return JSON.parse(content); } catch { return null; } })();
    const safe = !token || !content.includes(token);
    const page = expected !== 200 || Array.isArray(data?.content) && Number.isInteger(data?.totalElements);
    const noPersonalData = expected !== 401 && expected !== 403 || !/"(?:customerId|advisorSubject|email|amount|decisionReason)"\s*:/i.test(content);
    check(`${method} ${path.replace(missing, '/credits/<inexistant>')} HTTP ${expected} (observe ${response.status})`, response.status === expected && safe && page && noPersonalData);
}

async function main() {
    for (const [method, path] of [['POST','/credits'],['GET','/credits/me'],['GET', missing],['GET','/credits'],['PATCH',missing+'/accept'],['PATCH',missing+'/refuse']]) {
        await verify(null, method, path, 401);
    }
    await verify('invalid-token', 'GET', '/credits/me', 401);
    for (const suffix of ['/accept','/refuse']) {
        const cors = await request(gateway + missing + suffix, {method:'OPTIONS',headers:{Origin:'http://localhost:4200','Access-Control-Request-Method':'PATCH','Access-Control-Request-Headers':'authorization,content-type'}});
        check('Angular PATCH preflight '+suffix, cors.status === 200 && cors.headers.get('access-control-allow-origin') === 'http://localhost:4200' && cors.headers.get('access-control-allow-methods')?.includes('PATCH'));
    }
    const jwksResponse = await request(oidc + '/certs');
    if (!jwksResponse.ok) throw Error('JWKS unavailable');
    const jwks = await jwksResponse.json();
    const browser = await chromium.launch({channel:'chrome',headless:false});
    try {
        const { token: client } = await acquire(browser, 'client1', 'CLIENT', jwks);
        await verify(client, 'GET', '/credits/me', 200, undefined, {'X-Customer-Id':'999','X-Roles':'ADVISOR'});
        await verify(client, 'GET', '/credits', 403, undefined, {'X-Roles':'ADVISOR'});
        await verify(client, 'GET', missing, 404);
        await verify(client, 'POST', '/credits', 400, {amount:0,durationMonths:12});
        await verify(client, 'PATCH', missing+'/accept', 403);
        const { token: advisor } = await acquire(browser, 'advisor1', 'ADVISOR', jwks);
        await verify(advisor, 'GET', '/credits?size=1&channel=ANGULAR', 200);
        await verify(advisor, 'GET', '/credits/me', 403);
        await verify(advisor, 'POST', '/credits', 403);
        await verify(advisor, 'GET', missing, 404);
        await verify(advisor, 'PATCH', missing+'/accept', 404);
        await verify(advisor, 'PATCH', missing+'/refuse', 404, {decisionReason:'Fixture only'});
        await verify(advisor, 'DELETE', missing, 403);
    } finally { await browser.close(); }
}
if (require.main === module) main().catch(() => { check('Campagne OAuth/HTTP complete', false); }).finally(() => {
    const pass = results.filter(Boolean).length;
    const fail = results.length - pass;
    console.log(`PASS ${pass} | FAIL ${fail}`);
    process.exitCode = fail ? 1 : 0;
});

module.exports = { acquire, validateToken, request, config, oidc };

const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawnSync } = require('node:child_process');

// Disable diagnostic output that could contain OAuth requests or responses.
delete process.env.DEBUG;
delete process.env.PWDEBUG;
delete process.env.NODE_DEBUG;
const newman = require('newman');
const { chromium } = require('playwright-core');

const root = path.resolve(__dirname, '../..');
const collection = require('../postman/keycloak.postman_collection.json');
const environment = require('../postman/keycloak-local.postman_environment.json');
const config = Object.fromEntries(environment.values.map(({ key, value }) => [key, value]));
const users = [['client1', 'CLIENT'], ['client2', 'CLIENT'], ['advisor1', 'ADVISOR']];
const args = process.argv.slice(2);
const loginTimeout = Number(args[args.indexOf('--login-timeout') + 1] || 180) * 1000;
const skipLogin = args.includes('--skip-login');
const skipExpired = args.includes('--skip-expired');
const started = new Date().toISOString();
const results = [];
const report = path.join(root, 'docs', 'KEYCLOAK_TEST_REPORT.md');

function writeReport() {
    const counts = ['PASS', 'FAIL', 'SKIPPED'].map(status => `${status} ${results.filter(r => r.status === status).length}`);
    const rows = results.map(r => `| ${r.scope} | ${r.test} | ${r.status} | ${r.detail || ''} |`);
    fs.writeFileSync(report, [
        '# Phase 3.8 – Tests Keycloak', '',
        `Exécution UTC : ${started}`, '',
        `Realm : ${config.issuer}`, '',
        `Client : ${config.client_id} · audience : ${config.audience} · Authorization Code + PKCE S256`, '',
        `**${counts.join(' · ')}**`, '',
        '| Périmètre | Test | Résultat | Détail |', '|---|---|---|---|', ...rows, '',
        'Lorsqu’un access token est obtenu, la suite vérifie sa signature avec `node:crypto`, la clé publique RSA du JWKS et le `kid` du JWT. Les assertions Newman couvrent l’algorithme, l’issuer, l’audience, la durée de vie de 300 secondes, le nom d’utilisateur, le rôle realm, le subject et UserInfo (HTTP 200 et subject cohérent).', '',
        'Les valeurs des tokens, des codes OAuth, des mots de passe et des sujets restent en mémoire. Le rapport contient uniquement les statuts et les noms des tests.', '',
        '## Reproduction', '', 'Depuis la racine du dépôt (Chrome installé) :', '', '```powershell',
        'npm.cmd ci --prefix tests',
        'powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1',
        '```', '',
        'Saisir les mots de passe directement dans les fenêtres de connexion Keycloak ouvertes successivement. `-SkipLogin` exécute uniquement les contrôles publics. `-SkipExpired` désactive l’attente de l’expiration naturelle.', '',
        'Les autorisations métier Spring Security sont hors périmètre.', ''
    ].join('\n'), 'utf8');
}

function record(scope, test, status, detail = '') {
    results.push({ scope, test, status, detail });
    console.log(`${status} | ${scope} | ${test}${detail ? ' | ' + detail : ''}`);
    writeReport();
}

function check(scope, test, ok, detail = '') {
    record(scope, test, ok ? 'PASS' : 'FAIL', detail);
}

function skipUser(username, reason) {
    record(username, 'Authorization Code + PKCE S256', 'SKIPPED', reason);
    record(username, 'Signature JWT RS256 via JWKS', 'SKIPPED', reason);
    record(username, 'JWT claims et UserInfo authentifié', 'SKIPPED', reason);
}

function runCollection(folder, scope, variables = {}) {
    return new Promise(resolve => {
        let assertions = 0;
        const runtimeEnvironment = {
            ...environment,
            values: environment.values.map(v => ({ ...v, value: variables[v.key] ?? v.value }))
        };
        const run = newman.run({
            collection, environment: runtimeEnvironment, folder,
            reporters: [], silent: true, timeoutRequest: 10000, ignoreRedirects: true
        }, (error, summary) => {
            if (error || !summary || assertions === 0) {
                record(scope, 'Exécution Newman', 'FAIL', 'Erreur d’exécution ou aucune assertion');
            } else if (summary.run.failures.length && summary.run.failures.some(f => f.error.name !== 'AssertionError')) {
                record(scope, 'Exécution Newman', 'FAIL', 'Erreur de requête ou de script');
            }
            resolve();
        });
        run.on('assertion', (error, event) => {
            assertions++;
            record(scope, event.assertion, error || event.error ? 'FAIL' : 'PASS');
        });
    });
}

async function localJson(url, options = {}) {
    const response = await fetch(url, { ...options, redirect: 'error', signal: AbortSignal.timeout(10000) });
    if (!response.ok) throw new Error('HTTP request failed');
    return response.json();
}

function decodeJwt(token) {
    const parts = token.split('.');
    if (parts.length !== 3 || parts.some(part => !/^[A-Za-z0-9_-]+$/.test(part))) throw new Error('Invalid JWT');
    return {
        header: JSON.parse(Buffer.from(parts[0], 'base64url')),
        claims: JSON.parse(Buffer.from(parts[1], 'base64url')),
        message: Buffer.from(`${parts[0]}.${parts[1]}`),
        signature: Buffer.from(parts[2], 'base64url')
    };
}

function verifySignature(jwt, jwks) {
    if (jwt.header.alg !== 'RS256' || !jwt.header.kid) return false;
    const key = jwks.keys.find(k => k.kid === jwt.header.kid && k.kty === 'RSA' && k.alg === 'RS256' && k.use === 'sig');
    if (!key) return false;
    return crypto.verify('RSA-SHA256', jwt.message, crypto.createPublicKey({ key, format: 'jwk' }), jwt.signature);
}

async function acquireToken(browser, username) {
    const verifier = crypto.randomBytes(32).toString('base64url');
    const challenge = crypto.createHash('sha256').update(verifier).digest('base64url');
    const state = crypto.randomBytes(32).toString('base64url');
    const callback = new URL(config.redirect_uri);
    const url = new URL(`${config.issuer}/protocol/openid-connect/auth`);
    url.search = new URLSearchParams({
        client_id: config.client_id, redirect_uri: config.redirect_uri,
        response_type: 'code', scope: 'openid', code_challenge: challenge,
        code_challenge_method: 'S256', state, prompt: 'login', login_hint: username
    });

    const context = await browser.newContext({ serviceWorkers: 'block' });
    let timer;
    try {
        let complete;
        const callbackResult = new Promise(resolve => { complete = resolve; });
        await context.route(u => u.origin === callback.origin && u.pathname === callback.pathname, async route => {
            const returned = new URL(route.request().url());
            const valid = returned.searchParams.get('state') === state && !returned.searchParams.has('error');
            const code = valid ? returned.searchParams.get('code') : null;
            await route.fulfill({ status: 200, contentType: 'text/plain', body: 'Connexion recue. Retour aux tests locaux.' });
            complete(code);
        });
        const page = await context.newPage();
        page.on('close', () => complete(null));
        await page.goto(url.href, { timeout: 15000, waitUntil: 'domcontentloaded' });
        await page.bringToFront();
        console.log(`Connexion manuelle requise pour ${username} dans Chrome (maximum ${loginTimeout / 1000} s).`);
        timer = setTimeout(() => complete(null), loginTimeout);
        const code = await callbackResult;
        if (!code) return null;
        const tokenResponse = await localJson(`${config.issuer}/protocol/openid-connect/token`, {
            method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
            body: new URLSearchParams({ grant_type: 'authorization_code', client_id: config.client_id,
                redirect_uri: config.redirect_uri, code, code_verifier: verifier })
        });
        if (typeof tokenResponse.access_token !== 'string' || tokenResponse.token_type?.toLowerCase() !== 'bearer') {
            throw new Error('Missing access token');
        }
        return tokenResponse.access_token;
    } finally {
        clearTimeout(timer);
        await context.close();
    }
}

async function main() {
    const branch = spawnSync('git', ['branch', '--show-current'], { cwd: root, encoding: 'utf8' });
    check('Git', 'Branche feature/ebanking-v2', branch.status === 0 && branch.stdout.trim() === 'feature/ebanking-v2');
    const docker = spawnSync('docker', ['ps', '--filter', 'name=ebanking-keycloak', '--format', '{{.Names}} {{.Status}}'], { cwd: root, encoding: 'utf8' });
    if (docker.status !== 0) record('Docker', 'Keycloak et sa base sains', 'SKIPPED', 'Docker inaccessible');
    else check('Docker', 'Keycloak et sa base sains', ['ebanking-keycloak', 'ebanking-keycloak-db'].every(name => docker.stdout.split(/\r?\n/).some(line => line.startsWith(name + ' ') && line.includes('(healthy)'))));

    await runCollection('Public endpoints', 'Public');
    let jwks;
    try {
        jwks = await localJson(`${config.issuer}/protocol/openid-connect/certs`);
        if (!Array.isArray(jwks.keys)) throw new Error('Invalid JWKS');
    } catch (_) {
        record('Public', 'Chargement JWKS pour la signature', 'FAIL');
    }

    const acquired = [];
    let browser;
    let blocker = skipLogin ? 'Option -SkipLogin' : '';
    if (!skipLogin) {
        try {
            browser = await chromium.launch({ channel: 'chrome', headless: false });
        } catch (_) {
            blocker = 'Chrome/Playwright indisponible';
        }
    }
    try {
        for (const [username, role] of users) {
            if (!browser) {
                skipUser(username, blocker);
                continue;
            }
            let token;
            try {
                token = await acquireToken(browser, username);
            } catch (_) {
                record(username, 'Authorization Code + PKCE S256', 'FAIL', 'Échec de la navigation ou de l’échange du code');
                record(username, 'Signature JWT RS256 via JWKS et assertions Newman', 'SKIPPED', 'Aucun access token');
                continue;
            }
            if (!token) {
                skipUser(username, 'Connexion manuelle non terminée ou refusée');
                continue;
            }
            record(username, 'Authorization Code + PKCE S256', 'PASS');
            try {
                const jwt = decodeJwt(token);
                const validSignature = Boolean(jwks) && verifySignature(jwt, jwks);
                check(username, 'Signature JWT RS256 via JWKS', validSignature);
                if (validSignature && jwt.claims.preferred_username === username) {
                    acquired.push({ username, token, claims: jwt.claims });
                }
            } catch (_) {
                record(username, 'Signature JWT RS256 via JWKS', 'FAIL', 'JWT ou clé non valide');
            }
            await runCollection('Authenticated user', username, { access_token: token, expected_username: username, expected_role: role });
        }
    } finally {
        if (browser) await browser.close();
    }

    if (acquired.length === users.length) {
        const subjects = acquired.map(item => item.claims.sub);
        check('Identités', 'Trois sub distincts', subjects.every(sub => typeof sub === 'string' && sub.length > 0) && new Set(subjects).size === users.length);
    } else {
        record('Identités', 'Trois sub distincts', 'SKIPPED', 'Trois tokens vérifiés requis');
    }

    const expirable = acquired.filter(item => Number.isInteger(item.claims.exp)).sort((a, b) => a.claims.exp - b.claims.exp)[0];
    if (skipExpired || !expirable) {
        record('Expiration', 'UserInfo avec token expiré', 'SKIPPED', skipExpired ? 'Option -SkipExpired' : 'Aucun token vérifié');
    } else {
        const delay = Math.max(0, expirable.claims.exp * 1000 - Date.now() + 2000);
        if (delay > 305000) {
            record('Expiration', 'UserInfo avec token expiré', 'SKIPPED', 'Expiration au-delà de 305 secondes');
        } else {
            console.log(`Attente de l’expiration naturelle du token (${Math.ceil(delay / 1000)} s).`);
            await new Promise(resolve => setTimeout(resolve, delay));
            await runCollection('Expired token', 'Expiration', { access_token: expirable.token });
        }
    }
    writeReport();
    process.exitCode = results.some(r => r.status === 'FAIL') ? 1 : results.some(r => r.status === 'SKIPPED') ? 2 : 0;
}

main().catch(() => {
    record('Exécution', 'Suite interrompue', 'FAIL', 'Erreur inattendue');
    process.exitCode = 1;
});

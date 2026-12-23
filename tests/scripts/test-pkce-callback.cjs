const assert = require('node:assert/strict');
const http = require('node:http');
const { chromium } = require('playwright-core');
const { parseCallback, observeCallback } = require('./pkce-callback.cjs');

// Synthetic values only. The test uses a disposable loopback server and Chrome context.
async function main() {
    const callback = new URL('http://localhost:4200/__keycloak-test-callback');
    assert.equal(parseCallback(callback.href + '#code=example&state=expected', callback, 'expected').code, 'example');
    assert.ok(parseCallback(callback.href + '#code=example&state=incorrect', callback, 'expected').error);
    assert.ok(parseCallback(callback.href + '#code=example&state=expected&state=expected', callback, 'expected').error);
    assert.ok(parseCallback(callback.href + '?code=example&state=expected', callback, 'expected').error);
    assert.equal(parseCallback('http://localhost:4201/__keycloak-test-callback#code=example&state=expected', callback, 'expected'), null);

    let routeHits = 0;
    const requests = [];
    const server = http.createServer((request, response) => {
        requests.push(request.url);
        if (request.url === '/start') {
            response.writeHead(302, { Location: '/callback#code=synthetic&state=expected' });
            response.end();
        } else {
            response.end('Synthetic callback');
        }
    });
    await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
    const base = `http://127.0.0.1:${server.address().port}`;
    let browser;
    try {
        browser = await chromium.launch({ channel: 'chrome', headless: true });
        const context = await browser.newContext({ serviceWorkers: 'block' });
        await context.route(url => url.pathname === '/callback', async route => {
            routeHits++;
            await route.fulfill({ body: 'routed' });
        });
        const page = await context.newPage();
        const observer = observeCallback(page, new URL(base + '/callback'), 'expected', base, 5000);
        await page.goto(base + '/start');
        const result = await observer.result;
        assert.equal(routeHits, 0, 'Original route interception misses the redirected request');
        assert.equal(result.code, 'synthetic');
        assert.equal(result.source, 'Location HTTP');
        assert.ok(requests.includes('/callback'));
        assert.ok(requests.every(url => !url.includes('synthetic') && !url.includes('state=')));
        console.log('PASS: route manquée reproduite, retour Location capturé, state vérifié, fragment absent des requêtes HTTP.');
    } finally {
        if (browser) await browser.close();
        server.close();
    }
}

main().catch(() => { console.error('FAIL: régression callback PKCE'); process.exitCode = 1; });

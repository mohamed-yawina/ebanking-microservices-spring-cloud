// A Playwright route does not match the target of every HTTP redirect.
// Observe the OAuth Location before navigation, with frame navigation as a fallback.
function parseCallback(value, callback, expectedState) {
    let actual;
    try { actual = new URL(value, callback); } catch (_) { return null; }
    if (actual.origin !== callback.origin || actual.pathname !== callback.pathname) return null;

    const params = new URLSearchParams(actual.hash.slice(1));
    if (actual.searchParams.has('code') || actual.searchParams.has('state') || actual.searchParams.has('error')) {
        return { error: 'Mode de réponse OAuth inattendu (query au lieu de fragment)' };
    }
    if (!params.has('code') && !params.has('state') && !params.has('error')) return null;
    if (params.getAll('state').length !== 1 || params.get('state') !== expectedState) {
        return { error: 'State OAuth absent, dupliqué ou incorrect' };
    }
    if (params.has('error')) {
        const known = ['access_denied', 'login_required', 'interaction_required', 'invalid_request', 'server_error'];
        const error = params.get('error');
        return { error: `Retour OAuth en erreur (${known.includes(error) ? error : 'non classée'})` };
    }
    if (params.getAll('code').length !== 1 || !params.get('code')) {
        return { error: 'Code d’autorisation absent ou dupliqué' };
    }
    return { code: params.get('code') };
}

function observeCallback(page, callback, expectedState, issuer, timeoutMs) {
    let resolveResult;
    let settled = false;
    const result = new Promise(resolve => { resolveResult = resolve; });
    const finish = value => {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        resolveResult(value);
    };
    const inspect = (value, source) => {
        const parsed = parseCallback(value, callback, expectedState);
        if (parsed) finish({ ...parsed, source });
    };
    const timer = setTimeout(() => finish({ error: 'Délai expiré sans retour OAuth observé' }), timeoutMs);
    page.on('response', response => {
        if (response.status() < 300 || response.status() >= 400) return;
        if (new URL(response.url()).origin !== new URL(issuer).origin) return;
        const location = response.headers().location;
        if (location) inspect(new URL(location, response.url()).href, 'Location HTTP');
    });
    page.on('framenavigated', frame => {
        if (frame === page.mainFrame()) inspect(frame.url(), 'Navigation du navigateur');
    });
    page.on('close', () => finish({ error: 'Fenêtre de connexion fermée avant le retour OAuth' }));
    return { result, finish };
}

module.exports = { parseCallback, observeCallback };

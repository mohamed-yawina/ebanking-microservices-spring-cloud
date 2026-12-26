// Production E2E: interact with rendered pages and observe the actual Nginx API traffic.
// The deployed application requires no Angular debug injector or test-only hooks.
const origin = 'http://localhost:4200';

function observeApi(page) {
  const entries = [];
  const requests = [];
  page.on('request', request => {
    requests.push(request);
  });
  page.on('response', async response => {
    const url = new URL(response.url());
    if (url.origin !== origin || !url.pathname.startsWith('/api/')) return;
    try {
      const data = url.pathname === '/api/chat' ? await response.text() : await response.json().catch(() => null);
      entries.push({ path: url.pathname, status: response.status(), data,
        authorization: (await response.request().allHeaders()).authorization });
    } catch { /* A navigation can cancel an unfinished response. */ }
  });
  return { entries, requests };
}

async function observed(traffic, path, start = 0, timeout = 15000) {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    const entry = traffic.entries.slice(start).find(item => item.path === path);
    if (entry) return entry;
    await new Promise(resolve => setTimeout(resolve, 100));
  }
  throw new Error('Required API response not observed');
}

async function deployedLifecycle(page, identity, payload, traffic, check, validateJwt, tokenReply, jwks) {
  const { username, role, claims } = identity;
  const advisor = role === 'ADVISOR';
  let accessToken = payload.access_token;
  const authorized = entry => entry.status === 200 && entry.authorization === `Bearer ${accessToken}`;
  const ownId = username === 'client1' ? 1 : 2;
  const profilePath = '/api/customers/me';
  const accountsPath = advisor ? '/api/accounts' : `/api/accounts/customer/${ownId}`;
  const link = path => page.locator(`app-sidebar nav a[href="${path}"]`);
  async function visit(path, selector) {
    await link(path).click();
    await page.waitForURL(origin + path);
    await page.locator(selector).first().waitFor({ timeout: 20000 });
  }
  async function accountList(start = 0) {
    await page.locator('app-accounts table').waitFor({ timeout: 20000 });
    const accounts = await observed(traffic, accountsPath, start);
    const ids = await page.locator('app-accounts .account-id').evaluateAll(nodes => nodes.map(node => node.title));
    const data = accounts.data;
    check(username, 'Liste comptes réelle / JWT / rendu exact', authorized(accounts) && Array.isArray(data)
      && ids.length === data.length && data.every(a => ids.includes(a.id) && (advisor || a.customerId === ownId)));
    const management = page.locator('app-accounts .edit-btn, app-accounts .delete-btn, app-accounts .primary-btn');
    check(username, 'Actions bancaires réservées ADVISOR', advisor ? await management.count() > 0 : await management.count() === 0);
    return Array.isArray(data) ? data : [];
  }
  await page.waitForURL(origin + '/accounts', { timeout: 20000 });
  await page.locator('app-navbar .session-identity').waitFor({ timeout: 20000 });
  const navbar = await page.locator('app-navbar .session-identity').innerText();
  check(username, 'Identité et rôle navbar de production', navbar.includes(role) && navbar.includes(claims.name || username));
  check(username, 'Navigation RBAC', await link('/dashboard').count() === 1 && await link('/accounts').count() === 1
    && await link('/chatbot').count() === 1 && await link(advisor ? '/customers' : '/profile').count() === 1
    && await link(advisor ? '/profile' : '/customers').count() === 0);
  const accounts = await accountList();
  let profileId;
  if (!advisor) {
    const profile = await observed(traffic, profilePath);
    profileId = profile.data?.id;
    check(username, 'Profil authentifié utilisé pour les comptes', authorized(profile) && profileId === ownId);
    await visit('/profile', 'app-profile .stats-grid');
    check(username, 'Profil personnel rendu', (await page.locator('app-profile .stats-grid').innerText()).includes(profile.data.name));
    const foreign = ownId === 1 ? 2 : 1;
    for (const path of [`/api/customers/${foreign}`, `/api/accounts/customer/${foreign}`]) {
      const response = await page.request.get(origin + path, { headers: { Authorization: `Bearer ${accessToken}` }, maxRedirects: 0 });
      const text = await response.text();
      check(username, 'Gateway : accès étranger 403 sans données', response.status() === 403 && !text.includes(accessToken)
        && !/"(?:email|balance|customerId|keycloakSubject|access_token)"\s*:/i.test(text));
    }
  } else {
    await visit('/customers', 'app-customers table');
    const customers = await observed(traffic, '/api/customers');
    check(username, 'Consultation globale ADVISOR réelle', authorized(customers) && Array.isArray(customers.data)
      && await page.locator('app-customers .primary-btn').count() > 0);
  }
  await visit('/dashboard', 'app-dashboard .stats-grid');
  check(username, 'Dashboard et chargement différé', await page.locator('app-dashboard .stats-grid').isVisible());
  await visit('/chatbot', 'app-chatbot .chat-container');
  const suggestions = await page.locator('app-chatbot .suggestions').innerText();
  check(username, 'Chatbot et suggestions adaptées', advisor ? suggestions.includes('tous les clients') : suggestions.includes('mon profil'));
  if (username === 'client1') {
    const start = traffic.entries.length;
    await page.locator('app-chatbot input[name="message"]').fill('Donne uniquement mon identifiant client bancaire.');
    await page.locator('app-chatbot button[type="submit"]').click();
    const chat = await observed(traffic, '/api/chat', start, 90000);
    check(username, 'Chatbot réel via Nginx et Gateway', authorized(chat) && typeof chat.data === 'string'
      && /\b1\b/.test(chat.data) && !chat.data.includes(accessToken));
  }
  await visit('/accounts', 'app-accounts table');
  const start = traffic.entries.length;
  const restoredReply = tokenReply(page, 'authorization_code', 30000);
  await page.reload({ waitUntil: 'domcontentloaded' });
  const restoredResponse = await restoredReply;
  const restored = await restoredResponse.json();
  if (!restoredResponse.ok()) throw new Error('SSO renewal failed');
  const restoredIdentity = await validateJwt(username, restored.access_token, jwks);
  accessToken = restored.access_token;
  await page.waitForURL(origin + '/accounts');
  await accountList(start);
  check(username, 'Actualisation URL directe / SSO / identité conservée', restoredIdentity?.claims.sub === claims.sub
    && await page.locator('app-navbar .session-identity').isVisible());
  const persisted = await page.evaluate(tokens => [localStorage, sessionStorage].some(storage =>
    Array.from({ length: storage.length }, (_, i) => storage.getItem(storage.key(i)) || '')
      .some(value => tokens.some(token => token && value.includes(token)))),
  [payload.access_token, payload.refresh_token, payload.id_token, restored.access_token, restored.refresh_token, restored.id_token]);
  check(username, 'JWT absents du stockage navigateur et URL nettoyée', !persisted && !new URL(page.url()).hash && !new URL(page.url()).search);
  const outsideBearer = await Promise.all(traffic.requests.map(async request => {
    const url = new URL(request.url());
    if (url.origin === origin && url.pathname.startsWith('/api/')) return false;
    const headers = await request.allHeaders().catch(() => ({}));
    return /^Bearer\s/i.test(headers.authorization || '');
  }));
  check(username, 'Aucun Bearer hors API', !outsideBearer.some(Boolean));
  if (!advisor) {
    const global = traffic.entries.some(e => e.path === '/api/customers' || e.path === '/api/accounts');
    check(username, 'Aucun appel de liste globale CLIENT', !global);
    await page.goto(origin + '/customers', { waitUntil: 'domcontentloaded' });
    await page.waitForURL(origin + '/403', { timeout: 20000 });
    check(username, 'URL directe interdite après rechargement', await page.locator('app-access h2').isVisible());
  }
  return { profileId, accountIds: accounts.map(a => a.id) };
}

module.exports = { observeApi, deployedLifecycle };

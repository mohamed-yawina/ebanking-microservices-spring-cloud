const crypto = require('node:crypto');
const origin = 'http://localhost:4200';
const gateway = 'http://localhost:8080';

// Call the actual Angular services, including the registered HttpClient interceptor.
async function call(page, serviceMethod, args, method, path, token) {
  const response = page.waitForResponse(r => r.request().method() === method
    && new URL(r.url()).origin === origin && new URL(r.url()).pathname === '/api' + path, { timeout: 90000 });
  response.catch(() => {});
  const result = await page.evaluate(async ({ serviceMethod, args }) => {
    const view = globalThis.ng?.getInjector(document.querySelector('app-root'))?._lView;
    const queue = (view || []).filter(value => value?.records instanceof Map || value?.parentInjector);
    const visited = new Set();
    while (queue.length) {
      const injector = queue.shift();
      if (!injector || visited.has(injector)) continue;
      visited.add(injector);
      if (injector.records instanceof Map) {
        const service = [...injector.records.values()].map(record => record?.value)
          .find(value => typeof value?.[serviceMethod] === 'function');
        if (service) return new Promise(resolve => service[serviceMethod](...args).subscribe({
          next: data => resolve({ ok: true, data }),
          error: error => resolve({ ok: false, data: error.error })
        }));
      }
      queue.push(injector.injector, injector.parentInjector, injector.parent);
    }
    throw new Error('Angular service unavailable');
  }, { serviceMethod, args });
  const actual = await response;
  const headers = await actual.request().allHeaders();
  return { ...result, status: actual.status(), bearer: headers.authorization === `Bearer ${token}` };
}

function safeError(data, token, forbidden = []) {
  const body = JSON.stringify(data ?? '');
  return !body.includes(token) && !/eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+/.test(body)
    && !/"(?:balance|email|customerId|keycloakSubject|password|access_token)"\s*:/i.test(body)
    && forbidden.every(value => !value || !body.includes(value));
}

async function gatewayCall(token, method, path) {
  const response = await fetch(gateway + path, { method, headers: { Authorization: `Bearer ${token}` },
    redirect: 'error', signal: AbortSignal.timeout(15000) });
  return { status: response.status, data: response.status === 204 ? null : await response.json().catch(() => null) };
}

async function apiLifecycle(page, identity, payload, navigate, check) {
  const { username, role } = identity;
  const token = payload.access_token;
  const request = async (serviceMethod, args, method, path, expected, validate = () => true) => {
    const result = await call(page, serviceMethod, args, method, path, token);
    const valid = result.status === expected && result.bearer && result.ok === (expected < 400)
      && validate(result.data);
    check(username, `${method} ${path.replace(/^\/accounts\/(?!customer\/)[^/]+/, '/accounts/<id>')} HTTP ${expected}, Angular service/Bearer`, valid);
    return { ...result, valid };
  };
  await page.waitForSelector('app-dashboard .stats-grid', { timeout: 20000 });
  if (role === 'CLIENT') {
    const profile = await request('getCurrentCustomer', [], 'GET', '/customers/me', 200,
      data => data?.id === (username === 'client1' ? 1 : 2));
    if (!profile.valid) throw new Error('Profile unavailable');
    const id = profile.data.id;
    const foreign = id === 1 ? 2 : 1;
    const accounts = await request('getAccountsByCustomerId', [id], 'GET', `/accounts/customer/${id}`, 200,
      data => Array.isArray(data) && data.every(account => account.customerId === id));
    await request('getCustomerById', [foreign], 'GET', `/customers/${foreign}`, 403, data => safeError(data, token));
    await request('getAccountsByCustomerId', [foreign], 'GET', `/accounts/customer/${foreign}`, 403, data => safeError(data, token));
    if (accounts.valid && accounts.data.length) {
      const own = accounts.data[0];
      await request('getAccountDetails', [own.id], 'GET', `/accounts/${encodeURIComponent(own.id)}/details`, 200,
        data => data?.id === own.id && data.customerId === id && data.customer?.id === id);
    }
    // Actual Gemini invocation only once; prior backend campaigns validated injection and ADVISOR rights.
    if (username === 'client1') {
      await navigate(page, '/chatbot');
      await page.waitForSelector('app-chatbot .chat-container');
      await request('sendMessage', ['Donne uniquement mon identifiant client bancaire, sans autre information.'], 'GET', '/chat', 200,
        data => typeof data === 'string' && /\b1\b/.test(data) && safeError(data, token));
      // Simulate unavailability at the browser boundary, without stopping the actual backend.
      await page.route('**/api/customers/me', route => route.fulfill({ status: 503, contentType: 'application/json',
        body: JSON.stringify({ message: 'synthetic-sensitive-detail' }) }));
      try {
        await navigate(page, '/profile');
        await page.waitForSelector('app-profile .error');
        const error = await page.locator('app-profile .error').innerText();
        check(username, 'HTTP 503 simulé : message générique, aucun profil affiché', /indisponible/i.test(error)
          && !error.includes('synthetic-sensitive-detail') && await page.locator('app-profile .stats-grid').count() === 0);
      } finally { await page.unroute('**/api/customers/me'); }
    }
    return { profileId: id, accountIds: accounts.valid ? accounts.data.map(a => a.id) : [] };
  }

  const beforeCustomers = await request('getCustomers', [], 'GET', '/customers', 200, Array.isArray);
  const beforeAccounts = await request('getAccounts', [], 'GET', '/accounts', 200, Array.isArray);
  if (!beforeCustomers.valid || !beforeAccounts.valid) throw new Error('Baseline unavailable');
  const email = `angular-e2e-${crypto.randomUUID()}@example.test`;
  const name = 'Angular E2E fictif';
  const originalIds = new Set(beforeCustomers.data.map(c => c.id));
  let attempted = false;
  try {
    attempted = true;
    const created = await request('addCustomer', [{ name, email }], 'POST', '/customers', 201,
      c => Number.isSafeInteger(c?.id) && !originalIds.has(c.id) && c.name === name && c.email === email);
    if (!created.valid) throw new Error('Temporary customer creation failed');
    const id = created.data.id;
    await request('getCustomerById', [id], 'GET', `/customers/${id}`, 200, c => c?.email === email);
    await request('updateCustomer', [{ id, name: name + ' modifié', email }], 'PUT', `/customers/${id}`, 200,
      c => c?.id === id && c?.email === email && c?.name === name + ' modifié');
    const accountBody = { customerId: id, balance: 12.34, type: 'CURRENT_ACCOUNT' };
    const createdAccount = await request('addAccount', [accountBody], 'POST', '/accounts', 201,
      a => typeof a?.id === 'string' && a.customerId === id && a.balance === accountBody.balance);
    if (!createdAccount.valid) throw new Error('Temporary account creation failed');
    const aid = createdAccount.data.id;
    const accountPath = '/accounts/' + encodeURIComponent(aid);
    await request('getAccountById', [aid], 'GET', accountPath, 200, a => a?.id === aid && a.customerId === id);
    await request('getAccountDetails', [aid], 'GET', accountPath + '/details', 200,
      a => a?.id === aid && a.customerId === id && a.customer?.id === id);
    const updated = { customerId: id, balance: 23.45, type: 'SAVING_ACCOUNT' };
    await request('updateAccount', [aid, updated], 'PUT', accountPath, 200,
      a => a?.id === aid && a.customerId === id && a.balance === updated.balance && a.type === updated.type);
    const deleted = await request('deleteAccount', [aid], 'DELETE', accountPath, 204);
    if (!deleted.valid) throw new Error('Temporary account deletion failed');
    await request('deleteCustomer', [id], 'DELETE', `/customers/${id}`, 204);
  } finally {
    if (attempted) {
      // Re-discover only this run's uniquely marked fixture, including after a failed POST response.
      const list = await gatewayCall(token, 'GET', '/customers');
      if (list.status !== 200 || !Array.isArray(list.data)) throw new Error('Cleanup inventory unavailable');
      const fixtures = list.data.filter(c => c.email === email && !originalIds.has(c.id));
      for (const fixture of fixtures) {
        const accounts = await gatewayCall(token, 'GET', '/accounts/customer/' + fixture.id);
        if (accounts.status !== 200 || !Array.isArray(accounts.data) || accounts.data.some(a => a.customerId !== fixture.id)) throw new Error('Cleanup account inventory unavailable');
        for (const account of accounts.data) {
          const deleted = await gatewayCall(token, 'DELETE', '/accounts/' + encodeURIComponent(account.id));
          if (deleted.status !== 204) throw new Error('Cleanup account failed');
        }
        const deleted = await gatewayCall(token, 'DELETE', '/customers/' + fixture.id);
        if (deleted.status !== 204) throw new Error('Cleanup customer failed');
      }
      const finalCustomers = await gatewayCall(token, 'GET', '/customers');
      const finalAccounts = await gatewayCall(token, 'GET', '/accounts');
      const same = (a, b) => Array.isArray(a) && Array.isArray(b) && a.length === b.length
        && a.every(item => b.some(other => JSON.stringify(item) === JSON.stringify(other)));
      check(username, 'Nettoyage et données initiales intactes', finalCustomers.status === 200 && finalAccounts.status === 200
        && same(beforeCustomers.data, finalCustomers.data) && same(beforeAccounts.data, finalAccounts.data));
    }
  }
  return {};
}

module.exports = { apiLifecycle };

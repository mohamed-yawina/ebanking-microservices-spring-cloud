import { HttpClient, HttpErrorResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from './auth.service';
import { jwtInterceptor } from './jwt.interceptor';
import { API_AUDIENCE, KEYCLOAK_INSTANCE, KEYCLOAK_ISSUER } from './keycloak.config';

describe('JWT interceptor', () => {
  let http: HttpClient;
  let requests: HttpTestingController;
  const auth = {
    status: vi.fn(),
    refreshToken: vi.fn(),
    getAccessToken: vi.fn(),
    getSessionSubject: vi.fn(),
    getSubject: vi.fn()
  };

  beforeEach(() => {
    vi.resetAllMocks();
    auth.getSessionSubject.mockReturnValue('subject-1');
    auth.status.mockReturnValue('authenticated');
    auth.refreshToken.mockResolvedValue(true);
    auth.getAccessToken.mockReturnValue('synthetic-token');
    auth.getSubject.mockReturnValue('subject-1');
    TestBed.configureTestingModule({ providers: [
      provideHttpClient(withInterceptors([jwtInterceptor])),
      provideHttpClientTesting(),
      { provide: AuthService, useValue: auth }
    ] });
    http = TestBed.inject(HttpClient);
    requests = TestBed.inject(HttpTestingController);
  });

  afterEach(() => requests.verify());

  async function requestFor(url: string) {
    await Promise.resolve();
    return requests.expectOne(url);
  }

  it.each(['/api/customers', '/api/customers/me', '/api/accounts/customer/1', '/api/accounts/account-1/details',
    '/api/credits', '/api/credits/me', '/api/credits/me/telegram', '/api/credits/CR-123', '/api/credits/CR-123/accept', '/api/credits/CR-123/refuse',
    '/api/analytics/accounts/account-1', '/api/analytics/accounts/account-1?from=2026-12-01&to=2026-12-31', '/api/chat', `${location.origin}/api/customers/2`, 'http://localhost:8080/accounts'])('adds the Bearer only to Gateway URL %s', async url => {
    const result = firstValueFrom(http.get(url));
    const request = await requestFor(url);
    expect(auth.refreshToken).toHaveBeenCalledOnce();
    expect(request.request.headers.get('Authorization')).toBe('Bearer synthetic-token');
    expect(request.request.redirect).toBe('error');
    request.flush({});
    await result;
  });

  it.each(['https://external.example/api/customers', '//external.example/api/accounts',
    'http://localhost:8080.evil.example/customers', 'http://localhost:8080@evil.example/customers',
    'http://localhost:8081/customers', 'http://localhost:8180/realms/ebanking-realm',
    '/assets/file.json', '/api/customers-extra', '/api/credits-extra', '/api/analytics-extra', '/api/analytics/accounts', 'https://external.example/api/analytics/accounts/account-1', 'http://localhost:8086/analytics/accounts/account-1',
    '/api/customers/../../assets/file.json', '/api/accounts/%2Felsewhere', '/api/mcp'])('never transmits Bearer to %s', async url => {
    const result = firstValueFrom(http.get(url, { headers: { Authorization: 'Bearer synthetic-token' } }));
    const request = requests.expectOne(url);
    expect(request.request.headers.has('Authorization')).toBe(false);
    expect(auth.refreshToken).not.toHaveBeenCalled();
    request.flush({});
    await result;
  });

  it('leaves an unrelated external request without injecting a token', async () => {
    const url = 'https://external.example/data';
    const result = firstValueFrom(http.get(url));
    const request = requests.expectOne(url);
    expect(request.request.headers.has('Authorization')).toBe(false);
    expect(auth.refreshToken).not.toHaveBeenCalled();
    request.flush({});
    await result;
  });

  it('forwards anonymous requests without credentials and preserves their 401', async () => {
    auth.status.mockReturnValue('unauthenticated');
    const result = firstValueFrom(http.get('/api/customers', { headers: { Authorization: 'Bearer stale-token' } })).catch(e => e);
    const request = requests.expectOne('/api/customers');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush(null, { status: 401, statusText: 'Unauthorized' });
    expect((await result).status).toBe(401);
    expect(auth.refreshToken).not.toHaveBeenCalled();
  });

  it('waits for the renewed token even when the previous access token is expired', async () => {
    auth.getAccessToken.mockReturnValue(undefined);
    let renew!: (valid: boolean) => void;
    auth.refreshToken.mockReturnValue(new Promise<boolean>(resolve => { renew = resolve; }));
    const response = firstValueFrom(http.get('/api/customers/me'));
    requests.expectNone('/api/customers/me');
    auth.getAccessToken.mockReturnValue('renewed-token');
    renew(true);
    const request = await requestFor('/api/customers/me');
    expect(request.request.headers.get('Authorization')).toBe('Bearer renewed-token');
    request.flush({});
    await response;
  });

  it('does not send a protected request if refresh fails', async () => {
    auth.refreshToken.mockResolvedValue(false);
    const result = await firstValueFrom(http.get('/api/customers')).catch(e => e);
    expect(result).toBeInstanceOf(HttpErrorResponse);
    expect(result.status).toBe(401);
    requests.expectNone('/api/customers');
  });

  it('propagates 403 without a forced refresh or replay', async () => {
    const result = firstValueFrom(http.get('/api/customers')).catch(e => e);
    (await requestFor('/api/customers')).flush(null, { status: 403, statusText: 'Forbidden' });
    expect((await result).status).toBe(403);
    expect(auth.refreshToken).toHaveBeenCalledTimes(1);
  });

  it('retries one rejected read with a different JWT after a single forced renewal', async () => {
    auth.refreshToken.mockImplementation(async (margin?: number) => {
      if (margin === -1) auth.getAccessToken.mockReturnValue('renewed-token');
      return true;
    });
    const result = firstValueFrom(http.get('/api/customers/me'));
    (await requestFor('/api/customers/me')).flush(null, { status: 401, statusText: 'Unauthorized' });
    const retry = await requestFor('/api/customers/me');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer renewed-token');
    expect(auth.refreshToken.mock.calls).toEqual([[], [-1]]);
    retry.flush({ id: 1 });
    expect(await result).toEqual({ id: 1 });
  });

  it('never retries more than once when the renewed JWT is also rejected', async () => {
    auth.refreshToken.mockImplementation(async (margin?: number) => {
      if (margin === -1) auth.getAccessToken.mockReturnValue('renewed-token');
      return true;
    });
    const result = firstValueFrom(http.get('/api/customers/me')).catch(e => e);
    (await requestFor('/api/customers/me')).flush(null, { status: 401, statusText: 'Unauthorized' });
    (await requestFor('/api/customers/me')).flush(null, { status: 401, statusText: 'Unauthorized' });
    expect((await result).status).toBe(401);
    expect(auth.refreshToken).toHaveBeenCalledTimes(2);
  });

  it('reuses a token already renewed by another request', async () => {
    const result = firstValueFrom(http.get('/api/customers/me'));
    const original = await requestFor('/api/customers/me');
    auth.getAccessToken.mockReturnValue('already-renewed-token');
    original.flush(null, { status: 401, statusText: 'Unauthorized' });
    const retry = await requestFor('/api/customers/me');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer already-renewed-token');
    expect(auth.refreshToken).toHaveBeenCalledTimes(1);
    retry.flush({});
    await result;
  });

  it('does not replay a read under a different subject', async () => {
    const result = firstValueFrom(http.get('/api/customers/me')).catch(e => e);
    const original = await requestFor('/api/customers/me');
    auth.getSubject.mockReturnValue('subject-2');
    auth.getAccessToken.mockReturnValue('another-user-token');
    original.flush(null, { status: 401, statusText: 'Unauthorized' });
    expect((await result).status).toBe(401);
    expect(auth.refreshToken).toHaveBeenCalledTimes(1);
  });

  it.each(['POST', 'PUT', 'DELETE'])('does not replay %s on 401', async method => {
    const result = firstValueFrom(http.request(method, '/api/accounts/account-1')).catch(e => e);
    (await requestFor('/api/accounts/account-1')).flush(null, { status: 401, statusText: 'Unauthorized' });
    expect((await result).status).toBe(401);
    expect(auth.refreshToken).toHaveBeenCalledTimes(1);
  });

  it('attaches JWT to deposit POST without automatic replay', async () => {
    const url = '/api/accounts/account-1/operations';
    const payload = {
      operationId: 'test-operation',
      direction: 'CREDIT',
      amount: 100
    };

    const result = firstValueFrom(http.post(url, payload)).catch(e => e);
    const request = await requestFor(url);

    expect(request.request.headers.get('Authorization'))
      .toBe('Bearer synthetic-token');
    expect(request.request.body).toEqual(payload);

    request.flush(null, {
      status: 401,
      statusText: 'Unauthorized'
    });

    expect((await result).status).toBe(401);
    expect(auth.refreshToken).toHaveBeenCalledTimes(1);
    requests.expectNone(url);
  });

  it('never sends deposit credentials to an external origin', async () => {
    const url = 'https://external.example/api/accounts/account-1/operations';

    const result = firstValueFrom(http.post(url, {}, {
      headers: { Authorization: 'Bearer synthetic-token' }
    }));

    const request = requests.expectOne(url);
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush({});
    await result;
  });

  it('blocks deposit if subject changes during token renewal', async () => {
    const url = '/api/accounts/account-1/operations';

    let renew!: (valid: boolean) => void;
    auth.refreshToken.mockReturnValue(
      new Promise<boolean>(resolve => { renew = resolve; })
    );

    const result = firstValueFrom(http.post(url, {})).catch(e => e);

    auth.getSubject.mockReturnValue('subject-2');
    auth.getAccessToken.mockReturnValue('another-user-token');
    renew(true);

    expect((await result).status).toBe(401);
    requests.expectNone(url);
  });

  it('does not replay a Chatbot consultation on 401', async () => {
    const result = firstValueFrom(http.get('/api/chat')).catch(e => e);
    (await requestFor('/api/chat')).flush(null, { status: 401, statusText: 'Unauthorized' });
    expect((await result).status).toBe(401);
    expect(auth.refreshToken).toHaveBeenCalledTimes(1);
  });
});

describe('JWT interceptor with AuthService renewal', () => {
  it('shares one actual AuthService renewal among concurrent HTTP requests', async () => {
    let complete!: (value: boolean) => void;
    const adapter = {
      init: vi.fn().mockResolvedValue(true),
      authenticated: true,
      token: 'expired-token',
      refreshToken: 'synthetic-refresh-token',
      tokenParsed: { iss: KEYCLOAK_ISSUER, aud: API_AUDIENCE, sub: 'subject-1', exp: 2000000000, realm_access: { roles: ['CLIENT'] } },
      isTokenExpired: vi.fn().mockReturnValue(false),
      updateToken: vi.fn().mockReturnValue(new Promise<boolean>(resolve => { complete = resolve; })),
      timeSkew: 0
    };
    TestBed.configureTestingModule({ providers: [
      provideHttpClient(withInterceptors([jwtInterceptor])),
      provideHttpClientTesting(),
      { provide: KEYCLOAK_INSTANCE, useValue: adapter }
    ] });
    expect(await TestBed.inject(AuthService).initialize()).toBe(true);
    adapter.isTokenExpired.mockReturnValue(true);
    const http = TestBed.inject(HttpClient);
    const requests = TestBed.inject(HttpTestingController);
    const first = firstValueFrom(http.get('/api/customers/me'));
    const second = firstValueFrom(http.get('/api/accounts/customer/1'));
    expect(adapter.updateToken).toHaveBeenCalledTimes(1);
    requests.expectNone('/api/customers/me');
    requests.expectNone('/api/accounts/customer/1');
    adapter.token = 'renewed-token';
    adapter.isTokenExpired.mockReturnValue(false);
    complete(true);
    // Both subscriptions resume from the same promise before the next event-loop turn.
    await new Promise<void>(resolve => setTimeout(resolve, 0));
    expect(adapter.updateToken).toHaveBeenCalledTimes(1);
    const batch = requests.match(request => request.url.startsWith('/api/'));
    expect(batch).toHaveLength(2);
    for (const request of batch) {
      expect(request.request.headers.get('Authorization')).toBe('Bearer renewed-token');
      request.flush({});
    }
    await Promise.all([first, second]);
    requests.verify();
  });
});

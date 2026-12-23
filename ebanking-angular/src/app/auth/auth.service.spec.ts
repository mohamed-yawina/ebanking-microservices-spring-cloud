import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { AuthService } from './auth.service';
import { API_AUDIENCE, KEYCLOAK_CONFIG, KEYCLOAK_INIT_OPTIONS, KEYCLOAK_INSTANCE, KEYCLOAK_ISSUER } from './keycloak.config';

const validClaims = {
  iss: KEYCLOAK_ISSUER,
  sub: 'synthetic-subject',
  aud: ['account', API_AUDIENCE] as string | string[],
  exp: 2000000000,
  name: 'Client de test',
  preferred_username: 'client1',
  realm_access: { roles: ['CLIENT', 'technical-role', 'CLIENT'] }
};

describe('AuthService', () => {
  let service: AuthService;
  let adapter: {
    init: ReturnType<typeof vi.fn>;
    clearToken: ReturnType<typeof vi.fn>;
    isTokenExpired: ReturnType<typeof vi.fn>;
    login: ReturnType<typeof vi.fn>;
    logout: ReturnType<typeof vi.fn>;
    updateToken: ReturnType<typeof vi.fn>;
    authenticated: boolean;
    loginRequired: boolean;
    timeSkew: number;
    onAuthError?: () => void;
    onAuthLogout?: () => void;
    onTokenExpired?: () => void;
    token?: string;
    refreshToken?: string;
    tokenParsed?: Partial<typeof validClaims>;
  };

  beforeEach(() => {
    adapter = {
      init: vi.fn().mockResolvedValue(false),
      clearToken: vi.fn().mockImplementation(async () => {
        adapter.authenticated = false;
        adapter.token = undefined;
        adapter.refreshToken = undefined;
        adapter.tokenParsed = undefined;
        adapter.onAuthLogout?.();
      }),
      isTokenExpired: vi.fn().mockReturnValue(false),
      login: vi.fn().mockResolvedValue(undefined),
      logout: vi.fn().mockResolvedValue(undefined),
      updateToken: vi.fn().mockResolvedValue(true),
      authenticated: false,
      loginRequired: false,
      timeSkew: 0,
      refreshToken: 'synthetic-refresh-token'
    };
    TestBed.configureTestingModule({ providers: [{ provide: KEYCLOAK_INSTANCE, useValue: adapter }] });
    service = TestBed.inject(AuthService);
  });

  it('uses the public client configuration and standard PKCE S256 with SSO restoration', async () => {
    expect(KEYCLOAK_CONFIG).toEqual({ url: 'http://localhost:8180', realm: 'ebanking-realm', clientId: 'ebanking-angular' });
    expect(API_AUDIENCE).toBe('ebanking-api');
    expect(KEYCLOAK_INIT_OPTIONS).toMatchObject({ flow: 'standard', pkceMethod: 'S256', responseMode: 'fragment' });
    expect(KEYCLOAK_INIT_OPTIONS.onLoad).toBe('check-sso');
    expect(service.status()).toBe('uninitialized');
    expect(await service.initialize()).toBe(false);
    expect(adapter.init).toHaveBeenCalledWith(KEYCLOAK_INIT_OPTIONS);
    expect(service.status()).toBe('unauthenticated');
    expect(service.getAccessToken()).toBeUndefined();
  });

  it('initializes once and exposes only a usable in-memory API token', async () => {
    adapter.init.mockResolvedValue(true);
    adapter.authenticated = true;
    adapter.token = 'synthetic-access-token';
    adapter.tokenParsed = validClaims;
    const storage = vi.spyOn(Storage.prototype, 'setItem');
    try {
      const first = service.initialize();
      expect(service.initialize()).toBe(first);
      expect(await first).toBe(true);
      expect(adapter.init).toHaveBeenCalledTimes(1);
      expect(service.isAuthenticated()).toBe(true);
      expect(service.getAccessToken()).toBe(adapter.token);
      expect(service.getSubject()).toBe(validClaims.sub);
      expect(service.getRoles()).toEqual(['CLIENT']);
      expect(service.getDisplayName()).toBe('Client de test');
      expect(storage).not.toHaveBeenCalled();
      adapter.isTokenExpired.mockReturnValue(true);
      expect(service.isAuthenticated()).toBe(false);
      expect(service.getAccessToken()).toBeUndefined();
    } finally {
      storage.mockRestore();
    }
  });

  it('rejects an authenticated token with the wrong API audience', async () => {
    adapter.init.mockResolvedValue(true);
    adapter.authenticated = true;
    adapter.token = 'synthetic-access-token';
    adapter.tokenParsed = { ...validClaims, aud: 'another-api' };
    expect(await service.initialize()).toBe(false);
    expect(adapter.clearToken).toHaveBeenCalledOnce();
    expect(adapter.loginRequired).toBe(false);
    expect(service.status()).toBe('error');
    expect(service.getAccessToken()).toBeUndefined();
  });

  it('reports initialization failure without exposing a token', async () => {
    adapter.init.mockRejectedValue(new Error('simulated outage'));
    expect(await service.initialize()).toBe(false);
    expect(service.status()).toBe('error');
    expect(service.isAuthenticated()).toBe(false);
    expect(service.getAccessToken()).toBeUndefined();
  });

  it.each([
    { iss: 'http://localhost:8180/realms/another-realm' },
    { sub: '' },
    { sub: undefined },
    { exp: undefined },
    { exp: Number.NaN },
    { realm_access: { roles: ['technical-role'] } },
    { realm_access: undefined }
  ])('rejects missing or invalid banking claims: %j', async (invalidClaims) => {
    adapter.init.mockResolvedValue(true);
    adapter.authenticated = true;
    adapter.token = 'synthetic-access-token';
    adapter.tokenParsed = { ...validClaims, ...invalidClaims };
    expect(await service.initialize()).toBe(false);
    expect(adapter.loginRequired).toBe(false);
    expect(service.getAccessToken()).toBeUndefined();
    expect(service.getSubject()).toBeUndefined();
    expect(service.getRoles()).toEqual([]);
  });

  it('keeps ADVISOR and handles an adapter authentication error', async () => {
    adapter.init.mockResolvedValue(true);
    adapter.authenticated = true;
    adapter.token = 'synthetic-access-token';
    adapter.tokenParsed = { ...validClaims, aud: API_AUDIENCE, realm_access: { roles: ['ADVISOR', 'technical-role'] } };
    expect(await service.initialize()).toBe(true);
    expect(service.getRoles()).toEqual(['ADVISOR']);
    adapter.onAuthError?.();
    expect(service.status()).toBe('error');
    expect(service.getAccessToken()).toBeUndefined();
  });

  async function authenticate(): Promise<void> {
    adapter.init.mockResolvedValue(true);
    adapter.authenticated = true;
    adapter.token = 'synthetic-access-token';
    adapter.tokenParsed = { ...validClaims };
    expect(await service.initialize()).toBe(true);
  }

  it('opens Keycloak login once for an unauthenticated session', async () => {
    await service.initialize();
    await Promise.all([service.login(), service.login()]);
    expect(adapter.login).toHaveBeenCalledTimes(1);
    expect(service.status()).toBe('authenticating');
    expect(service.getAccessToken()).toBeUndefined();
  });

  it('preserves a direct protected URL in the Keycloak redirect', async () => {
    await service.initialize();
    await service.login('/accounts?view=details');
    expect(adapter.login).toHaveBeenCalledExactlyOnceWith({ redirectUri: `${window.location.origin}/accounts?view=details` });
  });

  it('rejects an external login redirect without sending it to Keycloak', async () => {
    await service.initialize();
    await service.login('https://untrusted.example/accounts');
    expect(adapter.login).not.toHaveBeenCalled();
    expect(service.status()).toBe('error');
    expect(service.getAccessToken()).toBeUndefined();
  });

  it('logs out via Keycloak and clears local identity and token', async () => {
    await authenticate();
    await service.logout();
    expect(adapter.logout).toHaveBeenCalledOnce();
    expect(adapter.logout).toHaveBeenCalledWith({ redirectUri: `${window.location.origin}/` });
    expect(adapter.clearToken).toHaveBeenCalledOnce();
    expect(service.status()).toBe('unauthenticated');
    expect(service.getAccessToken()).toBeUndefined();
    expect(service.getDisplayName()).toBeUndefined();
    expect(service.getRoles()).toEqual([]);
  });

  it('terminates local session even if remote logout fails', async () => {
    await authenticate();
    adapter.logout.mockRejectedValue(new Error('simulated outage'));
    await service.logout();
    expect(service.status()).toBe('error');
    expect(adapter.clearToken).toHaveBeenCalledOnce();
    expect(service.getAccessToken()).toBeUndefined();
  });

  it('does not renew a token that is still sufficiently valid', async () => {
    await authenticate();
    expect(await service.refreshToken()).toBe(true);
    expect(adapter.updateToken).not.toHaveBeenCalled();
  });

  it('supports an explicit forced renewal after a Gateway rejection', async () => {
    await authenticate();
    expect(await service.refreshToken(-1)).toBe(true);
    expect(adapter.updateToken).toHaveBeenCalledExactlyOnceWith(-1);
  });

  it('shares one refresh promise across callers and exposes the renewed token', async () => {
    await authenticate();
    adapter.isTokenExpired.mockReturnValue(true);
    let resolveRefresh!: (value: boolean) => void;
    adapter.updateToken.mockReturnValue(new Promise<boolean>(resolve => { resolveRefresh = resolve; }));
    const first = service.refreshToken();
    expect(service.refreshToken()).toBe(first);
    expect(adapter.updateToken).toHaveBeenCalledTimes(1);
    expect(service.getAccessToken()).toBeUndefined();
    adapter.token = 'synthetic-renewed-token';
    adapter.isTokenExpired.mockReturnValue(false);
    resolveRefresh(true);
    expect(await first).toBe(true);
    expect(service.status()).toBe('authenticated');
    expect(service.getAccessToken()).toBe('synthetic-renewed-token');
  });

  it('renews automatically on expiration and fails closed if refresh fails', async () => {
    await authenticate();
    adapter.isTokenExpired.mockReturnValue(true);
    adapter.updateToken.mockRejectedValue(new Error('simulated refresh failure'));
    adapter.onTokenExpired?.();
    expect(await service.refreshToken()).toBe(false);
    expect(adapter.updateToken).toHaveBeenCalledOnce();
    expect(adapter.clearToken).toHaveBeenCalledOnce();
    expect(service.status()).toBe('error');
    expect(service.getAccessToken()).toBeUndefined();
    expect(service.getRoles()).toEqual([]);
  });

  it('rejects a refreshed token with invalid claims', async () => {
    await authenticate();
    adapter.isTokenExpired.mockReturnValue(true);
    adapter.updateToken.mockImplementation(async () => {
      adapter.tokenParsed = { ...validClaims, aud: 'another-api' };
      adapter.isTokenExpired.mockReturnValue(false);
      return true;
    });
    expect(await service.refreshToken()).toBe(false);
    expect(adapter.clearToken).toHaveBeenCalledOnce();
    expect(service.getAccessToken()).toBeUndefined();
  });

  it('does not restore a session when refresh completes after logout', async () => {
    await authenticate();
    adapter.isTokenExpired.mockReturnValue(true);
    let resolveRefresh!: (value: boolean) => void;
    adapter.updateToken.mockReturnValue(new Promise<boolean>(resolve => { resolveRefresh = resolve; }));
    const renewal = service.refreshToken();
    await service.logout();
    adapter.authenticated = true;
    adapter.token = 'synthetic-late-token';
    adapter.refreshToken = 'synthetic-late-refresh-token';
    adapter.tokenParsed = validClaims;
    resolveRefresh(true);
    expect(await renewal).toBe(false);
    expect(service.status()).toBe('unauthenticated');
    expect(service.getAccessToken()).toBeUndefined();
    expect(adapter.token).toBeUndefined();
  });

  it('schedules one renewal before token expiration', async () => {
    vi.useFakeTimers();
    try {
      vi.setSystemTime(Math.floor(Date.now() / 1000) * 1000);
      await authenticate();
      adapter.tokenParsed = { ...validClaims, exp: Math.floor(Date.now() / 1000) + 300 };
      adapter.isTokenExpired.mockImplementation((margin = 0) =>
        adapter.tokenParsed!.exp! - Math.ceil(Date.now() / 1000) < margin);
      // Recalculate the timer for the fixture's five-minute token.
      await service.refreshToken();
      adapter.updateToken.mockImplementation(async () => {
        adapter.tokenParsed = { ...validClaims, exp: Math.floor(Date.now() / 1000) + 300 };
        return true;
      });
      await vi.advanceTimersByTimeAsync(271000);
      expect(adapter.updateToken).toHaveBeenCalledTimes(1);
      expect(service.isAuthenticated()).toBe(true);
    } finally {
      TestBed.resetTestingModule();
      vi.useRealTimers();
    }
  });
});

import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, Routes } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { vi } from 'vitest';
import { routes } from '../app.routes';
import { AuthService } from './auth.service';

@Component({ template: '<p>Protected screen</p>' })
class ProtectedScreen {
  static created = 0;
  constructor() { ProtectedScreen.created++; }
}

describe('Angular navigation RBAC', () => {
  // Use the real route definitions and the real access page without invoking banking HTTP services.
  const guardedRoutes: Routes = routes.map(route => route.data?.['roles'] ? { ...route, loadComponent: undefined, component: ProtectedScreen } : route);
  const auth = {
    initialize: vi.fn(),
    status: vi.fn(),
    isAuthenticated: vi.fn(),
    refreshToken: vi.fn(),
    getRoles: vi.fn(),
    login: vi.fn()
  };

  beforeEach(() => {
    vi.resetAllMocks();
    ProtectedScreen.created = 0;
    auth.initialize.mockResolvedValue(true);
    auth.status.mockReturnValue('authenticated');
    auth.isAuthenticated.mockReturnValue(true);
    auth.refreshToken.mockResolvedValue(true);
    auth.getRoles.mockReturnValue(['ADVISOR']);
    auth.login.mockResolvedValue(undefined);
    TestBed.configureTestingModule({ providers: [
      provideRouter(guardedRoutes), { provide: AuthService, useValue: auth }
    ] });
  });

  it('loads protected banking screens on demand', () => {
    const protectedRoutes = routes.filter(route => route.data?.['roles']);
    expect(protectedRoutes).toHaveLength(10);
    expect(protectedRoutes.every(route => typeof route.loadComponent === 'function' && !route.component)).toBe(true);
  });

  it.each(['/dashboard', '/customers', '/accounts', '/chatbot', '/credits', '/analytics', '/credit-statistics'])('allows ADVISOR to access %s directly', async url => {
    const harness = await RouterTestingHarness.create(url);
    expect(TestBed.inject(Router).url).toBe(url);
    expect(harness.routeNativeElement?.textContent).toContain('Protected screen');
  });

  it.each(['/customers', '/analytics', '/credit-statistics'])('denies CLIENT the existing global screen %s', async url => {
    auth.getRoles.mockReturnValue(['CLIENT']);
    const harness = await RouterTestingHarness.create(url);
    expect(TestBed.inject(Router).url).toBe('/403');
    expect(harness.routeNativeElement?.textContent).toContain('403');
    expect(ProtectedScreen.created).toBe(0);
    expect(auth.login).not.toHaveBeenCalled();
  });

  it.each(['/dashboard', '/profile', '/accounts', '/chatbot', '/credits'])('allows CLIENT to access %s', async url => {
    auth.getRoles.mockReturnValue(['CLIENT']);
    await RouterTestingHarness.create(url);
    expect(TestBed.inject(Router).url).toBe(url);
  });

  it.each([['ADVISOR', '/dashboard'], ['CLIENT', '/dashboard']])('routes a restored %s session to %s from home', async (role, destination) => {
    auth.getRoles.mockReturnValue([role]);
    await RouterTestingHarness.create('/');
    expect(TestBed.inject(Router).url).toBe(destination);
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('keeps the public home available after logout and sends anonymous deep links to Keycloak', async () => {
    auth.initialize.mockResolvedValue(false);
    auth.status.mockReturnValue('unauthenticated');
    auth.isAuthenticated.mockReturnValue(false);
    const harness = await RouterTestingHarness.create('/');
    expect(harness.routeNativeElement?.textContent).toContain('Accéder à mon espace');
    expect(auth.login).not.toHaveBeenCalled();
    expect(await TestBed.inject(Router).navigateByUrl('/accounts?view=details')).toBe(false);
    expect(auth.login).toHaveBeenCalledExactlyOnceWith('/accounts?view=details');
    expect(ProtectedScreen.created).toBe(0);
  });

  it('does not instantiate a protected component before initialization completes', async () => {
    let complete!: (value: boolean) => void;
    auth.status.mockReturnValue('initializing');
    auth.initialize.mockReturnValue(new Promise<boolean>(resolve => { complete = resolve; }));
    await RouterTestingHarness.create();
    const navigation = TestBed.inject(Router).navigateByUrl('/accounts');
    await vi.waitFor(() => expect(auth.initialize).toHaveBeenCalled());
    expect(ProtectedScreen.created).toBe(0);
    expect(auth.login).not.toHaveBeenCalled();
    auth.status.mockReturnValue('authenticated');
    complete(true);
    expect(await navigation).toBe(true);
    expect(ProtectedScreen.created).toBe(1);
  });

  it('checks roles after renewal rather than before', async () => {
    auth.getRoles.mockReturnValue(['ADVISOR']);
    auth.refreshToken.mockImplementation(async () => {
      auth.getRoles.mockReturnValue(['CLIENT']);
      return true;
    });
    await RouterTestingHarness.create('/customers');
    expect(TestBed.inject(Router).url).toBe('/403');
    expect(ProtectedScreen.created).toBe(0);
  });

  it('denies unknown roles without redirecting to login', async () => {
    auth.getRoles.mockReturnValue(['UNKNOWN']);
    const harness = await RouterTestingHarness.create('/chatbot');
    expect(TestBed.inject(Router).url).toBe('/403');
    expect(harness.routeNativeElement?.textContent).toContain('403');
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('handles a failed initialization without a login loop', async () => {
    auth.initialize.mockRejectedValue(new Error('Keycloak unavailable'));
    await RouterTestingHarness.create('/dashboard');
    expect(TestBed.inject(Router).url).toBe('/403');
    expect(auth.login).not.toHaveBeenCalled();
    expect(ProtectedScreen.created).toBe(0);
  });

  it('denies a failed renewal without automatic reauthentication', async () => {
    auth.refreshToken.mockResolvedValue(false);
    await RouterTestingHarness.create('/accounts');
    expect(TestBed.inject(Router).url).toBe('/403');
    expect(auth.login).not.toHaveBeenCalled();
    expect(ProtectedScreen.created).toBe(0);
  });

  it('does not start a second login during an existing redirect', async () => {
    auth.status.mockReturnValue('authenticating');
    const harness = await RouterTestingHarness.create('/403');
    expect(await TestBed.inject(Router).navigateByUrl('/chatbot')).toBe(false);
    expect(harness.routeNativeElement?.textContent).toContain('403');
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('keeps the 403 page public and non-recursive', async () => {
    auth.status.mockReturnValue('error');
    await RouterTestingHarness.create('/403');
    expect(TestBed.inject(Router).url).toBe('/403');
    expect(auth.initialize).not.toHaveBeenCalled();
    expect(auth.login).not.toHaveBeenCalled();
  });
});

import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, GuardResult, Router, RouterStateSnapshot } from '@angular/router';
import { AuthService } from './auth.service';

// Call after the shared initialization promise has settled.
export async function hasReadySession(auth: AuthService): Promise<boolean> {
  if (auth.status() !== 'authenticated' && auth.status() !== 'refreshing') return false;
  return await auth.refreshToken() && auth.isAuthenticated();
}

export async function authGuard(_route: ActivatedRouteSnapshot, state: RouterStateSnapshot): Promise<GuardResult> {
  const auth = inject(AuthService);
  const router = inject(Router);
  try {
    // A session that fails renewal must not immediately start another login loop.
    await auth.initialize();
    const activeSession = auth.status() === 'authenticated' || auth.status() === 'refreshing';
    if (activeSession) {
      return await hasReadySession(auth) ? true : router.createUrlTree(['/403']);
    }
    if (auth.status() === 'unauthenticated') {
      await auth.login(state.url);
      return auth.status() === 'error' ? router.createUrlTree(['/403']) : false;
    }
    if (auth.status() === 'authenticating' || auth.status() === 'signing-out') return false;
  } catch {
    // Fail closed when initialization, login or token renewal is unavailable.
  }
  return router.createUrlTree(['/403']);
}

import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';
import { authGuard, hasReadySession } from './auth.guard';

export const rolesGuard: CanActivateFn = async (route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  // Compose the guards sequentially so roles are read only after a successful refresh.
  const decision = await authGuard(route, state);
  if (decision !== true) return decision;

  const required: unknown = route.data['roles'];
  if (!Array.isArray(required) || !required.length || required.some(role => role !== 'CLIENT' && role !== 'ADVISOR')) {
    return router.createUrlTree(['/403']);
  }
  return auth.getRoles().some(role => required.includes(role))
    ? true
    : router.createUrlTree(['/403']);
};

export const landingGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  try {
    await auth.initialize();
    if (auth.status() === 'unauthenticated' || auth.status() === 'signing-out' || auth.status() === 'authenticating') {
      // The public home is also the existing post-logout redirect URI.
      return true;
    }
    if (await hasReadySession(auth)) {
      const roles = auth.getRoles();
      if (roles.includes('ADVISOR') || roles.includes('CLIENT')) return router.createUrlTree(['/dashboard']);
    }
  } catch {
    // Keep failed initialization and unknown roles out of business routes.
  }
  return router.createUrlTree(['/403']);
};

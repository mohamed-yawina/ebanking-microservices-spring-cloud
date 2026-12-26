import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import { API_AUDIENCE, KEYCLOAK_INIT_OPTIONS, KEYCLOAK_INSTANCE, KEYCLOAK_ISSUER } from './keycloak.config';

type AuthStatus = 'uninitialized' | 'initializing' | 'authenticating' | 'authenticated' | 'refreshing' | 'signing-out' | 'unauthenticated' | 'error';
export type BankingRole = 'CLIENT' | 'ADVISOR';
const REFRESH_MARGIN_SECONDS = 30;

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = inject(KEYCLOAK_INSTANCE);
  private readonly authStatus = signal<AuthStatus>('uninitialized');
  private initialization?: Promise<boolean>;
  private refresh?: Promise<boolean>;
  private renewalTimer?: ReturnType<typeof setTimeout>;
  private sessionGeneration = 0;

  readonly status = this.authStatus.asReadonly();

  constructor() {
    inject(DestroyRef).onDestroy(() => this.invalidateSession());
  }

  initialize(): Promise<boolean> {
    this.initialization ??= this.initializeAdapter();
    return this.initialization;
  }

  isAuthenticated(): boolean {
    return (this.status() === 'authenticated' || this.status() === 'refreshing') && this.hasUsableAccessToken();
  }

  getAccessToken(): string | undefined {
    return this.isAuthenticated() ? this.keycloak.token : undefined;
  }

  getSessionSubject(): string | undefined {
    const status = this.status();

    if (status !== 'authenticated' && status !== 'refreshing') {
      return undefined;
    }

    return this.keycloak.tokenParsed?.sub;
  }

  getSubject(): string | undefined {
    return this.isAuthenticated() ? this.keycloak.tokenParsed?.sub : undefined;
  }

  getRoles(): BankingRole[] {
    return this.isAuthenticated() ? this.bankingRoles() : [];
  }

  getDisplayName(): string | undefined {
    if (!this.isAuthenticated()) return undefined;
    const claims = this.keycloak.tokenParsed;
    const name: unknown = claims?.['name'];
    const username: unknown = claims?.['preferred_username'];
    return typeof name === 'string' && name.trim() ? name
      : typeof username === 'string' && username.trim() ? username : undefined;
  }

  async login(redirectUri?: string): Promise<void> {
    await this.initialize();
    if (this.isAuthenticated() || this.status() === 'authenticating' || this.status() === 'signing-out' || this.status() === 'refreshing') return;
    this.authStatus.set('authenticating');
    try {
      if (redirectUri) {
        const target = new URL(redirectUri, window.location.origin);
        if (target.origin !== window.location.origin || target.username || target.password) {
          throw new Error('Invalid login redirect');
        }
        target.hash = '';
        await this.keycloak.login({ redirectUri: target.href });
      } else {
        await this.keycloak.login();
      }
    } catch {
      await this.endLocalSession('error');
    }
  }

  async logout(): Promise<void> {
    if (this.status() === 'signing-out' || this.status() === 'unauthenticated') return;
    // Stop exposing tokens immediately, while the adapter still has the ID token for RP-initiated logout.
    this.invalidateSession();
    this.authStatus.set('signing-out');
    try {
      await this.keycloak.logout({ redirectUri: `${window.location.origin}/` });
      await this.endLocalSession('unauthenticated');
    } catch {
      await this.endLocalSession('error');
    }
  }

  refreshToken(minValidity = REFRESH_MARGIN_SECONDS): Promise<boolean> {
    if (this.status() !== 'authenticated' && this.status() !== 'refreshing') return Promise.resolve(false);
    if (this.refresh) return this.refresh;
    if (minValidity !== -1 && this.hasUsableAccessToken() && !this.keycloak.isTokenExpired(minValidity)) {
      this.scheduleRenewal();
      return Promise.resolve(true);
    }
    const generation = this.sessionGeneration;
    const subject = this.keycloak.tokenParsed?.sub;
    this.cancelRenewal();
    this.authStatus.set('refreshing');
    this.refresh = this.renewAccessToken(minValidity, generation, subject).finally(() => { this.refresh = undefined; });
    return this.refresh;
  }

  private async initializeAdapter(): Promise<boolean> {
    this.authStatus.set('initializing');
    this.keycloak.onAuthError = () => {
      this.invalidateSession();
      this.authStatus.set('error');
    };
    this.keycloak.onAuthLogout = () => {
      this.invalidateSession();
      if (this.status() !== 'signing-out' && this.status() !== 'error') this.authStatus.set('unauthenticated');
    };
    this.keycloak.onTokenExpired = () => { void this.refreshToken(); };
    try {
      const authenticated = await this.keycloak.init(KEYCLOAK_INIT_OPTIONS);
      if (authenticated && !this.hasUsableAccessToken()) {
        await this.endLocalSession('error');
        return false;
      }
      this.authStatus.set(authenticated ? 'authenticated' : 'unauthenticated');
      if (authenticated) this.scheduleRenewal();
      return authenticated;
    } catch {
      await this.endLocalSession('error');
      return false;
    }
  }

  private async endLocalSession(status: 'unauthenticated' | 'error'): Promise<void> {
    this.invalidateSession();
    this.authStatus.set(status);
    // A failed renewal or logout must not start another login automatically.
    this.keycloak.loginRequired = false;
    try {
      await this.keycloak.clearToken();
    } catch {
      // Access remains denied even if the adapter cannot clear its in-memory state.
    } finally {
      this.authStatus.set(status);
    }
  }

  private async renewAccessToken(minValidity: number, generation: number, subject: string | undefined): Promise<boolean> {
    try {
      await this.keycloak.updateToken(minValidity);
      if (generation !== this.sessionGeneration) {
        // Logout or session invalidation won the race; discard a late renewal.
        // While logout is being redirected, retain the adapter's ID token for the logout request.
        if (this.status() !== 'signing-out') {
          this.keycloak.loginRequired = false;
          await this.keycloak.clearToken();
        }
        return false;
      }
      if (!subject || this.keycloak.tokenParsed?.sub !== subject || !this.hasUsableAccessToken()) {
        await this.endLocalSession('error');
        return false;
      }
      this.authStatus.set('authenticated');
      this.scheduleRenewal();
      return true;
    } catch {
      if (generation === this.sessionGeneration) await this.endLocalSession('error');
      return false;
    }
  }

  private scheduleRenewal(): void {
    this.cancelRenewal();
    const exp = this.keycloak.tokenParsed?.exp;
    if (typeof exp !== 'number') return;
    const remaining = exp - Date.now() / 1000 + (this.keycloak.timeSkew ?? 0);
    // Keep within the browser timer range, and avoid a tight loop at the renewal threshold.
    const delay = Math.min(2147483647, Math.max(1000, (remaining - REFRESH_MARGIN_SECONDS) * 1000 + 1000));
    this.renewalTimer = setTimeout(() => { void this.refreshToken(); }, delay);
  }

  private cancelRenewal(): void {
    clearTimeout(this.renewalTimer);
    this.renewalTimer = undefined;
  }

  private invalidateSession(): void {
    this.sessionGeneration++;
    this.cancelRenewal();
  }

  private bankingRoles(): BankingRole[] {
    const roles: unknown = this.keycloak.tokenParsed?.realm_access?.roles;
    if (!Array.isArray(roles)) return [];
    return [...new Set(roles.filter((role): role is BankingRole => role === 'CLIENT' || role === 'ADVISOR'))];
  }

  private hasUsableAccessToken(): boolean {
    // JWT aud can be a string or an array, even though the adapter types it as a string.
    const audience: unknown = this.keycloak.tokenParsed?.aud;
    const validAudience = typeof audience === 'string'
      ? audience === API_AUDIENCE
      : Array.isArray(audience) && audience.includes(API_AUDIENCE);

    const claims = this.keycloak.tokenParsed;
    return Boolean(this.keycloak.authenticated && this.keycloak.token && this.keycloak.refreshToken && validAudience
      && claims?.iss === KEYCLOAK_ISSUER && typeof claims.sub === 'string' && claims.sub.trim().length > 0
      && typeof claims.exp === 'number' && Number.isInteger(claims.exp) && claims.exp > 0 && this.bankingRoles().length > 0
      && !this.keycloak.isTokenExpired(0));
  }
}

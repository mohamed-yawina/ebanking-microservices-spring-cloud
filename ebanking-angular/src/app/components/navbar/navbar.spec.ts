import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { AuthService } from '../../auth/auth.service';
import { Navbar } from './navbar';

describe('Navbar session controls', () => {
  const status = signal('unauthenticated');
  const auth = {
    status: status.asReadonly(),
    isAuthenticated: () => status() === 'authenticated',
    getDisplayName: () => 'Client de test',
    getRoles: () => ['CLIENT'],
    login: vi.fn(),
    logout: vi.fn()
  };

  beforeEach(() => {
    status.set('unauthenticated');
    auth.login.mockClear();
    auth.logout.mockClear();
    TestBed.configureTestingModule({ imports: [Navbar], providers: [{ provide: AuthService, useValue: auth }] });
  });

  it('offers connection without showing an unauthenticated identity', () => {
    const fixture = TestBed.createComponent(Navbar);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('.session-identity')).toBeNull();
    const button = element.querySelector('button')!;
    expect(button.textContent).toContain('Connexion');
    button.click();
    expect(auth.login).toHaveBeenCalledOnce();
  });

  it('shows the authenticated name and role and offers logout', () => {
    const fixture = TestBed.createComponent(Navbar);
    status.set('authenticated');
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('.session-identity')?.textContent).toContain('Client de test');
    expect(element.querySelector('.session-identity')?.textContent).toContain('CLIENT');
    const button = element.querySelector('button')!;
    expect(button.textContent).toContain('Déconnexion');
    button.click();
    expect(auth.logout).toHaveBeenCalledOnce();
  });

  it('shows a safe session error with an option to reconnect', () => {
    const fixture = TestBed.createComponent(Navbar);
    status.set('error');
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('[role="status"]')?.textContent).toContain('Session indisponible');
    expect(element.querySelector('button')?.textContent).toContain('Connexion');
    expect(element.querySelector('.session-identity')).toBeNull();
  });
});

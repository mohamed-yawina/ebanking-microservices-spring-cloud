import { signal } from '@angular/core';
﻿import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../auth/auth.service';
import { Sidebar } from '../components/sidebar/sidebar';
import { Dashboard } from './dashboard/dashboard';
import { Profile } from './profile/profile';
import { Accounts } from './accounts/accounts';

const client = { id: 1, name: 'Client fictif', email: 'client@example.test' };
const account = { id: 'account-test', customerId: 1, balance: 123, type: 'CURRENT_ACCOUNT', createdAt: '2026-01-01' };

describe('Role-based banking interfaces', () => {
  const roles = signal<string[]>([]);
  const subject = signal('');
  let http: HttpTestingController;
  beforeEach(() => {
    roles.set(['CLIENT']);
    subject.set('user-test');
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      { provide: AuthService, useValue: { getRoles: roles, isAuthenticated: () => roles().length > 0, getSubject: subject } }
    ] });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('loads only the authenticated profile and accounts for CLIENT dashboard', () => {
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();
    http.expectOne('/api/customers/me').flush(client);
    http.expectOne('/api/accounts/customer/1').flush([account]);
    http.expectOne('/api/statements/me').flush([]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain(client.name);
    expect(fixture.componentInstance.totalBalance).toBe(123);
    expect(fixture.nativeElement.textContent).not.toContain('Total Clients');
    subject.set('other-user');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain(client.name);
  });

  it('uses only the personal profile endpoint', () => {
    const fixture = TestBed.createComponent(Profile);
    fixture.detectChanges();
    http.expectOne('/api/customers/me').flush(client);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain(client.email);
  });

  it('hides CLIENT management actions and refuses foreign account details', () => {
    const fixture = TestBed.createComponent(Accounts);
    fixture.detectChanges();
    http.expectOne('/api/customers/me').flush(client);
    http.expectOne('/api/accounts/customer/1').flush([account]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector(".account-id")?.title).toBe(account.id);
    expect(fixture.nativeElement.textContent).not.toMatch(/Ajouter un compte|Modifier|Supprimer/);
    fixture.componentInstance.viewDetails({ ...account, customerId: 2, type: 'CURRENT_ACCOUNT' });
    expect(fixture.componentInstance.error).toBeTruthy();
    fixture.componentInstance.openAddForm();
    expect(fixture.componentInstance.showForm).toBe(false);
  });

  it('rejects an inconsistent account owner before rendering data', () => {
    const fixture = TestBed.createComponent(Accounts);
    fixture.detectChanges();
    http.expectOne('/api/customers/me').flush(client);
    http.expectOne('/api/accounts/customer/1').flush([{ ...account, customerId: 2 }]);
    fixture.detectChanges();
    expect(fixture.componentInstance.accounts).toEqual([]);
    expect(fixture.componentInstance.error).toBeTruthy();
  });

  it.each([401, 403, 503])('handles HTTP %s without showing data', status => {
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();
    http.expectOne('/api/customers/me').flush({ message: 'sensitive server error' }, { status, statusText: 'Error' });
    fixture.detectChanges();
    expect(fixture.componentInstance.error).toBeTruthy();
    expect(fixture.nativeElement.textContent).not.toContain('sensitive server error');
    expect(fixture.nativeElement.querySelector('.stats-grid')).toBeNull();
  });

  it('allows ADVISOR global account management', () => {
    roles.set(['ADVISOR']);
    const fixture = TestBed.createComponent(Accounts);
    fixture.detectChanges();
    http.expectOne('/api/accounts').flush([account]);
    http.expectOne('/api/customers').flush([client]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Ajouter un compte');
    expect(fixture.componentInstance.canManage).toBe(true);
    fixture.componentInstance.openAddForm();
    expect(fixture.componentInstance.showForm).toBe(true);
  });

  it('shows only role-appropriate navigation', () => {
    const fixture = TestBed.createComponent(Sidebar);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Mon profil');
    expect(fixture.nativeElement.querySelector('a[href="/customers"]')).toBeNull();
    roles.set(['ADVISOR']);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a[href="/customers"]')).not.toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Mon profil');
    roles.set(['UNKNOWN']);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('nav a')).toHaveLength(0);
  });
});

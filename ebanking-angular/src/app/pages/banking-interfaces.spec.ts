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

  function prepareDeposit() {
    const fixture = TestBed.createComponent(Accounts);
    fixture.detectChanges();
    http.expectOne('/api/customers/me').flush(client);
    http.expectOne('/api/accounts/customer/1').flush([account]);
    fixture.detectChanges();

    const component = fixture.componentInstance;
    component.openDeposit({ ...account, type: 'CURRENT_ACCOUNT' });

    return { fixture, component };
  }

  it('shows the deposit action for CLIENT', () => {
    const { fixture, component } = prepareDeposit();
    fixture.detectChanges();
    expect(component.canDeposit).toBe(true);
    expect(fixture.nativeElement.querySelector('.deposit-btn')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('#deposit-amount')).not.toBeNull();
  });

  it('does not submit without explicit confirmation', () => {
    const { component } = prepareDeposit();
    component.depositAmount = 100;
    component.submitDeposit();
    http.expectNone('/api/accounts/account-test/operations');
  });

  it.each([0, -100, 0.001, NaN, Infinity])(
    'rejects invalid deposit amount %s', amount => {
      const { component } = prepareDeposit();
      component.depositAmount = amount;
      component.depositConfirmed = true;
      component.submitDeposit();
      http.expectNone('/api/accounts/account-test/operations');
    }
  );

  it('rejects deposits on foreign accounts', () => {
    const { component } = prepareDeposit();
    component.cancelDeposit();
    component.openDeposit({
      ...account,
      id: 'foreign-account',
      customerId: 2,
      type: 'CURRENT_ACCOUNT'
    });
    expect(component.depositAccount).toBeNull();
    component.submitDeposit();
    http.expectNone('/api/accounts/foreign-account/operations');
  });

  it('submits one CREDIT and reloads the confirmed balance', () => {
    const { component } = prepareDeposit();
    component.depositAmount = 100;
    component.depositConfirmed = true;

    component.submitDeposit();
    component.submitDeposit();

    const request = http.expectOne('/api/accounts/account-test/operations');
    expect(request.request.method).toBe('POST');
    expect(request.request.body.direction).toBe('CREDIT');
    expect(request.request.body.amount).toBe(100);
    expect(request.request.body.operationId).toMatch(
      /^[0-9a-f-]{36}$/i
    );

    request.flush({
      ...request.request.body,
      resultingBalance: 223
    });

    http.expectOne('/api/customers/me').flush(client);
    http.expectOne('/api/accounts/customer/1').flush([
      { ...account, balance: 223 }
    ]);

    expect(component.totalBalance).toBe(223);
    expect(component.depositAccount).toBeNull();
    expect(component.success).toBeTruthy();
  });

  it('reuses the same UUID after an uncertain network failure', () => {
    const { component } = prepareDeposit();
    component.depositAmount = 100;
    component.depositConfirmed = true;
    component.submitDeposit();

    const first = http.expectOne('/api/accounts/account-test/operations');
    const payload = first.request.body;

    first.flush(null, {
      status: 503,
      statusText: 'Unavailable'
    });

    expect(component.depositLocked).toBe(true);

    component.submitDeposit();

    const retry = http.expectOne('/api/accounts/account-test/operations');
    expect(retry.request.body).toEqual(payload);

    retry.flush({
      ...payload,
      resultingBalance: 223
    });

    http.expectOne('/api/customers/me').flush(client);
    http.expectOne('/api/accounts/customer/1').flush([
      { ...account, balance: 223 }
    ]);

    expect(component.totalBalance).toBe(223);
  });

  it('blocks submission after a subject change', () => {
    const { fixture, component } = prepareDeposit();
    component.depositAmount = 100;
    component.depositConfirmed = true;

    subject.set('another-user');
    component.submitDeposit();
    fixture.detectChanges();

    http.expectNone('/api/accounts/account-test/operations');
    expect(fixture.nativeElement.querySelector('.deposit-panel')).toBeNull();
  });

  it('does not expose the deposit form to ADVISOR', () => {
    roles.set(['ADVISOR']);

    const fixture = TestBed.createComponent(Accounts);
    fixture.detectChanges();
    http.expectOne('/api/accounts').flush([account]);
    http.expectOne('/api/customers').flush([client]);
    fixture.detectChanges();

    const component = fixture.componentInstance;
    component.openDeposit({ ...account, type: 'CURRENT_ACCOUNT' });

    expect(component.canDeposit).toBe(false);
    expect(component.depositAccount).toBeNull();
    expect(fixture.nativeElement.querySelector('.deposit-btn')).toBeNull();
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

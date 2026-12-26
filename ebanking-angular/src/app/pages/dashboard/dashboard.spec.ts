import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { AuthService } from '../../auth/auth.service';
import { Dashboard } from './dashboard';

describe('Premium client dashboard', () => {

  const roles = signal(['CLIENT']);
  const subject = signal('client-test');

  const customer = {
    id: 1,
    name: 'Client Test',
    email: 'client@example.test'
  };

  const account1 = {
    id: 'account-1111',
    customerId: 1,
    balance: 1300,
    type: 'CURRENT_ACCOUNT',
    createdAt: '2026-01-01'
  };

  const account2 = {
    ...account1,
    id: 'account-2222',
    balance: 2500,
    type: 'SAVING_ACCOUNT'
  };

  const statement = {
    id: 'e12fd729-4dff-4cda-a1c3-05c7b1269c9f',
    accountId: account1.id,
    statementMonth: '2026-12-01',
    openingBalance: 1000,
    closingBalance: 1300,
    totalDebit: 200,
    totalCredit: 500,
    operationCount: 2,
    generatedAt: '2026-12-24T12:00:00Z'
  };

  const operations = [
    {
      operationId: 'operation-1',
      ledgerSequence: 1,
      direction: 'CREDIT',
      amount: 500,
      bookedAt: '2026-12-24T10:00:00Z',
      previousBalance: 1000,
      resultingBalance: 1500
    },
    {
      operationId: 'operation-2',
      ledgerSequence: 2,
      direction: 'DEBIT',
      amount: 200,
      bookedAt: '2026-12-24T11:00:00Z',
      previousBalance: 1500,
      resultingBalance: 1300
    }
  ];

  let http: HttpTestingController;

  beforeEach(() => {

    roles.set(['CLIENT']);
    subject.set('client-test');

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: {
            getRoles: roles,
            getSubject: subject,
            isAuthenticated: () => roles().length > 0
          }
        }
      ]
    });

    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function start() {
    const fixture = TestBed.createComponent(Dashboard);

    fixture.detectChanges();

    http.expectOne('/api/customers/me').flush(customer);

    http.expectOne('/api/accounts/customer/1')
      .flush([account1, account2]);

    return fixture;
  }

  function ready() {
    const fixture = start();

    http.expectOne('/api/statements/me')
      .flush([statement]);

    http.expectOne(`/api/statements/${statement.id}`)
      .flush({ statement, operations });

    fixture.detectChanges();

    return fixture;
  }

  it('displays personal balances and quick actions', () => {
    const fixture = ready();
    const component = fixture.componentInstance;

    expect(component.totalBalance).toBe(3800);
    expect(component.selectedAccount?.balance).toBe(1300);

    expect(
      fixture.nativeElement.querySelectorAll('.quick-action')
    ).toHaveLength(4);

    expect(
      fixture.nativeElement.textContent
    ).toContain(customer.name);
  });

  it('selects another personal account', () => {
    const fixture = ready();
    const component = fixture.componentInstance;

    component.selectAccount(account2.id);

    fixture.detectChanges();

    expect(component.selectedAccount?.balance).toBe(2500);
    expect(component.latestStatement).toBeNull();
    expect(component.recentOperations).toEqual([]);
  });

  it('rejects an unknown account selection', () => {
    const fixture = ready();
    const component = fixture.componentInstance;

    component.selectAccount('foreign-account');

    expect(component.selectedAccountId).toBe(account1.id);
  });

  it('selects the latest monthly statement', () => {
    const fixture = start();

    const older = {
      ...statement,
      id: 'older-statement',
      statementMonth: '2026-11-01'
    };

    http.expectOne('/api/statements/me')
      .flush([older, statement]);

    http.expectOne(`/api/statements/${statement.id}`)
      .flush({ statement, operations });

    expect(
      fixture.componentInstance.latestStatement?.id
    ).toBe(statement.id);
  });

  it('orders recent operations by descending sequence', () => {
    const fixture = ready();

    expect(
      fixture.componentInstance.recentOperations
        .map(operation => operation.ledgerSequence)
    ).toEqual([2, 1]);
  });

  it('ignores statements belonging to unknown accounts', () => {
    const fixture = start();

    http.expectOne('/api/statements/me').flush([
      { ...statement, accountId: 'foreign-account' }
    ]);

    expect(fixture.componentInstance.statements).toEqual([]);
    expect(fixture.componentInstance.latestStatement).toBeNull();
  });

  it('rejects inconsistent statement details', () => {
    const fixture = start();

    http.expectOne('/api/statements/me')
      .flush([statement]);

    http.expectOne(`/api/statements/${statement.id}`)
      .flush({
        statement: {
          ...statement,
          accountId: 'foreign-account'
        },
        operations
      });

    expect(fixture.componentInstance.latestStatement).toBeNull();
    expect(fixture.componentInstance.recentOperations).toEqual([]);
    expect(fixture.componentInstance.statementError).toBeTruthy();
  });

  it('hides personal data after a session change', () => {
    const fixture = ready();

    subject.set('another-client');

    fixture.detectChanges();

    expect(fixture.componentInstance.dataMatchesSession).toBe(false);

    expect(
      fixture.nativeElement.querySelector('.balance-card')
    ).toBeNull();

    expect(
      fixture.nativeElement.querySelector('.pdf-download')
    ).toBeNull();

    fixture.componentInstance.downloadLatestStatement();

    http.expectNone(`/api/statements/${statement.id}/pdf`);
  });

  it('rejects an invalid PDF response', () => {
    const fixture = ready();
    const component = fixture.componentInstance;

    component.downloadLatestStatement();

    http.expectOne(`/api/statements/${statement.id}/pdf`)
      .flush(new Blob(['invalid'], { type: 'text/plain' }));

    expect(component.downloadError).toBeTruthy();
    expect(component.downloadingPdf).toBe(false);
  });

  it('cancels PDF download when switching accounts', () => {
    const fixture = ready();
    const component = fixture.componentInstance;

    component.downloadLatestStatement();

    const request = http.expectOne(
      `/api/statements/${statement.id}/pdf`
    );

    component.selectAccount(account2.id);

    expect(request.cancelled).toBe(true);
    expect(component.downloadingPdf).toBe(false);
    expect(component.downloadError).toBe('');
  });

});
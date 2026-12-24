import { signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';

import {
  ComponentFixture,
  TestBed
} from '@angular/core/testing';

import { vi } from 'vitest';

import { AuthService } from '../../auth/auth.service';
import { BankAccount } from '../../models/bank-account';
import { Analytics } from './analytics';

const accounts: BankAccount[] = [
  {
    id: 'account-1',
    balance: 1300,
    createdAt: '2026-12-24',
    type: 'CURRENT_ACCOUNT',
    customerId: 1
  },
  {
    id: 'account-2',
    balance: 2000,
    createdAt: '2026-12-24',
    type: 'SAVING_ACCOUNT',
    customerId: 2
  }
];

describe('Banking Analytics dashboard', () => {

  const roles = signal<string[]>(['ADVISOR']);
  const subject = signal('advisor-sub-1');
  const authenticated = signal(true);

  let http: HttpTestingController;
  let fixture: ComponentFixture<Analytics>;
  let component: Analytics;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-24T10:00:00Z'));

    roles.set(['ADVISOR']);
    subject.set('advisor-sub-1');
    authenticated.set(true);

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: {
            getRoles: roles,
            getSubject: subject,
            isAuthenticated: authenticated
          }
        }
      ]
    });

    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    fixture?.destroy();
    vi.useRealTimers();
    http.verify({ ignoreCancelled: true });
  });

  function start(list = accounts): void {
    fixture = TestBed.createComponent(Analytics);
    component = fixture.componentInstance;

    fixture.detectChanges();

    http.expectOne('/api/accounts').flush(list);

    vi.advanceTimersByTime(0);
  }

  function expectSummary(
    id = 'account-1',
    from = '2026-12-01',
    to = '2026-12-31'
  ) {
    const request = http.expectOne(req =>
      req.url === `/api/analytics/accounts/${id}`
      && req.params.get('from') === from
      && req.params.get('to') === to
    );

    expect(request.request.method).toBe('GET');

    return request;
  }

  function respond(
    id = 'account-1',
    count = 2,
    debit = 200,
    credit = 500,
    from = '2026-12-01',
    to = '2026-12-31'
  ): void {
    expectSummary(id, from, to).flush({
      account: id,
      from,
      to,
      totals: { count, debit, credit }
    });
  }

  it('loads accounts and the current UTC month', () => {
    start();

    expect(component.accounts()).toHaveLength(2);
    expect(component.accountId).toBe('account-1');
    expect(component.from).toBe('2026-12-01');
    expect(component.to).toBe('2026-12-31');

    respond();

    expect(component.summary()?.totals.count).toBe(2);
    expect(component.lastUpdated()).not.toBeNull();
  });

  it('displays banking totals and calculates net flow', () => {
    start();
    respond();

    fixture.detectChanges();

    expect(component.netFlow()).toBe(300);
    expect(component.creditPercent()).toBe(100);
    expect(component.debitPercent()).toBe(40);

    const text = fixture.nativeElement.textContent;

    expect(text).toContain('500');
    expect(text).toContain('200');
    expect(text).toContain('300');
    expect(text).toContain('MAD');
  });

  it('supports a negative net flow', () => {
    start();
    respond('account-1', 2, 500, 200);

    expect(component.netFlow()).toBe(-300);
    expect(component.debitPercent()).toBe(100);
    expect(component.creditPercent()).toBe(40);
  });

  it('filters analytics by another account', () => {
    start();
    respond();

    component.accountId = 'account-2';
    component.applyFilters();

    vi.advanceTimersByTime(0);

    expect(component.summary()).toBeNull();

    respond('account-2', 1, 0, 800);

    expect(component.summary()?.account).toBe('account-2');
    expect(component.netFlow()).toBe(800);
  });

  it('filters analytics by a custom period', () => {
    start();
    respond();

    component.from = '2026-11-01';
    component.to = '2026-11-30';
    component.applyFilters();

    vi.advanceTimersByTime(0);

    respond(
      'account-1', 0, 0, 0,
      '2026-11-01', '2026-11-30'
    );

    expect(component.summary()?.from).toBe('2026-11-01');
    expect(component.summary()?.totals.count).toBe(0);
  });

  it('rejects a reversed date range', () => {
    start();
    respond();

    component.from = '2026-12-31';
    component.to = '2026-12-01';
    component.applyFilters();

    expect(component.error()).toBeTruthy();
    expect(component.summary()).toBeNull();

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );
  });

  it('rejects a period exceeding 366 inclusive days', () => {
    start();
    respond();

    component.from = '2025-01-01';
    component.to = '2026-12-31';
    component.applyFilters();

    expect(component.error()).toContain('366');

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );
  });

  it('accepts exactly 366 inclusive days', () => {
    start();
    respond();

    component.from = '2026-01-01';
    component.to = '2027-01-01';
    component.applyFilters();

    vi.advanceTimersByTime(0);

    respond(
      'account-1', 2, 200, 500,
      '2026-01-01', '2027-01-01'
    );

    expect(component.error()).toBe('');
  });

  it('rejects missing dates', () => {
    start();
    respond();

    component.from = '';
    component.applyFilters();

    expect(component.error()).toBeTruthy();

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );
  });

  it('rejects an unknown account', () => {
    start();
    respond();

    component.accountId = 'unknown-account';
    component.applyFilters();

    expect(component.error()).toBeTruthy();

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );
  });

  it('handles an empty list of bank accounts', () => {
    start([]);

    fixture.detectChanges();

    expect(component.accounts()).toHaveLength(0);
    expect(component.summary()).toBeNull();

    expect(fixture.nativeElement.textContent)
      .toContain('Aucun compte bancaire disponible');

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );
  });

  it('handles an empty operation period', () => {
    start();
    respond('account-1', 0, 0, 0);

    fixture.detectChanges();

    expect(component.netFlow()).toBe(0);
    expect(component.creditPercent()).toBe(0);
    expect(component.debitPercent()).toBe(0);

    expect(fixture.nativeElement.textContent)
      .toContain('Aucune opération enregistrée');
  });

  it('refreshes automatically every ten seconds', () => {
    start();
    respond();

    vi.advanceTimersByTime(9999);

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );

    vi.advanceTimersByTime(1);

    respond('account-1', 3, 200, 600);

    expect(component.summary()?.totals.count).toBe(3);
    expect(component.netFlow()).toBe(400);
  });

  it('supports manual refresh', () => {
    start();
    respond();

    component.refresh();

    respond('account-1', 4, 300, 700);

    expect(component.summary()?.totals.count).toBe(4);
  });

  it('prevents overlapping polling requests', () => {
    start();

    const pending = expectSummary();

    vi.advanceTimersByTime(10000);

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );

    pending.flush({
      account: 'account-1',
      from: '2026-12-01',
      to: '2026-12-31',
      totals: { count: 2, debit: 200, credit: 500 }
    });

    expect(component.loading()).toBe(false);
  });

  it('cancels a previous request when filters change', () => {
    start();

    const previous = expectSummary();

    component.accountId = 'account-2';
    component.applyFilters();

    vi.advanceTimersByTime(0);

    expect(previous.cancelled).toBe(true);

    respond('account-2', 1, 0, 800);

    expect(component.summary()?.account).toBe('account-2');
  });

  it('recovers automatically after HTTP 503', () => {
    start();

    expectSummary().flush(null, {
      status: 503,
      statusText: 'Service Unavailable'
    });

    expect(component.error()).toContain('Kafka Streams');
    expect(component.summary()).toBeNull();

    vi.advanceTimersByTime(10000);

    respond();

    expect(component.error()).toBe('');
    expect(component.summary()?.totals.count).toBe(2);
  });

  it.each([401, 403, 500])(
    'handles HTTP %s without exposing backend details',
    status => {
      start();

      expectSummary().flush(
        { detail: 'private-backend-information' },
        { status, statusText: 'Error' }
      );

      fixture.detectChanges();

      expect(component.error()).toBeTruthy();
      expect(component.summary()).toBeNull();

      expect(fixture.nativeElement.textContent)
        .not.toContain('private-backend-information');
    }
  );

  it('hides data after the authenticated subject changes', () => {
    start();
    respond();

    subject.set('another-subject');
    fixture.detectChanges();

    expect(component.dataMatchesSession).toBe(false);

    expect(fixture.nativeElement.querySelector('.stats-grid'))
      .toBeNull();

    vi.advanceTimersByTime(10000);

    expect(component.summary()).toBeNull();

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );
  });

  it('hides analytics when the ADVISOR role is removed', () => {
    start();
    respond();

    roles.set(['CLIENT']);
    fixture.detectChanges();

    expect(component.dataMatchesSession).toBe(false);

    expect(fixture.nativeElement.querySelector('.stats-grid'))
      .toBeNull();

    vi.advanceTimersByTime(10000);

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );
  });

  it('stops polling when the component is destroyed', () => {
    start();
    respond();

    fixture.destroy();

    vi.advanceTimersByTime(30000);

    http.expectNone(req =>
      req.url.startsWith('/api/analytics/')
    );
  });

});

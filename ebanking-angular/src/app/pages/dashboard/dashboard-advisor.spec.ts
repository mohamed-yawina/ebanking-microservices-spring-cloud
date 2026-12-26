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
import { CreditRequest } from '../../models/credit-request';

describe('Premium advisor dashboard', () => {

  const roles = signal(['ADVISOR']);
  const subject = signal('advisor-test');

  const customers = [
    { id: 1, name: 'Client Test', email: 'client@example.test' }
  ];

  const accounts = [
    {
      id: 'account-test',
      customerId: 1,
      balance: 1300,
      type: 'CURRENT_ACCOUNT',
      createdAt: '2026-01-01'
    }
  ];

  const pending: CreditRequest = {
    id: 'credit-1',
    reference: 'CR-TEST-0001',
    customerId: 1,
    amount: 5000,
    durationMonths: 12,
    status: 'PENDING',
    channel: 'ANGULAR',
    submittedAt: '2026-12-24T10:00:00Z',
    decidedAt: null,
    advisorSubject: null,
    decisionReason: null,
    version: 0
  };

  const accepted: CreditRequest = {
    ...pending,
    id: 'credit-2',
    reference: 'CR-TEST-0002',
    amount: 1000,
    status: 'ACCEPTED',
    channel: 'TELEGRAM',
    submittedAt: '2026-12-24T11:00:00Z',
    decidedAt: '2026-12-24T11:03:00Z',
    advisorSubject: 'advisor-test',
    version: 1
  };

  let http: HttpTestingController;

  beforeEach(() => {

    roles.set(['ADVISOR']);
    subject.set('advisor-test');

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

  function page(content: CreditRequest[], size: number) {
    return {
      content,
      page: 0,
      size,
      totalElements: content.length,
      totalPages: content.length ? 1 : 0
    };
  }

  function start() {
    const fixture = TestBed.createComponent(Dashboard);

    fixture.detectChanges();

    http.expectOne('/api/customers').flush(customers);
    http.expectOne('/api/accounts').flush(accounts);

    return fixture;
  }

  function statisticsRequest() {
    return http.expectOne(request =>
      request.url === '/api/credits' &&
      request.params.get('size') === '100'
    );
  }

  function recentRequest() {
    return http.expectOne(request =>
      request.url === '/api/credits' &&
      request.params.get('size') === '5'
    );
  }

  function ready(content = [pending, accepted]) {
    const fixture = start();

    statisticsRequest().flush(page(content, 100));
    recentRequest().flush(page(content, 5));

    fixture.detectChanges();

    return fixture;
  }

  it('displays advisor banking indicators', () => {
    const fixture = ready();
    const component = fixture.componentInstance;

    expect(component.totalCustomers).toBe(1);
    expect(component.totalAccounts).toBe(1);
    expect(component.totalBalance).toBe(1300);

    expect(
      fixture.nativeElement.querySelectorAll('.advisor-kpi')
    ).toHaveLength(4);
  });

  it('calculates credit statistics and channel percentages', () => {
    const component = ready().componentInstance;
    const stats = component.advisorStatistics!;

    expect(stats.total).toBe(2);
    expect(stats.pending).toBe(1);
    expect(stats.accepted).toBe(1);
    expect(stats.refused).toBe(0);

    expect(component.creditPercentage(stats.angular)).toBe(50);
    expect(component.creditPercentage(stats.telegram)).toBe(50);
  });

  it('calculates the average decision duration', () => {
    const component = ready().componentInstance;

    expect(component.averageDecisionDuration).toBe('3 min 0 s');
  });

  it('sorts recent credit requests by submission date', () => {
    const fixture = ready();

    expect(
      fixture.componentInstance.recentCredits.map(item => item.id)
    ).toEqual(['credit-2', 'credit-1']);

    expect(
      fixture.nativeElement.querySelectorAll('.advisor-table tbody tr')
    ).toHaveLength(2);
  });

  it('handles an empty credit portfolio', () => {
    const fixture = ready([]);
    const component = fixture.componentInstance;

    expect(component.advisorStatistics?.total).toBe(0);
    expect(component.creditPercentage(0)).toBe(0);
    expect(component.averageDecisionDuration).toBe('Non disponible');

    expect(fixture.nativeElement.textContent)
      .toContain('Aucune demande de crédit disponible.');
  });

  it('handles credit statistics API errors safely', () => {
    const fixture = start();

    const statistics = statisticsRequest();
    const recent = recentRequest();

    statistics.flush(
      { message: 'Sensitive internal information' },
      { status: 503, statusText: 'Service Unavailable' }
    );

    expect(recent.cancelled).toBe(true);

    fixture.detectChanges();

    expect(fixture.componentInstance.advisorError).toBeTruthy();
    expect(fixture.componentInstance.advisorStatistics).toBeNull();

    expect(fixture.nativeElement.textContent)
      .not.toContain('Sensitive internal information');
  });

  it('hides advisor data after a session change', () => {
    const fixture = ready();

    subject.set('another-advisor');

    fixture.detectChanges();

    expect(fixture.componentInstance.dataMatchesSession).toBe(false);

    expect(
      fixture.nativeElement.querySelector('.advisor-section')
    ).toBeNull();

    fixture.componentInstance.loadAdvisorStatistics();

    http.expectNone(request => request.url === '/api/credits');
  });

  it('does not display personal client features for an advisor', () => {
    const fixture = ready();

    expect(
      fixture.nativeElement.querySelector('.balance-card')
    ).toBeNull();

    expect(
      fixture.nativeElement.querySelector('.pdf-download')
    ).toBeNull();

    expect(
      fixture.nativeElement.querySelector('a[href="/customers"]')
    ).not.toBeNull();

    http.expectNone('/api/statements/me');
    http.expectNone('/api/customers/me');
  });

});
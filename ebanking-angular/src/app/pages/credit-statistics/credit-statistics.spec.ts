import { signal } from '@angular/core';
import {
  ComponentFixture,
  TestBed
} from '@angular/core/testing';

import {
  of,
  Subject,
  throwError
} from 'rxjs';

import { HttpErrorResponse } from '@angular/common/http';
import { vi } from 'vitest';

import { AuthService } from '../../auth/auth.service';
import { CreditStatisticsService } from '../../services/credit-statistics';
import { CreditStatistics } from '../../models/credit-statistics';
import { CreditStatisticsPage } from './credit-statistics';

const sample: CreditStatistics = {
  total: 10,
  pending: 4,
  accepted: 5,
  refused: 1,
  processed: 6,
  angular: 6,
  telegram: 4,
  averageDecisionTimeMs: 9300000,
  decisionSampleCount: 6
};

const empty: CreditStatistics = {
  total: 0,
  pending: 0,
  accepted: 0,
  refused: 0,
  processed: 0,
  angular: 0,
  telegram: 0,
  averageDecisionTimeMs: null,
  decisionSampleCount: 0
};

describe('Credit Statistics dashboard', () => {

  const roles = signal<string[]>(['ADVISOR']);
  const subject = signal('advisor-sub-1');
  const authenticated = signal(true);

  const getStatistics = vi.fn();

  let fixture: ComponentFixture<CreditStatisticsPage>;
  let component: CreditStatisticsPage;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-24T10:00:00Z'));

    roles.set(['ADVISOR']);
    subject.set('advisor-sub-1');
    authenticated.set(true);

    getStatistics.mockReset();
    getStatistics.mockReturnValue(of(sample));

    TestBed.configureTestingModule({
      providers: [
        {
          provide: AuthService,
          useValue: {
            getRoles: roles,
            getSubject: subject,
            isAuthenticated: authenticated
          }
        },
        {
          provide: CreditStatisticsService,
          useValue: { getStatistics }
        }
      ]
    });
  });

  afterEach(() => {
    fixture?.destroy();
    vi.useRealTimers();
  });

  function start(): void {
    fixture = TestBed.createComponent(CreditStatisticsPage);
    component = fixture.componentInstance;

    fixture.detectChanges();
    vi.advanceTimersByTime(0);
  }

  it('loads the current UTC month', () => {
    start();

    expect(component.from).toBe('2026-12-01');
    expect(component.to).toBe('2026-12-31');

    expect(getStatistics).toHaveBeenCalledWith({
      from: '2026-12-01',
      to: '2026-12-31'
    });

    expect(component.statistics()?.total).toBe(10);
    expect(component.lastUpdated()).not.toBeNull();
  });

  it('displays all credit indicators', () => {
    start();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent;

    expect(text).toContain('Dashboard Crédit');
    expect(text).toContain('En attente');
    expect(text).toContain('Acceptées');
    expect(text).toContain('Refusées');
    expect(text).toContain('Angular');
    expect(text).toContain('Telegram');
    expect(text).toContain('2 h 35 min');
  });

  it('calculates status percentages', () => {
    start();

    expect(component.pendingPercent()).toBe(40);
    expect(component.acceptedPercent()).toBe(50);
    expect(component.refusedPercent()).toBe(10);
  });

  it('calculates channel percentages', () => {
    start();

    expect(component.angularPercent()).toBe(60);
    expect(component.telegramPercent()).toBe(40);
  });

  it('handles an empty period', () => {
    getStatistics.mockReturnValue(of(empty));

    start();
    fixture.detectChanges();

    expect(component.statistics()?.total).toBe(0);
    expect(component.pendingPercent()).toBe(0);
    expect(component.angularPercent()).toBe(0);
    expect(component.averageDuration()).toBe('Non disponible');

    expect(fixture.nativeElement.textContent)
      .toContain('Aucune demande sur cette période');
  });

  it('formats a duration in seconds', () => {
    getStatistics.mockReturnValue(of({
      ...sample,
      averageDecisionTimeMs: 45000
    }));

    start();

    expect(component.averageDuration()).toBe('45 s');
  });

  it('formats a duration in minutes', () => {
    getStatistics.mockReturnValue(of({
      ...sample,
      averageDecisionTimeMs: 150000
    }));

    start();

    expect(component.averageDuration()).toBe('2 min 30 s');
  });

  it('formats a duration in days', () => {
    getStatistics.mockReturnValue(of({
      ...sample,
      averageDecisionTimeMs: 90000000
    }));

    start();

    expect(component.averageDuration()).toBe('1 j 1 h 0 min');
  });

  it('supports a custom submission period', () => {
    start();

    component.from = '2026-11-01';
    component.to = '2026-11-30';

    component.applyFilters();
    vi.advanceTimersByTime(0);

    expect(getStatistics).toHaveBeenLastCalledWith({
      from: '2026-11-01',
      to: '2026-11-30'
    });
  });

  it('rejects reversed dates', () => {
    start();
    getStatistics.mockClear();

    component.from = '2026-12-31';
    component.to = '2026-12-01';

    component.applyFilters();
    vi.advanceTimersByTime(0);

    expect(component.error()).toBeTruthy();
    expect(component.statistics()).toBeNull();
    expect(getStatistics).not.toHaveBeenCalled();
  });

  it('rejects missing dates', () => {
    start();
    getStatistics.mockClear();

    component.from = '';
    component.applyFilters();

    vi.advanceTimersByTime(0);

    expect(component.error()).toBeTruthy();
    expect(getStatistics).not.toHaveBeenCalled();
  });

  it('rejects invalid calendar dates', () => {
    start();
    getStatistics.mockClear();

    component.from = '2026-02-30';
    component.to = '2026-03-31';

    component.applyFilters();
    vi.advanceTimersByTime(0);

    expect(component.error()).toBeTruthy();
    expect(getStatistics).not.toHaveBeenCalled();
  });

  it('resets filters to the current month', () => {
    start();

    component.from = '2026-01-01';
    component.to = '2026-01-31';

    component.resetFilters();
    vi.advanceTimersByTime(0);

    expect(component.from).toBe('2026-12-01');
    expect(component.to).toBe('2026-12-31');
  });

  it('refreshes automatically every thirty seconds', () => {
    start();

    expect(getStatistics).toHaveBeenCalledTimes(1);

    vi.advanceTimersByTime(29999);

    expect(getStatistics).toHaveBeenCalledTimes(1);

    vi.advanceTimersByTime(1);

    expect(getStatistics).toHaveBeenCalledTimes(2);
  });

  it('supports manual refresh', () => {
    start();

    component.refresh();

    expect(getStatistics).toHaveBeenCalledTimes(2);
  });

  it('prevents overlapping requests', () => {
    const pending = new Subject<CreditStatistics>();

    getStatistics.mockReturnValue(pending);

    start();

    expect(component.loading()).toBe(true);

    component.refresh();
    vi.advanceTimersByTime(30000);

    expect(getStatistics).toHaveBeenCalledTimes(1);

    pending.next(sample);
    pending.complete();

    expect(component.loading()).toBe(false);
  });

  it('cancels previous requests when filters change', () => {
    const pending = new Subject<CreditStatistics>();

    getStatistics.mockReturnValueOnce(pending);

    start();

    expect(pending.observed).toBe(true);

    component.from = '2026-11-01';
    component.to = '2026-11-30';

    component.applyFilters();
    vi.advanceTimersByTime(0);

    expect(pending.observed).toBe(false);
    expect(getStatistics).toHaveBeenCalledTimes(2);
  });

  it('recovers automatically after HTTP 503', () => {
    getStatistics.mockReturnValueOnce(
      throwError(() => new HttpErrorResponse({
        status: 503
      }))
    );

    start();

    expect(component.error()).toBeTruthy();
    expect(component.statistics()).toBeNull();

    vi.advanceTimersByTime(30000);

    expect(component.error()).toBe('');
    expect(component.statistics()?.total).toBe(10);
  });

  it.each([401, 403, 500])(
    'handles HTTP %s without exposing backend details',
    status => {
      getStatistics.mockReturnValueOnce(
        throwError(() => new HttpErrorResponse({
          status,
          error: {
            detail: 'private-backend-information'
          }
        }))
      );

      start();
      fixture.detectChanges();

      expect(component.error()).toBeTruthy();
      expect(component.statistics()).toBeNull();

      expect(fixture.nativeElement.textContent)
        .not.toContain('private-backend-information');
    }
  );

  it('handles excessive pagination', () => {
    getStatistics.mockReturnValueOnce(
      throwError(() => new Error('STATISTICS_LIMIT'))
    );

    start();

    expect(component.error()).toContain('Trop de demandes');
    expect(component.statistics()).toBeNull();
  });

  it('handles inconsistent paginated results', () => {
    getStatistics.mockReturnValueOnce(
      throwError(() => new Error('STATISTICS_CHANGED'))
    );

    start();

    expect(component.error()).toContain('change');
    expect(component.statistics()).toBeNull();
  });

  it('does not load statistics for a CLIENT', () => {
    roles.set(['CLIENT']);

    start();

    expect(component.dataMatchesSession).toBe(false);
    expect(getStatistics).not.toHaveBeenCalled();

    expect(fixture.nativeElement.querySelector('.stats-grid'))
      .toBeNull();
  });

  it('does not load statistics without authentication', () => {
    authenticated.set(false);

    start();

    expect(component.dataMatchesSession).toBe(false);
    expect(getStatistics).not.toHaveBeenCalled();
  });

  it('hides data when the authenticated subject changes', () => {
    start();

    subject.set('another-subject');
    fixture.detectChanges();

    expect(component.dataMatchesSession).toBe(false);

    expect(fixture.nativeElement.querySelector('.stats-grid'))
      .toBeNull();

    vi.advanceTimersByTime(30000);

    expect(component.statistics()).toBeNull();
    expect(getStatistics).toHaveBeenCalledTimes(1);
  });

  it('hides data when the ADVISOR role is removed', () => {
    start();

    roles.set(['CLIENT']);
    fixture.detectChanges();

    expect(component.dataMatchesSession).toBe(false);

    expect(fixture.nativeElement.querySelector('.stats-grid'))
      .toBeNull();

    vi.advanceTimersByTime(30000);

    expect(getStatistics).toHaveBeenCalledTimes(1);
  });

  it('discards a response after a session change', () => {
    const pending = new Subject<CreditStatistics>();

    getStatistics.mockReturnValue(pending);

    start();

    subject.set('another-subject');

    pending.next(sample);
    pending.complete();

    expect(component.statistics()).toBeNull();
  });

  it('stops polling when destroyed', () => {
    start();

    fixture.destroy();

    vi.advanceTimersByTime(90000);

    expect(getStatistics).toHaveBeenCalledTimes(1);
  });
});

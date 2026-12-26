import { TestBed } from '@angular/core/testing';
import { firstValueFrom, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { CreditService } from './credit';

import {
  CreditStatisticsService,
  calculateCreditStatistics
} from './credit-statistics';

import {
  CreditRequest,
  CreditPage
} from '../models/credit-request';

function request(
  overrides: Partial<CreditRequest> = {}
): CreditRequest {
  return {
    id: 'credit-1',
    reference: 'CR-001',
    customerId: 1,
    amount: 1000,
    durationMonths: 12,
    status: 'PENDING',
    channel: 'ANGULAR',
    submittedAt: '2026-12-24T10:00:00Z',
    decidedAt: null,
    version: 0,
    ...overrides
  } as CreditRequest;
}

function page(
  content: CreditRequest[],
  index = 0,
  totalPages = 1,
  totalElements = content.length
): CreditPage {
  return {
    content,
    page: index,
    size: 100,
    totalPages,
    totalElements
  } as CreditPage;
}

describe('calculateCreditStatistics', () => {

  it('returns zero indicators for an empty list', () => {
    const result = calculateCreditStatistics([]);

    expect(result.total).toBe(0);
    expect(result.pending).toBe(0);
    expect(result.accepted).toBe(0);
    expect(result.refused).toBe(0);
    expect(result.averageDecisionTimeMs).toBeNull();
  });

  it('counts pending requests', () => {
    const result = calculateCreditStatistics([request()]);

    expect(result.total).toBe(1);
    expect(result.pending).toBe(1);
    expect(result.processed).toBe(0);
  });

  it('counts all three statuses', () => {
    const result = calculateCreditStatistics([
      request({ id: '1' }),
      request({ id: '2', status: 'ACCEPTED' }),
      request({ id: '3', status: 'REFUSED' })
    ]);

    expect(result.total).toBe(3);
    expect(result.pending).toBe(1);
    expect(result.accepted).toBe(1);
    expect(result.refused).toBe(1);
    expect(result.processed).toBe(2);
  });

  it('combines Angular and Telegram requests', () => {
    const result = calculateCreditStatistics([
      request({ id: '1', channel: 'ANGULAR' }),
      request({ id: '2', channel: 'TELEGRAM' }),
      request({ id: '3', channel: 'TELEGRAM' })
    ]);

    expect(result.angular).toBe(1);
    expect(result.telegram).toBe(2);
  });

  it('calculates average decision time', () => {
    const result = calculateCreditStatistics([
      request({
        id: '1',
        status: 'ACCEPTED',
        decidedAt: '2026-12-24T10:10:00Z'
      }),
      request({
        id: '2',
        status: 'REFUSED',
        decidedAt: '2026-12-24T10:30:00Z'
      })
    ]);

    expect(result.averageDecisionTimeMs).toBe(1200000);
    expect(result.decisionSampleCount).toBe(2);
  });

  it('excludes pending requests from average duration', () => {
    const result = calculateCreditStatistics([
      request({
        id: '1',
        status: 'PENDING',
        decidedAt: '2026-12-24T10:30:00Z'
      }),
      request({
        id: '2',
        status: 'ACCEPTED',
        decidedAt: '2026-12-24T10:10:00Z'
      })
    ]);

    expect(result.averageDecisionTimeMs).toBe(600000);
    expect(result.decisionSampleCount).toBe(1);
  });

  it('excludes missing decision dates', () => {
    const result = calculateCreditStatistics([
      request({ status: 'ACCEPTED', decidedAt: null })
    ]);

    expect(result.processed).toBe(1);
    expect(result.decisionSampleCount).toBe(0);
    expect(result.averageDecisionTimeMs).toBeNull();
  });

  it('excludes invalid decision dates', () => {
    const result = calculateCreditStatistics([
      request({
        status: 'REFUSED',
        decidedAt: 'invalid-date'
      })
    ]);

    expect(result.decisionSampleCount).toBe(0);
  });

  it('excludes negative decision durations', () => {
    const result = calculateCreditStatistics([
      request({
        status: 'ACCEPTED',
        decidedAt: '2026-12-24T09:00:00Z'
      })
    ]);

    expect(result.averageDecisionTimeMs).toBeNull();
  });

  it('accepts an immediate decision', () => {
    const result = calculateCreditStatistics([
      request({
        status: 'ACCEPTED',
        decidedAt: '2026-12-24T10:00:00Z'
      })
    ]);

    expect(result.averageDecisionTimeMs).toBe(0);
    expect(result.decisionSampleCount).toBe(1);
  });

  it('deduplicates identical requests', () => {
    const result = calculateCreditStatistics([
      request(),
      request()
    ]);

    expect(result.total).toBe(1);
    expect(result.pending).toBe(1);
  });

  it('keeps the latest request version', () => {
    const result = calculateCreditStatistics([
      request({ version: 2, status: 'ACCEPTED' }),
      request({ version: 1, status: 'PENDING' })
    ]);

    expect(result.total).toBe(1);
    expect(result.accepted).toBe(1);
    expect(result.pending).toBe(0);
  });
});

describe('CreditStatisticsService', () => {

  let service: CreditStatisticsService;
  const list = vi.fn();

  const filter = {
    from: '2026-12-01',
    to: '2026-12-31'
  };

  beforeEach(() => {
    list.mockReset();

    TestBed.configureTestingModule({
      providers: [
        CreditStatisticsService,
        {
          provide: CreditService,
          useValue: { list }
        }
      ]
    });

    service = TestBed.inject(CreditStatisticsService);
  });

  it('uses inclusive UTC calendar dates', async () => {
    list.mockReturnValue(of(page([])));

    await firstValueFrom(service.getStatistics(filter));

    expect(list).toHaveBeenCalledWith({
      from: '2026-12-01T00:00:00.000Z',
      to: '2027-01-01T00:00:00.000Z',
      page: 0,
      size: 100
    });
  });

  it('loads every page', async () => {
    const first = Array.from(
      { length: 100 },
      (_, i) => request({ id: `request-${i}` })
    );

    list
      .mockReturnValueOnce(of(page(first, 0, 2, 101)))
      .mockReturnValueOnce(of(page([
        request({
          id: 'request-100',
          channel: 'TELEGRAM',
          status: 'ACCEPTED'
        })
      ], 1, 2, 101)));

    const result = await firstValueFrom(
      service.getStatistics(filter)
    );

    expect(list).toHaveBeenCalledTimes(2);
    expect(result.total).toBe(101);
    expect(result.pending).toBe(100);
    expect(result.accepted).toBe(1);
    expect(result.telegram).toBe(1);
  });

  it('handles an empty paginated result', async () => {
    list.mockReturnValue(of(page([], 0, 0, 0)));

    const result = await firstValueFrom(
      service.getStatistics(filter)
    );

    expect(result.total).toBe(0);
    expect(list).toHaveBeenCalledTimes(1);
  });

  it('rejects reversed dates without calling the API', async () => {
    await expect(firstValueFrom(
      service.getStatistics({
        from: '2026-12-31',
        to: '2026-12-01'
      })
    )).rejects.toThrow('INVALID_PERIOD');

    expect(list).not.toHaveBeenCalled();
  });

  it('rejects invalid calendar dates', async () => {
    await expect(firstValueFrom(
      service.getStatistics({
        from: '2026-02-30',
        to: '2026-03-01'
      })
    )).rejects.toThrow('INVALID_PERIOD');

    expect(list).not.toHaveBeenCalled();
  });

  it('rejects empty dates', async () => {
    await expect(firstValueFrom(
      service.getStatistics({ from: '', to: '' })
    )).rejects.toThrow('INVALID_PERIOD');
  });

  it('rejects excessive pagination', async () => {
    list.mockReturnValue(
      of(page([], 0, 101, 10001))
    );

    await expect(firstValueFrom(
      service.getStatistics(filter)
    )).rejects.toThrow('STATISTICS_LIMIT');
  });

  it('rejects an unexpected page index', async () => {
    list.mockReturnValue(of(page([], 1, 2, 100)));

    await expect(firstValueFrom(
      service.getStatistics(filter)
    )).rejects.toThrow('STATISTICS_LIMIT');
  });

  it('detects changes in totalElements', async () => {
    list
      .mockReturnValueOnce(of(page([request()], 0, 2, 101)))
      .mockReturnValueOnce(of(page([
        request({ id: '2' })
      ], 1, 2, 102)));

    await expect(firstValueFrom(
      service.getStatistics(filter)
    )).rejects.toThrow('STATISTICS_CHANGED');
  });

  it('rejects incomplete results', async () => {
    list.mockReturnValue(of(page([request()], 0, 1, 2)));

    await expect(firstValueFrom(
      service.getStatistics(filter)
    )).rejects.toThrow('STATISTICS_CHANGED');
  });

  it('propagates backend errors', async () => {
    list.mockReturnValue(
      throwError(() => new Error('API_UNAVAILABLE'))
    );

    await expect(firstValueFrom(
      service.getStatistics(filter)
    )).rejects.toThrow('API_UNAVAILABLE');
  });
});

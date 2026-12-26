import { Injectable, inject } from '@angular/core';
import {
  Observable,
  EMPTY,
  defer,
  expand,
  map,
  reduce,
  throwError,
  timeout
} from 'rxjs';

import { CreditService } from './credit';
import {
  CreditPage,
  CreditRequest
} from '../models/credit-request';

import {
  CreditStatistics,
  CreditStatisticsFilter
} from '../models/credit-statistics';

export function calculateCreditStatistics(
  requests: readonly CreditRequest[]
): CreditStatistics {

  const unique = new Map<string, CreditRequest>();

  for (const request of requests) {
    const previous = unique.get(request.id);

    if (!previous || request.version >= previous.version) {
      unique.set(request.id, request);
    }
  }

  const statistics: CreditStatistics = {
    total: unique.size,
    pending: 0,
    accepted: 0,
    refused: 0,
    processed: 0,
    angular: 0,
    telegram: 0,
    averageDecisionTimeMs: null,
    decisionSampleCount: 0
  };

  let totalDecisionTime = 0;

  for (const request of unique.values()) {

    switch (request.status) {
      case 'PENDING':
        statistics.pending++;
        break;

      case 'ACCEPTED':
        statistics.accepted++;
        break;

      case 'REFUSED':
        statistics.refused++;
        break;
    }

    if (request.channel === 'ANGULAR') {
      statistics.angular++;
    }

    if (request.channel === 'TELEGRAM') {
      statistics.telegram++;
    }

    if (
      request.status === 'ACCEPTED' ||
      request.status === 'REFUSED'
    ) {
      statistics.processed++;

      if (request.decidedAt) {
        const submitted = Date.parse(request.submittedAt);
        const decided = Date.parse(request.decidedAt);
        const duration = decided - submitted;

        if (Number.isFinite(duration) && duration >= 0) {
          totalDecisionTime += duration;
          statistics.decisionSampleCount++;
        }
      }
    }
  }

  if (statistics.decisionSampleCount > 0) {
    statistics.averageDecisionTimeMs =
      totalDecisionTime / statistics.decisionSampleCount;
  }

  return statistics;
}

@Injectable({
  providedIn: 'root'
})
export class CreditStatisticsService {

  private readonly creditService = inject(CreditService);

  private readonly pageSize = 100;
  private readonly maxPages = 100;

  getStatistics(
    filter: CreditStatisticsFilter
  ): Observable<CreditStatistics> {

    return defer(() => {

      const from = new Date(
        `${filter.from}T00:00:00Z`
      );

      const to = new Date(
        `${filter.to}T00:00:00Z`
      );

      if (
        !Number.isFinite(from.getTime()) ||
        !Number.isFinite(to.getTime()) ||
        from.toISOString().slice(0, 10) !== filter.from ||
        to.toISOString().slice(0, 10) !== filter.to ||
        from.getTime() > to.getTime()
      ) {
        return throwError(
          () => new Error('INVALID_PERIOD')
        );
      }

      // The backend uses an exclusive upper boundary.
      to.setUTCDate(to.getUTCDate() + 1);

      const fetchPage = (
        page: number
      ): Observable<CreditPage> =>
        this.creditService.list({
          from: from.toISOString(),
          to: to.toISOString(),
          page,
          size: this.pageSize
        }).pipe(
          timeout(15000),
          map(result => {
            if (
              result.page !== page ||
              result.totalPages > this.maxPages
            ) {
              throw new Error('STATISTICS_LIMIT');
            }

            return result;
          })
        );

      return fetchPage(0).pipe(

        expand(result => {
          const nextPage = result.page + 1;

          if (nextPage >= result.totalPages) {
            return EMPTY;
          }

          return fetchPage(nextPage);
        }, 1),

        reduce(
          (state, result) => {

            if (
              state.expectedTotal !== null &&
              state.expectedTotal !== result.totalElements
            ) {
              throw new Error('STATISTICS_CHANGED');
            }

            state.expectedTotal = result.totalElements;

            for (const request of result.content) {
              state.requests.push(request);
            }

            return state;
          },
          {
            expectedTotal: null as number | null,
            requests: [] as CreditRequest[]
          }
        ),

        map(state => {

          const statistics =
            calculateCreditStatistics(state.requests);

          if (statistics.total !== state.expectedTotal) {
            throw new Error('STATISTICS_CHANGED');
          }

          return statistics;
        })
      );
    });
  }
}

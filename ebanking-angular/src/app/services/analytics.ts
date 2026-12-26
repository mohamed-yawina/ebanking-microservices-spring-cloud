import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';

import {
  AnalyticsFilter,
  AnalyticsSummary
} from '../models/analytics';

@Injectable({
  providedIn: 'root'
})
export class AnalyticsService {

  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/analytics/accounts';

  getSummary(
    filter: AnalyticsFilter
  ): Observable<AnalyticsSummary> {

    const params = new HttpParams()
      .set('from', filter.from)
      .set('to', filter.to);

    return this.http.get<AnalyticsSummary>(
      `${this.apiUrl}/${encodeURIComponent(filter.accountId)}`,
      { params }
    );
  }
}

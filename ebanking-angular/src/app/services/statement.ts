import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  StatementSummary,
  StatementDetails,
  StatementGenerationResponse
} from '../models/statement';

@Injectable({ providedIn: 'root' })
export class StatementService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/statements';

  mine(): Observable<StatementSummary[]> {
    return this.http.get<StatementSummary[]>(`${this.url}/me`);
  }

  details(id: string): Observable<StatementDetails> {
    return this.http.get<StatementDetails>(
      `${this.url}/${encodeURIComponent(id)}`
    );
  }

  downloadPdf(id: string): Observable<Blob> {
    return this.http.get(
      `${this.url}/${encodeURIComponent(id)}/pdf`,
      { responseType: 'blob' }
    );
  }

  generate(month: string): Observable<StatementGenerationResponse> {
    return this.http.post<StatementGenerationResponse>(
      `${this.url}/generate`,
      null,
      { params: { month } }
    );
  }
}
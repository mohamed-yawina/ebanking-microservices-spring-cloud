import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { CreditFilters, CreditPage, CreditRequest } from '../models/credit-request';

@Injectable({ providedIn: 'root' })
export class CreditService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/credits';

  telegramCode(): Observable<{code: string}> {
    return this.http.post<{code: string}>(this.url + '/me/telegram', {});
  }

  revokeTelegram(): Observable<void> {
    return this.http.delete<void>(this.url + '/me/telegram');
  }

  create(amount: number, durationMonths: number): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(this.url, { amount, durationMonths });
  }
  mine(page = 0, size = 20): Observable<CreditPage> {
    return this.http.get<CreditPage>(`${this.url}/me`, { params: { page, size } });
  }
  list(filters: CreditFilters = {}): Observable<CreditPage> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filters)) {
      if (value !== undefined && value !== '') params = params.set(key, value);
    }
    return this.http.get<CreditPage>(this.url, { params });
  }
  details(reference: string): Observable<CreditRequest> {
    return this.http.get<CreditRequest>(`${this.url}/${encodeURIComponent(reference)}`);
  }
  accept(reference: string, decisionReason?: string): Observable<CreditRequest> {
    return this.http.patch<CreditRequest>(`${this.url}/${encodeURIComponent(reference)}/accept`,
      decisionReason?.trim() ? { decisionReason: decisionReason.trim() } : {});
  }
  refuse(reference: string, decisionReason: string): Observable<CreditRequest> {
    return this.http.patch<CreditRequest>(`${this.url}/${encodeURIComponent(reference)}/refuse`,
      { decisionReason: decisionReason.trim() });
  }
}

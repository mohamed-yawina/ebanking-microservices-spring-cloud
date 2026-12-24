import { signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthService } from '../../auth/auth.service';
import { CreditRequest } from '../../models/credit-request';
import { Credits } from './credits';

const request: CreditRequest = { id: 'id-1', reference: 'CR-123', customerId: 1, amount: 5000,
  durationMonths: 12, status: 'PENDING', channel: 'ANGULAR', submittedAt: '2026-12-01T10:00:00Z',
  decidedAt: null, advisorSubject: null, decisionReason: null, version: 0 };
const page = (content: CreditRequest[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: content.length ? 1 : 0 });

describe('Credit interfaces and REST contract', () => {
  const roles = signal<string[]>(['CLIENT']);
  const subject = signal('client-sub-1');
  let http: HttpTestingController;
  beforeEach(() => {
    roles.set(['CLIENT']); subject.set('client-sub-1');
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(),
      { provide: AuthService, useValue: { getRoles: roles, getSubject: subject, isAuthenticated: () => true } }] });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('CLIENT issues a temporary code, revokes it and clears it on a subject change', () => {
    const fixture = TestBed.createComponent(Credits);
    fixture.detectChanges();
    http.expectOne('/api/credits/me?page=0&size=20').flush(page([]));
    const component = fixture.componentInstance;
    component.manageTelegram(false);
    const issue = http.expectOne('/api/credits/me/telegram');
    expect(issue.request.method).toBe('POST');
    expect(issue.request.body).toEqual({});
    issue.flush({ code: 'temporary-fixture' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('/lier temporary-fixture');
    subject.set('other');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('temporary-fixture');
    subject.set('client-sub-1');
    component.manageTelegram(true);
    const revoke = http.expectOne('/api/credits/me/telegram');
    expect(revoke.request.method).toBe('DELETE');
    revoke.flush(null);
    expect(component.telegramCode).toBe('');
  });

  it('ADVISOR can see the Telegram channel and cannot issue a pairing code', () => {
    roles.set(['ADVISOR']);
    const fixture = TestBed.createComponent(Credits);
    fixture.detectChanges();
    http.expectOne('/api/credits?page=0&size=20').flush(page([{ ...request, channel: 'TELEGRAM' }]));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('tbody').textContent).toContain('TELEGRAM');
    expect(fixture.nativeElement.querySelector('code')).toBeNull();
    fixture.componentInstance.manageTelegram(false);
    http.expectNone('/api/credits/me/telegram');
  });

  it('CLIENT sees only the personal history and can inspect a refusal reason', () => {
    const fixture = TestBed.createComponent(Credits); fixture.detectChanges();
    const list = http.expectOne('/api/credits/me?page=0&size=20'); list.flush(page([{ ...request, status: 'REFUSED', decisionReason: 'Revenus insuffisants' }]));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('CR-123');
    expect(fixture.nativeElement.textContent).not.toContain('customerId');
    fixture.componentInstance.view({ ...request, status: 'REFUSED' });
    http.expectOne('/api/credits/CR-123').flush({ ...request, status: 'REFUSED', decidedAt: '2026-12-02T10:00:00Z', decisionReason: 'Revenus insuffisants' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Revenus insuffisants');
    expect(fixture.nativeElement.querySelector('textarea')).toBeNull();
  });

  it('CLIENT confirms and sends only amount and duration; server supplies identity and channel', () => {
    const fixture = TestBed.createComponent(Credits); fixture.detectChanges();
    http.expectOne('/api/credits/me?page=0&size=20').flush(page([]));
    const component = fixture.componentInstance;
    component.amount = 5000; component.durationMonths = 12; component.prepareConfirmation(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Confirmez-vous');
    component.submit();
    const result = http.expectOne('/api/credits');
    expect(result.request.method).toBe('POST'); expect(result.request.body).toEqual({ amount: 5000, durationMonths: 12 });
    result.flush(request, { status: 201, statusText: 'Created' });
    http.expectOne('/api/credits/me?page=0&size=20').flush(page([request]));
    fixture.detectChanges(); expect(fixture.nativeElement.textContent).toContain('CR-123');
  });

  it('ADVISOR uses global filters, requires a refusal reason and submits the decision contract', () => {
    roles.set(['ADVISOR']);
    const fixture = TestBed.createComponent(Credits); fixture.detectChanges();
    http.expectOne('/api/credits?page=0&size=20').flush(page([request]));
    const component = fixture.componentInstance; component.view(request);
    http.expectOne('/api/credits/CR-123').flush(request); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('textarea')).not.toBeNull();
    component.decide('refuse'); expect(component.error).toContain('obligatoire');
    component.decisionReason = 'Dossier incomplet'; component.decide('refuse');
    const decision = http.expectOne('/api/credits/CR-123/refuse');
    expect(decision.request.method).toBe('PATCH'); expect(decision.request.body).toEqual({ decisionReason: 'Dossier incomplet' });
    decision.flush({ ...request, status: 'REFUSED', decisionReason: 'Dossier incomplet' });
    http.expectOne('/api/credits?page=0&size=20').flush(page([]));
    fixture.detectChanges(); expect(fixture.nativeElement.textContent).toContain('Dossier incomplet');
  });

  it.each([401, 403, 503])('shows a safe error state for HTTP %s', status => {
    const fixture = TestBed.createComponent(Credits); fixture.detectChanges();
    http.expectOne('/api/credits/me?page=0&size=20').flush({ email: 'private@example.test' }, { status, statusText: 'Error' });
    fixture.detectChanges(); expect(fixture.nativeElement.textContent).not.toContain('private@example.test');
    expect(fixture.componentInstance.error).toBeTruthy();
  });
});

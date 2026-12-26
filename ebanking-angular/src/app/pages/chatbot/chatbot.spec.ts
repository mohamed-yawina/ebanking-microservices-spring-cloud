import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting
} from '@angular/common/http/testing';

import { AuthService } from '../../auth/auth.service';
import { Chatbot } from './chatbot';

describe('Premium banking chatbot', () => {

  const roles = signal(['CLIENT']);
  const subject = signal('client-test');
  const authenticated = signal(true);

  let http: HttpTestingController;

  beforeEach(() => {

    roles.set(['CLIENT']);
    subject.set('client-test');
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

  afterEach(() => http.verify());

  function start() {
    const fixture = TestBed.createComponent(Chatbot);
    fixture.detectChanges();
    return fixture;
  }

  function request(question: string) {
    return http.expectOne(req =>
      req.url === '/api/chat' &&
      req.method === 'GET' &&
      req.params.get('message') === question
    );
  }

  it('displays the initial assistant greeting', () => {

    const fixture = start();

    expect(fixture.componentInstance.messages).toHaveLength(1);

    expect(fixture.nativeElement.textContent)
      .toContain('Bonjour');

    expect(fixture.componentInstance.sessionAuthorized)
      .toBe(true);
  });

  it('displays client-specific suggestions', () => {

    const component = start().componentInstance;

    expect(component.suggestions)
      .toContain('Affiche mes comptes bancaires');

    expect(component.suggestions)
      .not.toContain('Affiche tous les clients bancaires');
  });

  it('displays advisor-specific suggestions', () => {

    roles.set(['ADVISOR']);

    const component = start().componentInstance;

    expect(component.suggestions)
      .toContain('Affiche tous les clients bancaires');
  });

  it('sends a question and displays the assistant response', () => {

    const fixture = start();
    const component = fixture.componentInstance;

    component.userMessage = 'Quel est mon solde ?';
    component.sendMessage();

    expect(component.loading).toBe(true);

    request('Quel est mon solde ?')
      .flush('Votre solde est de **1300 MAD**.');

    fixture.detectChanges();

    expect(component.loading).toBe(false);
    expect(component.messages).toHaveLength(3);

    expect(fixture.nativeElement.querySelector('.message-bubble strong')
      ?.textContent).toBe('1300 MAD');
  });

  it('rejects empty messages', () => {

    const component = start().componentInstance;

    component.userMessage = '   ';
    component.sendMessage();

    http.expectNone(req => req.url === '/api/chat');

    expect(component.messages).toHaveLength(1);
  });

  it('prevents duplicate requests while loading', () => {

    const component = start().componentInstance;

    component.userMessage = 'Question 1';
    component.sendMessage();

    component.userMessage = 'Question 2';
    component.sendMessage();

    http.expectNone(req =>
      req.params.get('message') === 'Question 2'
    );

    request('Question 1').flush('Reponse');

    expect(component.messages).toHaveLength(3);
  });

  it('handles API errors without exposing internal details', () => {

    const fixture = start();
    const component = fixture.componentInstance;

    component.userMessage = 'Mon compte';
    component.sendMessage();

    request('Mon compte').flush(
      'Sensitive internal information',
      {
        status: 503,
        statusText: 'Service Unavailable'
      }
    );

    fixture.detectChanges();

    expect(component.loading).toBe(false);
    expect(component.error).toBeTruthy();

    expect(fixture.nativeElement.textContent)
      .not.toContain('Sensitive internal information');
  });

  it('clears the conversation on demand', () => {

    const component = start().componentInstance;

    component.userMessage = 'Mon profil';
    component.sendMessage();

    request('Mon profil').flush('Profil bancaire');

    component.clearChat();

    expect(component.messages).toHaveLength(1);
    expect(component.userMessage).toBe('');
    expect(component.error).toBe('');
  });

  it('clears confidential data when the subject changes', () => {

    const fixture = start();
    const component = fixture.componentInstance;

    component.userMessage = 'Mon solde';
    component.sendMessage();

    request('Mon solde').flush('Solde confidentiel 1300 MAD');

    subject.set('another-client');

    fixture.detectChanges();

    expect(component.messages).toHaveLength(1);

    expect(fixture.nativeElement.textContent)
      .not.toContain('Solde confidentiel');
  });

  it('cancels pending requests when the session changes', () => {

    const fixture = start();
    const component = fixture.componentInstance;

    component.userMessage = 'Mes comptes';
    component.sendMessage();

    const pending = request('Mes comptes');

    subject.set('another-client');

    fixture.detectChanges();

    expect(pending.cancelled).toBe(true);
    expect(component.loading).toBe(false);
    expect(component.messages).toHaveLength(1);
  });

  it('blocks requests from unauthenticated users', () => {

    authenticated.set(false);

    const fixture = start();
    const component = fixture.componentInstance;

    component.userMessage = 'Mon solde';
    component.sendMessage();

    http.expectNone(req => req.url === '/api/chat');

    expect(component.sessionAuthorized).toBe(false);

    expect(fixture.nativeElement.querySelector('.chat-container'))
      .toBeNull();
  });

  it('sanitizes malicious HTML and preserves safe Markdown', () => {

    const component = start().componentInstance;

    const payload = [
      '**Solde bancaire**',
      '',
      '<script>alert(1)</script>',
      '',
      '<img src="https://example.test/image" onerror="alert(1)">',
      '',
      '<a href="javascript:alert(1)">Lien dangereux</a>',
      '',
      '<iframe src="https://example.test"></iframe>'
    ].join('\n');

    const result = component.formatMessage(payload);

    expect(result).toContain('<strong>Solde bancaire</strong>');
    expect(result).not.toContain('<script');
    expect(result).not.toContain('<img');
    expect(result).not.toContain('<iframe');
    expect(result).not.toContain('<a ');
    expect(result).not.toContain('onerror=');
    expect(result).not.toContain('javascript:');
  });

});
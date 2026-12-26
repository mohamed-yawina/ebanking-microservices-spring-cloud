import {
  Component,
  ChangeDetectorRef,
  DestroyRef,
  ElementRef,
  ViewChild,
  effect,
  inject
} from '@angular/core';

import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription } from 'rxjs';
import { marked } from 'marked';
import DOMPurify from 'dompurify';

import { ChatbotService } from '../../services/chatbot';
import { AuthService } from '../../auth/auth.service';
import { apiErrorMessage } from '../../services/api-error';

interface ChatMessage {
  role: 'user' | 'assistant';
  content: string;
  timestamp: Date;
}

@Component({
  selector: 'app-chatbot',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './chatbot.html',
  styleUrl: './chatbot.css'
})
export class Chatbot {

  private readonly chatbotService = inject(ChatbotService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);

  readonly auth = inject(AuthService);

  private activeRequest?: Subscription;
  private conversationOwner = this.sessionKey();

  @ViewChild('messagesContainer')
  messagesContainer?: ElementRef<HTMLDivElement>;

  userMessage = '';
  loading = false;
  error = '';

  messages: ChatMessage[] = this.initialMessages();

  constructor() {
    effect(() => {
      const current = this.sessionKey();

      if (current !== this.conversationOwner) {
        this.activeRequest?.unsubscribe();
        this.conversationOwner = current;
        this.resetConversation();
        this.cdr.markForCheck();
      }
    });
  }

  private sessionKey(): string {
    const subject = this.auth.getSubject();
    const roles = [...this.auth.getRoles()].sort();

    if (!this.auth.isAuthenticated() || !subject) {
      return '';
    }

    if (!roles.includes('CLIENT') && !roles.includes('ADVISOR')) {
      return '';
    }

    return JSON.stringify([subject, roles]);
  }

  get sessionAuthorized(): boolean {
    const current = this.sessionKey();

    return !!current && current === this.conversationOwner;
  }

  private initialMessages(): ChatMessage[] {
    return [{
      role: 'assistant',
      content:
        'Bonjour ! Je suis votre assistant bancaire IA. ' +
        'Comment puis-je vous aider ?',
      timestamp: new Date()
    }];
  }

  private resetConversation(): void {
    this.messages = this.initialMessages();
    this.userMessage = '';
    this.loading = false;
    this.error = '';
  }

  get suggestions(): string[] {

    if (!this.sessionAuthorized) return [];

    return this.auth.getRoles().includes('ADVISOR') ? [
      'Affiche tous les clients bancaires',
      'Combien de comptes bancaires existent ?',
      'Affiche les comptes du client 1',
      'Donne les informations du client 2'
    ] : [
      'Affiche mon profil bancaire',
      'Affiche mes comptes bancaires',
      'Quel est le solde de mes comptes ?'
    ];
  }

  formatMessage(content: string): string {

    const html = marked.parse(content, {
      async: false,
      breaks: true,
      gfm: true
    }) as string;

    return DOMPurify.sanitize(html, {
      ALLOWED_TAGS: [
        'p', 'br', 'strong', 'b', 'em', 'i',
        'ul', 'ol', 'li', 'h1', 'h2', 'h3',
        'h4', 'h5', 'h6', 'table', 'thead',
        'tbody', 'tr', 'th', 'td', 'pre',
        'code', 'blockquote', 'hr', 'del'
      ],
      ALLOWED_ATTR: [],
      ALLOW_DATA_ATTR: false,
      ALLOW_ARIA_ATTR: false
    });
  }

  sendMessage(): void {

    const question = this.userMessage.trim();

    if (!question || this.loading || !this.sessionAuthorized) {
      return;
    }

    const owner = this.conversationOwner;

    const authorized = () =>
      this.sessionAuthorized &&
      this.conversationOwner === owner;

    this.messages.push({
      role: 'user',
      content: question,
      timestamp: new Date()
    });

    this.userMessage = '';
    this.loading = true;
    this.error = '';

    this.cdr.detectChanges();
    this.scrollToBottom();

    this.activeRequest = this.chatbotService
      .sendMessage(question)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({

        next: response => {

          if (!authorized()) return;

          this.messages.push({
            role: 'assistant',
            content: response || 'Aucune réponse reçue.',
            timestamp: new Date()
          });

          this.loading = false;
          this.cdr.detectChanges();
          this.scrollToBottom();
        },

        error: err => {

          if (!authorized()) return;

          this.error = apiErrorMessage(
            err,
            "Impossible de contacter l'assistant IA."
          );

          this.messages.push({
            role: 'assistant',
            content:
              "Désolé, une erreur s'est produite. " +
              "Veuillez réessayer.",
            timestamp: new Date()
          });

          this.loading = false;
          this.cdr.detectChanges();
          this.scrollToBottom();
        }

      });
  }

  useSuggestion(suggestion: string): void {

    if (this.loading || !this.sessionAuthorized) return;

    this.userMessage = suggestion;
    this.sendMessage();
  }

  clearChat(): void {

    if (this.loading || !this.sessionAuthorized) return;

    this.activeRequest?.unsubscribe();
    this.resetConversation();

    this.cdr.detectChanges();
    this.scrollToBottom();
  }

  private scrollToBottom(): void {

    requestAnimationFrame(() => {

      const element = this.messagesContainer?.nativeElement;

      if (element && this.sessionAuthorized) {
        element.scrollTop = element.scrollHeight;
      }

    });
  }
}
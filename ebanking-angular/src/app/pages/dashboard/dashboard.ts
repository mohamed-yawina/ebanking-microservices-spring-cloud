import { CreditService } from '../../services/credit';
import { CreditStatisticsService } from '../../services/credit-statistics';
import { CreditStatistics } from '../../models/credit-statistics';
import { CreditRequest } from '../../models/credit-request';

import {
  Component,
  OnInit,
  ChangeDetectorRef,
  DestroyRef,
  inject
} from '@angular/core';

import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin, map, Subscription } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';

import { CustomerService } from '../../services/customer';
import { BankAccountService } from '../../services/bank-account';
import { AuthService } from '../../auth/auth.service';
import { PersonalBankingService } from '../../services/personal-banking';
import { StatementService } from '../../services/statement';
import { apiErrorMessage } from '../../services/api-error';

import { Customer } from '../../models/customer';
import { BankAccount } from '../../models/bank-account';
import {
  StatementSummary,
  StatementOperation
} from '../../models/statement';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './dashboard.html',
  styleUrls: ['./dashboard.css', './dashboard-advisor.css']
})
export class Dashboard implements OnInit {

  private readonly customerService = inject(CustomerService);
  private readonly accountService = inject(BankAccountService);
  private readonly personalBanking = inject(PersonalBankingService);
  private readonly statementService = inject(StatementService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);

  readonly auth = inject(AuthService);

  private readonly creditService = inject(CreditService);
  private readonly creditStatisticsService = inject(CreditStatisticsService);

  private advisorRequest?: Subscription;

  advisorStatistics: CreditStatistics | null = null;
  recentCredits: CreditRequest[] = [];

  advisorLoading = false;
  advisorError = '';
  advisorPeriod = '';


  private loadedSubject?: string;
  private loadedAsAdvisor = false;

  private overviewRequest?: Subscription;
  private statementsRequest?: Subscription;
  private detailsRequest?: Subscription;

  profile: Customer | null = null;
  accounts: BankAccount[] = [];
  selectedAccountId = '';

  statements: StatementSummary[] = [];
  latestStatement: StatementSummary | null = null;
  recentOperations: StatementOperation[] = [];

  totalCustomers = 0;
  totalAccounts = 0;
  totalBalance = 0;
  currentAccounts = 0;
  savingAccounts = 0;

  loading = true;
  error = '';

  statementsLoading = false;
  statementError = '';

  get advisor(): boolean {
    return this.auth.getRoles().includes('ADVISOR');
  }

  get client(): boolean {
    return this.auth.getRoles().includes('CLIENT') && !this.advisor;
  }

  get dataMatchesSession(): boolean {
    return this.auth.isAuthenticated()
      && !!this.loadedSubject
      && this.loadedSubject === this.auth.getSubject()
      && this.loadedAsAdvisor === this.advisor
      && (this.advisor || this.client);
  }

  get selectedAccount(): BankAccount | null {
    if (!this.dataMatchesSession || !this.client) return null;

    return this.accounts.find(
      account => account.id === this.selectedAccountId
    ) ?? null;
  }

  ngOnInit(): void {
    this.loadDashboard();
  }

  loadDashboard(): void {

    this.advisorRequest?.unsubscribe();
    this.advisorStatistics = null;
    this.recentCredits = [];
    this.advisorLoading = false;
    this.advisorError = '';
    this.advisorPeriod = '';
    this.cancelPdfDownload();

    this.overviewRequest?.unsubscribe();
    this.statementsRequest?.unsubscribe();
    this.detailsRequest?.unsubscribe();

    this.loading = true;
    this.error = '';
    this.profile = null;
    this.accounts = [];
    this.selectedAccountId = '';
    this.statements = [];
    this.latestStatement = null;
    this.recentOperations = [];
    this.statementError = '';
    this.statementsLoading = false;
    this.loadedSubject = undefined;

    this.totalCustomers = 0;
    this.totalAccounts = 0;
    this.totalBalance = 0;
    this.currentAccounts = 0;
    this.savingAccounts = 0;

    const subject = this.auth.getSubject();
    const advisor = this.advisor;

    if (!this.auth.isAuthenticated() || !subject ||
        (!advisor && !this.client)) {
      this.loading = false;
      this.error = 'Session indisponible. Veuillez vous reconnecter.';
      return;
    }

    const sameSession = () =>
      this.auth.isAuthenticated()
      && this.auth.getSubject() === subject
      && this.advisor === advisor
      && (advisor || this.client);

    const overview = advisor
      ? forkJoin({
          customers: this.customerService.getCustomers(),
          accounts: this.accountService.getAccounts()
        })
      : this.personalBanking.getOverview().pipe(
          map(({ profile, accounts }) => ({
            customers: [profile],
            accounts
          }))
        );

    this.overviewRequest = overview.pipe(
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({

      next: ({ customers, accounts }) => {

        if (!sameSession()) {
          this.loading = false;
          this.cdr.markForCheck();
          return;
        }

        this.loadedSubject = subject;
        this.loadedAsAdvisor = advisor;

        this.profile = advisor ? null : customers[0] ?? null;
        this.accounts = accounts;

        this.totalCustomers = customers.length;
        this.totalAccounts = accounts.length;

        this.totalBalance = accounts.reduce(
          (total, account) => total + account.balance, 0
        );

        this.currentAccounts = accounts.filter(
          account => account.type === 'CURRENT_ACCOUNT'
        ).length;

        this.savingAccounts = accounts.filter(
          account => account.type === 'SAVING_ACCOUNT'
        ).length;

        this.selectedAccountId = advisor
          ? ''
          : accounts[0]?.id ?? '';

        this.loading = false;

        if (this.client && this.selectedAccountId) {
          this.loadStatements();
        } else if (this.advisor) {
          this.loadAdvisorStatistics();
        }

        this.cdr.markForCheck();
      },

      error: err => {
        this.loading = false;

        if (sameSession()) {
          this.error = apiErrorMessage(
            err,
            'Impossible de charger les données du Dashboard.'
          );
        }

        this.cdr.markForCheck();
      }
    });
  }

  loadStatements(): void {
    this.cancelPdfDownload();

    if (!this.dataMatchesSession || !this.client) return;

    this.statementsRequest?.unsubscribe();
    this.detailsRequest?.unsubscribe();

    this.statements = [];
    this.latestStatement = null;
    this.recentOperations = [];
    this.statementsLoading = true;
    this.statementError = '';

    this.statementsRequest = this.statementService.mine().pipe(
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({

      next: statements => {

        if (!this.dataMatchesSession || !this.client) {
          this.statementsLoading = false;
          this.cdr.markForCheck();
          return;
        }

        const accountIds = new Set(
          this.accounts.map(account => account.id)
        );

        this.statements = statements.filter(
          statement => accountIds.has(statement.accountId)
        );

        this.loadLatestStatement();
      },

      error: err => {
        this.statementsLoading = false;

        if (this.dataMatchesSession && this.client) {
          this.statementError = apiErrorMessage(
            err,
            'Impossible de charger les relevés bancaires.'
          );
        }

        this.cdr.markForCheck();
      }
    });
  }

  selectAccount(id: string): void {

    if (!this.dataMatchesSession || !this.client) return;

    if (!this.accounts.some(account => account.id === id)) return;

    this.cancelPdfDownload();
    this.selectedAccountId = id;

    if (!this.statementsRequest || this.statementsRequest.closed) {
      this.loadLatestStatement();
    }
  }

  private loadLatestStatement(): void {

    this.detailsRequest?.unsubscribe();

    this.latestStatement = null;
    this.recentOperations = [];
    this.statementError = '';

    if (!this.dataMatchesSession || !this.client) {
      this.statementsLoading = false;
      return;
    }

    const accountId = this.selectedAccountId;

    const latest = this.statements
      .filter(statement => statement.accountId === accountId)
      .sort((a, b) =>
        b.statementMonth.localeCompare(a.statementMonth)
      )[0];

    if (!latest) {
      this.statementsLoading = false;
      this.cdr.markForCheck();
      return;
    }

    this.latestStatement = latest;
    this.statementsLoading = true;

    this.detailsRequest = this.statementService.details(latest.id).pipe(
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({

      next: details => {

        if (!this.dataMatchesSession || !this.client ||
            this.selectedAccountId !== accountId) return;

        if (details.statement.id !== latest.id ||
            details.statement.accountId !== accountId) {
          this.latestStatement = null;
          this.statementError = 'Relevé bancaire incohérent.';
        } else {
          this.latestStatement = details.statement;

          this.recentOperations = [...details.operations]
            .sort((a, b) => b.ledgerSequence - a.ledgerSequence)
            .slice(0, 5);
        }

        this.statementsLoading = false;
        this.cdr.markForCheck();
      },

      error: err => {

        if (!this.dataMatchesSession || !this.client ||
            this.selectedAccountId !== accountId) return;

        this.statementsLoading = false;

        this.statementError = apiErrorMessage(
          err,
          'Impossible de charger les opérations du relevé.'
        );

        this.cdr.markForCheck();
      }
    });
  }

  money(value: number): string {
    return new Intl.NumberFormat('fr-MA', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    }).format(value);
  }

  accountLabel(account: BankAccount): string {
    const type = account.type === 'CURRENT_ACCOUNT'
      ? 'Compte courant'
      : 'Compte épargne';

    return `${type} •••• ${account.id.slice(-4).toUpperCase()}`;
  }

  monthLabel(value: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      month: 'long',
      year: 'numeric',
      timeZone: 'UTC'
    }).format(new Date(value + 'T00:00:00Z'));
  }

  dateLabel(value: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      dateStyle: 'medium',
      timeZone: 'UTC'
    }).format(new Date(value));
  }


  downloadingPdf = false;
  downloadError = '';

  private pdfRequest?: Subscription;

  downloadLatestStatement(): void {

    const statement = this.latestStatement;

    if (!this.dataMatchesSession ||
        !this.client ||
        !statement ||
        this.statementsLoading ||
        this.statementError ||
        this.downloadingPdf ||
        statement.accountId !== this.selectedAccountId) {
      return;
    }

    const subject = this.auth.getSubject();
    const accountId = this.selectedAccountId;

    const stillAuthorized = () =>
      this.dataMatchesSession &&
      this.client &&
      this.auth.getSubject() === subject &&
      this.selectedAccountId === accountId &&
      this.latestStatement?.id === statement.id;

    this.downloadingPdf = true;
    this.downloadError = '';

    this.pdfRequest = this.statementService.downloadPdf(statement.id).pipe(
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({

      next: blob => {

        try {

          if (!stillAuthorized()) return;

          if (!blob.size || blob.type !== 'application/pdf') {
            this.downloadError = 'Le document PDF reçu est invalide.';
            return;
          }

          const url = URL.createObjectURL(blob);

          try {
            const link = document.createElement('a');

            link.href = url;
            link.download =
              `releve-${statement.statementMonth.slice(0, 7)}-${statement.id}.pdf`;

            document.body.appendChild(link);

            try {
              link.click();
            } finally {
              link.remove();
            }

          } finally {
            setTimeout(() => URL.revokeObjectURL(url), 1000);
          }

        } catch {
          if (stillAuthorized()) {
            this.downloadError = 'Impossible de télécharger le document.';
          }
        } finally {
          this.downloadingPdf = false;
          this.cdr.markForCheck();
        }
      },

      error: err => {

        this.downloadingPdf = false;

        if (stillAuthorized()) {
          this.downloadError = apiErrorMessage(
            err,
            'Impossible de télécharger le relevé bancaire.'
          );
        }

        this.cdr.markForCheck();
      }
    });
  }

  private cancelPdfDownload(): void {
    this.pdfRequest?.unsubscribe();
    this.downloadingPdf = false;
    this.downloadError = '';
  }


  loadAdvisorStatistics(): void {

    if (!this.dataMatchesSession || !this.advisor) return;

    this.advisorRequest?.unsubscribe();

    this.advisorStatistics = null;
    this.recentCredits = [];
    this.advisorLoading = true;
    this.advisorError = '';

    const subject = this.auth.getSubject();
    const now = new Date();

    const first = new Date(Date.UTC(
      now.getUTCFullYear(),
      now.getUTCMonth(),
      1
    ));

    const last = new Date(Date.UTC(
      now.getUTCFullYear(),
      now.getUTCMonth() + 1,
      0
    ));

    const filter = {
      from: first.toISOString().slice(0, 10),
      to: last.toISOString().slice(0, 10)
    };

    this.advisorPeriod = this.monthLabel(filter.from);

    const authorized = () =>
      this.dataMatchesSession &&
      this.advisor &&
      this.auth.getSubject() === subject;

    this.advisorRequest = forkJoin({

      statistics: this.creditStatisticsService.getStatistics(filter),

      credits: this.creditService.list({
        page: 0,
        size: 5
      })

    }).pipe(
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({

      next: ({ statistics, credits }) => {

        this.advisorLoading = false;

        if (authorized()) {
          this.advisorStatistics = statistics;

          this.recentCredits = [...credits.content]
            .sort((a, b) =>
              Date.parse(b.submittedAt) -
              Date.parse(a.submittedAt)
            )
            .slice(0, 5);
        }

        this.cdr.markForCheck();
      },

      error: err => {

        this.advisorLoading = false;

        if (authorized()) {
          this.advisorError = apiErrorMessage(
            err,
            'Impossible de charger les indicateurs de crédit.'
          );
        }

        this.cdr.markForCheck();
      }
    });
  }

  creditPercentage(value: number): number {
    const total = this.advisorStatistics?.total ?? 0;

    return total > 0
      ? Math.round(value * 100 / total)
      : 0;
  }

  creditStatusLabel(status: string): string {
    switch (status) {
      case 'PENDING': return 'En attente';
      case 'ACCEPTED': return 'Acceptée';
      case 'REFUSED': return 'Refusée';
      default: return 'Inconnu';
    }
  }

  creditChannelLabel(channel: string): string {
    switch (channel) {
      case 'ANGULAR': return 'Application web';
      case 'TELEGRAM': return 'Telegram';
      default: return 'Inconnu';
    }
  }

  get averageDecisionDuration(): string {

    const value =
      this.advisorStatistics?.averageDecisionTimeMs;

    if (value === null || value === undefined) {
      return 'Non disponible';
    }

    const seconds = Math.floor(value / 1000);
    const days = Math.floor(seconds / 86400);
    const hours = Math.floor((seconds % 86400) / 3600);
    const minutes = Math.floor((seconds % 3600) / 60);

    if (days > 0) return `${days} j ${hours} h`;
    if (hours > 0) return `${hours} h ${minutes} min`;
    if (minutes > 0) return `${minutes} min ${seconds % 60} s`;

    return `${seconds} s`;
  }

  refreshDashboard(): void {
    this.loadDashboard();
  }
}
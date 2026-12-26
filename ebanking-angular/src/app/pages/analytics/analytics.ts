import {
  Component,
  OnInit,
  DestroyRef,
  inject,
  signal,
  computed
} from '@angular/core';

import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';

import {
  Subject,
  EMPTY,
  merge,
  timer,
  of,
  switchMap,
  exhaustMap,
  catchError,
  map,
  tap,
  timeout
} from 'rxjs';

import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { AuthService } from '../../auth/auth.service';
import { BankAccountService } from '../../services/bank-account';
import { AnalyticsService } from '../../services/analytics';
import { apiErrorMessage } from '../../services/api-error';

import { BankAccount } from '../../models/bank-account';

import {
  AnalyticsFilter,
  AnalyticsSummary
} from '../../models/analytics';

@Component({
  selector: 'app-analytics',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './analytics.html',
  styleUrl: './analytics.css'
})
export class Analytics implements OnInit {

  readonly auth = inject(AuthService);

  private readonly accountService = inject(BankAccountService);
  private readonly analyticsService = inject(AnalyticsService);
  private readonly destroyRef = inject(DestroyRef);

  private readonly filters$ =
    new Subject<AnalyticsFilter | null>();

  private readonly refresh$ = new Subject<void>();

  private loadedSubject?: string;

  readonly accounts = signal<BankAccount[]>([]);
  readonly summary = signal<AnalyticsSummary | null>(null);

  readonly accountsLoading = signal(true);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly accountsError = signal('');
  readonly lastUpdated = signal<Date | null>(null);
  readonly activeFilter = signal<AnalyticsFilter | null>(null);

  accountId = '';
  from = '';
  to = '';

  readonly netFlow = computed(() => {
    const totals = this.summary()?.totals;
    return totals ? totals.credit - totals.debit : 0;
  });

  readonly creditPercent = computed(() => {
    const totals = this.summary()?.totals;
    if (!totals) return 0;

    const max = Math.max(totals.credit, totals.debit);
    return max > 0 ? totals.credit / max * 100 : 0;
  });

  readonly debitPercent = computed(() => {
    const totals = this.summary()?.totals;
    if (!totals) return 0;

    const max = Math.max(totals.credit, totals.debit);
    return max > 0 ? totals.debit / max * 100 : 0;
  });

  get dataMatchesSession(): boolean {
    return this.auth.isAuthenticated()
      && this.auth.getRoles().includes('ADVISOR')
      && !!this.loadedSubject
      && this.loadedSubject === this.auth.getSubject();
  }

  ngOnInit(): void {
    this.loadedSubject = this.auth.getSubject();

    this.setCurrentMonth();
    this.initializePolling();
    this.loadAccounts();
  }

  private setCurrentMonth(): void {
    const now = new Date();

    const year = now.getUTCFullYear();
    const month = now.getUTCMonth();

    this.from = new Date(Date.UTC(year, month, 1))
      .toISOString().slice(0, 10);

    this.to = new Date(Date.UTC(year, month + 1, 0))
      .toISOString().slice(0, 10);
  }

  loadAccounts(): void {
    this.accountsLoading.set(true);
    this.accountsError.set('');

    this.accountService.getAccounts().pipe(
      timeout(15000),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: accounts => {
        this.accountsLoading.set(false);

        if (!this.dataMatchesSession) return;

        this.accounts.set(accounts);

        if (accounts.length > 0) {
          this.accountId = accounts[0].id;
          this.applyFilters();
        }
      },
      error: err => {
        this.accountsLoading.set(false);
        this.accountsError.set(
          apiErrorMessage(
            err,
            'Impossible de charger les comptes bancaires.'
          )
        );
      }
    });
  }

  private initializePolling(): void {
    this.filters$.pipe(

      switchMap(filter => {
        if (!filter) return EMPTY;

        return merge(timer(0, 10000), this.refresh$).pipe(

          exhaustMap(() => {
            if (!this.dataMatchesSession) {
              this.summary.set(null);
              this.loading.set(false);
              return EMPTY;
            }

            this.loading.set(true);
            this.error.set('');

            return this.analyticsService.getSummary(filter).pipe(
              timeout(15000),

              map(data => ({
                data,
                error: null as unknown
              })),

              catchError(error => of({
                data: null,
                error
              }))
            );
          })
        );
      }),

      tap(() => this.loading.set(false)),

      takeUntilDestroyed(this.destroyRef)

    ).subscribe(result => {

      if (!this.dataMatchesSession) {
        this.summary.set(null);
        return;
      }

      if (result.error) {
        this.summary.set(null);
        this.lastUpdated.set(null);

        const err = result.error;

        if (err instanceof HttpErrorResponse && err.status === 503) {
          this.error.set(
            'Kafka Streams est temporairement indisponible. Nouvelle tentative automatique dans quelques secondes.'
          );
        } else {
          this.error.set(
            apiErrorMessage(
              err,
              'Impossible de charger les statistiques.'
            )
          );
        }

        return;
      }

      if (result.data) {
        this.summary.set(result.data);
        this.lastUpdated.set(new Date());
      }
    });
  }

  applyFilters(): void {
    this.filters$.next(null);
    this.summary.set(null);
    this.lastUpdated.set(null);
    this.activeFilter.set(null);
    this.loading.set(false);
    this.error.set('');

    if (!this.dataMatchesSession) {
      this.error.set('Session indisponible ou accès refusé.');
      return;
    }

    if (!this.accounts().some(a => a.id === this.accountId)) {
      this.error.set('Veuillez sélectionner un compte bancaire.');
      return;
    }

    if (!this.from || !this.to) {
      this.error.set('Veuillez renseigner les deux dates.');
      return;
    }

    const start = Date.parse(this.from);
    const end = Date.parse(this.to);

    if (!Number.isFinite(start) || !Number.isFinite(end)) {
      this.error.set('Les dates sont invalides.');
      return;
    }

    if (end < start) {
      this.error.set(
        'La date de fin doit être supérieure ou égale à la date de début.'
      );
      return;
    }

    const days = (end - start) / 86400000;

    if (days > 365) {
      this.error.set(
        'La période ne doit pas dépasser 366 jours inclusifs.'
      );
      return;
    }

    const filter: AnalyticsFilter = {
      accountId: this.accountId,
      from: this.from,
      to: this.to
    };

    this.activeFilter.set(filter);
    this.filters$.next(filter);
  }

  refresh(): void {
    if (!this.loading() && this.activeFilter()) {
      this.refresh$.next();
    }
  }

  resetFilters(): void {
    this.setCurrentMonth();
    this.applyFilters();
  }
}

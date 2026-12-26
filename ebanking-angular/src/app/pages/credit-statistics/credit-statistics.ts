import {
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  signal
} from '@angular/core';

import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import {
  EMPTY,
  Subject,
  timer,
  merge,
  switchMap,
  exhaustMap,
  map,
  catchError,
  of,
  timeout
} from 'rxjs';

import { AuthService } from '../../auth/auth.service';
import { apiErrorMessage } from '../../services/api-error';

import {
  CreditStatisticsService
} from '../../services/credit-statistics';

import {
  CreditStatistics,
  CreditStatisticsFilter
} from '../../models/credit-statistics';

@Component({
  selector: 'app-credit-statistics',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './credit-statistics.html',
  styleUrls: ['./credit-statistics.css', './credit-statistics-premium.css']
})
export class CreditStatisticsPage implements OnInit {

  readonly auth = inject(AuthService);

  private readonly service = inject(CreditStatisticsService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly owner = this.auth.getSubject();

  private readonly filters$ =
    new Subject<CreditStatisticsFilter | null>();

  private readonly refresh$ = new Subject<void>();

  readonly statistics = signal<CreditStatistics | null>(null);
  readonly activeFilter = signal<CreditStatisticsFilter | null>(null);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly lastUpdated = signal<Date | null>(null);

  from = '';
  to = '';

  get dataMatchesSession(): boolean {
    return !!this.owner
      && this.auth.isAuthenticated()
      && this.auth.getSubject() === this.owner
      && this.auth.getRoles().includes('ADVISOR');
  }

  readonly pendingPercent = computed(() =>
    this.percentage(this.statistics()?.pending ?? 0)
  );

  readonly acceptedPercent = computed(() =>
    this.percentage(this.statistics()?.accepted ?? 0)
  );

  readonly refusedPercent = computed(() =>
    this.percentage(this.statistics()?.refused ?? 0)
  );

  readonly angularPercent = computed(() =>
    this.percentage(this.statistics()?.angular ?? 0)
  );

  readonly telegramPercent = computed(() =>
    this.percentage(this.statistics()?.telegram ?? 0)
  );

  readonly averageDuration = computed(() => {

    const value = this.statistics()?.averageDecisionTimeMs;

    if (value === null || value === undefined) {
      return 'Non disponible';
    }

    const seconds = Math.floor(value / 1000);
    const days = Math.floor(seconds / 86400);
    const hours = Math.floor((seconds % 86400) / 3600);
    const minutes = Math.floor((seconds % 3600) / 60);
    const remaining = seconds % 60;

    if (days > 0) {
      return `${days} j ${hours} h ${minutes} min`;
    }

    if (hours > 0) {
      return `${hours} h ${minutes} min`;
    }

    if (minutes > 0) {
      return `${minutes} min ${remaining} s`;
    }

    return `${remaining} s`;
  });

  ngOnInit(): void {
    this.initializePolling();
    this.resetFilters();
  }

  private percentage(value: number): number {
    const total = this.statistics()?.total ?? 0;
    return total > 0 ? value * 100 / total : 0;
  }

  private initializePolling(): void {

    this.filters$.pipe(

      switchMap(filter => {

        if (!filter) {
          return EMPTY;
        }

        return merge(
          timer(0, 30000),
          this.refresh$
        ).pipe(

          exhaustMap(() => {

            if (!this.dataMatchesSession) {
              this.statistics.set(null);
              this.loading.set(false);
              this.lastUpdated.set(null);
              return EMPTY;
            }

            this.loading.set(true);
            this.error.set('');

            return this.service.getStatistics(filter).pipe(

              timeout(60000),

              map(data => ({
                data,
                error: ''
              })),

              catchError(err => {

                let message = apiErrorMessage(
                  err,
                  'Impossible de charger les statistiques.'
                );

                if (err.message === 'STATISTICS_LIMIT') {
                  message =
                    'Trop de demandes. Selectionnez une periode plus courte.';
                }

                if (err.message === 'STATISTICS_CHANGED') {
                  message =
                    'Les donnees ont change. Veuillez actualiser.';
                }

                return of({
                  data: null,
                  error: message
                });
              })
            );
          })
        );
      }),

      takeUntilDestroyed(this.destroyRef)

    ).subscribe(result => {

      this.loading.set(false);

      if (!this.dataMatchesSession) {
        this.statistics.set(null);
        this.lastUpdated.set(null);
        return;
      }

      this.statistics.set(result.data);
      this.error.set(result.error);

      this.lastUpdated.set(
        result.data ? new Date() : null
      );
    });
  }

  applyFilters(): void {

    this.filters$.next(null);

    this.statistics.set(null);
    this.activeFilter.set(null);
    this.lastUpdated.set(null);
    this.loading.set(false);
    this.error.set('');

    if (!this.dataMatchesSession) {
      this.error.set('Acces non autorise.');
      return;
    }

    const from = new Date(`${this.from}T00:00:00Z`);
    const to = new Date(`${this.to}T00:00:00Z`);

    if (
      !Number.isFinite(from.getTime()) ||
      !Number.isFinite(to.getTime()) ||
      from.toISOString().slice(0, 10) !== this.from ||
      to.toISOString().slice(0, 10) !== this.to ||
      from > to
    ) {
      this.error.set('Veuillez selectionner une periode valide.');
      return;
    }

    const filter = {
      from: this.from,
      to: this.to
    };

    this.activeFilter.set(filter);
    this.filters$.next(filter);
  }

  resetFilters(): void {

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

    this.from = first.toISOString().slice(0, 10);
    this.to = last.toISOString().slice(0, 10);

    this.applyFilters();
  }

  refresh(): void {
    if (
      this.dataMatchesSession &&
      this.activeFilter() &&
      !this.loading()
    ) {
      this.refresh$.next();
    }
  }
}

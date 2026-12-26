import {
  ChangeDetectorRef,
  Component,
  DestroyRef,
  OnInit,
  inject
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../auth/auth.service';
import { StatementSummary } from '../../models/statement';
import { StatementService } from '../../services/statement';
import { apiErrorMessage } from '../../services/api-error';

@Component({
  selector: 'app-statements',
  standalone: true,
  imports: [FormsModule, RouterLink],
  templateUrl: './statements.html',
  styleUrl: './statements.css'
})
export class Statements implements OnInit {
  private readonly service = inject(StatementService);
  private readonly auth = inject(AuthService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly owner = this.auth.getSubject();

  statements: StatementSummary[] = [];
  loading = false;
  error = '';
  accountFilter = '';
  yearFilter = '';
  downloadingId: string | null = null;

  private readonly moneyFormatter = new Intl.NumberFormat('fr-MA', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });

  private readonly monthFormatter = new Intl.DateTimeFormat('fr-FR', {
    month: 'long',
    year: 'numeric',
    timeZone: 'UTC'
  });

  get authorized(): boolean {
    return !!this.owner &&
      this.owner === this.auth.getSubject() &&
      this.auth.getRoles().includes('CLIENT');
  }

  get accounts(): string[] {
    return [...new Set(this.statements.map(s => s.accountId))].sort();
  }

  get years(): string[] {
    return [...new Set(
      this.statements.map(s => s.statementMonth.slice(0, 4))
    )].sort().reverse();
  }

  get filteredStatements(): StatementSummary[] {
    if (!this.authorized) return [];

    return this.statements.filter(s =>
      (!this.accountFilter || s.accountId === this.accountFilter) &&
      (!this.yearFilter || s.statementMonth.startsWith(this.yearFilter))
    );
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    if (!this.authorized || this.loading) return;

    this.loading = true;
    this.error = '';
    this.statements = [];

    this.service.mine()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: items => {
          this.loading = false;

          if (this.authorized) {
            this.statements = items;

            if (!this.accounts.includes(this.accountFilter)) {
              this.accountFilter = '';
            }

            if (!this.years.includes(this.yearFilter)) {
              this.yearFilter = '';
            }
          }

          this.cdr.markForCheck();
        },
        error: err => {
          this.loading = false;
          this.error = apiErrorMessage(
            err,
            'Impossible de charger vos relevés bancaires.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  resetFilters(): void {
    this.accountFilter = '';
    this.yearFilter = '';
  }

  money(value: number): string {
    return this.moneyFormatter.format(value);
  }

  monthLabel(value: string): string {
    const date = new Date(value + 'T00:00:00Z');

    if (Number.isNaN(date.getTime())) return value;

    const label = this.monthFormatter.format(date);
    return label.charAt(0).toUpperCase() + label.slice(1);
  }

  accountLabel(id: string): string {
    return 'Compte •••• ' + id.slice(-4).toUpperCase();
  }

  download(item: StatementSummary): void {
    if (!this.authorized || this.downloadingId) return;

    this.downloadingId = item.id;
    this.error = '';

    this.service.downloadPdf(item.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: blob => {
          this.downloadingId = null;

          if (!this.authorized) {
            this.cdr.markForCheck();
            return;
          }

          if (!blob.size || blob.type !== 'application/pdf') {
            this.error = 'Le document PDF reçu est invalide.';
            this.cdr.markForCheck();
            return;
          }

          const url = URL.createObjectURL(blob);
          const link = document.createElement('a');

          link.href = url;
          link.download =
            `releve-${item.statementMonth.slice(0, 7)}-${item.id}.pdf`;

          document.body.appendChild(link);

          try {
            link.click();
          } finally {
            link.remove();
            setTimeout(() => URL.revokeObjectURL(url), 1000);
          }

          this.cdr.markForCheck();
        },
        error: err => {
          this.downloadingId = null;
          this.error = apiErrorMessage(
            err,
            'Impossible de télécharger ce relevé.'
          );
          this.cdr.markForCheck();
        }
      });
  }
}
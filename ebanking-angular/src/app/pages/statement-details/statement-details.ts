import {
  Component, OnInit, DestroyRef,
  ChangeDetectorRef, inject
} from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../auth/auth.service';
import { StatementService } from '../../services/statement';
import { StatementDetails as StatementData } from '../../models/statement';
import { apiErrorMessage } from '../../services/api-error';

@Component({
  selector: 'app-statement-details',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './statement-details.html',
  styleUrls: [
    '../statements/statements.css',
    './statement-details.css'
  ]
})
export class StatementDetails implements OnInit {
  private readonly service = inject(StatementService);
  private readonly route = inject(ActivatedRoute);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly owner = this.auth.getSubject();

  data: StatementData | null = null;
  loading = false;
  downloading = false;
  error = '';

  private readonly formatter = new Intl.NumberFormat('fr-MA', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });

  get authorized(): boolean {
    return !!this.owner &&
      this.owner === this.auth.getSubject() &&
      this.auth.getRoles().includes('CLIENT');
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    if (!this.authorized || this.loading) return;

    const id = this.route.snapshot.paramMap.get('id');

    this.data = null;
    this.error = '';

    if (!id || !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id)) {
      this.error = 'Identifiant de relevé invalide.';
      return;
    }

    this.loading = true;

    this.service.details(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: result => {
          this.loading = false;
          if (this.authorized) this.data = result;
          this.cdr.markForCheck();
        },
        error: err => {
          this.loading = false;
          this.error = apiErrorMessage(err,
            err.status === 404
              ? 'Relevé introuvable ou inaccessible.'
              : 'Impossible de charger ce relevé.');
          this.cdr.markForCheck();
        }
      });
  }

  money(value: number): string {
    return this.formatter.format(value);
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
      dateStyle: 'short',
      timeStyle: 'medium',
      timeZone: 'UTC'
    }).format(new Date(value));
  }

  download(): void {
    const item = this.data?.statement;

    if (!item || !this.authorized || this.downloading) return;

    this.downloading = true;
    this.error = '';

    this.service.downloadPdf(item.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: blob => {
          this.downloading = false;

          if (this.authorized) {
            if (!blob.size || blob.type !== 'application/pdf') {
              this.error = 'Document PDF invalide.';
            } else {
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
            }
          }

          this.cdr.markForCheck();
        },
        error: err => {
          this.downloading = false;
          this.error = apiErrorMessage(err,
            'Impossible de télécharger le PDF.');
          this.cdr.markForCheck();
        }
      });
  }
}
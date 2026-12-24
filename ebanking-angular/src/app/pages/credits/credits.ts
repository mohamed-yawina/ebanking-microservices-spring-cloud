import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../auth/auth.service';
import { CreditRequest, CreditStatus } from '../../models/credit-request';
import { apiErrorMessage } from '../../services/api-error';
import { CreditService } from '../../services/credit';

@Component({ selector: 'app-credits', standalone: true, imports: [FormsModule, CurrencyPipe, DatePipe],
  templateUrl: './credits.html', styleUrl: './credits.css' })
export class Credits implements OnInit {
  readonly auth = inject(AuthService);
  private readonly service = inject(CreditService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  get advisor(): boolean { return this.auth.getRoles().includes('ADVISOR'); }
  requests: CreditRequest[] = [];
  selected: CreditRequest | null = null;
  showConfirmation = false;
  loading = false;
  saving = false;
  error = '';
  success = '';
  amount: number | null = null;
  durationMonths: number | null = null;
  statusFilter = '';
  channelFilter = '';
  from = '';
  to = '';
  page = 0;
  totalPages = 0;
  decisionReason = '';
  readonly pageSize = 20;

  private readonly owner = this.auth.getSubject();
  telegramCode = '';
  telegramNotice = '';
  linking = false;
  private codeTimer?: ReturnType<typeof setTimeout>;

  get canLink(): boolean {
    return !!this.owner && this.owner === this.auth.getSubject() && this.auth.getRoles().includes('CLIENT') && !this.advisor;
  }

  manageTelegram(revoke: boolean): void {
    if (!this.canLink || this.linking) return;
    this.linking = true;
    this.telegramCode = this.telegramNotice = '';
    clearTimeout(this.codeTimer);
    const call: import("rxjs").Observable<{code: string} | void> = revoke ? this.service.revokeTelegram() : this.service.telegramCode();
    call.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        this.linking = false;
        if (!this.canLink) return;
        if (result) {
          this.telegramCode = result.code;
          this.codeTimer = setTimeout(() => {
            this.telegramCode = '';
            this.cdr.markForCheck();
          }, 300000);
        } else this.telegramNotice = 'Association et code révoqués.';
        this.cdr.markForCheck();
      },
      error: err => {
        this.linking = false;
        this.telegramNotice = apiErrorMessage(err, err.status === 409
          ? 'Révoquez le lien existant avant une nouvelle association.' : 'Service Telegram indisponible.');
        this.cdr.markForCheck();
      }
    });
  }

  ngOnInit(): void {
    this.destroyRef.onDestroy(() => clearTimeout(this.codeTimer));
    this.load();
  }
  load(): void {
    if (this.loading) return;
    this.loading = true; this.error = ''; this.requests = [];
    const request = this.advisor
      ? this.service.list({ status: (this.statusFilter || undefined) as CreditStatus | undefined,
          channel: (this.channelFilter || undefined) as 'ANGULAR' | 'TELEGRAM' | undefined,
          from: this.toIso(this.from), to: this.toIso(this.to), page: this.page, size: this.pageSize })
      : this.service.mine(this.page, this.pageSize);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => { this.requests = result.content; this.page = result.page; this.totalPages = result.totalPages;
        this.loading = false; this.cdr.markForCheck(); },
      error: err => { this.error = apiErrorMessage(err, 'Impossible de charger les demandes de crédit.');
        this.loading = false; this.cdr.markForCheck(); }
    });
  }
  submit(): void {
    if (this.advisor || this.saving || this.amount === null || !Number.isFinite(this.amount) || this.amount <= 0
        || this.durationMonths === null || !Number.isInteger(this.durationMonths) || this.durationMonths < 1) {
      this.error = 'Saisissez un montant positif et une durée entière d’au moins un mois.'; return;
    }
    this.showConfirmation = false; this.saving = true; this.error = ''; this.success = '';
    this.service.create(this.amount, this.durationMonths).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: created => { this.saving = false; this.success = `Demande créée : ${created.reference}`;
        this.amount = null; this.durationMonths = null; this.load(); this.cdr.markForCheck(); },
      error: err => { this.saving = false; this.error = apiErrorMessage(err, 'Impossible de créer la demande.'); this.cdr.markForCheck(); }
    });
  }
  prepareConfirmation(): void {
    if (this.amount === null || !Number.isFinite(this.amount) || this.amount <= 0
        || this.durationMonths === null || !Number.isInteger(this.durationMonths) || this.durationMonths < 1) {
      this.error = 'Saisissez un montant positif et une durée entière d’au moins un mois.'; return;
    }
    this.error = ''; this.showConfirmation = true;
  }
  view(request: CreditRequest): void {
    this.selected = null; this.error = '';
    this.service.details(request.reference).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: item => { this.selected = item; this.cdr.markForCheck(); },
      error: err => { this.error = apiErrorMessage(err, 'Impossible de charger le détail de la demande.'); this.cdr.markForCheck(); }
    });
  }
  decide(action: 'accept' | 'refuse'): void {
    const current = this.selected;
    const reason = this.decisionReason.trim();
    if (!this.advisor || !current || current.status !== 'PENDING' || this.saving) return;
    if (action === 'refuse' && !reason) { this.error = 'Un motif est obligatoire pour refuser une demande.'; return; }
    this.saving = true; this.error = ''; this.success = '';
    const call = action === 'accept' ? this.service.accept(current.reference, reason || undefined)
      : this.service.refuse(current.reference, reason);
    call.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: updated => { this.selected = updated; this.decisionReason = ''; this.success = action === 'accept'
        ? 'Demande acceptée.' : 'Demande refusée.'; this.saving = false; this.load(); this.cdr.markForCheck(); },
      error: err => { this.error = apiErrorMessage(err, err?.status === 409
        ? 'Cette demande a déjà été traitée. Actualisez la liste.' : 'Impossible de traiter la demande.');
        this.saving = false; this.cdr.markForCheck(); }
    });
  }
  changePage(delta: number): void {
    if (this.loading || this.page + delta < 0 || this.page + delta >= this.totalPages) return;
    this.page += delta; this.load();
  }
  applyFilters(): void { this.page = 0; this.load(); }
  private toIso(date: string): string | undefined { return date ? new Date(`${date}T00:00:00Z`).toISOString() : undefined; }
}

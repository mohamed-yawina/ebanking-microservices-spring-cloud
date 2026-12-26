
import {
  Component,
  OnInit,
  ChangeDetectorRef,
  DestroyRef,
  inject
} from '@angular/core';

import { FormsModule } from '@angular/forms';
import { DecimalPipe, DatePipe } from '@angular/common';
import { forkJoin, map } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { CustomerService } from '../../services/customer';
import { BankAccountService } from '../../services/bank-account';
import { PersonalBankingService } from '../../services/personal-banking';
import { apiErrorMessage } from '../../services/api-error';
import { AuthService } from '../../auth/auth.service';

import { Customer } from '../../models/customer';

import {
  BankAccount,
  BankAccountDetails,
  BankAccountPayload,
  AccountType
} from '../../models/bank-account';

@Component({
  selector: 'app-accounts',
  standalone: true,
  imports: [FormsModule, DecimalPipe, DatePipe],
  templateUrl: './accounts.html',
  styleUrls: ['./accounts.css', './accounts-deposit.css']
})
export class Accounts implements OnInit {

  private accountService = inject(BankAccountService);
  private customerService = inject(CustomerService);
  private cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly personalBanking = inject(PersonalBankingService);
  readonly auth = inject(AuthService);
  private loadedSubject?: string;
  private loadedAsAdvisor = false;
  get dataMatchesSession(): boolean {
    return this.auth.isAuthenticated() && !!this.loadedSubject && this.loadedSubject === this.auth.getSubject()
      && this.loadedAsAdvisor === this.canManage;
  }
  get canManage(): boolean { return this.auth.getRoles().includes('ADVISOR'); }

  accounts: BankAccount[] = [];
  customers: Customer[] = [];

  loading = false;
  saving = false;
  detailsLoading = false;

  error = '';
  success = '';
  searchTerm = '';
  typeFilter = 'ALL';

  showForm = false;
  editing = false;
  editingAccountId = '';

  selectedAccount: BankAccountDetails | null = null;
  get visibleSelectedAccount() { return this.dataMatchesSession ? this.selectedAccount : null; }

  formAccount: BankAccountPayload = {
    balance: 0,
    type: 'CURRENT_ACCOUNT',
    customerId: 0
  };

  depositAccount: BankAccount | null = null;
  depositAmount: number | null = null;
  depositConfirmed = false;
  depositSaving = false;
  depositError = '';
  private depositSubject?: string;
  private pendingDeposit?: {
    operationId: string;
    direction: 'CREDIT';
    amount: number;
  };

  get depositLocked(): boolean { return !!this.pendingDeposit; }

  get canDeposit(): boolean {
    return this.dataMatchesSession
      && !this.canManage
      && this.auth.getRoles().includes('CLIENT');
  }

  get depositSessionValid(): boolean {
    return this.canDeposit
      && !!this.depositSubject
      && this.depositSubject === this.auth.getSubject();
  }

  get visibleDepositAccount(): BankAccount | null {
    return this.depositSessionValid ? this.depositAccount : null;
  }

  get validDepositAmount(): boolean {
    const amount = this.depositAmount;
    return typeof amount === 'number'
      && Number.isFinite(amount)
      && amount > 0
      && Number.isSafeInteger(Math.round(amount * 100))
      && Math.abs(amount * 100 - Math.round(amount * 100)) < 0.000001;
  }

  openDeposit(account: BankAccount): void {
    if (!this.canDeposit || this.loading || this.saving
        || this.detailsLoading || this.depositSaving
        || this.pendingDeposit) return;

    const owned = this.accounts.find(a =>
      a.id === account.id && a.customerId === this.customers[0]?.id
    );

    if (!owned) return;

    this.depositAccount = owned;
    this.depositSubject = this.auth.getSubject();
    this.depositAmount = null;
    this.depositConfirmed = false;
    this.depositError = '';
    this.error = '';
    this.success = '';
    this.selectedAccount = null;
    this.cdr.markForCheck();
  }

  cancelDeposit(): void {
    if (this.depositSaving || this.pendingDeposit) return;
    this.depositAccount = null;
    this.depositAmount = null;
    this.depositConfirmed = false;
    this.depositSubject = undefined;
    this.depositError = '';
  }

  submitDeposit(): void {
    if (!this.depositSessionValid || !this.depositAccount
        || !this.validDepositAmount || !this.depositConfirmed
        || this.depositSaving || this.loading || this.detailsLoading) return;

    const accountId = this.depositAccount.id;
    const subject = this.depositSubject;
    const amount = Number(this.depositAmount);

    if (!this.accounts.some(a =>
      a.id === accountId && a.customerId === this.customers[0]?.id
    )) return;

    if (!this.pendingDeposit) {
      this.pendingDeposit = {
        operationId: crypto.randomUUID(),
        direction: 'CREDIT',
        amount
      };
    }

    const request = this.pendingDeposit;

    if (request.amount !== amount) return;

    this.depositSaving = true;
    this.depositError = '';
    this.cdr.markForCheck();

    this.accountService.deposit(accountId, request)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: result => {
          this.depositSaving = false;

          if (this.auth.getSubject() !== subject
              || !this.depositSessionValid) {
            this.pendingDeposit = undefined;
            this.cancelDeposit();
            this.cdr.markForCheck();
            return;
          }

          if (result.operationId !== request.operationId
              || result.direction !== 'CREDIT'
              || result.amount !== request.amount) {
            this.depositError = 'Resultat inattendu. Reessayez avec la meme reference.';
            this.cdr.markForCheck();
            return;
          }

          this.pendingDeposit = undefined;
          this.cancelDeposit();
          this.success = 'Depot effectue avec succes.';
          this.loadAccounts();
          this.cdr.markForCheck();
        },
        error: err => {
          this.depositSaving = false;

          if (this.auth.getSubject() !== subject
              || !this.depositSessionValid) {
            this.pendingDeposit = undefined;
            this.cancelDeposit();
            this.cdr.markForCheck();
            return;
          }



          this.depositError = apiErrorMessage(
            err, 'Depot non confirme. Reessayez avec la meme reference.'
          );
          this.cdr.markForCheck();
        }
      });
  }

  ngOnInit(): void {
    this.loadAccounts();
  }

  get totalAccounts(): number {
    return this.accounts.length;
  }

  get currentAccounts(): number {
    return this.accounts.filter(
      a => a.type === 'CURRENT_ACCOUNT'
    ).length;
  }

  get savingAccounts(): number {
    return this.accounts.filter(
      a => a.type === 'SAVING_ACCOUNT'
    ).length;
  }

  get totalBalance(): number {
    return this.accounts.reduce(
      (sum, account) => sum + account.balance,
      0
    );
  }

  get filteredAccounts(): BankAccount[] {
    if (!this.dataMatchesSession) return [];
    const term = this.searchTerm.toLowerCase().trim();

    return this.accounts.filter(account => {
      const customer = this.customers.find(
        c => c.id === account.customerId
      );

      const matchesSearch =
        account.id.toLowerCase().includes(term) ||
        account.customerId.toString().includes(term) ||
        (customer?.name.toLowerCase().includes(term) ?? false);

      const matchesType =
        this.typeFilter === 'ALL' ||
        account.type === this.typeFilter;

      return matchesSearch && matchesType;
    });
  }

  getCustomerName(customerId: number): string {
    return this.customers.find(
      c => c.id === customerId
    )?.name ?? `Client #${customerId}`;
  }

  loadAccounts(): void {
    if (this.loading || this.detailsLoading || this.depositSaving) return;
    this.accounts = [];
    this.customers = [];
    this.selectedAccount = null;
    this.loading = true;
    this.error = '';
    this.cdr.markForCheck();

    if (!this.auth.isAuthenticated()) {
      this.error = 'Session indisponible. Veuillez vous reconnecter.';
      this.loading = false;
      return;
    }
    const subject = this.auth.getSubject();
    const advisor = this.canManage;
    const overview = advisor ? forkJoin({
      accounts: this.accountService.getAccounts(), customers: this.customerService.getCustomers()
    }) : this.personalBanking.getOverview().pipe(map(({ profile, accounts }) => ({ customers: [profile], accounts })));
    overview.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ accounts, customers }) => {
        this.loadedSubject = subject;
        this.loadedAsAdvisor = advisor;
        this.accounts = accounts;
        this.customers = customers;
        this.loading = false;
        this.cdr.detectChanges();
      },
      error: err => {
        this.error = apiErrorMessage(err, 'Impossible de charger les comptes.');
        this.loading = false;
        this.cdr.detectChanges();
      }
    });
  }

  openAddForm(): void {
    if (!this.canManage || this.loading || this.saving || this.detailsLoading) return;
    this.editing = false;
    this.editingAccountId = '';
    this.showForm = true;
    this.selectedAccount = null;
    this.error = '';
    this.success = '';

    this.formAccount = {
      balance: 0,
      type: 'CURRENT_ACCOUNT',
      customerId: this.customers[0]?.id ?? 0
    };
  }

  openEditForm(account: BankAccount): void {
    if (!this.canManage || this.loading || this.saving || this.detailsLoading) return;
    this.editing = true;
    this.editingAccountId = account.id;
    this.showForm = true;
    this.selectedAccount = null;
    this.error = '';
    this.success = '';

    this.formAccount = {
      balance: account.balance,
      type: account.type,
      customerId: account.customerId
    };
  }

  cancelForm(): void {
    this.showForm = false;
  }

  saveAccount(): void {
    if (!this.canManage || this.saving || this.loading || this.detailsLoading) return;
    if (
      !Number.isFinite(this.formAccount.balance) ||
      this.formAccount.balance < 0 ||
      !this.customers.some(
        c => c.id === Number(this.formAccount.customerId)
      )
    ) {
      this.error =
        'Veuillez saisir un solde valide et sélectionner un client.';
      return;
    }

    this.saving = true;
    this.error = '';
    this.success = '';
    this.cdr.markForCheck();

    const payload: BankAccountPayload = {
      balance: Number(this.formAccount.balance),
      type: this.formAccount.type,
      customerId: Number(this.formAccount.customerId)
    };

    const request = this.editing
      ? this.accountService.updateAccount(
          this.editingAccountId, payload
        )
      : this.accountService.addAccount(payload);

    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.saving = false;
        this.showForm = false;

        this.success = this.editing
          ? 'Compte modifié avec succès.'
          : 'Compte créé avec succès.';

        this.cdr.detectChanges();
        this.loadAccounts();
      },
      error: err => {
        this.error = apiErrorMessage(err, "Impossible d'enregistrer le compte.");
        this.saving = false;
        this.cdr.detectChanges();
      }
    });
  }

  viewDetails(account: BankAccount): void {
    if (!this.dataMatchesSession || this.loading || this.detailsLoading || this.saving || this.depositSaving) return;
    const owner = this.customers[0]?.id;
    if (!this.canManage && (owner !== account.customerId
        || !this.accounts.some(owned => owned.id === account.id && owned.customerId === owner))) {
      this.error = 'Accès refusé.';
      return;
    }
    this.selectedAccount = null;
    this.detailsLoading = true;
    this.error = '';
    this.cdr.markForCheck();

    this.accountService.getAccountDetails(account.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: data => {
        if (this.canManage || (data.id === account.id && data.customerId === owner && (!data.customer || data.customer.id === owner))) {
          this.selectedAccount = data;
        } else {
          this.error = 'Accès refusé.';
        }
        this.detailsLoading = false;
        this.cdr.detectChanges();
      },
      error: err => {
        this.error = apiErrorMessage(err, 'Impossible de charger les détails du compte.');
        this.detailsLoading = false;
        this.cdr.detectChanges();
      }
    });
  }

  closeDetails(): void {
    this.selectedAccount = null;
  }

  deleteAccount(account: BankAccount): void {
    if (!this.canManage || this.saving || this.loading || this.detailsLoading) return;
    if (!confirm(`Supprimer le compte ${account.id} ?`)) {
      return;
    }

    this.error = '';
    this.success = '';
    this.saving = true;

    this.accountService.deleteAccount(account.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.saving = false;
        this.success = 'Compte supprimé avec succès.';
        this.selectedAccount = null;
        this.cdr.detectChanges();
        this.loadAccounts();
      },
      error: err => {
        this.saving = false;
        this.error = apiErrorMessage(err, 'Impossible de supprimer le compte.');
        this.cdr.detectChanges();
      }
    });
  }
}


import {
  Component,
  OnInit,
  ChangeDetectorRef,
  DestroyRef,
  inject
} from '@angular/core';

import { CommonModule } from '@angular/common';
import { forkJoin, map } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';

import { CustomerService } from '../../services/customer';
import { BankAccountService } from '../../services/bank-account';
import { AuthService } from '../../auth/auth.service';
import { PersonalBankingService } from '../../services/personal-banking';
import { apiErrorMessage } from '../../services/api-error';
import { Customer } from '../../models/customer';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css'
})
export class Dashboard implements OnInit {

  private customerService = inject(CustomerService);
  private accountService = inject(BankAccountService);
  private cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly personalBanking = inject(PersonalBankingService);
  readonly auth = inject(AuthService);
  private loadedSubject?: string;
  private loadedAsAdvisor = false;
  get dataMatchesSession(): boolean {
    return this.auth.isAuthenticated() && !!this.loadedSubject && this.loadedSubject === this.auth.getSubject()
      && this.loadedAsAdvisor === this.advisor;
  }
  get advisor(): boolean { return this.auth.getRoles().includes('ADVISOR'); }
  profile: Customer | null = null;

  // Statistiques
  totalCustomers: number = 0;
  totalAccounts: number = 0;
  totalBalance: number = 0;

  currentAccounts: number = 0;
  savingAccounts: number = 0;

  // États de l'interface
  loading: boolean = true;
  error: string = '';

  ngOnInit(): void {
    this.loadDashboard();
  }

  loadDashboard(): void {

    this.loading = true;
    this.error = '';
    this.profile = null;
    this.totalCustomers = this.totalAccounts = this.totalBalance = this.currentAccounts = this.savingAccounts = 0;

    if (!this.auth.isAuthenticated()) {
      this.loading = false;
      this.error = 'Session indisponible. Veuillez vous reconnecter.';
      return;
    }
    const subject = this.auth.getSubject();
    const advisor = this.advisor;
    const overview = advisor ? forkJoin({
      customers: this.customerService.getCustomers(),
      accounts: this.accountService.getAccounts()
    }) : this.personalBanking.getOverview().pipe(map(({ profile, accounts }) => ({ customers: [profile], accounts })));
    overview.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({

      next: ({ customers, accounts }) => {
        this.loadedSubject = subject;
        this.loadedAsAdvisor = advisor;

        this.profile = this.advisor ? null : customers[0] ?? null;
        // Nombre total de clients
        this.totalCustomers = customers.length;

        // Nombre total de comptes
        this.totalAccounts = accounts.length;

        // Solde total de tous les comptes
        this.totalBalance = accounts.reduce(
          (total, account) => total + account.balance,
          0
        );

        // Nombre de comptes courants
        this.currentAccounts = accounts.filter(
          account => account.type === 'CURRENT_ACCOUNT'
        ).length;

        // Nombre de comptes épargne
        this.savingAccounts = accounts.filter(
          account => account.type === 'SAVING_ACCOUNT'
        ).length;

        // Fin du chargement
        this.loading = false;
        this.error = '';

        // Correction du problème d'affichage Angular
        this.cdr.detectChanges();
      },

      error: (err) => {

        this.error = apiErrorMessage(err, 'Impossible de charger les données du Dashboard.');

        this.loading = false;

        // Actualiser l'interface même en cas d'erreur
        this.cdr.detectChanges();
      }
    });
  }

  // Bouton pour actualiser les statistiques
  refreshDashboard(): void {
    this.loadDashboard();
  }
}

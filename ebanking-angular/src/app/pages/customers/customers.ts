
import {
  Component,
  OnInit,
  ChangeDetectorRef,
  DestroyRef,
  inject
} from '@angular/core';

import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { CustomerService } from '../../services/customer';
import { Customer } from '../../models/customer';
import { AuthService } from '../../auth/auth.service';
import { apiErrorMessage } from '../../services/api-error';

@Component({
  selector: 'app-customers',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './customers.html',
  styleUrl: './customers.css'
})
export class Customers implements OnInit {

  private customerService = inject(CustomerService);
  private cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly auth = inject(AuthService);
  get canManage(): boolean { return this.auth.getRoles().includes('ADVISOR'); }

  // Liste des clients
  customers: Customer[] = [];

  // Recherche
  searchTerm = '';

  // États
  loading = false;
  saving = false;
  error = '';
  success = '';

  // Formulaire
  showForm = false;
  editing = false;

  formCustomer: Customer = {
    id: 0,
    name: '',
    email: ''
  };

  // Initialisation
  initials(name: string): string {
    return (name || '')
      .trim()
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map(part => part.charAt(0).toUpperCase())
      .join('') || 'CL';
  }

  ngOnInit(): void {
    this.loadCustomers();
  }

  // Filtrer les clients
  get filteredCustomers(): Customer[] {
    const term = this.searchTerm.toLowerCase().trim();

    return this.customers.filter(customer =>
      customer.name.toLowerCase().includes(term) ||
      customer.email.toLowerCase().includes(term) ||
      customer.id.toString().includes(term)
    );
  }

  // Charger tous les clients
  loadCustomers(): void {
    if (!this.canManage || this.loading) return;
    this.customers = [];

    this.loading = true;
    this.error = '';
    this.cdr.markForCheck();

    this.customerService.getCustomers().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (data) => {
        this.customers = data;
        this.loading = false;

        this.cdr.detectChanges();
      },
      error: (err) => {
        this.error = apiErrorMessage(err, 'Impossible de charger les clients.');
        this.loading = false;

        this.cdr.detectChanges();
      }
    });
  }

  // Ouvrir formulaire d'ajout
  openAddForm(): void {
    if (!this.canManage || this.loading || this.saving) return;
    this.editing = false;
    this.showForm = true;

    this.error = '';
    this.success = '';

    this.formCustomer = {
      id: 0,
      name: '',
      email: ''
    };
  }

  // Ouvrir formulaire de modification
  openEditForm(customer: Customer): void {
    if (!this.canManage || this.loading || this.saving) return;
    this.editing = true;
    this.showForm = true;

    this.error = '';
    this.success = '';

    this.formCustomer = { ...customer };
  }

  // Annuler le formulaire
  cancelForm(): void {
    this.showForm = false;
  }

  // Ajouter ou modifier un client
  saveCustomer(): void {
    if (!this.canManage || this.loading || this.saving) return;

    if (
      !this.formCustomer.name.trim() ||
      !this.formCustomer.email.trim()
    ) {
      this.error = 'Veuillez remplir tous les champs.';
      return;
    }

    this.saving = true;
    this.error = '';
    this.success = '';

    this.cdr.markForCheck();

    const request = this.editing
      ? this.customerService.updateCustomer(this.formCustomer)
      : this.customerService.addCustomer({
          name: this.formCustomer.name,
          email: this.formCustomer.email
        });

    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.saving = false;
        this.showForm = false;

        this.success = this.editing
          ? 'Client modifié avec succès.'
          : 'Client ajouté avec succès.';

        this.cdr.detectChanges();

        // Actualiser la liste
        this.loadCustomers();
      },
      error: (err) => {
        this.error = apiErrorMessage(err, "Erreur lors de l'enregistrement du client.");

        this.saving = false;

        this.cdr.detectChanges();
      }
    });
  }

  // Supprimer un client
  deleteCustomer(customer: Customer): void {
    if (!this.canManage || this.loading || this.saving) return;

    const confirmed = confirm(
      `Voulez-vous vraiment supprimer ${customer.name} ?`
    );

    if (!confirmed) {
      return;
    }

    this.error = '';
    this.success = '';
    this.saving = true;

    this.customerService.deleteCustomer(customer.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.saving = false;
        this.success = 'Client supprimé avec succès.';

        this.cdr.detectChanges();

        // Actualiser la liste
        this.loadCustomers();
      },
      error: (err) => {
        this.saving = false;
        this.error = apiErrorMessage(err, 'Impossible de supprimer ce client.');

        this.cdr.detectChanges();
      }
    });
  }
}

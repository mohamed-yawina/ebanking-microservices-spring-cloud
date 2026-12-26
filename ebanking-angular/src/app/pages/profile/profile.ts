import { RouterLink } from '@angular/router';
import { ChangeDetectorRef, Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../auth/auth.service';
import { Customer } from '../../models/customer';
import { PersonalBankingService } from '../../services/personal-banking';
import { apiErrorMessage } from '../../services/api-error';

@Component({
  selector: 'app-profile',
  templateUrl: './profile.html',
  imports: [RouterLink],
  styleUrl: './profile.css'
})
export class Profile implements OnInit {
  private readonly personalBanking = inject(PersonalBankingService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly cdr = inject(ChangeDetectorRef);
  readonly auth = inject(AuthService);
  profile: Customer | null = null;
  private loadedSubject?: string;
  get visibleProfile() { return this.auth.isAuthenticated() && this.auth.getRoles().includes('CLIENT') && this.loadedSubject && this.loadedSubject === this.auth.getSubject() ? this.profile : null; }
  loading = false;
  error = '';

  initials(name: string): string {
    return name.trim()
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map(part => part.charAt(0).toUpperCase())
      .join('') || 'CL';
  }

  ngOnInit(): void { this.loadProfile(); }

  loadProfile(): void {
    this.profile = null;
    this.error = '';
    if (!this.auth.getRoles().includes('CLIENT')) {
      this.error = 'Accès refusé.';
      return;
    }
    this.loading = true;
    const subject = this.auth.getSubject();
    this.personalBanking.getProfile().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: profile => {
        this.loadedSubject = subject;
        this.profile = profile;
        this.loading = false;
        this.cdr.markForCheck();
      },
      error: error => {
        this.error = apiErrorMessage(error, 'Impossible de charger votre profil.');
        this.loading = false;
        this.cdr.markForCheck();
      }
    });
  }
}

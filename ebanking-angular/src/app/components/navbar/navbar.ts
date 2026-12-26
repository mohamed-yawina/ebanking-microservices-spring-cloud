import { Component, inject } from '@angular/core';
import { AuthService } from '../../auth/auth.service';

@Component({
  imports: [],
  selector: 'app-navbar',
  styleUrl: './navbar.css',
  templateUrl: './navbar.html',
})
export class Navbar {
  readonly auth = inject(AuthService);

  get initials(): string {
    if (!this.auth.isAuthenticated()) return '';

    return (this.auth.getDisplayName() || '')
      .trim()
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map(part => part.charAt(0).toUpperCase())
      .join('') || 'U';
  }

  get spaceLabel(): string {
    if (!this.auth.isAuthenticated()) {
      return 'Bienvenue';
    }

    const roles = this.auth.getRoles();

    if (roles.includes('ADVISOR')) return 'Espace conseiller';
    if (roles.includes('CLIENT')) return 'Espace client';

    return 'Espace utilisateur';
  }
}
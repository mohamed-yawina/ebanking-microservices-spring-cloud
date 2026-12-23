import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

@Component({
  selector: 'app-access',
  imports: [RouterLink],
  template: `
    <section class="access-panel">
      @if (forbidden) {
        <h2>403 — Accès refusé</h2>
        <p>Vous ne disposez pas des autorisations nécessaires pour accéder à cette page.</p>
        <a routerLink="/">Retour à l’accueil</a>
      } @else {
        <h2>Connexion requise</h2>
        <p>Connectez-vous pour accéder à votre espace bancaire.</p>
      }
    </section>
  `,
  styles: [`
    .access-panel {
      margin: 25px;
      padding: 25px;
      background: white;
      border: 1px solid #e2e8f0;
      border-radius: 8px;
      color: #0f172a;
    }
    h2 { margin-top: 0; }
    p { color: #64748b; }
    a { color: #2563eb; font-weight: 600; }
  `]
})
export class AccessPage {
  readonly forbidden = inject(ActivatedRoute).snapshot.data['forbidden'] === true;
}

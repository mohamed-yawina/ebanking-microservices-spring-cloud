import { RevealDirective } from './reveal.directive';
import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../auth/auth.service';

@Component({
  selector: 'app-access',
  standalone: true,
  imports: [RouterLink, RevealDirective],
  templateUrl: './access.html',
  styleUrls: [
    './access.css',
    './access-sections.css',
    './access-premium.css',
    './access-technology.css',
    './access-animations.css',
    './access-responsive.css'
  ]
})
export class AccessPage {
  readonly auth = inject(AuthService);
  readonly forbidden =
    inject(ActivatedRoute).snapshot.data['forbidden'] === true;



  motionPaused = false;

  get busy(): boolean {
    return [
      'initializing',
      'uninitialized',
      'authenticating',
      'refreshing',
      'signing-out'
    ].includes(this.auth.status());
  }

  login(): void {
    if (!this.busy && !this.auth.isAuthenticated()) {
      this.auth.login();
    }
  }
}
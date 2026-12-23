
import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../auth/auth.service';

@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.css'
})
export class Sidebar {
  readonly auth = inject(AuthService);
  get advisor(): boolean { return this.auth.getRoles().includes('ADVISOR'); }
  get client(): boolean { return this.auth.getRoles().includes('CLIENT'); }
}

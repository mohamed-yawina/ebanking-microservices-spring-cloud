
import { Routes } from '@angular/router';

import { AccessPage } from './pages/access/access';
import { landingGuard, rolesGuard } from './auth/roles.guard';

export const routes: Routes = [
  { path: '', component: AccessPage, canActivate: [landingGuard], pathMatch: 'full' },

  { path: 'dashboard', loadComponent: () => import('./pages/dashboard/dashboard').then(m => m.Dashboard), canActivate: [rolesGuard], data: { roles: ['CLIENT', 'ADVISOR'] } },
  { path: 'profile', loadComponent: () => import('./pages/profile/profile').then(m => m.Profile), canActivate: [rolesGuard], data: { roles: ['CLIENT'] } },
  { path: 'customers', loadComponent: () => import('./pages/customers/customers').then(m => m.Customers), canActivate: [rolesGuard], data: { roles: ['ADVISOR'] } },
  { path: 'accounts', loadComponent: () => import('./pages/accounts/accounts').then(m => m.Accounts), canActivate: [rolesGuard], data: { roles: ['CLIENT', 'ADVISOR'] } },
  { path: 'chatbot', loadComponent: () => import('./pages/chatbot/chatbot').then(m => m.Chatbot), canActivate: [rolesGuard], data: { roles: ['CLIENT', 'ADVISOR'] } },
  { path: 'credits', loadComponent: () => import('./pages/credits/credits').then(m => m.Credits), canActivate: [rolesGuard], data: { roles: ['CLIENT', 'ADVISOR'] } },
  { path: 'analytics', loadComponent: () => import('./pages/analytics/analytics').then(m => m.Analytics), canActivate: [rolesGuard], data: { roles: ['ADVISOR'] } },

  { path: 'credit-statistics', loadComponent: () => import('./pages/credit-statistics/credit-statistics').then(m => m.CreditStatisticsPage), canActivate: [rolesGuard], data: { roles: ['ADVISOR'] } },
  { path: 'statements', loadComponent: () => import('./pages/statements/statements').then(m => m.Statements), canActivate: [rolesGuard], data: { roles: ['CLIENT'] } },

  { path: 'statements/:id', loadComponent: () => import('./pages/statement-details/statement-details').then(m => m.StatementDetails), canActivate: [rolesGuard], data: { roles: ['CLIENT'] } },

  { path: '403', component: AccessPage, data: { forbidden: true } },

  { path: '**', redirectTo: '403' }
];

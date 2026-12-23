import { HttpErrorResponse } from '@angular/common/http';

export function apiErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof HttpErrorResponse) {
    switch (error.status) {
      case 401: return 'Session expirée ou non authentifiée. Veuillez vous reconnecter.';
      case 403: return 'Accès refusé. Vous ne disposez pas des autorisations nécessaires.';
      case 503: return 'Service temporairement indisponible. Veuillez réessayer.';
    }
  }
  return fallback;
}

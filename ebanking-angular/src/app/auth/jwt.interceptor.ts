import { DOCUMENT, inject } from '@angular/core';
import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { catchError, defer, from, map, of, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

const GATEWAY_ORIGIN = 'http://localhost:8080';
const API_PATH = /^\/(?:customers(?:\/(?:me|\d+))?|accounts(?:\/(?:customer\/\d+|[A-Za-z0-9_-]+(?:\/(?:details|operations))?))?|credits(?:\/(?:me(?:\/telegram)?|[A-Za-z0-9_-]+(?:\/(?:accept|refuse))?)?)?|analytics\/accounts\/[A-Za-z0-9_-]+|statements\/(?:me|generate|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}(?:\/pdf)?)|chat)$/;

function gatewayPath(rawUrl: string, document: Document): string | undefined {
  try {
    const url = new URL(rawUrl, document.baseURI);
    if (url.username || url.password || !['http:', 'https:'].includes(url.protocol)) return undefined;

    // The Angular dev proxy and Nginx both forward this same-origin API prefix to Gateway.
    const path = url.origin === document.location.origin && url.pathname.startsWith('/api/')
      ? url.pathname.slice('/api'.length)
      : url.origin === GATEWAY_ORIGIN ? url.pathname : undefined;
    return path && API_PATH.test(path) ? path : undefined;
  } catch {
    return undefined;
  }
}

function tokenAfterRefresh(auth: AuthService, force = false) {
  return defer(() => from(force ? auth.refreshToken(-1) : auth.refreshToken())).pipe(
    map(valid => valid ? auth.getAccessToken() : undefined),
    catchError(() => of(undefined))
  );
}

function withBearer(request: HttpRequest<unknown>, token: string) {
  // Angular 22 uses Fetch; disallow redirects for authenticated requests.
  return request.clone({ setHeaders: { Authorization: `Bearer ${token}` }, redirect: 'error' });
}

export const jwtInterceptor: HttpInterceptorFn = (request, next) => {
  const path = gatewayPath(request.url, inject(DOCUMENT));
  if (!path) {
    // Prevent an accidentally supplied bearer credential from escaping the API allowlist.
    const containsBearer = request.headers.getAll('Authorization')?.some(value => /^\s*Bearer(?:\s|$)/i.test(value));
    return next(containsBearer ? request.clone({ headers: request.headers.delete('Authorization') }) : request);
  }

  const auth = inject(AuthService);
  const cleanRequest = request.clone({ headers: request.headers.delete('Authorization') });
  if (auth.status() !== 'authenticated' && auth.status() !== 'refreshing') {
    return next(cleanRequest);
  }

  const originalSubject = auth.getSessionSubject();
  return tokenAfterRefresh(auth).pipe(switchMap(token => {
    const subject = auth.getSubject();
    if (!token || !subject || subject !== originalSubject) {
      return throwError(() => new HttpErrorResponse({ status: 401, statusText: 'Authentication required' }));
    }

    return next(withBearer(cleanRequest, token)).pipe(catchError(error => {
      // Do not replay writes or Chatbot requests. A forbidden resource is not an expired session.
      if (!(error instanceof HttpErrorResponse) || error.status !== 401
          || !['GET', 'HEAD'].includes(request.method) || path === '/chat') {
        return throwError(() => error);
      }
      const currentSubject = auth.getSubject();
      if (currentSubject && currentSubject !== subject) return throwError(() => error);
      const currentToken = auth.getAccessToken();
      // Another request may already have renewed the token. Retry at most once with a different token.
      const renewed = currentToken && currentToken !== token ? of(currentToken) : tokenAfterRefresh(auth, true);
      return renewed.pipe(switchMap(newToken => newToken && newToken !== token && auth.getSubject() === subject
        ? next(withBearer(cleanRequest, newToken))
        : throwError(() => error)));
    }));
  }));
};

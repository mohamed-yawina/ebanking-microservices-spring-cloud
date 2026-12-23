import { InjectionToken } from '@angular/core';
import Keycloak, { type KeycloakInitOptions, type KeycloakServerConfig } from 'keycloak-js';

export const KEYCLOAK_CONFIG: KeycloakServerConfig = {
  url: 'http://localhost:8180',
  realm: 'ebanking-realm',
  clientId: 'ebanking-angular'
};

export const API_AUDIENCE = 'ebanking-api';
export const KEYCLOAK_ISSUER = `${KEYCLOAK_CONFIG.url}/realms/${KEYCLOAK_CONFIG.realm}`;

export const KEYCLOAK_INIT_OPTIONS: KeycloakInitOptions = {
  flow: 'standard',
  pkceMethod: 'S256',
  responseMode: 'fragment',
  onLoad: 'check-sso',
  checkLoginIframe: false
};

export const KEYCLOAK_INSTANCE = new InjectionToken<Keycloak>('Keycloak adapter', {
  providedIn: 'root',
  factory: () => new Keycloak(KEYCLOAK_CONFIG)
});

# Phase 4.7 — Sécurité E-Bank et OpenFeign

E-Bank est un Resource Server JWT Servlet stateless. Il applique les paramètres centralisés `issuer-uri`, `jwk-set-uri`, `audiences=ebanking-api` et `jws-algorithms=RS256`. Les validateurs natifs vérifient la signature, l'issuer, l'audience et les dates avec la tolérance Spring Security de 60 secondes. Les validateurs additionnels exigent `exp` et un `sub` non vide. Les rôles métier proviennent de `realm_access.roles`.

| Endpoint | CLIENT | ADVISOR |
|---|---|---|
| GET `/accounts` | 403 | 200 |
| GET `/accounts/{id}` | 200 si propriétaire, sinon 403 | 200 ou 404 |
| GET `/accounts/{id}/details` | 200 si propriétaire, sinon 403 | 200 ou 404 si compte absent |
| GET `/accounts/customer/{customerId}` | 200 si propriétaire, sinon 403 | 200 |
| POST `/accounts` | 403 | 201 |
| PUT `/accounts/{id}` | 403 | 200 ou 404 |
| DELETE `/accounts/{id}` | 403 | 204 ou 404 |
| GET `/actuator/health` | Public | Public |

Pour un CLIENT, `CustomerRestClient.getCurrentCustomer` appelle `/customers/me` avec son JWT. E-Bank utilise l'ID métier obtenu et les requêtes JPA filtrées par `customerId`. Lors de la consultation des détails, le profil reçu est réutilisé. Un compte absent et un compte d'un autre client produisent le même 403. Les identités Keycloak restent associées dans Customer Service. Voir [la procédure de rattachement](CUSTOMER_SECURITY.md).

## Propagation et résilience

L'intercepteur Feign est importé exclusivement par `CustomerRestClient`. Il récupère le JWT du `SecurityContext` authentifié et remplace toute valeur du header Authorization. Un appel sans JWT utilisateur authentifié échoue avant toute requête distante. La journalisation Feign est désactivée et les redirections sont bloquées. Les tâches de démarrage initialisent les comptes directement dans H2 sans appel à Customer. Toute future tâche autonome devra disposer d'une stratégie d'authentification et d'autorisation dédiée.

Le circuit breaker `customerService` protège uniquement les consultations Customer. Les refus 401/403 sont propagés et ne déclenchent pas l'ouverture du circuit. Une panne réseau, un HTTP 5xx ou un circuit ouvert retourne 503 sans données bancaires. Une réponse Customer incohérente ou inattendue retourne 502. Les détails de compte nécessitent une réponse Customer valide. Les opérations ADVISOR n'ayant pas besoin de Customer restent locales.

Le healthcheck Docker existant utilise `/actuator/health`. L'endpoint est public et affiche uniquement le statut général. Le statut peut passer à DOWN lorsque le circuit breaker s'ouvre. Les autres endpoints Actuator, Swagger et H2 sont interdits par la sécurité HTTP.

## Vérification

```powershell
mvn.cmd -f ebank-service/pom.xml '-Dtest=EbankAuthorizationTest,EbankJwtValidationTest,KeycloakRoleConverterTest' test
```

Les tests utilisent H2, des JWT synthétiques ou signés avec des clés RSA de test et deux destinations HTTP locales pour contrôler la portée de l'intercepteur. Le déploiement Docker et les comptes Keycloak réels seront validés séparément.

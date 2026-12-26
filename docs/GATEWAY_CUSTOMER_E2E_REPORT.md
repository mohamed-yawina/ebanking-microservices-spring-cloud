# Tests de sécurité réels Gateway et Customer

---

## Mission 4.9.6 — Campagne Gateway/Customer

Exécution UTC : 2026-12-22T16:09:48.703Z

**RÉUSSIE — PASS 164 · FAIL 0 · BLOCKED 0**

Les tests dépendant d’un token absent sont BLOCKED. Un échec de connexion ou de validation obligatoire est FAIL.

| Périmètre | Test | Résultat | Détail |
|---|---|---|---|
| Git | Branche feature/ebanking-v2 | PASS |  |
| Docker | Keycloak et sa base sains | PASS |  |
| Public | Discovery HTTP 200 | PASS |  |
| Public | Discovery issuer and local endpoints | PASS |  |
| Public | Authorization Code and PKCE S256 advertised | PASS |  |
| Public | JWKS HTTP 200 | PASS |  |
| Public | RSA signing key for RS256 | PASS |  |
| Public | Missing token HTTP 401 | PASS |  |
| Public | Invalid token HTTP 401 | PASS |  |
| Associations | Configuration Customer déployée disponible | PASS |  |
| Exécution | Marqueur fictif de la campagne | PASS | e2e496-e9bc9729-0047-4f3e-9a42-a844c8be539e |
| Gateway / anonyme | GET /actuator/health | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / anonyme | GET /customers | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /customers (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /customers/me | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /customers/me (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /customers/1 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /customers/1 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / anonyme | GET /customers/2 (identité falsifiée sans JWT) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Customer direct / anonyme | GET /actuator/health | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / anonyme | GET /customers | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Customer direct / anonyme | GET /customers (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Customer direct / anonyme | GET /customers/me | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Customer direct / anonyme | GET /customers/me (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Customer direct / anonyme | GET /customers/1 | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Customer direct / anonyme | GET /customers/1 (JWT invalide) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Customer direct / anonyme | GET /customers/2 (identité falsifiée sans JWT) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Gateway / CORS | OPTIONS /customers/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / CORS | OPTIONS /customers/1 (origine étrangère) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / CORS | OPTIONS /customers/1 (méthode interdite) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / CORS | OPTIONS /customers/me (écriture /me interdite) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / CORS | OPTIONS /mcp (route interne interdite) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| advisor1 | Capture OAuth et state | PASS | Location HTTP |
| advisor1 | Échange du code PKCE | PASS |  |
| advisor1 | Signature JWT RS256 via JWKS | PASS |  |
| advisor1 | Issuer exact | PASS |  |
| advisor1 | Audience ebanking-api | PASS |  |
| advisor1 | exp obligatoire, iat et durée 300 s | PASS |  |
| advisor1 | nbf facultatif et valide | PASS |  |
| advisor1 | sub non vide et compte attendu | PASS |  |
| advisor1 | Rôle realm attendu | PASS |  |
| advisor1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| advisor1 | UserInfo sub cohérent | PASS |  |
| Gateway / advisor1 | GET /customers | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /customers/me | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / advisor1 | GET /customers/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /customers/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /customers/3 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | GET /customers/1/extra | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / advisor1 | GET /actuator/info | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / advisor1 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / advisor1 | GET /chat/extra | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / advisor1 | GET /customers | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / advisor1 | GET /customers/me | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / advisor1 | GET /customers/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / advisor1 | GET /customers/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / advisor1 | GET /customers/3 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / advisor1 | GET /customers/1/extra | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / advisor1 | GET /actuator/info | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / advisor1 | GET /v3/api-docs | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / advisor1 | GET /h2-console | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / advisor1 | POST /customers (target-client1-0) | PASS | Attendu HTTP 201 ; observé HTTP 201 |
| Gateway / advisor1 | PUT /customers/<temp> (updated-target-client1-0) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | POST /customers (target-client2-0) | PASS | Attendu HTTP 201 ; observé HTTP 201 |
| Gateway / advisor1 | PUT /customers/<temp> (updated-target-client2-0) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / advisor1 | POST /customers (target-client1-1) | PASS | Attendu HTTP 201 ; observé HTTP 201 |
| Customer direct / advisor1 | PUT /customers/<temp> (updated-target-client1-1) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / advisor1 | POST /customers (target-client2-1) | PASS | Attendu HTTP 201 ; observé HTTP 201 |
| Customer direct / advisor1 | PUT /customers/<temp> (updated-target-client2-1) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| client1 | Capture OAuth et state | PASS | Location HTTP |
| client1 | Échange du code PKCE | PASS |  |
| client1 | Signature JWT RS256 via JWKS | PASS |  |
| client1 | Issuer exact | PASS |  |
| client1 | Audience ebanking-api | PASS |  |
| client1 | exp obligatoire, iat et durée 300 s | PASS |  |
| client1 | nbf facultatif et valide | PASS |  |
| client1 | sub non vide et compte attendu | PASS |  |
| client1 | Rôle realm attendu | PASS |  |
| client1 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client1 | UserInfo sub cohérent | PASS |  |
| Gateway / client1 | GET /customers | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /customers/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /customers/2 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /customers/3 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /customers/2 (identité et rôle falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | GET /customers/me (identité falsifiée) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client1 | GET /customers/9223372036854775807 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client1 | GET /customers | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client1 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / client1 | GET /customers/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / client1 | GET /customers/2 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client1 | GET /customers/3 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client1 | GET /customers/2 (identité et rôle falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client1 | GET /customers/me (identité falsifiée) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / client1 | GET /customers/9223372036854775807 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / CORS / client1 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / CORS / client1 | GET /customers/me (origine étrangère) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | POST /customers (création fictive interdite) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | PUT /customers/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client1 | DELETE /customers/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client1 | POST /customers (création fictive interdite) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client1 | PUT /customers/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client1 | DELETE /customers/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / advisor1 | POST /customers (keycloakSubject-injecte) | PASS | Attendu HTTP 201 ; observé HTTP 201 |
| Customer direct / advisor1 | PUT /customers/<temp> (keycloakSubject-modifie) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / client1 | GET /customers/me après injection | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / client1 | GET /customers/<temp> après injection | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| client2 | Capture OAuth et state | PASS | Location HTTP |
| client2 | Échange du code PKCE | PASS |  |
| client2 | Signature JWT RS256 via JWKS | PASS |  |
| client2 | Issuer exact | PASS |  |
| client2 | Audience ebanking-api | PASS |  |
| client2 | exp obligatoire, iat et durée 300 s | PASS |  |
| client2 | nbf facultatif et valide | PASS |  |
| client2 | sub non vide et compte attendu | PASS |  |
| client2 | Rôle realm attendu | PASS |  |
| client2 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client2 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client2 | UserInfo sub cohérent | PASS |  |
| Gateway / client2 | GET /customers | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /customers/1 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /customers/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /customers/3 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /customers/1 (identité et rôle falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | GET /customers/me (identité falsifiée) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / client2 | GET /customers/9223372036854775807 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client2 | GET /customers | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client2 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / client2 | GET /customers/1 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client2 | GET /customers/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / client2 | GET /customers/3 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client2 | GET /customers/1 (identité et rôle falsifiés) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client2 | GET /customers/me (identité falsifiée) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Customer direct / client2 | GET /customers/9223372036854775807 | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / CORS / client2 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / CORS / client2 | GET /customers/me (origine étrangère) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | POST /customers (création fictive interdite) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | PUT /customers/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gateway / client2 | DELETE /customers/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client2 | POST /customers (création fictive interdite) | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client2 | PUT /customers/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Customer direct / client2 | DELETE /customers/<temp> | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Nettoyage | GET /customers (inventaire temporaire) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Gateway / advisor1 | DELETE /customers/<temp> (nettoyage ADVISOR) | PASS | Attendu HTTP 204 ; observé HTTP 204 |
| Nettoyage | GET /customers/<temp> après suppression | PASS | Attendu HTTP 404 ; observé HTTP 404 |
| Gateway / advisor1 | DELETE /customers/<temp> (nettoyage ADVISOR) | PASS | Attendu HTTP 204 ; observé HTTP 204 |
| Nettoyage | GET /customers/<temp> après suppression | PASS | Attendu HTTP 404 ; observé HTTP 404 |
| Customer direct / advisor1 | DELETE /customers/<temp> (nettoyage ADVISOR) | PASS | Attendu HTTP 204 ; observé HTTP 204 |
| Nettoyage | GET /customers/<temp> après suppression | PASS | Attendu HTTP 404 ; observé HTTP 404 |
| Customer direct / advisor1 | DELETE /customers/<temp> (nettoyage ADVISOR) | PASS | Attendu HTTP 204 ; observé HTTP 204 |
| Nettoyage | GET /customers/<temp> après suppression | PASS | Attendu HTTP 404 ; observé HTTP 404 |
| Customer direct / advisor1 | DELETE /customers/<temp> (nettoyage ADVISOR) | PASS | Attendu HTTP 204 ; observé HTTP 204 |
| Nettoyage | GET /customers/<temp> après suppression | PASS | Attendu HTTP 404 ; observé HTTP 404 |
| Nettoyage | GET /customers (inventaire temporaire) | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Nettoyage | Absence de données temporaires restantes | PASS | Restantes : 0 |
| Nettoyage | Clients de démonstration 1, 2 et 3 préservés | PASS |  |
| Identités | Trois sub distincts | PASS |  |
| Associations | Deux CLIENT associés à des IDs distincts | PASS |  |
| Expiration | UserInfo avec token expiré HTTP 401 | PASS | HTTP 401 |
| Gateway / expiration | GET /customers/1 (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Customer direct / expiration | GET /customers/1 (JWT naturellement expiré) | PASS | Attendu HTTP 401 ; observé HTTP 401 |

Newman exécute uniquement les contrôles publics. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.

Reproduction depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300 -GatewayCustomer
```

Les écritures portent uniquement sur des clients fictifs identifiés par le marqueur unique de la campagne. Le nettoyage est exécuté avant l’attente d’expiration (60 secondes de tolérance Spring Security).

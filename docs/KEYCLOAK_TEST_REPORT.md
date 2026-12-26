# Phase 3.8 – Tests Keycloak

Exécution UTC : 2026-12-22T15:30:02.295Z

Realm : http://localhost:8180/realms/ebanking-realm

Client : ebanking-angular · audience : ebanking-api · Authorization Code + PKCE S256

**PASS 9 · FAIL 0 · SKIPPED 11**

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
| client1 | Authorization Code + PKCE S256 | SKIPPED | Connexion manuelle non terminée ou refusée |
| client1 | Signature JWT RS256 via JWKS | SKIPPED | Connexion manuelle non terminée ou refusée |
| client1 | JWT claims et UserInfo authentifié | SKIPPED | Connexion manuelle non terminée ou refusée |
| client2 | Authorization Code + PKCE S256 | SKIPPED | Connexion manuelle non terminée ou refusée |
| client2 | Signature JWT RS256 via JWKS | SKIPPED | Connexion manuelle non terminée ou refusée |
| client2 | JWT claims et UserInfo authentifié | SKIPPED | Connexion manuelle non terminée ou refusée |
| advisor1 | Authorization Code + PKCE S256 | SKIPPED | Connexion manuelle non terminée ou refusée |
| advisor1 | Signature JWT RS256 via JWKS | SKIPPED | Connexion manuelle non terminée ou refusée |
| advisor1 | JWT claims et UserInfo authentifié | SKIPPED | Connexion manuelle non terminée ou refusée |
| Identités | Trois sub distincts | SKIPPED | Trois tokens vérifiés requis |
| Expiration | UserInfo avec token expiré | SKIPPED | Aucun token vérifié |

Lorsqu’un access token est obtenu, la suite vérifie sa signature avec `node:crypto`, la clé publique RSA du JWKS et le `kid` du JWT. Les assertions Newman couvrent l’algorithme, l’issuer, l’audience, la durée de vie de 300 secondes, le nom d’utilisateur, le rôle realm, le subject et UserInfo (HTTP 200 et subject cohérent).

Les valeurs des tokens, des codes OAuth, des mots de passe et des sujets restent en mémoire. Le rapport contient uniquement les statuts et les noms des tests.

## Reproduction

Depuis la racine du dépôt (Chrome installé) :

```powershell
npm.cmd ci --prefix tests
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1
```

Saisir les mots de passe directement dans les fenêtres de connexion Keycloak ouvertes successivement. `-SkipLogin` exécute uniquement les contrôles publics. `-SkipExpired` désactive l’attente de l’expiration naturelle.

Les autorisations métier Spring Security sont hors périmètre.

---

## Mission 4.9.5 — Campagne JWT réels

Exécution UTC : 2026-12-22T15:40:16.794Z

**RÉUSSIE — PASS 51 · FAIL 0 · BLOCKED 0**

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
| client1 | HTTP Gateway authentifié | PASS | HTTP 200 |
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
| client2 | HTTP Gateway authentifié | PASS | HTTP 200 |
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
| advisor1 | HTTP Gateway authentifié | PASS | HTTP 200 |
| Identités | Trois sub distincts | PASS |  |
| Associations | Deux CLIENT associés à des IDs distincts | PASS |  |
| Expiration | UserInfo avec token expiré HTTP 401 | PASS | HTTP 401 |

Newman exécute uniquement les contrôles publics. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.

Reproduction depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300
```

Ajouter -ApiSmoke pour les consultations HTTP Gateway en lecture seule, pendant que chaque token est encore valide.

### Diagnostic, correction et validation

Historique conservé : la campagne du 22 décembre 2026 à 09:06 UTC avait enregistré **9 PASS, 1 FAIL, 9 SKIPPED** malgré trois connexions manuelles déclarées réussies. La campagne à 15:30 UTC, reproduite en tête de ce rapport, comptait 9 PASS, 0 FAIL et 11 SKIPPED.

La cause a été identifiée avec un serveur HTTP synthétique et Chrome/Playwright 1.58.2. Une réponse 302 vers le chemin de callback a donné zéro appel au handler `context.route`, un événement `request` et une requête effective vers la destination. Le handler de routage n'observait donc pas le retour OAuth, tandis que le navigateur poursuivait jusqu'à Angular. Une fermeture ou un délai conduisait à la valeur `null`, que le runner interprétait comme un échec de connexion manuelle. Aucune preuve ne mettait en cause les mots de passe ou le calcul PKCE. [Documentation Playwright](https://playwright.dev/docs/api/class-page#page-route).

Le callback `http://localhost:4200/__keycloak-test-callback` est couvert par `http://localhost:4200/*`, déjà configuré dans `ebanking-angular`. L'endpoint d'autorisation a accepté ce chemin avec `response_type=code`, `response_mode=fragment` et `code_challenge_method=S256`. Le runner observe désormais le header `Location` des redirections Keycloak et, en secours, la navigation du frame principal. Le fragment maintient le code hors de la requête HTTP vers Angular. La vérification du state, le challenge SHA-256, le vérificateur unique par utilisateur et l'échange sur le token endpoint restent obligatoires. Aucun changement du client Keycloak ni d'Angular n'a été nécessaire.

Le test synthétique `node tests/scripts/test-pkce-callback.cjs` est PASS. Les trois connexions réelles ont capturé le code dans `Location HTTP`, puis l'échange PKCE a réussi. Les signatures RS256 ont été vérifiées avec `node:crypto`. Les deux sujets CLIENT correspondent à la configuration effective du conteneur Customer et les réponses `/customers/me` correspondent aux IDs associés. ADVISOR a obtenu HTTP 200 sur `/customers`. Les sujets distincts et le refus HTTP 401 de UserInfo après l'expiration naturelle sont confirmés. Les noms d'utilisateur, rôles et statuts sont conservés ici. Aucun sujet complet, JWT, code ou mot de passe n'est enregistré.

Le flag `-ApiSmoke` prépare les missions 4.9.6–4.9.9 en permettant des requêtes HTTP de lecture dans le même processus juste après chaque validation. Les futures suites peuvent réutiliser `authenticatedRequest` dans `validateUser` avec le token et les claims en mémoire. Le runner ne persiste aucun token ni refresh token. Une nouvelle campagne PKCE est nécessaire lorsque les tokens expirent ou lorsque le processus se termine. `-SkipLogin` et `-SkipExpired` rendent la campagne explicitement incomplète.

### Dépendances des outils de test

L'audit npm actualisé a échoué au niveau du registre (`ECONNRESET`) malgré une nouvelle tentative bornée. Les 20 vulnérabilités de l'audit historique ne constituent donc pas un décompte actualisé. Le verrou contient Newman 6.2.1, Playwright Core 1.58.2, lodash 4.17.21, node-forge 1.3.1, postman-runtime 7.39.1 et postman-request 2.88.1-postman.34.

Deux exemples confirmés sur les versions verrouillées sont [CVE-2026-4800 (lodash)](https://github.com/advisories/GHSA-r5fr-rjxr-66jc) et [CVE-2025-66031 (node-forge)](https://github.com/advisories/GHSA-554w-wpv2-vw27). Newman 6.2.3 est disponible mais déclare encore lodash 4.17.21. Playwright Core 1.66.1 est disponible. Ces mises à jour doivent être testées avant adoption, avec un audit de la nouvelle arborescence. Un simple changement de Newman ne garantit pas la disparition des alertes transitives.

La correction compatible privilégiée est de migrer à terme les sept assertions publiques restantes vers `fetch` natif, comme les assertions authentifiées déjà migrées, puis de retirer Newman des dépendances du runner. Les collections Postman restent importables pour les contrôles manuels locaux. Aucun `npm audit fix --force` ni changement de version n'a été exécuté. Lorsque le registre répond à nouveau, relancer `npm.cmd audit --prefix tests`, analyser les dépendances résiduelles et vérifier le callback synthétique ainsi que la campagne PKCE après une mise à jour ciblée.

---

## Mission 4.9.5 — Campagne JWT réels

Exécution UTC : 2026-12-26T21:17:00.787Z

**RÉUSSIE — PASS 48 · FAIL 0 · BLOCKED 0**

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
| Identités | Trois sub distincts | PASS |  |
| Associations | Deux CLIENT associés à des IDs distincts | PASS |  |
| Expiration | UserInfo avec token expiré HTTP 401 | PASS | HTTP 401 |

Les contrôles publics utilisent Node fetch. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.

Reproduction depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300
```

Ajouter -ApiSmoke pour les consultations HTTP Gateway en lecture seule, pendant que chaque token est encore valide.

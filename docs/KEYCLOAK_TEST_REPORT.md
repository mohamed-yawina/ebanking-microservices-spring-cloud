# Phase 3.8 – Tests Keycloak

Exécution UTC : 2026-12-22T09:06:55.458Z

Realm : http://localhost:8180/realms/ebanking-realm

Client : ebanking-angular · audience : ebanking-api · Authorization Code + PKCE S256

## Validation manuelle

Les connexions manuelles de `client1` (CLIENT), `client2` (CLIENT) et `advisor1` (ADVISOR) ont réussi, selon la validation communiquée pour la phase 3. Cette validation est distincte de l'exécution Newman/Playwright ci-dessous. Les contrôles cryptographiques et les assertions JWT non exécutés restent à vérifier.

## Historique automatisé

**PASS 9 · FAIL 1 · SKIPPED 9**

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
| advisor1 | Authorization Code + PKCE S256 | FAIL | Échec de la navigation ou de l’échange du code |
| advisor1 | Signature JWT RS256 via JWKS et assertions Newman | SKIPPED | Aucun access token |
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

## Limites et suite

- Les résultats historiques automatisés sont conservés. Les connexions manuelles réussies ne modifient aucun statut du tableau.
- 20 vulnérabilités npm ont été signalées dans les outils de test. Analyse et correction à prévoir.
- L’import du realm sur une base PostgreSQL vierge reste non testé.
- Les contrôles automatisés restants (signature, claims, rôles, sujets distincts, UserInfo authentifié et expiration) sont à reprendre, ainsi que les tests Spring Security et les autorisations métier CLIENT/ADVISOR en phase 4.

# Phase 5 — Validation Angular / Keycloak

**Verdict : PASS sur le périmètre frontend local et Docker.** Branche `feature/ebanking-v2`, baseline `caffc87`. Consolidation des validations existantes, sans nouvelle exécution.

| Mission | Résultat vérifié |
|---|---|
| 5.1 | Quatre vulnérabilités npm corrigées sans force, audit production/dev à zéro, npm ci, build et 2/2 tests réussis. |
| 5.2 | Angular 22.3.4, keycloak-js 26.2.5, configuration centralisée et initialisation. Les résultats de cette étape sont couverts par les vérifications ultérieures. |
| 5.3 | 14 tests Angular et 40 contrôles réels PKCE réussis après reprise des connexions manuelles. |
| 5.4 | Login/logout Keycloak, identité navbar, restauration SSO, refresh mutualisé et fin de session sur échec. Couvert par la suite finale. |
| 5.5 | Intercepteur fonctionnel, allowlist API, renouvellement et gestion 401/403. Couvert par la suite finale et les campagnes suivantes. |
| 5.6 | 79 tests Angular et 82 contrôles E2E réussis sur la matrice de cette étape, avant adaptation des écrans. |
| 5.7 | 89 tests Angular, 66 contrôles E2E réussis, écrans CLIENT/ADVISOR et isolation. |
| 5.8 | 41 tests ciblés et 65 contrôles E2E réussis sur deux passages complémentaires. CRUD fictif, nettoyage confirmé, 401/403 réels, 503 simulé et Chatbot réel. Agrégation du runner corrigée et vérifiée séparément. |
| 5.9 | **90/90 tests Angular et 102/102 contrôles E2E réels sur Angular Docker, code de sortie 0.** Build local et Docker, audit npm production/dev à zéro. |

Les chiffres par mission retracent les campagnes successives. Les suites se recouvrent et leurs totaux ne s'additionnent pas. La référence de clôture est de 90 tests Angular et 102 contrôles E2E en production, chacun issu de sa dernière campagne. Les contrôles CRUD et 503 de 5.8 complètent cette référence sans être ajoutés au total. Les échecs intermédiaires de connexion et d'agrégation sont conservés dans l'historique ; aucun échec fonctionnel ouvert.

## Architecture et sécurité

- `auth/keycloak.config.ts` et `auth/auth.service.ts` configurent le client public, Authorization Code + PKCE S256, les tokens uniquement en mémoire, le contrôle de session et le refresh partagé. Le Backend valide cryptographiquement les JWT et leurs claims.
- `auth/jwt.interceptor.ts` réserve le Bearer aux chemins API autorisés via le proxy `/api` ou le Gateway local. Les lectures éligibles peuvent être rejouées une seule fois après renouvellement sur 401 ; les écritures et le chatbot ne sont pas rejoués. Un 403 conserve la session.
- Les guards attendent l'initialisation, appliquent les rôles et redirigent vers Keycloak ou 403. Les contrôles Backend restent déterminants. CLIENT consulte `/customers/me` puis `/accounts/customer/{customerId}` à partir de l'identité serveur ; ADVISOR gère clients et comptes. Les deux rôles accèdent au chatbot sécurisé.
- Les cinq pages protégées sont chargées à la demande. Bundle initial : 525,80 kB → 338,55 kB (-35,6 %), budget 500 kB conservé.
- Le build Docker Angular sert les assets via Nginx et transmet `/api/` au Gateway. Seul Angular a été recréé ; 10/10 conteneurs healthy et les neuf autres identifiants de conteneurs inchangés. Les trois connexions, l'actualisation SSO, les routes directes, les refus étrangers 403, les profils et comptes disjoints et un appel Chatbot réel sont validés sur localhost:4200.

## Reproduction

Depuis la racine, avec la configuration locale existante et Chrome :

```powershell
npm.cmd ci --prefix ebanking-angular
npm.cmd run build --prefix ebanking-angular
npm.cmd test --prefix ebanking-angular -- --watch=false
npm.cmd audit --prefix ebanking-angular
npm.cmd audit --prefix ebanking-angular --omit=dev
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml build angular
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up -d --no-deps angular
npm.cmd ci --prefix tests
node ebanking-angular/tests/oidc-e2e.cjs --deployed
```

Saisir les identifiants dans les fenêtres Keycloak dans l'ordre advisor1, client1, client2. Le mode `--deployed` fonctionne sans injecteur Angular de debug ; `--api` est réservé au serveur de développement et effectue le CRUD temporaire. `--api-user=client2` permet une reprise ciblée. Le runner retourne un code non nul en cas d'échec.

## Réserves

- H2 en mémoire demeure non persistant ; import du realm sur base vierge toujours non testé. Keycloak `start-dev`, HTTP local et secrets locaux nécessitent un durcissement pour une production publique.
- Les tests unitaires et le 503 injecté au navigateur sont déterministes ; le 503 réel Backend est documenté en phase 4. Le scénario d'expiration simulée vérifie le refresh réel sans attendre l'expiration naturelle. La campagne Docker ne rejoue pas le CRUD déjà validé en 5.8.
- La sécurité MCP/Gemini repose aussi sur les preuves déterministes phase 4 ; le trafic HTTPS réellement reçu par Gemini n'a pas été inspecté. Telegram/Discord sans identité bancaire vérifiée restent limités.
- npm signale la dépréciation de dts-resolver et quatre scripts d'installation non encore couverts par allowScripts ; aucun blocage ni vulnérabilité signalée. Aucun changement de budget ou mise à jour forcée.

Références : [audit Angular](ANGULAR_AUDIT.md), [rapport OIDC](ANGULAR_OIDC_REPORT.md), [configuration Keycloak](KEYCLOAK_SETUP.md), [validation Backend](PHASE4_VALIDATION_REPORT.md), [non-régression sécurité](SECURITY_REGRESSION_REPORT.md).

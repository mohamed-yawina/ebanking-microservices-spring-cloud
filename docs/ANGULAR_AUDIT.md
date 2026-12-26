# Mission 5.1 — Audit Angular et sécurité

Branche `feature/ebanking-v2`, baseline `caffc87`, 23 décembre 2026. Périmètre audité : `ebanking-angular/`. Node 24.18.0, npm 11.16.0.

## Résultats

| Contrôle | Avant | Après |
|---|---|---|
| npm audit (production + dev) | 4 : 2 critiques, 1 élevée, 1 modérée | 0 — PASS |
| npm audit --omit=dev | 0 | 0 — PASS |
| npm ci | — | PASS (320 paquets installés) |
| Build production | — | PASS (471,94 kB initial, dans le budget de 500 kB) |
| Tests unitaires | Première exécution : 2 FAIL, fournisseur `ActivatedRoute` absent | 2/2 PASS |

### Correctifs de dépendances

| Paquet signalé | Sévérité | Version résolue corrigée |
|---|---|---|
| `@angular/build` (transitif) | Critique | 22.3.2 |
| `vite` | Critique | 8.3.8 ([GHSA-p4f5-76q4-ffq7](https://github.com/advisories/GHSA-p4f5-76q4-ffq7)) |
| `domutils` | Élevée | 4.1.2 |
| `semver` | Modérée | 7.8.6 ([GHSA-rfgr-cjwv-66j6](https://github.com/advisories/GHSA-rfgr-cjwv-66j6)) |

Le premier `npm audit fix` a corrigé `domutils`. Les dépendances Vite et semver étaient épinglées par Angular Build 22.2.5. Angular Build et CLI ont été alignés en 22.3.2, les bibliothèques Angular et `compiler-cli` en 22.3.4, dans la version majeure 22 et avec TypeScript 6.0 compatible. Le conflit de peers de l'ancien lockfile a été résolu en générant le nouveau lockfile dans un répertoire temporaire à partir du manifeste mis à jour. Aucun `--force` ni `--legacy-peer-deps`. Les autres dépendances ont été résolues dans les plages déclarées. `npm ci` et les audits finaux ont réussi.

Le test `app.spec.ts` contenait une attente obsolète sur le titre du projet Angular initial et ne fournissait pas le routeur. Il vérifie désormais la coque réellement affichée (navbar, quatre liens de navigation, outlet) avec un routeur de test. Aucun changement de composant, style ou fonctionnalité de production. L'installation signale des avertissements de dépréciation et de scripts npm non approuvés ; la compilation et les tests fonctionnent sans autorisation supplémentaire de ces scripts.

## Préparation de l'intégration Keycloak (missions suivantes)

| Fichiers | Constat et travaux à prévoir |
|---|---|
| `src/app/app.config.ts`, `src/main.ts` | `provideHttpClient()` et `provideRouter()` présents ; aucun fournisseur OIDC ni initialisation de session. Configurer Keycloak (`ebanking-realm`, `ebanking-angular`, Authorization Code + PKCE S256), traiter connexion, renouvellement et déconnexion. |
| `src/app/app.routes.ts` | Routes ouvertes sans guards. Ajouter les contrôles de navigation authentifiée et des rôles CLIENT/ADVISOR, avec traitement de la redirection OAuth. |
| Nouveaux fichiers d'authentification à définir | Service OIDC, guards, intercepteur HTTP limité aux requêtes `/api/`. JWT en mémoire ; aucune transmission à des domaines tiers. Les décisions métier restent appliquées par le Backend. |
| `src/app/services/customer.ts`, `bank-account.ts`, `chatbot.ts` | Appels relatifs `/api` sans Bearer actuellement. Ajouter `/customers/me` et charger les comptes du client identifié côté serveur. Gestion des réponses 401/403 ; aucun `customerId` prétendant établir une identité. |
| `src/app/pages/dashboard/`, `customers/`, `accounts/` | Le dashboard et les pages de gestion utilisent les listes globales et les actions CRUD. Adapter les vues au rôle : CLIENT limité au profil/comptes propres, ADVISOR aux opérations autorisées. |
| `src/app/components/navbar/`, `sidebar/` | Afficher l'identité, la déconnexion et les liens correspondant au rôle sans remplacer la validation serveur. |
| `src/app/pages/chatbot/chatbot.ts`, `.html` | Markdown converti avec marked, HTML nettoyé par DOMPurify avant `bypassSecurityTrustHtml`. Conserver et tester cette frontière ; ne transmettre aucun credential dans les messages. Les suggestions globales devront tenir compte des rôles. |
| `proxy.conf.json`, `nginx.conf`, `angular.json` | Proxy local et Nginx `/api/` vers le Gateway, fallback SPA pour le callback. Vérifier transmission du header Authorization et URI de redirection exacte ; aucune modification de proxy pendant cet audit. |

L'authentification Angular et les vues par rôle ne sont pas encore implémentées. Le build et les tests unitaires valident l'installation et la coque actuelle, sans campagne navigateur ni appels bancaires réels. Le backend, Docker et Keycloak n'ont pas été modifiés.

## Reproduction

Depuis `ebanking-angular/` :

```powershell
npm.cmd ci
npm.cmd run build
npm.cmd test -- --watch=false
npm.cmd audit
npm.cmd audit --omit=dev
```

**Verdict : PASS — quatre vulnérabilités corrigées, zéro restante signalée par npm audit, build et tests réussis.**


## Phase 5 ? final validation

The historical findings above describe their respective milestones. Angular now uses PKCE S256, memory-only tokens, shared refresh, JWT interception, role guards, personal CLIENT views and ADVISOR management. The deployed application passed 90 Angular tests and 102 real E2E checks; the initial bundle is 338.55 kB. See [Phase 5 validation report](PHASE5_VALIDATION_REPORT.md) for reproduction, results and remaining limitations.

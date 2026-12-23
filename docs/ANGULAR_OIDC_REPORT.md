# Mission 5.3 — Authentification Angular OIDC / PKCE

Branche `feature/ebanking-v2`, Angular 22.3.4, keycloak-js 26.2.5.

## Implémentation

- Initialisation avant le routeur, `login-required` : le navigateur utilise la page d'authentification Keycloak existante. Aucun composant login/logout ajouté.
- Client public `ebanking-angular`, issuer `http://localhost:8180/realms/ebanking-realm`, Authorization Code (`standard`), PKCE S256, callback fragment. Aucun secret client.
- Le service `AuthService` n'expose un token que si l'adaptateur est authentifié et si l'issuer, l'audience `ebanking-api`, l'expiration, le `sub` et les rôles métier sont conformes. Seuls CLIENT et ADVISOR sont exposés, sans doublons. Ces contrôles locaux ne remplacent pas les validations cryptographiques et les autorisations du Backend.
- États explicites initialisation, authentification, erreur et expiration. Un refus de claims ou une initialisation échouée masque les tokens et tente de vider l'adaptateur, sans redirection automatique répétée après rejet. Aucun JWT écrit dans localStorage ou sessionStorage. Le renouvellement, les interfaces de connexion/déconnexion, les guards et l'intercepteur sont réservés aux missions suivantes.

## Tests déterministes

| Contrôle | Résultat |
|---|---|
| Compilation production | PASS — 505,51 kB initial, avertissement de budget +5,51 kB |
| Tests Angular | 14 PASS, 0 FAIL, 0 SKIPPED (12 tests AuthService et 2 de coque) |
| Validation des claims simulés, erreur d'initialisation, rôles et expiration | PASS |
| `git diff --check` | PASS |

## Campagne navigateur réelle

Le runner `ebanking-angular/tests/oidc-e2e.cjs` utilise le navigateur Chrome via le Playwright existant dans `tests/`. Il observe l'authentification déclenchée par Angular, vérifie le state, le code, le challenge S256 calculé à partir du vérificateur réellement envoyé, l'échange sans secret, la signature RSA via JWKS, les claims des trois comptes et l'identité finale du service Angular. Il vérifie également l'absence de JWT dans les stockages Web et le nettoyage de l'URL. Aucun mot de passe ou token n'est publié ; les connexions sont manuelles dans des contextes séparés. L'inspection du service utilise l'injecteur de debug Angular uniquement dans le serveur de développement.

**Résultat final : 40 PASS, 0 FAIL, 0 BLOCKED.** Après autorisation, le conteneur `ebanking-angular` a été temporairement arrêté pour libérer `localhost:4200`. Le serveur Angular de développement a été démarré, puis arrêté et le conteneur restauré systématiquement dans un bloc `finally`, y compris lors des tentatives intermédiaires. La dernière vérification Docker a confirmé **10/10 conteneurs healthy**. Aucun arrêt Backend, rebuild, commit ou push.

| Contrôle réel | client1 | client2 | advisor1 |
|---|---|---|---|
| Authorization Code, client public, challenge S256, callback state/code et échange avec vérificateur correspondant | PASS | PASS | PASS |
| Signature RSA RS256 via JWKS, issuer exact, audience `ebanking-api` | PASS | PASS | PASS |
| Expiration valide, durée 300 s, subject et compte attendu | PASS | PASS | PASS |
| Rôle realm attendu | CLIENT | CLIENT | ADVISOR |
| AuthService authentifié, empreinte du JWT original en mémoire, identité/rôle exposés | PASS | PASS | PASS |
| Aucun JWT dans les stockages Web, URL du callback nettoyée, application initialisée | PASS | PASS | PASS |

Les trois comptes attendus et leurs trois subjects distincts ont été confirmés. Le total de 40 contrôles correspond au passage final (13 par utilisateur et un contrôle global d'identités). Les 14 tests déterministes précédemment validés n'ont pas été relancés. Deux passages intermédiaires ont été conservés comme diagnostics : 22 PASS / 6 FAIL en raison de l'ordre des comptes saisis, puis 34 PASS / 6 FAIL en raison de la résolution incomplète de l'injecteur Angular de debug. Le runner identifie désormais les comptes signés indépendamment de l'ordre et parcourt l'injecteur chaîné Angular 22. Le passage final confirme que les échecs étaient liés au runner, sans modification du service applicatif, du realm ni du Backend.

Après autorisation et libération du port, exécuter depuis `ebanking-angular/` :

```powershell
npm.cmd start -- --host 127.0.0.1 --port 4200 --proxy-config proxy.conf.json
```

Dans un second terminal depuis la racine du dépôt :

```powershell
node ebanking-angular/tests/oidc-e2e.cjs
```

Les erreurs HTTP 401 du dashboard existant sont attendues tant que l'intercepteur JWT n'est pas implémenté ; cette campagne porte exclusivement sur l'authentification Angular. Aucun changement du realm, du Backend ou du design.


## Phase 5 ? final validation

The historical findings above describe their respective milestones. Angular now uses PKCE S256, memory-only tokens, shared refresh, JWT interception, role guards, personal CLIENT views and ADVISOR management. The deployed application passed 90 Angular tests and 102 real E2E checks; the initial bundle is 338.55 kB. See [Phase 5 validation report](PHASE5_VALIDATION_REPORT.md) for reproduction, results and remaining limitations.

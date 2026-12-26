# Phase 3 — Configuration Keycloak

## Architecture et OIDC

Keycloak 26.4.7 fournit l’identité OAuth2/OIDC à E-Banking V2. Docker Compose lance Keycloak et PostgreSQL 17 Alpine sur le réseau interne, avec un volume dédié à PostgreSQL. Le navigateur accède à Keycloak sur `http://localhost:8180` (port publié uniquement sur la boucle locale).

```text
Navigateur / Angular :4200 <--> Keycloak :8180 <--> PostgreSQL :5432
           |
           +--> Gateway :8080 --> microservices (sécurité prévue en phase 4)
```

| Paramètre | Valeur |
|---|---|
| Realm | `ebanking-realm` |
| Issuer | `http://localhost:8180/realms/ebanking-realm` |
| Client OIDC public | `ebanking-angular` |
| Flux | Authorization Code, PKCE S256 obligatoire |
| Redirect URIs | `http://localhost:4200/*` |
| Web origin | `http://localhost:4200` |
| Audience des access tokens | `ebanking-api` |
| Signature | RS256, clé publique disponible dans le JWKS |
| Durée de vie des access tokens | 300 secondes |
| Rôles realm | `CLIENT`, `ADVISOR` |

Dans le client `ebanking-angular`, Standard Flow est activé, Client authentication, Direct Access Grants et Implicit Flow sont désactivés. Le navigateur génère un vérificateur PKCE aléatoire, envoie son challenge S256 et échange le code contre les tokens avec le vérificateur. L’audience `ebanking-api` doit figurer dans le claim `aud` et les rôles dans `realm_access.roles`.

## Installation et démarrage

Prérequis : Git, Docker Engine/Desktop et Docker Compose. Pour les tests automatisés, Node.js, npm et Chrome sont également nécessaires.

Depuis la racine du dépôt, créer le fichier local s’il n’existe pas déjà :

```powershell
if (-not (Test-Path ebanking-docker/.env)) {
    Copy-Item ebanking-docker/.env.example ebanking-docker/.env
}
```

Le modèle `.env.example` contient les variables attendues par Compose. Renseigner localement `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD`, `KEYCLOAK_DB_NAME`, `KEYCLOAK_DB_USER`, `KEYCLOAK_DB_PASSWORD`, ainsi que les variables des autres services si nécessaire. Choisir des identifiants et mots de passe propres à l’environnement. Le fichier `.env` est ignoré par Git.

```powershell
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml config --quiet
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up -d keycloak-db keycloak
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml ps keycloak-db keycloak
```

Attendre que les deux services soient `healthy`. En cas de problème, consulter localement les diagnostics avec `docker compose -f ebanking-docker/compose.yaml logs --tail=50 keycloak`.

Console d’administration : http://localhost:8180/admin/. Vérifier le realm et le client dans la console.

### Vérification OIDC

```powershell
$issuer = 'http://localhost:8180/realms/ebanking-realm'
$discovery = Invoke-RestMethod "$issuer/.well-known/openid-configuration"
$discovery | Select-Object issuer, authorization_endpoint, token_endpoint, userinfo_endpoint, jwks_uri, code_challenge_methods_supported
(Invoke-RestMethod $discovery.jwks_uri).keys | Select-Object kid, kty, alg, use
```

Les endpoints attendus sont sous `$issuer/protocol/openid-connect/` : `auth`, `token`, `userinfo` et `certs`. Discovery et JWKS doivent répondre HTTP 200, avec S256 annoncé et une clé RSA de signature RS256 disponible.

## Comptes de test

Dans la console d’administration, sélectionner `ebanking-realm`. Vérifier les rôles dans **Realm roles**, puis, dans **Users**, créer les comptes absents ou ouvrir les comptes existants :

| Username | Rôle realm |
|---|---|
| `client1` | `CLIENT` |
| `client2` | `CLIENT` |
| `advisor1` | `ADVISOR` |

Pour chaque compte, activer l’utilisateur, renseigner les champs de profil requis, définir un mot de passe local dans **Credentials** et affecter le rôle correspondant dans **Role mapping**. Pour les comptes de test uniquement, désactiver l’option Temporary si aucune modification du mot de passe au premier accès n’est souhaitée. Conserver les mots de passe hors du dépôt et des rapports.

## Import et persistance

Le service démarre avec `start-dev --import-realm`. Le fichier `ebanking-docker/keycloak/ebanking-realm-realm.json` est monté en lecture seule dans `/opt/keycloak/data/import/`. Au démarrage, Keycloak importe le realm absent et conserve un realm déjà existant. Les comptes de test doivent être créés dans la console s’ils sont absents de la base.

Le volume nommé `keycloak-db-data` stocke les données sous `/var/lib/postgresql/data`. Un arrêt ou redémarrage ordinaire conserve les données. Éviter `docker compose down -v` et la suppression du volume. L’import sur une base vierge reste à valider dans un environnement isolé.

## Tests Postman et runner Node

Les fichiers suivants se trouvent dans `tests/postman/` :

- `keycloak.postman_collection.json` : Discovery, JWKS, UserInfo sans token, token invalide, token valide et token expiré.
- `keycloak-local.postman_environment.json` : paramètres locaux, variable `access_token` vide.

Importer les deux fichiers dans Postman pour des contrôles locaux. Garder les tokens dans des variables locales temporaires sans synchronisation ni export. Pour une acquisition PKCE et une vérification cryptographique complète, utiliser le runner Node/Playwright :

```powershell
npm.cmd ci --prefix tests
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1
```

L'option `-PublicOnly` exécute les sept assertions OIDC/JWKS/UserInfo avec `fetch`, sans navigateur ni token réel. Newman a été retiré du runner en mission 4.9.9 ; les collections Postman restent utilisables manuellement.

Saisir les mots de passe directement dans les fenêtres Chrome successives. Le script vérifie les signatures RS256 via JWKS, les claims JWT, les rôles, les sujets distincts, UserInfo et l’expiration naturelle. `-SkipLogin` limite les contrôles aux endpoints publics. `-SkipExpired` désactive l’attente du token expiré. Chaque exécution régénère le rapport automatisé, conserver une copie de l’historique si nécessaire.

## Validation et limites

- Les connexions manuelles des trois comptes ont réussi, selon la validation manuelle consignée pour la phase 3.
- L’exécution automatisée historique compte **9 PASS, 1 FAIL, 9 SKIPPED**. Voir [le rapport](KEYCLOAK_TEST_REPORT.md) pour le détail et les vérifications JWT toujours en attente.
- La phase 3 avait signalé 20 vulnérabilités npm dans les outils de test. La migration Node de la mission 4.9.9 retire Newman ; l'audit du lockfile du runner est désormais à zéro vulnérabilité signalée. Voir [le rapport de non-régression](SECURITY_REGRESSION_REPORT.md).
- L’import sur une base PostgreSQL vierge reste non testé.
- En phase 4, intégrer Spring Security et la validation des JWT au Gateway et aux microservices, puis tester les autorisations métier CLIENT/ADVISOR, les refus 401/403 et l’isolation des données entre clients. Reprendre les contrôles automatisés non concluants de la phase 3.
- `start-dev` est réservé au développement local. Une configuration de production nécessite notamment HTTPS, gestion des secrets, sauvegardes et durcissement de Keycloak.

## Hygiène Git

Les exclusions couvrent `.env`, `node_modules`, `*.log`, `*.tmp` et les sauvegardes YAML. Le modèle `.env.example` reste versionnable. Le contrôle ciblé des fichiers Keycloak et Postman n’a détecté aucun JWT ni clé privée selon les motifs recherchés. Garder les identifiants réels, tokens et exports sensibles hors de Git.


## Phase 5 ? final validation

The historical findings above describe their respective milestones. Angular now uses PKCE S256, memory-only tokens, shared refresh, JWT interception, role guards, personal CLIENT views and ADVISOR management. The deployed application passed 90 Angular tests and 102 real E2E checks; the initial bundle is 338.55 kB. See [Phase 5 validation report](PHASE5_VALIDATION_REPORT.md) for reproduction, results and remaining limitations.
## Identité de service Telegram

Depuis la racine du dépôt, avec Keycloak déjà démarré et les identifiants administrateur locaux dans `ebanking-docker/.env`, exécuter `node ebanking-docker/keycloak/provision-telegram.cjs` (Node.js 22+). Le script utilise le client d’administration existant du realm `master` puis configure le client confidentiel `ebanking-telegram-service` dans le realm persistant `ebanking-realm`. Il refuse un client ou un rôle homonyme dont il ne reconnaît pas la provenance.

Le compte de service utilise `client_credentials`. Le seul rôle accordé et autorisé dans le jeton est `TELEGRAM_CREDIT_DELEGATE` et la seule audience est `ebanking-credit-delegation`. Les flux navigateur, Direct Access Grants, Device Authorization, CIBA et l’échange standard de jetons sont désactivés pour ce client. Le script vérifie la signature RS256 et les claims du JWT réel avant d’enregistrer le secret sous `TELEGRAM_KEYCLOAK_CLIENT_SECRET` dans le fichier ignoré. Une nouvelle exécution réutilise le client, le rôle et le secret. Aucun redémarrage ni import du realm n’est requis.
### Paramètres Telegram pour Docker

Le script de provisionnement génère aussi `TELEGRAM_PROOF_KEY` (clé aléatoire partagée uniquement entre le bot et Credit) et relève `TELEGRAM_SERVICE_SUB` pour Credit et MCP. À réexécuter après recréation du client Keycloak. Seul le chatbot reçoit `TELEGRAM_KEYCLOAK_CLIENT_SECRET`. Protéger le fichier local .env et les accès à Docker. Après rotation, recréer les seuls consommateurs concernés. La migration Flyway V2 ajoute la table des associations et des dialogues dans credit_db.

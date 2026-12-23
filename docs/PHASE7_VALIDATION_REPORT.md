# Phase 7 — Validation de l'intégration Credit Service

**Verdict : PASS sur le périmètre Crédit déployé localement.** Branche `feature/ebanking-v2`, baseline `404c54fd`. Consolidation des campagnes déjà exécutées, sans nouvelle exécution.

| Mission | Résultat vérifié |
|---|---|
| 7.1 | PostgreSQL 17.12 dédié, rôle applicatif non superutilisateur propriétaire de `credit_db`, volume persistant, authentification TCP et marqueur conservé après redémarrage de la seule base. Marqueur supprimé, aucun port hôte, 11/11 conteneurs healthy. |
| 7.2 | Build et démarrage du seul Credit Service ; configuration native chargée, `CREDIT-SERVICE` UP dans Eureka (8083 interne), Flyway V1 appliquée, tables détenues par le rôle applicatif, health UP et six routes anonymes HTTP 401. JWKS interne RSA et issuer public vérifiés. 12/12 healthy. |
| 7.3 | 123/123 tests Gateway (101 autorisations, 13 JWT RSA, 9 conversion de rôles) ; 23/23 contrôles réels PKCE client1/advisor1, routage, 200/400/401/403/404 et CORS PATCH. Une attente CORS intermédiaire corrigée : un preflight mixte obtient uniquement les headers autorisés, le navigateur refuse le header non autorisé. Seul Gateway reconstruit et recréé, 12/12 healthy. |
| 7.4 | 51 PASS / 5 FAIL sur la première campagne réelle client1/client2/advisor1 ; reprise ciblée 25/25 PASS, cinq échecs résolus, zéro BLOCKED. Les deux inventaires initiaux ont été restaurés après nettoyage SQL des données fictives. |

Les chiffres sont ceux des exécutions observées par mission, sans cumul des contrôles qui se recouvrent. La référence backend de phase 6 demeure **41/41 tests Maven avec JDK 17.0.12**, dont 12 tests JWT RSA locaux, packaging JAR réussi et 210 coordonnées Maven auditées par OSV sans signalement (voir [rapport Credit Service](CREDIT_SERVICE_VALIDATION_REPORT.md)). Les campagnes 7.3 et 7.4 ont des prérequis communs et la reprise 7.4 reproduit des prérequis ; leurs nombres ne sont donc pas additionnés en un total de tests uniques.

## E2E et convergence Eureka

Les trois véritables comptes Keycloak ont été authentifiés par Authorization Code + PKCE S256. La campagne vérifie les associations réelles Customer, les créations PENDING/ANGULAR, références distinctes, consultations personnelles et refus étrangers 404, listes/filtres/pagination ADVISOR, décisions acceptées et refusées avec motif et subject conseiller, falsifications rejetées, montants/durées invalides, conflits 409 et deux décisions concurrentes avec un seul gagnant. Les demandes et métadonnées sont persistantes après redémarrage du seul Credit Service.

Lors de la première campagne 7.4, cinq relectures HTTP immédiatement après la santé UP de Credit Service ont échoué. Le contenu PostgreSQL était identique avant/après redémarrage. Les logs Gateway comportaient cinq occurrences `No servers available` alors que Credit venait de se réenregistrer : la santé locale ne garantit pas la convergence du registre Eureka et du cache LoadBalancer. Le runner attend désormais un GET authentifié réussi via Gateway, avec délai borné de 90 secondes et reprise seulement sur 503 sans fuite. La reprise ciblée a confirmé les trois relectures ADVISOR et les deux listes CLIENT HTTP 200, sans 503 observé pendant cette reprise. Les cinq échecs historiques sont conservés ; aucun échec fonctionnel ouvert.

Le runner identifie ses demandes par marqueurs uniques vérifiés absents avant création, UUID, référence, durée et période ; il supprime uniquement ces lignes via le rôle PostgreSQL applicatif. L'empreinte et le nombre de lignes initiaux ont été restaurés dans les deux campagnes. Aucun endpoint DELETE métier. Les contrôles des logs Gateway et Credit n'ont détecté ni JWT ni secrets configurés.

## Architecture et exploitation

Gateway route `/credits` et `/credits/**` vers `lb://CREDIT-SERVICE`. Les six endpoints déclarés sont protégés par JWT et RBAC, `/credits/me` est prioritaire. Credit applique l'ownership indépendamment du Gateway et utilise `/customers/me` avec le Bearer authentifié propagé par Feign ; le canal ANGULAR est fixé côté serveur. Les erreurs Customer indisponible sont génériques (503), validées par simulation de transport en phase 6. Aucun arrêt de Customer/Ebank en phase 7.

La base Crédit est indépendante de celle de Keycloak, avec volume `credit-db-data` et rôle applicatif sans privilège superutilisateur. Credit et PostgreSQL ne publient aucun port hôte. Le Config Server charge `ebanking-config-repo/credit-service.properties` via son montage natif. L'issuer reste `http://localhost:8180/realms/ebanking-realm` et le JWKS est récupéré sur `http://keycloak:8080/realms/ebanking-realm/protocol/openid-connect/certs` depuis Docker. Les secrets `CREDIT_DB_PASSWORD` et `CREDIT_DB_ADMIN_PASSWORD` sont distincts et restent dans `.env` ignoré.

## Reproduction

Depuis la racine, avec Docker, Chrome et les variables Crédit renseignées dans `ebanking-docker/.env` selon `.env.example` :

```powershell
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml config --quiet
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up -d --no-deps credit-db
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up -d --no-deps --build credit-service
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up -d --no-deps --build gateway-service
npm.cmd ci --prefix tests
node tests/scripts/credit-gateway-smoke.cjs
node tests/scripts/credit-e2e.cjs
# Reprise ciblée de persistance uniquement, si nécessaire
node tests/scripts/credit-e2e.cjs --persistence-only
```

Le smoke utilise client1 puis advisor1. La campagne Crédit utilise client1, client2 puis advisor1 ; elle crée et nettoie les fixtures et redémarre uniquement credit-service. Exécuter sur l'environnement local de démonstration. Les tokens restent en mémoire.

## Réserves

- La convergence Eureka/LoadBalancer peut temporairement produire un HTTP 503 après redémarrage ; la reprise contrôlée est validée.
- Les pannes Customer, signatures RSA de référence et transport de test Feign de phase 6 comprennent des simulations ; la campagne phase 7 valide les échanges réels Keycloak, Customer, Gateway et PostgreSQL sans provoquer une panne Customer.
- Interfaces Angular Crédit, Telegram sécurisé, analytics et relevés restent à implémenter. Les données H2 des autres services restent volatiles. Keycloak `start-dev`, import sur base vierge, durcissement public/HTTPS et sauvegardes demeurent des limites de l'environnement local.
- Les 12 conteneurs étaient healthy après la campagne et les contrôles de clôture ne nécessitent aucun nouveau test ni redémarrage.

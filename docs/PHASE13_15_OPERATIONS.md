# Phases 13 à 15 — Journal et statistiques

## Procédure de migration

**Risque de perte définitive** au premier arrêt de l'ancien Ebank. Sa base H2 réside en mémoire et son générateur crée des identifiants et soldes aléatoires. Une sauvegarde de l'image Docker ne contient pas cette mémoire. Suspendre les écritures avant l'export et jusqu'à la comparaison des comptes. Ne lancer la recréation d'Ebank qu'après vérification de la copie sur disque.

### Reprise des comptes existants

1. Avec un compte ADVISOR dans Angular, ouvrir la liste complète des comptes. Dans Réseau, enregistrer le corps brut de la réponse 200 de `GET /accounts` comme `ebanking-docker/.accounts-backup.json`. Conserver le JSON original, sans conversion des nombres en flottants et sans en-têtes. Restreindre l'accès au fichier et conserver une seconde copie protégée hors du dépôt. Vérifier les identifiants uniques, le nombre et les champs id, customerId, type, createdAt et balance.
2. Dans `ebanking-docker`, préparer le volume dédié avec la nouvelle image. Désactiver Eureka et la publication pour cette instance provisoire. Surveiller sa santé puis comparer la réponse complète de `GET /accounts` du port local 18082 avec l'export, par identifiant et par montant décimal exact. Utiliser un JWT ADVISOR en mémoire. Bloquer la bascule au moindre écart.

```powershell
docker compose build ebank-service
docker compose run --no-deps -d --name ebank-import -p 127.0.0.1:18082:8082 -e EUREKA_CLIENT_ENABLED=false -e SPRING_CLOUD_SERVICE_REGISTRY_AUTO_REGISTRATION_ENABLED=false -e BANK_RELAY_ENABLED=false -e BANK_SNAPSHOT=/import/accounts.json -v "${PWD}/.accounts-backup.json:/import/accounts.json:ro" ebank-service
```

3. Après comparaison, arrêter uniquement le conteneur provisoire avec `docker stop ebank-import`. Relire la source avec ADVISOR et vérifier son égalité avec l'export. Ensuite seulement, lancer `docker compose up -d --no-deps --no-build ebank-service`. Contrôler de nouveau la liste via Gateway après convergence Eureka. Le volume `ebank-data` conserve la base fichier. Le chargeur refuse une base déjà remplie, un export vide ou des identifiants dupliqués. Compose exige des comptes au démarrage. Le jeu aléatoire requiert explicitement `bank.demo=true` sur une base de démonstration isolée.
4. Les soldes importés forment l'ouverture du journal. Les soldes historiques conservent jusqu'à 30 décimales. Aucun mouvement antérieur à la migration ne peut être déduit d'un solde. Une base créée à neuf exige également un fichier d'ouverture avec les comptes à créer.

## Flux et API

Depuis `ebanking-docker`, avec Config Server, Eureka et Keycloak disponibles, lancer `docker compose up -d --build analytics-service`. Le service ponctuel `operations-topic` initialise le topic après le démarrage de Kafka. Pour Gateway, utiliser `docker compose up -d --no-deps --build gateway-service`. Le broker KRaft et son contrôleur restent sur le réseau interne. Les volumes conservent le journal Kafka et l'état local de Kafka Streams.

Les trois routes passent par Gateway sur le port 8080. Gateway et le service destinataire exigent le rôle de realm ADVISOR, avec le même contrôle RS256, émetteur, audience ebanking-api et validité temporelle que pour Ebank.

| Méthode et route | Contrat |
| --- | --- |
| POST /accounts/{id}/operations | Corps JSON avec operationId (UUID stable par intention), direction DEBIT ou CREDIT et amount positif, au plus deux décimales. Le serveur horodate en UTC et calcule les soldes. |
| GET /accounts/{id}/operations?after=0 | Jusqu'à 100 écritures ordonnées par seq. Reprendre avec la dernière valeur reçue. |
| GET /analytics/accounts/{id}?from=2026-03-01&to=2026-03-31 | Nombre et sommes débit et crédit, jours UTC inclusifs, 366 jours maximum. Vue asynchrone. |

Le verrou d'écriture du compte sérialise les mouvements. Une transaction unique enregistre le nouveau solde et le mouvement. La réutilisation du même UUID sur le même compte retourne l'écriture existante. Un contenu différent ou des fonds insuffisants donnent 409. Les corrections de solde par PUT produisent une écriture du montant de l'écart. Utiliser POST avec un UUID stable pour les mouvements rejouables.

Pour les futurs relevés Batch, le journal garde la date UTC, le sens, le montant, les soldes avant et après et la séquence. Lire les périodes avec borne finale exclusive, tri par date puis séquence. Les suppressions de comptes conservent l'historique.

Le relais relit les lignes validées sans accusé de publication et marque chaque ligne après acquittement Kafka. Le topic `bank.operations.v1` utilise l'identifiant du compte comme clé. Le message contient uniquement operationId, direction, amount en texte décimal et bookedAt. Kafka Streams déduplique par compte et UUID, additionne en décimal par jour UTC et restaure les magasins à partir des changelogs avec exactly_once_v2. Une restauration en cours peut donner 503.

Le déploiement local utilise un broker, une partition et une instance Analytics. Les requêtes lisent l'état local. Avant une réplication applicative, prévoir le routage vers le propriétaire des clés. La rétention des événements et des identifiants de déduplication est illimitée. Le réseau Kafka est interne, en clair. Le volume H2 fichier reste mono-instance.

## Validation ciblée

| Périmètre | Réussites | Preuve |
| --- | ---: | --- |
| EbankAuthorizationTest | 34 | MVC, H2, rôles simulés, rejeu et conflits |
| GatewayAuthorizationTest.advisorLedgerRoutes | 3 | Filtres Gateway et amont de test |
| LedgerRecoveryTest | 1 | Import fictif, réouverture H2 fichier, débit refusé, solde exact, reprise et consommation sur Kafka KRaft embarqué |
| AnalyticsTest | 2 | Rôles simulés, vrai broker KRaft embarqué, agrégats, séparation des comptes et périodes, doublons et reconstruction de l'état |

Total de 40 tests réussis. Docker a démarré Kafka, Analytics et Gateway. Eureka a enregistré Analytics. Les accès anonymes directs et via Gateway ont renvoyé 401. La migration des 15 comptes existants et la recette avec de vrais JWT CLIENT et ADVISOR ont été validées le 24 décembre 2026. Les 10 scénarios fonctionnels sont réussis.


## Validation finale du 24 décembre 2026

- Migration des 15 comptes : PASS.
- Comparaison exacte des soldes via Gateway : PASS.
- Tests automatisés ciblés précédents : 40/40.
- Scénarios fonctionnels réels : 10/10.
- Docker : 14/14 Healthy.
- Eureka : Ebank et Analytics UP via DNS Docker.

Voir le [rapport final de validation](PHASE13_15_VALIDATION_REPORT.md).

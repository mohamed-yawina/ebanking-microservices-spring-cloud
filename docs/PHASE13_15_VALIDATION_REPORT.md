# Rapport de validation — Phases 13 à 15

## 1. Informations générales

- Projet : E-Banking Microservices Platform V3
- Auteur : Mohamed Yawina
- Date : 24 décembre 2026
- Périmètre : opérations bancaires, Kafka et Analytics
- Verdict fonctionnel : PASS

## 2. Fonctionnalités implémentées

- Journal transactionnel des opérations bancaires.
- Crédit et débit avec précision décimale.
- Protection contre les doubles opérations par UUID.
- Refus des opérations avec solde insuffisant.
- Migration H2 en mémoire vers H2 fichier persistant.
- Publication fiable des événements vers Apache Kafka.
- Broker Kafka en mode KRaft.
- Topic bank.operations.v1.
- Agrégation des opérations avec Kafka Streams.
- Microservice Analytics intégré à Eureka et Gateway.
- Contrôle des accès par JWT Keycloak et rôle ADVISOR.

## 3. Migration des données

La migration a été effectuée avec une instance provisoire
isolée, avant le remplacement du service Ebank original.

Les comptes ont été exportés, restaurés et comparés avec
une précision décimale exacte.

| Contrôle | Résultat |
|---|---|
| Comptes originaux | 15 |
| Comptes restaurés | 15 |
| Identifiants | PASS |
| Soldes exacts | PASS |
| Identifiants clients | PASS |
| Types de comptes | PASS |
| Dates de création | PASS |
| Comparaison finale via Gateway | PASS |

Aucune perte de données parmi les champs contrôlés.

La base Ebank utilise désormais jdbc:h2:file:/data/ebank-db
avec le volume Docker ebank-data.

## 4. Correction réseau Docker et Eureka

Une erreur HTTP 500 a été diagnostiquée après la migration.

Ebank était connecté aux réseaux default et events.
Eureka annonçait une adresse IP du réseau events,
inaccessible depuis Gateway.

La correction utilise les noms DNS Docker :

- ebank-service
- analytics-service

La préférence pour les adresses IP Eureka a été désactivée
pour ces deux services.

Le réseau Kafka reste isolé du Gateway.

Résultats :

- Ebank enregistré UP dans Eureka.
- Analytics enregistré UP dans Eureka.
- Communication Gateway vers Ebank : PASS.
- Communication Gateway vers Analytics : PASS.

## 5. Tests automatisés ciblés

| Suite | Tests réussis |
|---|---:|
| EbankAuthorizationTest | 34 |
| GatewayAuthorizationTest.advisorLedgerRoutes | 3 |
| LedgerRecoveryTest | 1 |
| AnalyticsTest | 2 |
| Total | 40 |

Résultats de la campagne automatisée précédente :

- 40 tests réussis.
- 0 échec.
- 0 test ignoré.

Cette campagne couvre les règles métier, la sécurité simulée,
la reprise du journal, Kafka embarqué et les agrégations.

## 6. Validation fonctionnelle réelle

Les tests ont été exécutés via Gateway avec des JWT
Keycloak réels CLIENT et ADVISOR.

| Test | Description | Verdict |
|---|---|---|
| T01 | Création du compte fictif | PASS |
| T02 | Crédit de 500 MAD | PASS |
| T03 | Débit de 200 MAD | PASS |
| T04 | Rejeu sans double débit | PASS |
| T05 | Solde insuffisant, HTTP 409 | PASS |
| T06 | Conflit UUID, HTTP 409 | PASS |
| T07 | Historique de deux opérations | PASS |
| T08 | Kafka et agrégation Analytics | PASS |
| T09 | Sécurité CLIENT et ADVISOR | PASS |
| T10 | Intégrité des comptes originaux | PASS |

Total : 10 scénarios réussis sur 10.

## 7. Résultats bancaires et Analytics

| Indicateur | Valeur |
|---|---:|
| Solde initial | 1000 MAD |
| Total crédit | 500 MAD |
| Total débit | 200 MAD |
| Solde final | 1300 MAD |
| Nombre d'opérations | 2 |
| Offset final Kafka | 2 |

Période Analytics : du 1 au 31 décembre 2026.

Les agrégats retournés correspondent exactement
aux opérations enregistrées dans le journal bancaire.

Le rejeu du débit ne génère aucune nouvelle écriture.

## 8. Validation de la sécurité

| Fonctionnalité | CLIENT | ADVISOR |
|---|---|---|
| Consultation du compte personnel | 200 | Autorisé |
| Journal des opérations | 403 | 200 |
| Exécution des opérations | 403 | 200 |
| Consultation Analytics | 403 | 200 |

Les accès anonymes aux nouvelles routes ont également
été refusés lors de la campagne précédente.

Aucun JWT, mot de passe ou secret ne doit être conservé
dans les rapports ou le dépôt Git.

## 9. État Docker

- 14 conteneurs actifs et Healthy.
- Ebank et Analytics enregistrés dans Eureka.
- Kafka accessible sur le réseau interne.
- Volumes persistants pour Ebank, Kafka et Analytics.
- Customer Service non redémarré pendant la migration.

## 10. Intégrité finale

Après les tests :

- 15 comptes originaux inchangés.
- 1 compte fictif supplémentaire.
- 16 comptes au total.
- Solde du compte fictif : 1300 MAD.

Le compte fictif est conservé pour les prochains tests
des dashboards et des relevés bancaires.

## 11. Limites et travaux futurs

- Customer Service utilise encore une base H2 en mémoire.
- Kafka utilise un seul broker et une seule partition.
- Analytics utilise une seule instance.
- H2 fichier reste une solution de démonstration.
- La résolution dynamique des upstreams Nginx reste à traiter.
- L'exposition réseau des ports doit être revue.
- Les dashboards Angular seront réalisés aux phases 16 et 17.
- Les relevés Spring Batch seront réalisés aux phases 19 à 22.
- Une campagne globale de non-régression reste prévue.

## 12. Conclusion

Les fonctionnalités des phases 13 à 15 ont été validées
sur le déploiement Docker local.

Les 40 tests automatisés précédents et les 10 scénarios
fonctionnels réels sont réussis dans leurs périmètres respectifs.

La migration a préservé les 15 comptes originaux.

Verdict fonctionnel final : PASS.

La prochaine étape concerne les dashboards Analytics et Crédit.

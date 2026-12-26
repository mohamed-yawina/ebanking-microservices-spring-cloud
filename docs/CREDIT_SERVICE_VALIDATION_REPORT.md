# Phase 6 — Validation credit-service

Branche `feature/ebanking-v2`, baseline `404c54fd`. Périmètre : nouveau module Credit et sa configuration centralisée. Les services existants, le realm, Gateway, Angular et Compose sont hors périmètre de cette campagne.

## Campagne Maven complète

Exécution unique de la suite avec Maven 3.10.0 et **JDK 17.0.12**, Java release 17. PostgreSQL 17.12 réel dans un conteneur éphémère dédié, données de test en tmpfs, port local dynamique et schémas isolés `public`, `credit_service_test` et `credit_security_test`. Aucun serveur Credit déployé.

| Suite | PASS | FAIL | BLOCKED | Preuve |
|---|---:|---:|---:|---|
| CreditKeycloakRoleConverterTest | 2 | 0 | 0 | Conversion exclusive des rôles métier, claims mal formés |
| CreditModelTest | 5 | 0 | 0 | DTO, validations, mapper et cohérence des décisions |
| CreditPostgresMigrationTest | 1 | 0 | 0 | Flyway V1, contraintes PostgreSQL, JPA, index et recherches |
| CreditRealJwtTest | 12 | 0 | 0 | Vrai décodeur RSA/JWKS, JWT signés localement, service et base réels, Customer HTTP simulé |
| CreditRequestRestControllerTest | 9 | 0 | 0 | MockMvc, contextes et service simulés, validation, ProblemDetail et OpenAPI |
| CreditRequestServiceTest | 7 | 0 | 0 | Transactions, filtres, références, ownership et concurrence réelle PostgreSQL |
| CreditSimulatedJwtTest | 5 | 0 | 0 | MockMvc et authentifications JWT simulées ; contrôle RBAC |
| **Total** | **41** | **0** | **0** | Aucune exécution ignorée |

Les résultats historiques des missions 6.1–6.5 ne sont pas additionnés. Le packaging a initialement échoué hors ligne, après la réussite des 41 tests, en raison de dépendances du plugin Spring Boot absentes du cache local.

## Résultats fonctionnels et sécurité

- Migration Flyway V1 appliquée et validée sur PostgreSQL vierge de test. UUID, référence unique, montant numérique positif fini, durée positive, dates `TIMESTAMPTZ`, cohérence des états et métadonnées de décision, associations par identifiant métier et version optimiste JPA sont vérifiés.
- Création PENDING via contexte serveur, référence UUID, consultation propriétaire et recherche ADVISOR filtrée/paginée. Acceptation/refus depuis PENDING uniquement, refus motivé et conflits explicites. Deux décisions concurrentes sur la même ligne conduisent à un seul gagnant et à un conflit métier ; la version persistée est vérifiée.
- Les six routes REST, les entrées JSON, la pagination, les filtres statut/canal/période et les réponses 201/200/400/401/403/404/409/503 sont couvertes. Les identifiants injectés ne déterminent pas le contexte ; le canal ANGULAR est fixé côté serveur.
- Validation cryptographique réelle RS256 via JWKS local avec clés RSA de test, issuer exact, audience obligatoire, expiration et subject obligatoires et nbf contrôlé si présent. Signatures, algorithmes, claims invalides et rôles inconnus sont refusés. Les JWT Keycloak déployés restent à valider en phase 7.
- Propagation Feign du Bearer authentifié exclusivement vers `/customers/me` sur le serveur Customer simulé. Tests de non-propagation vers un autre client Feign, absence de redirection, coupure de connexion et HTTP 503 générique. Aucun accès inter-client ni modification de données lors d'une panne. Deux identités concurrentes restent isolées.
- Healthcheck public sans détails ; routes non déclarées refusées. OpenAPI est configuré et l'accès direct reste fermé par les règles HTTP actuelles.

## Audit Maven et sécurité Git

`dependency:list` a résolu 210 coordonnées distinctes (148 compile, 23 runtime, 39 test). Requêtes OSV `querybatch`, uniquement les coordonnées publiques Maven et leurs versions, au moment de l'audit : **210/210 réponses, 0 coordonnée signalée**. Aucun changement de dépendances. Périmètre : graphe applicatif résolu, hors plugins de build, JDK, couches OS et images Docker. Versions principales : Spring Boot 4.1.3, Spring Cloud 2025.1.4, Security 7.1.3, PostgreSQL JDBC 42.7.14, Flyway 12.4.0 et OpenAPI 3.0.2.

Contrôle des nouveaux fichiers source/configuration : aucun JWT littéral, clé privée, secret détecté selon les motifs recherchés ; paramètres de connexion fournis par variables d'environnement. Les mots de passe de test éphémères ne sont pas versionnés. Les fichiers temporaires et `target/` sont ignorés. `git diff --check` réussi.

## Réserves et phase 7

- Validation réelle de Keycloak, Customer Service, Gateway et des routes publiées à effectuer en phase 7. Les signatures RSA de test sont réelles ; le fournisseur JWKS et le service Customer sont des fixtures locales. Le rôle et l'identité ne sont pas validés avec des utilisateurs Keycloak déployés dans cette campagne.
- La base de crédit permanente reste à provisionner et à intégrer avec Compose. La persistance et les migrations ont été vérifiées sur PostgreSQL temporaire, sans conserver de données. L'intégration sécurisée Telegram reste future.
- Les dix conteneurs existants sont restés healthy et leurs IDs sont identiques avant/après la campagne. PostgreSQL temporaire arrêté et supprimé automatiquement ; aucun volume ou service existant n'a été supprimé.

## Packaging et verdict final

La reprise du packaging avec `-DskipTests` via Maven Central direct a échoué (accès aux descripteurs de trois dépendances du plugin). Le miroir public `https://repo1.maven.org/maven2` a permis de résoudre les artefacts manquants et de terminer le packaging avec une configuration Maven temporaire, sans changement du POM ni réexécution des tests.

JAR exécutable `credit-service/target/credit-service-0.0.1-SNAPSHOT.jar` (90 346 112 octets). Vérification du manifeste : `JarLauncher`, classe de démarrage `ma.emsi.creditservice.CreditServiceApplication`, Spring Boot 4.1.3 ; bytecode Java 17 (major 61), 157 bibliothèques embarquées et migration V1 présente. Aucun lancement du JAR.

**PASS : 41 tests réussis, 0 FAIL, 0 BLOCKED dans la suite ; packaging et audit applicatif Maven réussis.** Les validations de déploiement explicitement reportées à la phase 7 ne sont pas comptées dans les 41 tests. Aucune anomalie bloquante restante sur le périmètre de cette campagne.

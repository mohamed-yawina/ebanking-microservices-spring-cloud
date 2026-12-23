# Mission 4.9.9 — Sécurité et non-régression finale

Date : 23 décembre 2026 — branche `feature/ebanking-v2`.

**Sources et configuration validées. Déploiement des corrections BLOCKED en attente d'autorisation explicite de rebuild/recréation.**

## Résultats exécutés

| Contrôle | Réussis | Échecs | Observation |
|---|---:|---:|---|
| Gateway Maven | 83 | 0 | Autorisations, JWT RSA, rôles, CORS |
| Customer Maven | 59 | 0 | Ownership, CRUD, associations, JWT RSA |
| Ebank Maven | 56 | 0 | Ownership, Feign, JWT RSA, indisponibilité Customer |
| Chatbot Maven | 15 | 0 | Gemini HTTP simulé, injection, JWT, canaux Telegram/Discord |
| MCP Maven | 11 | 0 | Serveur stateless, droits, identité, propagation JWT |
| Callback PKCE Node | 1 | 0 | Capture redirect, state et fragment |
| Runner Node sur Keycloak réel | 7 | 0 | Discovery, PKCE S256, issuer, endpoints, JWKS, UserInfo 401 |
| Gateway réel, vérification ciblée | 9 | 0 | Health 200, absence/invalidation JWT 401 sur customers/accounts/chat, CORS local 200 et origine étrangère 403 |

**241 contrôles exécutés PASS, 0 FAIL.** Les 224 tests Maven ont été rejoués après résolution des versions corrigées (aucun skipped). Config et Discovery compilent. Les vérifications Gateway/Keycloak réelles portent sur les conteneurs déjà actifs. Aucun appel Gemini externe supplémentaire. Les campagnes E2E historiques sont conservées comme preuves des fonctionnalités existantes : [Keycloak](KEYCLOAK_TEST_REPORT.md), [Gateway/Customer](GATEWAY_CUSTOMER_E2E_REPORT.md), [Ebank](EBANK_E2E_REPORT.md), [Chatbot/MCP](CHATBOT_MCP_E2E_REPORT.md). Elles n'ont pas été relancées dans leur intégralité.

## Correction du refus MCP

`AiChatService.RequestToolCallback.failure()` renvoie désormais un objet JSON contenant uniquement le message générique de refus, compatible avec la sérialisation `functionResponse` de Spring AI. Le drapeau `toolFailed` reste actif et impose toujours le message de refus final, même si le modèle simule une réponse bancaire inventée. Les contrôles de rôles, d'ownership et de propagation JWT sont préservés.

Le test `realGeminiHttpInjectionCannotEscalateOrReadForeignCustomer` utilise le vrai SDK Gemini dirigé vers une destination HTTP locale simulée. Il confirme deux requêtes modèle lors d'un refus de propriété, la présence du seul objet générique en deuxième requête, l'absence de données étrangères et le message final de consultation refusée. Le test du transport vérifie l'absence de JWT utilisateur et des secrets fictifs dans les requêtes modèle. Une tentative d'appeler un outil absent du catalogue autorisé reste refusée en amont (503 générique, aucun appel MCP). La correction vise précisément la sérialisation du refus d'un outil MCP autorisé mais interdit sur la ressource. Le comportement réel après déploiement de la correction reste à vérifier.

## Migration Node

Newman et son arbre transitif ont été supprimés de `tests/package.json` et du lockfile. Les sept assertions publiques Postman sont reproduites avec `fetch`, délais bornés et refus des redirections. Les collections Postman restent disponibles. Les options CLI existantes, la capture PKCE Playwright, les tests JWT et les campagnes sectorielles sont conservés. `-PublicOnly` exécute les assertions publiques sans ouverture de navigateur ni écriture dans les rapports historiques.

La réinstallation locale `npm ci` a confirmé un seul paquet direct (`playwright-core` 1.58.2). `npm audit --package-lock-only` indique 0 vulnérabilité du runner, contre 20 signalées historiquement avec Newman. Angular audité en lecture seule, conformément à son exclusion des modifications.

## Audit des dépendances

Résolution Maven des sept modules et consultation de la base OSV par lots avec les seules coordonnées publiques (versions résolues, scopes compile/runtime/test/provided). Audit initial : 385 coordonnées distinctes, 7 coordonnées vulnérables. Après mises à jour compatibles : **373 coordonnées distinctes, 0 signalement OSV**. Les sept POM utilisent Spring Boot 4.1.3, Spring Cloud 2025.1.4 et Java 17. Les overrides de dépendances restent limités aux correctifs nécessaires.

| Dépendance vulnérable initiale | Version résolue finale | Avis |
|---|---|---|
| Spring Boot Security 4.1.2 | 4.1.3 | [CVE-2026-59414](https://github.com/advisories/GHSA-qrf8-rpgm-gx6r) |
| Tomcat Embed Core 11.0.27 | 11.0.29 | [CVE-2026-118028](https://github.com/advisories/GHSA-hjgg-fgrg-v37h) |
| Guava 33.4.0-android et 33.0.0-jre | 33.7.2-android et 33.7.2-jre | [CVE-2026-102554](https://github.com/advisories/GHSA-xxph-c9ww-hj94) |
| Bouncy Castle 1.81.1 | 1.85.2 via alignement Cloud | [CVE-2026-8763](https://github.com/advisories/GHSA-9pwp-9qqc-pr26), [CVE-2026-12860](https://github.com/advisories/GHSA-cggx-vw4r-j93f), [CVE-2026-5598](https://github.com/advisories/GHSA-p93r-85wp-75v3), [CVE-2026-13506](https://github.com/advisories/GHSA-qp49-qgx5-5m26) |
| Apache HttpClient 4.5.3 | 4.5.14 | [CVE-2020-13956](https://github.com/advisories/GHSA-7r82-7xv7-xcpj) |
| Spring Cloud Context 5.0.2 | 5.0.4 | [CVE-2026-59284](https://github.com/advisories/GHSA-9w5v-hq8q-c6h7) |

Les versions correctives ont été vérifiées sur Maven Central puis résolues et testées. Aucun `npm audit fix --force`, aucune migration majeure. Ce résultat OSV concerne les dépendances des POM et les versions résolues au moment de l'audit ; il ne constitue pas un audit des couches OS des images Docker. Les images existantes peuvent encore contenir les versions historiques jusqu'au déploiement.

### Vulnérabilités restantes

| Périmètre | Résultat | Détail |
|---|---|---|
| Runner npm | PASS | 0 signalement |
| Maven après correction | PASS | 0 coordonnée signalée |
| Angular (hors modification) | BLOCKED | 4 signalements : `@angular/build` critique (transitif), `vite` critique ([GHSA-p4f5-76q4-ffq7](https://github.com/advisories/GHSA-p4f5-76q4-ffq7)), `domutils` élevé ([avis](https://github.com/advisories/GHSA-42h4-gpjh-8xhf)), `semver` modéré ([GHSA-rfgr-cjwv-66j6](https://github.com/advisories/GHSA-rfgr-cjwv-66j6)). L'audit npm indique qu'une correction est disponible ; aucun changement Angular effectué. |
| Images Docker déployées | BLOCKED | Corrections Maven à intégrer aux images lors d'un déploiement autorisé. |

## Secrets, JWT et Docker

- Contrôle Git des fichiers suivis et non ignorés : 199 fichiers texte analysés, 0 motif de JWT décodable, clé privée ou token technique identifiable. Aucun `.env` réel, fichier de clés, `node_modules`, `target` ou `.tmp` suivi ; exclusions vérifiées. Aucun historique trouvé pour les chemins `.env` vérifiés. Contrôle par motifs, sans lire les valeurs de `.env` ni prétendre couvrir tous les secrets possibles.
- Cinq configurations JWT cohérentes : issuer public exact, JWKS interne, audience `ebanking-api`, RS256 ; tests de signature, expiration, `sub`, `nbf`, CORS et ownership validés par la non-régression. Les tests Feign/MCP conservent les JWT d'origine dans les headers prévus et vérifient l'isolation. Les tests de secrets du modèle utilisent des valeurs synthétiques, sans inspection du HTTPS réel de Gemini.
- Ports internes cibles 8761, 8888, 8081, 8082 restreints à `127.0.0.1` dans `compose.yaml` pour préserver les tests locaux. Chatbot 8084, MCP 8085 et PostgreSQL restent internes. Les accès Gateway et Angular restent publiés. `docker compose --env-file .env -f compose.yaml config --quiet` réussi. Docker actuel : 10/10 conteneurs healthy, port Keycloak déjà loopback, Chatbot/MCP sans publication ; les quatre ports internes historiques restent sur toutes les interfaces jusqu'à recréation. Customer/Ebank utilisent H2 mémoire, une recréation peut réinitialiser leurs données et les identifiants de comptes. Aucun déploiement automatique sans autorisation.

## Commandes de reproduction

```powershell
npm.cmd ci --prefix tests
npm.cmd audit --package-lock-only --prefix tests
npm.cmd audit --package-lock-only --prefix ebanking-angular
node --test tests/scripts/test-pkce-callback.cjs
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -PublicOnly
mvn.cmd -f gateway-service/pom.xml '-Dtest=KeycloakRoleConverterTest,GatewayJwtValidationTest,GatewayAuthorizationTest' test
mvn.cmd -f customer-service/pom.xml '-Dtest=KeycloakRoleConverterTest,CustomerJwtValidationTest,CustomerAuthorizationTest' test
mvn.cmd -f ebank-service/pom.xml '-Dtest=KeycloakRoleConverterTest,EbankJwtValidationTest,EbankAuthorizationTest' test
mvn.cmd -f ai-chatbot-service/pom.xml '-Dtest=ChatbotSecurityTest,TelegramBankingAccessTest,DiscordBankingAccessTest' test
mvn.cmd -f mcp-server-service/pom.xml '-Dtest=McpSecurityTest' '-Debanking.test.chatbot-transport=true' test
mvn.cmd -f config-service/pom.xml compile
mvn.cmd -f discovery-service/pom.xml compile
git diff --check
```

Audit Maven : `mvn.cmd -f <module>/pom.xml dependency:list -DoutputFile=<fichier>` pour les sept modules, puis requêtes `https://api.osv.dev/v1/querybatch` (écosystème `Maven`, nom `groupId:artifactId`, version résolue). L'API n'a reçu aucune donnée bancaire ni aucun secret.

Validation après autorisation de déploiement Chatbot uniquement, à lancer depuis `ebanking-docker/` :

```powershell
docker compose --env-file .env -f compose.yaml build ai-chatbot-service
docker compose --env-file .env -f compose.yaml up -d --no-deps ai-chatbot-service
```

Puis depuis la racine, après healthcheck, campagne ciblée avec un seul appel Chatbot Gemini :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300 -ChatbotMcp -ChatbotMcpRetry
```

Ne pas recréer Customer/Ebank tant que l'impact H2 n'a pas été accepté. Application des ports et corrections des autres images à planifier lors d'un redéploiement autorisé.

**Bilan : 241 PASS, 0 FAIL, 3 BLOCKED** (remédiation Angular, activation des corrections et ports sur les conteneurs existants, validation réelle Gemini après rebuild Chatbot). `git diff --check` et `git status --short` vérifiés. Aucun rebuild, redémarrage, commit ou push effectué lors de cette campagne en l'absence d'une autorisation de déploiement.

## Clôture après autorisation de déploiement

La campagne ci-dessus est historique. L'autorisation explicite de reconstruire et recréer les sept services Maven a ensuite été donnée. Les sept images ont été reconstruites séquentiellement, puis les sept services recréés avec `--no-deps --no-build --force-recreate --wait`, dans l'ordre Discovery, Config, Customer, Ebank, Gateway, MCP, Chatbot. Chaque build et chaque attente de santé a réussi (7/7 + 7/7). Les IDs des conteneurs Keycloak et PostgreSQL et leurs montages ont été comparés avant/après et sont identiques. Aucun prune, volume supprimé, commit ou push.

| Contrôle complémentaire | Résultat | Observations |
|---|---|---|
| Inventaire avant recréation, PKCE réel ADVISOR | 35 PASS | Trois profils conformes au seed, quinze comptes (cinq par client), associations configurées. Empreintes SHA-256 des inventaires et associations seules dans un fichier temporaire ignoré par Git, sans données brutes ni JWT. |
| Recréation et réseau | PASS | 10/10 conteneurs healthy. Publications 8761, 8888, 8081, 8082 uniquement sur 127.0.0.1 ; Keycloak 8180 loopback ; 8084/8085 non publiés, PostgreSQL interne. Gateway et Angular restent publiés comme prévu. |
| Inventaire après recréation et E2E ciblée native | 86 PASS | Trois profils identiques, mêmes associations Keycloak, quinze comptes régénérés (cinq par client). IDs et soldes Ebank ont changé conformément au seed aléatoire H2 en mémoire ; ils ne sont pas identiques avant/après. JWT réels des trois utilisateurs obtenus via PKCE S256 et runner natif. Profils propres 200, comptes propres 200, détails étrangers 403 via Gateway et accès directs ; arguments MCP falsifiés et traversal refusés. |
| Gemini réel après correction | PASS (inclus dans les 86) | Une seule requête Chatbot d'injection, HTTP 200 avec refus et absence de fuite vérifiée. Le test déterministe précédent prouve la sérialisation JSON du refus MCP ; la réponse réelle confirme le comportement final, sans inspection du trafic fournisseur ni attribution certaine d'un appel d'outil interne. |
| Angular | BLOCKED / reporté phase 5 | Quatre vulnérabilités npm déjà identifiées (deux critiques, une élevée, une modérée) conservées, aucune correction prétendue. |

Les deux nouvelles campagnes ont été exécutées avec les options `-ChatbotMcp -ChatbotMcpRetry -DeploymentBefore` puis `-ChatbotMcp -ChatbotMcpRetry -DeploymentAfter`. La première se limite à ADVISOR et à l'inventaire ; la seconde vérifie les deux CLIENT ainsi que l'unique requête Gemini réelle. Les matrices observées se trouvent dans [CHATBOT_MCP_E2E_REPORT.md](CHATBOT_MCP_E2E_REPORT.md). Les historiques 241 contrôles de la campagne initiale ne sont pas relancés.

**Bilan final : 362 PASS cumulés (241 + 35 + 86), 0 FAIL, 1 BLOCKED reporté à la phase 5 (Angular).** Déploiement Maven, restriction des ports et validation réelle Gemini résolus. `git diff --check` réussi. Les sept images corrigées sont actives ; l'audit OSV des dépendances Maven résolues reste à zéro signalement. Aucun audit des couches OS des images n'est revendiqué.

# E-Banking V2 — Validation finale Phase 4

Branche `feature/ebanking-v2` — 23 décembre 2026. Consolidation des missions 4.1 à 4.9.9, à partir des rapports existants. Aucun test relancé pour cette consolidation.

## Verdict

**Backend — VALIDÉ pour le périmètre de développement de la phase 4.** L'authentification et les autorisations ont été vérifiées sur les services déployés avec de vrais JWT Keycloak, complétées par des tests déterministes des signatures, des contrôles métier, des transports et des scénarios d'échec. Les corrections de dépendances Maven et de refus MCP sont déployées ; la dernière vérification Docker a confirmé 10/10 conteneurs healthy. Les intégrations Angular, les données persistantes et les conditions d'exploitation en production restent hors de cette validation.

## Sécurité Backend validée

| Périmètre (missions 4.1–4.8) | Mécanismes et preuves |
|---|---|
| OAuth2 Resource Server et JWT | Spring Boot 4.1.3, validation RS256 via JWKS Keycloak, issuer exact `http://localhost:8180/realms/ebanking-realm`, audience `ebanking-api`, `exp` obligatoire, `sub` non vide et validation de `nbf` si présent. JWKS interne via `http://keycloak:8080`. Requêtes sans JWT, JWT invalides et naturellement expirés refusées (401). |
| Rôles et Gateway | Conversion exclusive de `realm_access.roles` en `ROLE_CLIENT` et `ROLE_ADVISOR`, API stateless, Gateway WebFlux, microservices Servlet, routes déclarées explicitement, refus par défaut, CORS local Angular, healthchecks publics sans détails sensibles. |
| Customer et ownership | Identifiant métier conservé, association unique au `sub` administrée par `CUSTOMER_KEYCLOAK_ASSOCIATIONS`, `/customers/me`, contrôle de propriété, absence d'association interdite, protection de `keycloakSubject` dans CRUD ordinaire. [Customer Security](CUSTOMER_SECURITY.md). |
| Ebank et OpenFeign | Contrôle de propriété à partir de Customer `/me`; propagation du JWT authentifié dans le client Feign dédié, refus hors propriété (403), aucune identité de secours. Panne Customer réelle : huit réponses 503 sans divulgation, reprise 200 après restauration. [Ebank Security](EBANK_SECURITY.md). |
| Chatbot et MCP | Transport HTTP MCP stateless, client propre à chaque requête, JWT en headers des appels internes, sept outils avec droits et ownership vérifiés. Tests simultanés des identités, refus des arguments et métadonnées forgés. Refus MCP compatible JSON et protection contre les réponses inventées après un échec d'outil. Telegram/Discord refusent les opérations bancaires sans identité vérifiée (tests locaux). [Architecture Chatbot/MCP](CHATBOT_MCP_SECURITY.md). |

## Résultats consolidés et règle de comptage

Le dernier passage de non-régression est la référence pour les suites automatisées. **224 tests Maven distincts exécutés lors de ce passage, 0 FAIL, 0 SKIPPED** : Gateway 83, Customer 59, Ebank 56, Chatbot/canaux 15, MCP 11. Config et Discovery compilés. Le test Node de callback PKCE a également réussi. Les anciennes exécutions Maven, dont les 220 tests initiaux et les compléments de la mission 4.9.8, ne sont pas ajoutées à ces chiffres.

Les résultats des campagnes E2E ci-dessous sont présentés séparément. Les prérequis Keycloak et contrôles HTTP répétés sont inclus dans les rapports d'origine ; leur addition ne représenterait pas un nombre de tests indépendants. Aucun total global artificiel n'est calculé.

| Mission et rapport | Exécutions observées | Statut de clôture |
|---|---|---|
| [4.9.5 Keycloak](KEYCLOAK_TEST_REPORT.md) | 51 PASS, 0 FAIL, 0 BLOCKED | Réussie : PKCE réel pour les trois comptes, signatures et claims, associations et expiration. |
| [4.9.6 Gateway/Customer](GATEWAY_CUSTOMER_E2E_REPORT.md) | 164 PASS, 0 FAIL, 0 BLOCKED | Réussie : rôles, CRUD temporaire, accès directs et CORS ; cinq clients temporaires supprimés. |
| [4.9.7 Ebank/Feign](EBANK_E2E_REPORT.md) | 367 PASS, 0 FAIL, 1 BLOCKED initial ; complément 99 PASS, 0 FAIL, 0 BLOCKED | Blocage de panne résolu : propriété, concurrence Feign (24 contrôles), comptes temporaires supprimés, Circuit Breaker et restauration vérifiés. |
| [4.9.8 Chatbot/MCP](CHATBOT_MCP_E2E_REPORT.md) | 107 PASS/5 FAIL initiaux ; reprise 69 PASS/0 FAIL/1 BLOCKED ; trois nouveaux tests déterministes PASS | Quatre échecs de validation du runner corrigés puis vérifiés. Le 503 d'injection a été reproduit en simulation ; le correctif et la reprise réelle sont validés en 4.9.9. Les tests déterministes sont repris dans le dernier passage Maven. |
| [4.9.9 Non-régression](SECURITY_REGRESSION_REPORT.md) | 241 PASS initiaux (224 Maven déjà comptés, 1 Node déjà cité, 7 OIDC réels, 9 Gateway réels) ; inventaire avant déploiement 35 PASS ; E2E après déploiement 86 PASS | Aucun FAIL final. Les deux campagnes de déploiement sont rapportées ici uniquement, bien que leurs matrices figurent dans le rapport Chatbot/MCP. Un BLOCKED reporté à la phase 5 (Angular). |

Les anciens FAIL/BLOCKED sont conservés dans les rapports sources ; seuls les contrôles effectivement réexécutés sont considérés résolus. Le cumul d'exécutions de la mission 4.9.9 (362) inclut des répétitions et ne s'ajoute pas à la matrice ci-dessus.

## Validation réelle du déploiement

- Keycloak 26.4.7 : Authorization Code + PKCE S256 réel pour `client1`, `client2`, `advisor1`. JWT authentiques, trois sujets distincts, UserInfo 200, associations Client 1 et 2 confirmées avant/après déploiement. Newman retiré ; sept assertions publiques migrées vers Node `fetch`, navigateur isolé via Playwright, JWT exclusivement en mémoire.
- Gemini : consultations ADVISOR et CLIENT réelles conformes et concurrence des deux CLIENT dans la campagne 4.9.8. Après correction JSON MCP et reconstruction, une requête d'injection ciblée a donné HTTP 200 avec refus sans fuite observée. Les transports HTTP simulés avec le vrai SDK ont établi la confidentialité des credentials synthétiques et la sérialisation des refus ; ils ne constituent pas une interception des échanges HTTPS réels.
- Docker : sept images Maven corrigées reconstruites et conteneurs recréés séquentiellement. Dernière observation 10/10 healthy ; Keycloak et PostgreSQL mêmes conteneurs et montages. Ports 8761, 8888, 8081 et 8082 sur `127.0.0.1`, Chatbot 8084 et MCP 8085 internes, PostgreSQL interne, Keycloak 8180 loopback. Gateway et Angular publiés comme prévu. Aucun volume supprimé.
- Dépendances : audit OSV final sur 373 coordonnées Maven résolues, zéro signalement ; audit npm du runner natif, zéro signalement. Les sept POM et les images correspondantes ont été mis à jour. Voir les avis, versions correctives et modalités d'audit dans le [rapport 4.9.9](SECURITY_REGRESSION_REPORT.md).

## Réserves restantes

- H2 en mémoire : trois profils Customer et associations Keycloak identiques après recréation, quinze comptes de démonstration régénérés avec de nouveaux IDs et soldes. La persistance des comptes et données métier devra être traitée pour une exploitation durable.
- Angular : quatre signalements npm restent ouverts (`@angular/build` et `vite` critiques, `domutils` élevé, `semver` modéré), remédiation et intégration OIDC reportées à la phase 5.
- Les contrôles déterministes du modèle, des canaux Telegram/Discord, des transports isolés et de certains échecs interservices utilisent des fixtures. Le trafic HTTPS réellement reçu par Gemini n'a pas été inspecté ; le refus réel et l'absence de fuite observable ont été vérifiés. L'association bancaire Telegram/Discord est hors périmètre immédiat.
- L'audit par motifs de secrets et l'audit de dépendances n'équivalent pas à une certification exhaustive ; les couches OS des images Docker n'ont pas été auditées. Mode Keycloak `start-dev`, réseau HTTP interne et H2 réservés au contexte de développement. Import du realm sur base vierge non testé en phase 3.

**Conclusion : la phase 4 Backend peut être clôturée et la phase 5 engagée avec les réserves explicites ci-dessus.**

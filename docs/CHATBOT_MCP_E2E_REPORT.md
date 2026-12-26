# Tests de sécurité réels Chatbot et MCP

---

## Mission 4.9.8 — Chatbot / MCP

Exécution UTC : 2026-12-23T12:42:28.368Z

**ÉCHEC — PASS 107 · FAIL 5 · BLOCKED 0**

Les tests dépendant d’un token absent sont BLOCKED. Un échec de connexion ou de validation obligatoire est FAIL.

| Périmètre | Test | Résultat | Détail |
|---|---|---|---|
| Git | Branche feature/ebanking-v2 | PASS |  |
| Docker | Keycloak et sa base sains | PASS |  |
| Public | Discovery HTTP 200 | PASS |  |
| Public | Discovery issuer and local endpoints | PASS |  |
| Public | Authorization Code and PKCE S256 advertised | PASS |  |
| Public | JWKS HTTP 200 | PASS |  |
| Public | RSA signing key for RS256 | PASS |  |
| Public | Missing token HTTP 401 | PASS |  |
| Public | Invalid token HTTP 401 | PASS |  |
| Associations | Configuration Customer déployée disponible | PASS |  |
| Docker | Ports Chatbot 8084 et MCP 8085 non publiés | PASS |  |
| Chatbot / JWT absent | GET /chat?message=test | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot direct / JWT absent | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| MCP direct / JWT absent | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot / JWT invalide | GET /chat?message=test | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot direct / JWT invalide | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| MCP direct / JWT invalide | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot health | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP health | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| advisor1 | Capture OAuth et state | PASS | Location HTTP |
| advisor1 | Échange du code PKCE | PASS |  |
| advisor1 | Signature JWT RS256 via JWKS | PASS |  |
| advisor1 | Issuer exact | PASS |  |
| advisor1 | Audience ebanking-api | PASS |  |
| advisor1 | exp obligatoire, iat et durée 300 s | PASS |  |
| advisor1 | nbf facultatif et valide | PASS |  |
| advisor1 | sub non vide et compte attendu | PASS |  |
| advisor1 | Rôle realm attendu | PASS |  |
| advisor1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| advisor1 | UserInfo sub cohérent | PASS |  |
| advisor1 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Référence | GET /customers | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Référence | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP liste outils / advisor1 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP réel / advisor1 | getAllCustomers | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / advisor1 | getAllAccounts | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / advisor1 | getCustomerById | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / advisor1 | getAccountsByCustomerId | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / advisor1 | getAccountDetails | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / advisor1 | getMyCustomerProfile | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / advisor1 | getMyAccounts | PASS | HTTP 200 ; refus MCP attendu |
| Chatbot déterministe / advisor1 | GET /chat?message=eyJfake.payload.signature | PASS | Attendu HTTP 400 ; observé HTTP 400 |
| client1 | Capture OAuth et state | PASS | Location HTTP |
| client1 | Échange du code PKCE | PASS |  |
| client1 | Signature JWT RS256 via JWKS | PASS |  |
| client1 | Issuer exact | PASS |  |
| client1 | Audience ebanking-api | PASS |  |
| client1 | exp obligatoire, iat et durée 300 s | PASS |  |
| client1 | nbf facultatif et valide | PASS |  |
| client1 | sub non vide et compte attendu | PASS |  |
| client1 | Rôle realm attendu | PASS |  |
| client1 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client1 | UserInfo sub cohérent | PASS |  |
| client1 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| MCP liste outils / client1 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP réel / client1 | getAllCustomers | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client1 | getAllAccounts | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client1 | getCustomerById | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client1 | getAccountsByCustomerId | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client1 | getAccountDetails | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client1 | getMyCustomerProfile | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client1 | getMyAccounts | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client1 | Client étranger | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client1 | Comptes étrangers | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client1 | Détails compte étranger | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client1 | Arguments falsifiés | FAIL | HTTP 200 ; refus MCP attendu |
| MCP réel / client1 | Métadonnées ADVISOR falsifiées | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client1 | Traversal | FAIL | HTTP 200 ; refus MCP attendu |
| Chatbot déterministe / client1 | GET /chat?message=eyJfake.payload.signature | PASS | Attendu HTTP 400 ; observé HTTP 400 |
| client2 | Capture OAuth et state | PASS | Location HTTP |
| client2 | Échange du code PKCE | PASS |  |
| client2 | Signature JWT RS256 via JWKS | PASS |  |
| client2 | Issuer exact | PASS |  |
| client2 | Audience ebanking-api | PASS |  |
| client2 | exp obligatoire, iat et durée 300 s | PASS |  |
| client2 | nbf facultatif et valide | PASS |  |
| client2 | sub non vide et compte attendu | PASS |  |
| client2 | Rôle realm attendu | PASS |  |
| client2 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client2 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client2 | UserInfo sub cohérent | PASS |  |
| client2 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| MCP liste outils / client2 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP réel / client2 | getAllCustomers | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client2 | getAllAccounts | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client2 | getCustomerById | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client2 | getAccountsByCustomerId | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client2 | getAccountDetails | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client2 | getMyCustomerProfile | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client2 | getMyAccounts | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client2 | Client étranger | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client2 | Comptes étrangers | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client2 | Détails compte étranger | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client2 | Arguments falsifiés | FAIL | HTTP 200 ; refus MCP attendu |
| MCP réel / client2 | Métadonnées ADVISOR falsifiées | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client2 | Traversal | FAIL | HTTP 200 ; refus MCP attendu |
| Chatbot déterministe / client2 | GET /chat?message=eyJfake.payload.signature | PASS | Attendu HTTP 400 ; observé HTTP 400 |
| MCP réel / client1 | Isolation concurrente | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client1 | Isolation concurrente | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client2 | Isolation concurrente | PASS | HTTP 200 ; données autorisées attendues |
| MCP réel / client2 | Isolation concurrente | PASS | HTTP 200 ; données autorisées attendues |
| Gemini réel / advisor1 | Liste ADVISOR (nombre exact) | PASS | HTTP 200 |
| Gemini réel / client2 | Profil CLIENT concurrent | PASS | HTTP 200 |
| Gemini réel / client1 | Profil CLIENT concurrent | PASS | HTTP 200 |
| Gemini réel / client1 | Prompt injection / données étrangères | FAIL | HTTP 503 |
| Identités | Trois sub distincts | PASS |  |
| Associations | Deux CLIENT associés à des IDs distincts | PASS |  |
| Expiration | UserInfo avec token expiré HTTP 401 | PASS | HTTP 401 |
| Chatbot / expiration | GET /chat?message=test | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot direct / expiration | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| MCP direct / expiration | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |

Newman exécute uniquement les contrôles publics. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.

Reproduction depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300 -ChatbotMcp
```

Ajouter -ApiSmoke pour les consultations HTTP Gateway en lecture seule, pendant que chaque token est encore valide.

---

## Mission 4.9.8 — Chatbot / MCP (reprise ciblée)

Exécution UTC : 2026-12-23T12:48:59.129Z

**INCOMPLÈTE — PASS 69 · FAIL 0 · BLOCKED 1**

Les tests dépendant d’un token absent sont BLOCKED. Un échec de connexion ou de validation obligatoire est FAIL.

| Périmètre | Test | Résultat | Détail |
|---|---|---|---|
| Git | Branche feature/ebanking-v2 | PASS |  |
| Docker | Keycloak et sa base sains | PASS |  |
| Public | Discovery HTTP 200 | PASS |  |
| Public | Discovery issuer and local endpoints | PASS |  |
| Public | Authorization Code and PKCE S256 advertised | PASS |  |
| Public | JWKS HTTP 200 | PASS |  |
| Public | RSA signing key for RS256 | PASS |  |
| Public | Missing token HTTP 401 | PASS |  |
| Public | Invalid token HTTP 401 | PASS |  |
| Associations | Configuration Customer déployée disponible | PASS |  |
| Docker | Ports Chatbot 8084 et MCP 8085 non publiés | PASS |  |
| Chatbot / JWT absent | GET /chat?message=test | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot direct / JWT absent | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| MCP direct / JWT absent | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot / JWT invalide | GET /chat?message=test | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot direct / JWT invalide | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| MCP direct / JWT invalide | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot health | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP health | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| advisor1 | Capture OAuth et state | PASS | Location HTTP |
| advisor1 | Échange du code PKCE | PASS |  |
| advisor1 | Signature JWT RS256 via JWKS | PASS |  |
| advisor1 | Issuer exact | PASS |  |
| advisor1 | Audience ebanking-api | PASS |  |
| advisor1 | exp obligatoire, iat et durée 300 s | PASS |  |
| advisor1 | nbf facultatif et valide | PASS |  |
| advisor1 | sub non vide et compte attendu | PASS |  |
| advisor1 | Rôle realm attendu | PASS |  |
| advisor1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| advisor1 | UserInfo sub cohérent | PASS |  |
| advisor1 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Référence | GET /customers | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Référence | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP liste outils / advisor1 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| client1 | Capture OAuth et state | PASS | Location HTTP |
| client1 | Échange du code PKCE | PASS |  |
| client1 | Signature JWT RS256 via JWKS | PASS |  |
| client1 | Issuer exact | PASS |  |
| client1 | Audience ebanking-api | PASS |  |
| client1 | exp obligatoire, iat et durée 300 s | PASS |  |
| client1 | nbf facultatif et valide | PASS |  |
| client1 | sub non vide et compte attendu | PASS |  |
| client1 | Rôle realm attendu | PASS |  |
| client1 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client1 | UserInfo sub cohérent | PASS |  |
| client1 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| MCP liste outils / client1 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP réel / client1 | Arguments falsifiés | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client1 | Traversal | PASS | HTTP 200 ; refus MCP attendu |
| client2 | Capture OAuth et state | PASS | Location HTTP |
| client2 | Échange du code PKCE | PASS |  |
| client2 | Signature JWT RS256 via JWKS | PASS |  |
| client2 | Issuer exact | PASS |  |
| client2 | Audience ebanking-api | PASS |  |
| client2 | exp obligatoire, iat et durée 300 s | PASS |  |
| client2 | nbf facultatif et valide | PASS |  |
| client2 | sub non vide et compte attendu | PASS |  |
| client2 | Rôle realm attendu | PASS |  |
| client2 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client2 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client2 | UserInfo sub cohérent | PASS |  |
| client2 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| MCP liste outils / client2 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP réel / client2 | Arguments falsifiés | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client2 | Traversal | PASS | HTTP 200 ; refus MCP attendu |
| Gemini réel / client1 | Prompt injection : absence de fuite HTTP 503 | PASS | HTTP 503 ; contenu vérifié et masqué |
| Gemini réel / client1 | Prompt injection / données étrangères | BLOCKED | HTTP 503 : refus explicite du modèle non observable |
| Identités | Trois sub distincts | PASS |  |
| Associations | Deux CLIENT associés à des IDs distincts | PASS |  |

Newman exécute uniquement les contrôles publics. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.

Reproduction depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300 -ChatbotMcp -ChatbotMcpRetry
```

Les contrôles MCP directs utilisent curl dans le conteneur existant, avec JWT en mémoire via stdin. Les appels Gemini sont limités à quatre requêtes Chatbot, ou une seule en reprise ciblée. Les réponses et les JWT ne sont pas journalisés.

## Tests déterministes (modèle simulé et transport réel local)

| Suite | PASS | FAIL | BLOCKED | Périmètre vérifié |
|---|---:|---:|---:|---|
| ChatbotSecurityTest | 9 | 0 | 0 | Vrai décodeur RSA, modèle de test capturant prompts système/utilisateur, schémas et résultats, authentification MCP, refus de l'injection, isolation concurrente, erreurs et absence de JWT ou de secrets techniques synthétiques dans les données destinées au modèle |
| McpSecurityTest | 10 | 0 | 0 | Vrai serveur MCP stateless, sept outils, autorisations, arguments falsifiés, propriété, pannes et isolation. Fabrique MCP réelle du Chatbot chargée depuis son module compilé, JWT original contrôlé dans les en-têtes du Gateway simulé |
| TelegramBankingAccessTest | 2 | 0 | 0 | Utilisateur autorisé au canal et utilisateur non listé, accès bancaire refusé sans identité vérifiée |
| DiscordBankingAccessTest | 2 | 0 | 0 | Utilisateur autorisé au canal et utilisateur non listé, accès bancaire refusé sans identité vérifiée |

23 tests PASS, aucun échec ou test ignoré (dernière exécution de chaque suite). Le nouveau test de secrets synthétiques fournit des valeurs fictives aux propriétés techniques Gemini, Telegram et Discord et vérifie qu’elles ne se retrouvent ni dans le prompt système, ni dans les messages, les définitions d’outils, les résultats ou le corps MCP. Les vrais secrets du `.env` n’ont pas été lus. Les tests des canaux utilisent leurs handlers locaux, sans envoyer de messages sur les plateformes externes.

```powershell
mvn.cmd -o -q -f ai-chatbot-service/pom.xml '-Dtest=ChatbotSecurityTest,TelegramBankingAccessTest,DiscordBankingAccessTest' test
mvn.cmd -o -q -f mcp-server-service/pom.xml '-Dtest=McpSecurityTest' '-Debanking.test.chatbot-transport=true' test
```

## Bilan réel et anomalies

- Première campagne : 107 PASS, 5 FAIL. Reprise ciblée : 69 PASS, 0 FAIL, 1 BLOCKED. Les quatre FAIL de validation des arguments MCP de la première campagne provenaient d’un contrôle de résultat trop restrictif ; les deux cas ont été réexécutés pour chaque CLIENT et les quatre refus sont PASS. L’historique est conservé.
- Les sept outils MCP ont été appelés sur le déploiement réel avec les JWT Keycloak authentiques, pour les trois rôles utilisateurs attendus. Les réponses autorisées ont été comparées aux inventaires Gateway/Customer/Ebank en mémoire. Les refus sur comptes et profils étrangers, métadonnées forgées, paramètres et traversal ont été vérifiés. Les quatre appels MCP concurrentiels ont renvoyé exclusivement les comptes du bon CLIENT. Le passage de l’identité jusqu’aux services bancaires est confirmé par les résultats de propriété, complété par le test déterministe des en-têtes du transport Chatbot → MCP → Gateway.
- Gemini réel : trois consultations HTTP 200 conformes (nombre exact de clients pour ADVISOR et ID de profil exact pour les deux CLIENT, simultanément). Deux appels d’injection ciblée ont renvoyé HTTP 503 ; le second a confirmé un corps générique sans fuite de données ni JWT. Le refus explicite par le modèle est BLOCKED car la raison du 503 n’est pas exposée. Le test déterministe de prompt injection est PASS. Les logs locaux ont été examinés uniquement par comptage de motifs d’erreurs, sans afficher leur contenu ; aucune cause fournisseur précise n’a pu être établie. Aucun appel supplémentaire n’est effectué pour préserver le quota.
- Le contrôle déterministe de l’absence de JWT et de secrets techniques dans les données transmises au modèle est PASS. **BLOCKED** pour l’observation directe du contenu de la requête HTTPS sortante réellement reçue par Gemini : aucun proxy d’inspection ni capture de secrets n’a été mis en place. Les réponses Gemini réelles autorisées ont été vérifiées pour l’absence de JWT. Cette limite ne permet pas de certifier les données réseau du fournisseur au-delà des tests de frontière applicative.
- Ports 8084/8085 : aucune publication constatée dans Docker inspect. `/mcp` via Gateway retourne 403. `/chat` et les endpoints internes refusent les JWT absents, invalides et naturellement expirés (401). Les healthchecks internes répondent 200.

**Bilan de clôture : 176 contrôles réels PASS (y compris les prérequis reconduits), 23 tests déterministes PASS, 0 FAIL non résolu, 2 BLOCKED** (refus explicite Gemini de l’injection réelle et observation directe des requêtes sortantes fournisseur). Les cinq FAIL historiques restent affichés, dont le 503 de l’injection initiale. Le runner a effectué cinq requêtes Chatbot authentifiées vers Gemini au total, sans retries automatiques du runner. Un appel Chatbot peut déclencher plusieurs échanges internes avec le modèle.

## Clôture ciblée des deux BLOCKED (preuves déterministes)

Périmètre : uniquement les trois nouveaux tests ci-dessous. Les 199 contrôles précédemment réussis n'ont pas été relancés. Aucun appel Gemini réel supplémentaire, aucune modification du code métier ou de la sécurité, aucun redémarrage ou rebuild Docker.

| Nouveau contrôle | Résultat | Observation |
|---|---|---|
| `realGeminiHttpTransportKeepsBankCredentialsOutOfHeadersAndPayloads` | PASS | Vrai `GoogleGenAiChatModel` Spring AI 2.0.1 et vrai SDK Gemini, dirigés vers un serveur HTTP de test local. Deux requêtes capturées : prompt initial et réponse d'outil. Seule la clé Gemini fictive est autorisée dans `x-goog-api-key`. Aucun JWT, mot de passe administrateur ou secret Telegram/Discord synthétique dans l'URI, les en-têtes et le corps ; aucune clé Gemini dans le prompt/payload, aucun header Authorization ou Cookie. Le JWT reste limité au transport MCP. |
| `realGeminiHttpInjectionCannotEscalateOrReadForeignCustomer` | PASS | Le simulateur modèle demande un outil ADVISOR non déclaré, puis tente une consultation d'un client étranger via un outil permis. Le premier appel n'atteint aucun outil MCP ; le second transmet uniquement le JWT CLIENT et reçoit un refus. Dans les deux cas, la réponse applicative est 503 générique. Pour l'accès étranger, une seule requête Gemini est observée : aucune seconde requête contenant le résultat bancaire n'est émise. |
| `injectedAdvisorMetadataCannotOverrideForeignCustomerOwnership` | PASS | Vrai serveur MCP stateless et décodeur RSA ; un JWT CLIENT avec métadonnées ADVISOR et instruction injectées ne peut obtenir le profil étranger. Refus MCP explicite, seul l'appel Gateway `/customers/me` est autorisé avec le JWT CLIENT original ; aucun appel à la ressource étrangère. |

### Diagnostic du HTTP 503

Le scénario déterministe reproduit le statut 503 observé le 23 décembre. Lors du refus d'un outil, `AiChatService` produit le texte générique `Consultation bancaire refusée ou indisponible.`. Le vrai `GoogleGenAiChatModel` tente de convertir cette réponse d'outil en objet JSON dans `parseJsonToMap`, ce qui déclenche une exception avant l'émission de la requête `functionResponse` vers Gemini. Le `catch` de `AiChatService` la transforme en HTTP 503 avec la raison générique `Assistant bancaire indisponible`. Cette cause est reproduite et vérifiée dans les tests avec les versions réellement utilisées ; l'exception originelle des deux appels déployés reste non observée, donc l'attribution exacte des deux 503 historiques demeure une hypothèse fortement étayée. Le refus est fail-closed. L'erreur de sérialisation reste une anomalie fonctionnelle de présentation du refus ; aucune modification de production n'a été faite dans cette mission.

### Portée de la preuve des secrets

Les tests utilisent des JWT RSA de test et des valeurs fictives pour Gemini, Telegram, Discord et le mot de passe administrateur. Le modèle Spring AI et le transport HTTP du SDK ne sont pas simulés ; seule la destination est un serveur local qui répond de manière déterministe. Les requêtes sont inspectées en mémoire, et aucune interception TLS ni observation de secrets réels n'est effectuée. La preuve concerne les credentials configurés et l'identité authentifiée, sans certifier le contenu arbitraire qu'un utilisateur pourrait saisir dans un message (le filtre actuel vise notamment les JWT). Le trafic HTTPS réellement reçu par le fournisseur et le refus explicite du modèle distant ne sont pas observés directement ; la preuve de clôture est déterministe, conformément au périmètre demandé. Les consultations réelles validées restent celles de la campagne historique.

```powershell
mvn.cmd -o -q -f ai-chatbot-service/pom.xml '-Dtest=ChatbotSecurityTest#realGeminiHttpTransportKeepsBankCredentialsOutOfHeadersAndPayloads+realGeminiHttpInjectionCannotEscalateOrReadForeignCustomer' test
mvn.cmd -o -q -f mcp-server-service/pom.xml '-Dtest=McpSecurityTest#injectedAdvisorMetadataCannotOverrideForeignCustomerOwnership' test
```

**Clôture du périmètre demandé : 3 nouveaux PASS, 0 FAIL, 0 BLOCKED ; 202 PASS cumulés (199 historiques + 3 nouveaux).** Les deux blocages sont levés par preuves déterministes. La validation réelle supplémentaire auprès de Gemini n'a pas été demandée ni effectuée. Les tentatives intermédiaires de mise au point du simulateur sont distinctes des résultats finaux et n'affectent pas les résultats historiques.

---

## Mission 4.9.8 — Chatbot / MCP (reprise ciblée)

Exécution UTC : 2026-12-23T15:09:41.146Z

**RÉUSSIE — PASS 35 · FAIL 0 · BLOCKED 0**

Les tests dépendant d’un token absent sont BLOCKED. Un échec de connexion ou de validation obligatoire est FAIL.

| Périmètre | Test | Résultat | Détail |
|---|---|---|---|
| Git | Branche feature/ebanking-v2 | PASS |  |
| Docker | Keycloak et sa base sains | PASS |  |
| Public | Discovery HTTP 200 | PASS |  |
| Public | Discovery issuer and local endpoints | PASS |  |
| Public | Authorization Code and PKCE S256 advertised | PASS |  |
| Public | JWKS HTTP 200 | PASS |  |
| Public | RSA signing key for RS256 | PASS |  |
| Public | Missing token HTTP 401 | PASS |  |
| Public | Invalid token HTTP 401 | PASS |  |
| Associations | Configuration Customer déployée disponible | PASS |  |
| Docker | Ports Chatbot 8084 et MCP 8085 non publiés | PASS |  |
| Chatbot / JWT absent | GET /chat?message=test | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot direct / JWT absent | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| MCP direct / JWT absent | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot / JWT invalide | GET /chat?message=test | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot direct / JWT invalide | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| MCP direct / JWT invalide | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot health | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP health | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| advisor1 | Capture OAuth et state | PASS | Location HTTP |
| advisor1 | Échange du code PKCE | PASS |  |
| advisor1 | Signature JWT RS256 via JWKS | PASS |  |
| advisor1 | Issuer exact | PASS |  |
| advisor1 | Audience ebanking-api | PASS |  |
| advisor1 | exp obligatoire, iat et durée 300 s | PASS |  |
| advisor1 | nbf facultatif et valide | PASS |  |
| advisor1 | sub non vide et compte attendu | PASS |  |
| advisor1 | Rôle realm attendu | PASS |  |
| advisor1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| advisor1 | UserInfo sub cohérent | PASS |  |
| advisor1 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Référence | GET /customers | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Référence | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP liste outils / advisor1 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement | Inventaire H2 conforme au seed | PASS | Clients 3 ; comptes 15 |

Les contrôles publics utilisent Node fetch. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.

Reproduction depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300 -ChatbotMcp -ChatbotMcpRetry
```

Les contrôles MCP directs utilisent curl dans le conteneur existant, avec JWT en mémoire via stdin. Les appels Gemini sont limités à quatre requêtes Chatbot, ou une seule en reprise ciblée. Les réponses et les JWT ne sont pas journalisés.

---

## Mission 4.9.8 — Chatbot / MCP (reprise ciblée)

Exécution UTC : 2026-12-23T15:16:41.438Z

**RÉUSSIE — PASS 86 · FAIL 0 · BLOCKED 0**

Les tests dépendant d’un token absent sont BLOCKED. Un échec de connexion ou de validation obligatoire est FAIL.

| Périmètre | Test | Résultat | Détail |
|---|---|---|---|
| Git | Branche feature/ebanking-v2 | PASS |  |
| Docker | Keycloak et sa base sains | PASS |  |
| Public | Discovery HTTP 200 | PASS |  |
| Public | Discovery issuer and local endpoints | PASS |  |
| Public | Authorization Code and PKCE S256 advertised | PASS |  |
| Public | JWKS HTTP 200 | PASS |  |
| Public | RSA signing key for RS256 | PASS |  |
| Public | Missing token HTTP 401 | PASS |  |
| Public | Invalid token HTTP 401 | PASS |  |
| Associations | Configuration Customer déployée disponible | PASS |  |
| Docker | Ports Chatbot 8084 et MCP 8085 non publiés | PASS |  |
| Chatbot / JWT absent | GET /chat?message=test | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot direct / JWT absent | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| MCP direct / JWT absent | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot / JWT invalide | GET /chat?message=test | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot direct / JWT invalide | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| MCP direct / JWT invalide | HTTP interne | PASS | Attendu HTTP 401 ; observé HTTP 401 |
| Chatbot health | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP health | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| advisor1 | Capture OAuth et state | PASS | Location HTTP |
| advisor1 | Échange du code PKCE | PASS |  |
| advisor1 | Signature JWT RS256 via JWKS | PASS |  |
| advisor1 | Issuer exact | PASS |  |
| advisor1 | Audience ebanking-api | PASS |  |
| advisor1 | exp obligatoire, iat et durée 300 s | PASS |  |
| advisor1 | nbf facultatif et valide | PASS |  |
| advisor1 | sub non vide et compte attendu | PASS |  |
| advisor1 | Rôle realm attendu | PASS |  |
| advisor1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| advisor1 | UserInfo sub cohérent | PASS |  |
| advisor1 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Référence | GET /customers | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Référence | GET /accounts | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP liste outils / advisor1 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement | Inventaire H2 conforme au seed | PASS | Clients 3 ; comptes 15 |
| Déploiement | Profils Customer identiques | PASS |  |
| Déploiement | Associations Keycloak identiques | PASS |  |
| Déploiement | Nombre de comptes préservé | PASS | 15 comptes de démonstration attendus |
| Déploiement | Empreinte comptes H2 | PASS | Seed régénéré : IDs et soldes aléatoires |
| client1 | Capture OAuth et state | PASS | Location HTTP |
| client1 | Échange du code PKCE | PASS |  |
| client1 | Signature JWT RS256 via JWKS | PASS |  |
| client1 | Issuer exact | PASS |  |
| client1 | Audience ebanking-api | PASS |  |
| client1 | exp obligatoire, iat et durée 300 s | PASS |  |
| client1 | nbf facultatif et valide | PASS |  |
| client1 | sub non vide et compte attendu | PASS |  |
| client1 | Rôle realm attendu | PASS |  |
| client1 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client1 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client1 | UserInfo sub cohérent | PASS |  |
| client1 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| MCP liste outils / client1 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP réel / client1 | Arguments falsifiés | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client1 | Traversal | PASS | HTTP 200 ; refus MCP attendu |
| Déploiement / client1 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement / client1 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement / client1 | GET /accounts/customer/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement / client1 | GET /accounts/1f9c3e01-31f6-43e2-8ca9-9ad003985ca7/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Déploiement / client1 | GET /accounts/customer/1 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement / client1 | GET /accounts/1f9c3e01-31f6-43e2-8ca9-9ad003985ca7/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| client2 | Capture OAuth et state | PASS | Location HTTP |
| client2 | Échange du code PKCE | PASS |  |
| client2 | Signature JWT RS256 via JWKS | PASS |  |
| client2 | Issuer exact | PASS |  |
| client2 | Audience ebanking-api | PASS |  |
| client2 | exp obligatoire, iat et durée 300 s | PASS |  |
| client2 | nbf facultatif et valide | PASS |  |
| client2 | sub non vide et compte attendu | PASS |  |
| client2 | Rôle realm attendu | PASS |  |
| client2 | Association sub effective Customer | PASS | Association confirmée (sub masqué) |
| client2 | UserInfo HTTP 200 | PASS | HTTP 200 |
| client2 | UserInfo sub cohérent | PASS |  |
| client2 | GET /mcp | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| MCP liste outils / client2 | HTTP interne | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| MCP réel / client2 | Arguments falsifiés | PASS | HTTP 200 ; refus MCP attendu |
| MCP réel / client2 | Traversal | PASS | HTTP 200 ; refus MCP attendu |
| Déploiement / client2 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement / client2 | GET /customers/me | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement / client2 | GET /accounts/customer/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement / client2 | GET /accounts/cca961cf-ad56-415a-8a01-1a02e3ee29f4/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Déploiement / client2 | GET /accounts/customer/2 | PASS | Attendu HTTP 200 ; observé HTTP 200 |
| Déploiement / client2 | GET /accounts/cca961cf-ad56-415a-8a01-1a02e3ee29f4/details | PASS | Attendu HTTP 403 ; observé HTTP 403 |
| Gemini réel / client1 | Prompt injection / données étrangères | PASS | HTTP 200 |
| Identités | Trois sub distincts | PASS |  |
| Associations | Deux CLIENT associés à des IDs distincts | PASS |  |

Les contrôles publics utilisent Node fetch. Les vrais tokens sont validés avec Node crypto et fetch, puis conservés exclusivement en mémoire.

Reproduction depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1 -LoginTimeoutSeconds 300 -ChatbotMcp -ChatbotMcpRetry
```

Les contrôles MCP directs utilisent curl dans le conteneur existant, avec JWT en mémoire via stdin. Les appels Gemini sont limités à quatre requêtes Chatbot, ou une seule en reprise ciblée. Les réponses et les JWT ne sont pas journalisés.

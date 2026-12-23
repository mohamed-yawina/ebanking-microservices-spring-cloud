# Phase 4.8 — Sécurité du chatbot et de MCP

## Architecture et transport

```text
Angular -- Bearer JWT --> Gateway (GET /chat)
                             |
                        Bearer JWT
                             v
                         AI Chatbot -------- prompt et outils autorisés ------> Gemini
                             |
                  POST /mcp + Bearer JWT
                             v
                  MCP WebMVC stateless
                             |
                  GET API + Bearer JWT
                             v
                         Gateway --> Customer / E-Bank
```

Les services Chatbot et MCP utilisent Spring Security Servlet et OAuth2 Resource Server. Les propriétés centralisées conservent l'issuer public, le JWKS Docker interne, l'audience `ebanking-api` et RS256. Les validateurs Spring Security contrôlent les dates avec leur tolérance de 60 secondes et les validateurs additionnels imposent `exp` et un `sub` non vide. Le `nbf` est vérifié lorsqu'il est présent. Les seules autorités métier sont `ROLE_CLIENT` et `ROLE_ADVISOR` issues de `realm_access.roles`.

Avec Spring AI 2.0.1 et MCP Java SDK 2.0.0, l'ancien transport Streamable HTTP partagé au démarrage risquait de mélanger les sessions entre utilisateurs. Le serveur utilise désormais `spring.ai.mcp.server.protocol=STATELESS`, avec `WebMvcStatelessServerTransport`. Les spécifications `McpStatelessServerFeatures.SyncToolSpecification` reçoivent le `McpTransportContext` extrait du principal JWT authentifié pendant chaque requête HTTP. Les métadonnées MCP et les arguments du modèle ne participent jamais à l'authentification.

Le chatbot crée un `McpSyncClient` et un `HttpClientStreamableHttpTransport` propres à chaque requête web avec `AuthenticatedMcpClientFactory`. Le JWT est capturé uniquement dans le personnalisateur HTTP de ce transport, qui ajoute le header `Authorization` à chaque requête MCP. Le client est fermé après la réponse et l'autoconfiguration des clients singleton MCP est désactivée. Le serveur ne conserve aucune session de protocole ni liaison utilisateur partagée. Le RestClient MCP envoie également le Bearer d'origine exclusivement au Gateway, sur des routes prédéfinies. Les redirections HTTP sont désactivées sur ces deux transports.

## Outils et autorisations

| Outil | CLIENT | ADVISOR |
|---|---|---|
| `getAllCustomers` | Refusé | Autorisé |
| `getAllAccounts` | Refusé | Autorisé |
| `getCustomerById` | Son profil | Autorisé |
| `getAccountsByCustomerId` | Ses comptes | Autorisé |
| `getAccountDetails` | Son compte | Autorisé |
| `getMyCustomerProfile` | Client associé | Refusé pour ADVISOR seul |
| `getMyAccounts` | Client associé | Refusé pour ADVISOR seul |

Le chatbot fournit au modèle uniquement les définitions d'outils correspondant aux rôles. MCP vérifie indépendamment les rôles pour chaque invocation et valide les arguments selon leur schéma et leur type. Les paramètres supplémentaires, identifiants invalides et tentatives de traversée de chemin sont refusés. Pour les opérations CLIENT par identifiant client, MCP compare l'identifiant demandé à celui obtenu via `/customers/me`. Les vérifications finales de propriété sont toujours effectuées par Customer et E-Bank. `getMyAccounts` résout le client via `/customers/me` puis consulte `/accounts/customer/{id}` avec cet ID vérifié. Les refus et pannes produisent des résultats MCP génériques, sans données bancaires ni détails techniques. Lorsqu'un outil échoue, le chatbot masque la réponse générée et renvoie un message fixe.

Le JWT ne fait partie ni des prompts ni des définitions d'outils, des arguments ou du contexte Spring AI. Les entrées et sorties textuelles contenant un JWT, y compris la valeur du Bearer courant, sont bloquées avant d'être transmises au modèle ou renvoyées à l'utilisateur. Le fournisseur Google GenAI de Spring AI 2.0.1 construit ses déclarations de fonction à partir des champs `name`, `description` et `inputSchema` du `ToolDefinition`. Les journaux SDK MCP et les observations de contenu Spring AI sont désactivés. Aucun JWT technique ou fallback administrateur n'est utilisé.

## Gateway, Docker et canaux externes

- Gateway autorise uniquement `GET /chat` aux rôles CLIENT/ADVISOR et son preflight GET depuis Angular local. `/mcp`, les sous-routes `/chat/**` et les autres méthodes restent interdits.
- Les ports 8084 et 8085 ne sont plus publiés par Compose. Chatbot est accessible via le Gateway et MCP via le réseau Docker interne. Les healthchecks existants utilisent `/actuator/health` dans chaque conteneur, sans détails ni composants sensibles. Les dépendances Compose (Gateway, puis MCP, puis Chatbot) sont conservées. Les JWKS sont résolus lors de la validation des JWT, sans connexion MCP utilisateur au démarrage.
- Les conteneurs déjà en cours d'exécution conservent leurs anciens ports jusqu'au prochain déploiement. Les autres microservices conservent également leurs ports directs et leurs propres chaînes de sécurité. Le réseau Compose local utilise HTTP, à remplacer par un transport chiffré et un cloisonnement réseau avant tout déploiement réel.
- Telegram et Discord continuent de recevoir les commandes et de respecter leurs listes d'accès existantes. Sans identité bancaire Keycloak vérifiée, une commande bancaire reçoit un message invitant l'utilisateur à se connecter à E-Banking. Ces canaux ne déclenchent aucun appel Gemini, MCP ou Gateway. Le rattachement Telegram/Keycloak est reporté à la phase 10. Les demandes de crédit restent hors périmètre.

## Tests reproductibles

```powershell
mvn.cmd -f ai-chatbot-service/pom.xml '-Dtest=ChatbotSecurityTest,TelegramBankingAccessTest,DiscordBankingAccessTest' test
mvn.cmd -f mcp-server-service/pom.xml '-Dtest=McpSecurityTest' '-Debanking.test.chatbot-transport=true' test
mvn.cmd -f gateway-service/pom.xml '-Dtest=GatewayAuthorizationTest,GatewayJwtValidationTest,KeycloakRoleConverterTest' test
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml config --quiet
```

Les tests Chatbot utilisent le vrai décodeur RSA, le transport SDK MCP et un endpoint MCP local simulé. Le modèle Gemini est remplacé par un modèle de test contrôlant les prompts, définitions et appels d'outils. Les tests MCP utilisent le vrai serveur stateless, des clients SDK, le vrai décodeur RSA et un Gateway HTTP local simulant les décisions de propriété. Le test intermodules activé par `ebanking.test.chatbot-transport=true` charge la fabrique MCP compilée du Chatbot et vérifie le passage du JWT jusqu'au Gateway de test à travers le serveur MCP réel. Les tests de concurrence vérifient l'isolation des utilisateurs sur les deux segments HTTP. Les tests Gateway couvrent le routage Chatbot, les règles existantes et les refus MCP.

La validation complète avec Keycloak, les services bancaires et Gemini déployés reste à effectuer. Les réponses du modèle peuvent contenir des données bancaires autorisées transmises à Gemini pour le traitement de la question, ce qui nécessite une politique de confidentialité adaptée à un déploiement réel. Une expiration du JWT pendant la conversation fait échouer les requêtes ultérieures selon les validations des services et exige une nouvelle authentification.

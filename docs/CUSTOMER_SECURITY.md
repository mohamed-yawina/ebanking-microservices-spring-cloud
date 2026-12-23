# Phase 4.6 — Identité et sécurité Customer Service

La clé métier `Customer.id` (Long) est conservée pour les comptes bancaires et les appels Feign existants. Le champ `keycloakSubject` est nullable et unique pour les valeurs renseignées. Il contient uniquement le `sub` Keycloak attribué explicitement au client par un opérateur autorisé. Les clients existants peuvent rester non associés.

## Rattachement administratif

1. Identifier le client bancaire et son ID métier via la liste réservée à ADVISOR ou les données de référence administrées. Vérifier l'identité de la personne selon le processus métier.
2. Dans la console Keycloak du realm `ebanking-realm`, identifier le compte correspondant et relever son sujet réel. Confirmer le `sub` à partir d'un access token validé obtenu par le flux PKCE. Conserver le token et le sujet hors des rapports et du dépôt.
3. Renseigner la variable locale `CUSTOMER_KEYCLOAK_ASSOCIATIONS` dans `ebanking-docker/.env` avec une liste de couples `customerId=subject` séparés par `;`. Par exemple, remplacer les deux marqueurs suivants par les sujets effectivement vérifiés avant toute utilisation :

   ```dotenv
   CUSTOMER_KEYCLOAK_ASSOCIATIONS=1=<SUB_REEL_CLIENT_1>;2=<SUB_REEL_CLIENT_2>
   ```

   Les IDs 1 et 2 correspondent aux données de démonstration lorsque la base est initialement vide. Vérifier les IDs réels avant le rattachement. Le fichier `.env` est ignoré par Git. Pour une exécution hors Docker, fournir la même variable d'environnement au processus Customer.
4. Au démarrage suivant du Customer Service, le provisionnement applique les associations après l'initialisation des clients. Il rejette les IDs inconnus, les doublons, les valeurs invalides et toute tentative de remplacer une association existante. Le lot est transactionnel et une association identique peut être rejouée. Une variable vide laisse les clients non associés.
5. Vérifier avec le JWT de chaque client que `GET /customers/me` renvoie le profil attendu, et que `GET /customers/{id}` répond 403 lorsqu'un autre client est demandé.

Le provisionnement est administré par la configuration du processus, sans endpoint HTTP de liaison. Le rattachement repose sur le `sub` vérifié et l'ID métier confirmé. Les champs `id` et `keycloakSubject` sont ignorés dans les corps POST/PUT ordinaires. Le sujet Keycloak est masqué dans les réponses et dans les représentations textuelles de l'entité. Une suppression autorisée d'un client supprime également sa liaison. Une réaffectation d'identité existante nécessitera une procédure de migration explicitement contrôlée.

## Autorisations

| Endpoint | CLIENT | ADVISOR |
|---|---|---|
| GET `/customers` | 403 | 200 |
| GET `/customers/{id}` | 200 si propriétaire, sinon 403 | 200 ou 404 |
| GET `/customers/me` | 200 si associé, sinon 403 | 403 pour le rôle ADVISOR seul |
| POST `/customers` | 403 | 201 |
| PUT `/customers/{id}` | 403 | 200 ou 404 |
| DELETE `/customers/{id}` | 403 | 204 ou 404 |
| GET `/actuator/health` | Public | Public |

L'API vérifie le JWT (RS256, issuer, audience, expiration obligatoire, sujet non vide et `nbf` si présent). Le Gateway applique les règles de rôle et Customer vérifie la propriété indépendamment, même lors d'un appel direct. Feign continue de consommer la représentation `id`, `name`, `email` sur `/customers/{id}`. La propagation du JWT par E-Bank reste nécessaire lors de sa sécurisation.

## Stockage et healthcheck

`jdbc:h2:mem:customer-db` et `spring.jpa.hibernate.ddl-auto=create-drop` impliquent que les données et liaisons disparaissent au redémarrage. Les données initiales sont recréées lorsque la base est vide et les associations configurées sont rejouées. Pour une base persistante, prévoir une migration de schéma ajoutant la colonne nullable et la contrainte d'unicité, puis un mécanisme de gestion durable des liaisons. Ne pas présumer que les identifiants recréés correspondent à des données réelles.

Docker utilise désormais `GET /actuator/health`, accessible sans token. Seul le statut général est exposé. Les autres endpoints Actuator, Swagger et la console H2 sont bloqués par les règles de sécurité.

## Vérification locale

```powershell
mvn.cmd -f customer-service/pom.xml '-Dtest=CustomerAuthorizationTest,CustomerJwtValidationTest,KeycloakRoleConverterTest' test
mvn.cmd -f gateway-service/pom.xml '-Dtest=GatewayAuthorizationTest,GatewayJwtValidationTest,KeycloakRoleConverterTest' test
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml config --quiet
```

Les fixtures utilisent des sujets synthétiques et des clés RSA générées localement pour les tests. Aucun compte ni token réel n'est nécessaire à cette suite.

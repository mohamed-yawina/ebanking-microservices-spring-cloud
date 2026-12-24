<div align="center">

# E-Banking Microservices Platform

**Spring Boot · Spring Cloud · Angular 22 · Kafka · Docker · Keycloak · Gemini AI · MCP**

An educational full-stack banking platform demonstrating **service discovery, centralized configuration, API routing, inter-service communication, fault tolerance, and AI-assisted interactions**.

[![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)](https://www.java.com/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1.3-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Angular](https://img.shields.io/badge/Angular-22-DD0031?logo=angular&logoColor=white)](https://angular.dev/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)](https://docs.docker.com/compose/)
[![License](https://img.shields.io/badge/License-Not_specified-lightgrey)](#project-status-and-limitations)

[Architecture](#architecture) · [Services](#services-and-local-ports) · [Quick Start](#quick-start) · [Configuration](#configuration-and-security) · [Limitations](#project-status-and-limitations)

</div>

---

## Overview

This repository contains a modular E-Banking application developed as a **software engineering / microservices learning project**. It brings together backend services, an Angular web application, a centralized configuration repository, Docker Compose orchestration, and optional AI integrations.

### Key capabilities

- Customer and bank-account management through REST APIs
- Persistent banking ledger with idempotent debit and credit operations
- Event-driven banking analytics with Apache Kafka and Kafka Streams
- Secure credit requests and advisor decisions with PostgreSQL 17, Flyway and optimistic concurrency control
- **Spring Cloud Gateway** with service-discovery-based routing
- **Netflix Eureka** for service registration and discovery
- **Spring Cloud Config Server** for shared configuration
- **OpenFeign**, **Spring Cloud LoadBalancer**, and **Resilience4J** dependencies in the banking service
- **Angular 22** frontend served by **Nginx** in the containerized setup
- **Gemini-powered AI chatbot**, **MCP server**, and Telegram / Discord integrations
- **Docker Compose** with health checks and startup dependencies
- **Keycloak 26.4.7** with PostgreSQL 17 Alpine for OIDC identity management (E-Banking V2, phase 3)

## Architecture

```text
                       Browser
                          |
                          v
                 Angular 22 + Nginx
                    localhost:4200
                          |
                          v
                  Spring Cloud Gateway
                    localhost:8080
                          |
             +------------+-------------+
             |            |             |
        /customers/**  /accounts/**   /chat/**
             |            |             |
             v            v             v
       Customer Service  E-Bank      AI Chatbot
          :8081         Service        :8084
                         :8082           |
                                        +---- Google Gemini
                                        +---- MCP Server :8085
                                        +---- Telegram / Discord

     Gateway /credits/** ? Credit Service :8083 ? PostgreSQL credit_db :5432
                            ?? Customer Service /customers/me (user JWT)

     Eureka Discovery :8761  |  Config Server :8888
                Shared configuration repository
```

The diagram summarizes configured routes and components; it is not a guarantee that all integrations are operational in every environment.

## Services and local ports

| Component | Port | Responsibility |
| :--- | ---: | :--- |
| Angular + Nginx | 4200 | Browser-facing web application |
| Gateway Service | 8080 | API routing and service discovery |
| Customer Service | 8081 | Customer REST endpoints |
| E-Bank Service | 8082 | Persistent accounts and transactional banking ledger |
| Analytics Service | 8086 (internal) | Kafka Streams banking aggregates |
| Apache Kafka | 9092 (internal) | KRaft event broker |
| Credit Service | 8083 (internal) | Credit requests and advisor decisions |
| PostgreSQL (Credit) | 5432 (internal) | Persistent credit database, dedicated volume |
| AI Chatbot Service | 8084 (internal) | Gemini-based assistant and bot integrations |
| MCP Server Service | 8085 (internal) | Model Context Protocol integration |
| Eureka Discovery | 8761 | Service registry and dashboard |
| Config Server | 8888 | Centralized Spring configuration |
| Keycloak | 8180 | Local OAuth2/OIDC identity provider |
| PostgreSQL (Keycloak) | 5432 (internal) | Persistent realm and identity storage |

**Gateway route definitions:** `/customers/**`, `/accounts/**`, `/chat/**`, `/credits/**`, and `/analytics/**` are configured in `ebanking-config-repo/gateway-service.properties`.

## Technology stack

| Layer | Technologies |
| :--- | :--- |
| Backend | Java 17, Spring Boot, Spring Web MVC, Spring Data JPA, Maven |
| Microservices | Spring Cloud Gateway, Eureka, Spring Cloud Config, OpenFeign, LoadBalancer, Resilience4J |
| Frontend | Angular 22, TypeScript, HTML, CSS |
| AI & integrations | Spring AI, Google Gemini, MCP, Telegram, Discord (JDA) |
| Database | H2 file for Ebank, H2 in-memory for Customer, PostgreSQL 17/Flyway for Credit |
| Event streaming | Apache Kafka, KRaft, Kafka Streams |
| Identity | Keycloak 26.4.7, PostgreSQL 17 Alpine, OAuth2/OIDC |
| Infrastructure | Docker, Docker Compose, Nginx, Git |

The inspected Maven files use **Spring Boot 4.1.2**; some services specify different Spring Cloud BOM patch versions. See [Limitations](#project-status-and-limitations).

## Repository structure

```text
ebanking-microservices-spring-cloud/
├── ai-chatbot-service/
├── config-service/
├── customer-service/
├── discovery-service/
├── ebank-service/
├── ebanking-angular/
├── ebanking-config-repo/
├── ebanking-docker/
│   ├── compose.yaml
│   └── .env.example
├── gateway-service/
├── mcp-server-service/
├── .gitignore
└── README.md
```

## Quick start

### Prerequisites

- Git
- Docker Desktop or a compatible Docker Engine
- Docker Compose plugin
- Credentials for any optional AI/bot integrations you intend to enable

### 1. Clone

```bash
git clone https://github.com/mohamed-yawina/ebanking-microservices-spring-cloud.git
cd ebanking-microservices-spring-cloud
```

### 2. Configure environment variables

On Windows PowerShell:

```powershell
Copy-Item .\ebanking-docker\.env.example .\ebanking-docker\.env
```

On macOS/Linux:

```bash
cp ebanking-docker/.env.example ebanking-docker/.env
```

Edit `ebanking-docker/.env` and replace placeholders with **your own** Keycloak administrator and database credentials, as well as keys and identifiers if using Gemini, Discord, or Telegram. Do not commit this file.

### 3. Validate the Compose configuration

```bash
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml config --quiet
```

### 4. Build and launch

```bash
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up --build -d
```

### 5. Inspect status and logs

```bash
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml ps
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml logs --tail=100 gateway-service
```

### 6. Open local endpoints

- **Web app:** http://localhost:4200
- **Gateway:** http://localhost:8080
- **Eureka dashboard:** http://localhost:8761
- **Config Server:** http://localhost:8888
- **Keycloak:** http://localhost:8180

These addresses assume successful local startup with the published Compose port mappings.

### 7. Stop

```bash
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml down
```

> **Data persistence:** Ebank now uses persistent H2 file storage in the `ebank-data` volume. Kafka, Analytics, Credit and Keycloak also use persistent volumes. Customer still uses an in-memory database. Avoid restarting Customer when its data must be preserved. Never remove volumes without a verified backup.

## Configuration and security

- Phase 3 configures the `ebanking-realm` realm and public `ebanking-angular` client with mandatory Authorization Code + PKCE S256, RS256 access tokens (300 seconds), audience `ebanking-api`, and realm roles CLIENT/ADVISOR.
- Keycloak imports `ebanking-docker/keycloak/ebanking-realm-realm.json` at startup when the realm is absent. PostgreSQL persists identities in the `keycloak-db-data` volume. See [Keycloak setup](docs/KEYCLOAK_SETUP.md) for architecture, startup, account creation, persistence and test commands.
- Keycloak runs in `start-dev` mode for local development. Spring Security JWT validation, role-based access, ownership and secure interservice propagation were implemented in phase 4. Phase 5 integrates Angular with Keycloak PKCE, memory-only JWTs, session renewal, API interceptor and route guards. CLIENT sees personal profile/accounts; ADVISOR manages customers/accounts. Both roles can use the secured chatbot.
- Configuration files are maintained in `ebanking-config-repo/` and served by Spring Cloud Config.
- The AI service uses environment variables from `ebanking-docker/.env`, based on `.env.example`.
- The repository's `.gitignore` excludes common `.env` files, build artifacts, IDE settings, and local secrets.
- **Never commit API keys, tokens, passwords, or production customer data.**
- This repository is a **demonstration**, not a production banking system. Production use would require a security review, authentication and authorization, HTTPS, managed secrets, persistent storage, and deployment hardening.

## Credit Service (phases 6 and 7)

Credit Service uses JWT-based authorization and a dedicated PostgreSQL database with Flyway V1, optimistic locking, and a persistent `credit-db-data` volume. Customer identity is resolved server-side by forwarding the authenticated JWT to `/customers/me`; the channel is ANGULAR for web submissions.

| Method | Gateway path | Role |
|---|---|---|
| POST | `/credits` | CLIENT |
| GET | `/credits/me` | CLIENT |
| GET | `/credits/{reference}` | CLIENT owner or ADVISOR |
| GET | `/credits` | ADVISOR (pagination, status, channel, period) |
| PATCH | `/credits/{reference}/accept` | ADVISOR |
| PATCH | `/credits/{reference}/refuse` | ADVISOR (reason required) |

Set `CREDIT_DB_NAME=credit_db`, `CREDIT_DB_USERNAME=credit_app`, distinct strong `CREDIT_DB_PASSWORD` and `CREDIT_DB_ADMIN_PASSWORD`, and `CREDIT_DB_URL=jdbc:postgresql://credit-db:5432/credit_db` in ignored `ebanking-docker/.env`. The initial SQL provisions a non-superuser application database owner. Config Server supplies JWT issuer, internal JWKS and database configuration. With existing dependencies healthy, start only the Credit components and update Gateway:

```powershell
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up -d --no-deps credit-db
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up -d --no-deps --build credit-service
docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up -d --no-deps --build gateway-service
```

Phase 6: 41 Maven tests passed and no OSV finding among 210 resolved application dependencies. Phase 7: 123 Gateway tests, 23 real Gateway smoke checks, and the real Credit campaign with targeted persistence recovery passed their final scopes. All 12 containers are healthy. See [Phase 7 validation](docs/PHASE7_VALIDATION_REPORT.md) and [Credit Service validation](docs/CREDIT_SERVICE_VALIDATION_REPORT.md). Eureka convergence can briefly cause HTTP 503 after Credit restarts; Credit data remains persistent.

### Angular credit requests (phases 8 and 9)

The Angular `/credits` page uses the existing in-memory Keycloak PKCE session, role guard and Gateway-only JWT interceptor. CLIENT can submit an amount and duration after confirmation, then view their own paginated request history, details, status and refusal reason. ADVISOR can filter the global paginated queue by status, channel and date period, inspect a request, and accept or refuse a pending request (a refusal reason is required). The client ID, channel, status and advisor identity are never supplied as trusted client input; Credit Service remains authoritative for identity, ownership and transitions.

Credit requests are sent to `GET/POST/PATCH /api/credits...` from the browser; Nginx and the Angular dev proxy forward these same-origin calls to Gateway, which routes to Credit Service. Existing REST endpoints and role matrix are listed above. Angular tests: `cd ebanking-angular; npm test -- --run`; production build: `npm run build`; browser PKCE/E2E runner: `node tests/oidc-e2e.cjs --credits` (manual Keycloak sign-in is required for client1, client2 and advisor1 when their isolated browser contexts open). Do not paste or record tokens. Docker frontend rebuild, when authorized, is limited to `docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml build angular` followed by recreating only `angular`.

## Project status and limitations

**E-Banking V2, phase 3:** Manual logins for the three test accounts succeeded. The historical automated run recorded 9 PASS, 1 FAIL and 9 SKIPPED. The original test tools had 20 reported npm vulnerabilities, removed with the native Node runner migration in phase 4.9.9. Realm import into a fresh database has not yet been tested. See [Keycloak test report](docs/KEYCLOAK_TEST_REPORT.md) and [security regression report](docs/SECURITY_REGRESSION_REPORT.md).

The repository structure, Compose definitions, Maven dependencies, Angular package manifest, and selected configuration files were inspected to prepare this documentation. Phase 5 is validated on Docker: 90 Angular tests and 102 deployed E2E checks passed, npm audit reports zero vulnerabilities, and all 10 containers are healthy. Lazy loading reduced the initial bundle from 525.80 kB to 338.55 kB under the existing 500 kB budget. See [Phase 5 validation](docs/PHASE5_VALIDATION_REPORT.md) and [Phase 4 validation](docs/PHASE4_VALIDATION_REPORT.md).

Items to verify when running locally:

1. **Docker networking:** Ebank and Analytics register with Eureka using Docker DNS hostnames. Kafka remains on an isolated internal network. Dynamic Nginx upstream resolution remains a deployment improvement.
2. **Service readiness:** Compose includes health checks and `depends_on` conditions. Check container health and logs if startup is blocked.
3. **Version alignment:** The validated Credit module uses Spring Boot 4.1.3 and Spring Cloud 2025.1.4. Verify dependency compatibility during future upgrades.
4. **AI integrations:** Gemini, Telegram, and Discord require valid credentials and may not work with placeholder values.
5. **Data storage:** Customer still uses in-memory H2. Ebank uses persistent single-instance H2 file storage for this educational deployment.
6. **Licensing:** No license is declared in this README; check repository licensing before reuse or redistribution.

## Suggested verification commands

For Keycloak (from the repository root, with Chrome installed):

```powershell
npm.cmd ci --prefix tests
powershell -NoProfile -ExecutionPolicy Bypass -File tests/scripts/test-keycloak.ps1
```

For an individual Java module, from its directory:

```bash
./mvnw test
```

On Windows, use `mvnw.cmd test` if the Maven wrapper is present. Alternatively use an installed Maven distribution with `mvn test`.

For the Angular app:

```bash
cd ebanking-angular
npm ci
npm run build
npm test
```

To validate the deployed frontend from the repository root, install the test runner dependencies with `npm ci --prefix tests`, then run `node ebanking-angular/tests/oidc-e2e.cjs --deployed` and sign in manually as advisor1, client1 and client2. To rebuild only Angular, use `docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml build angular` followed by `docker compose --env-file ebanking-docker/.env -f ebanking-docker/compose.yaml up -d --no-deps angular`.

## Author

**Mohamed Yawina** — Software Engineering Student, EMSI (Morocco)

[GitHub Profile](https://github.com/mohamed-yawina) · [LinkedIn](https://www.linkedin.com/in/mohamed-yawina/)

---

<div align="center"><sub>Built for learning, architecture practice, and practical full-stack experimentation.</sub></div>
### Crédit en conversation privée Telegram (phases 10 à 12)

Après le [provisionnement Keycloak](docs/KEYCLOAK_SETUP.md), le CLIENT ouvre **Crédit → Telegram** et génère un code à usage unique valable cinq minutes. Depuis le compte autorisé par `TELEGRAM_ALLOWED_USER_ID`, il envoie `/lier <code>` au bot en privé. **Révoquer le lien et le code** invalide aussi le dialogue en cours. Les administrateurs doivent révoquer le lien avant toute réaffectation d'une identité bancaire.

Envoyer `/credit`, puis le montant en MAD et la durée en mois. Vérifier le récapitulatif et envoyer la commande `/confirmer` complète avec le code du récapitulatif sous cinq minutes. `/annuler` supprime le brouillon. En cas de réponse perdue, vérifier la référence dans l'historique personnel avant toute nouvelle saisie. Le conseiller retrouve la demande dans **Credit requests → Canal → Telegram**.

Le bot traite ces commandes directement. L'outil MCP `createTelegramCredit` ne prend aucun argument métier. MCP et Credit vérifient le JWT dédié. Credit vérifie la preuve du bot liée au jeton, la fraîcheur, le numéro de message et l'association persistante. La confirmation et l'enregistrement du crédit partagent la même transaction. Les commandes transitent par Telegram. Réserver les URL HTTP internes au réseau Docker local de développement.

### Validation E2E Telegram réelle (phases 10–12)

TLS rétabli, association CLIENT effectuée, annulation sans création, puis demande de **1 000 MAD sur 4 mois** confirmée avec référence retournée. La demande est apparue dans Angular pour ADVISOR, a été acceptée, puis le CLIENT a vu le statut **ACCEPTED**. Tests automatisés ciblés : **77 PASS, 1 test ignoré**. Le rapport détaillé est dans [PHASE10_12_VALIDATION_REPORT.md](docs/PHASE10_12_VALIDATION_REPORT.md).

## Phases 13 à 15 — Opérations et Analytics

Ebank conserve les écritures débit et crédit avec les soldes avant et après chaque mouvement. Kafka Streams calcule le nombre et les totaux par compte sur une période UTC. Les routes `/accounts/{id}/operations` et `/analytics/accounts/{id}` exigent ADVISOR.

**Avant de recréer Ebank**, exporter et vérifier les comptes H2 en mémoire. Suivre la [procédure de reprise et le contrat REST](docs/PHASE13_15_OPERATIONS.md) pour préparer le volume et comparer les soldes.


### Architecture of banking operations

    Angular / REST client
            |
       API Gateway
            |
       Ebank Service ---- Persistent H2 ledger
            |
       Reliable event relay
            |
       Apache Kafka (KRaft)
       bank.operations.v1
            |
       Kafka Streams
            |
       Analytics Service

### Banking operations API

| Method | Gateway path | Role |
|---|---|---|
| POST | /accounts/{id}/operations | ADVISOR |
| GET | /accounts/{id}/operations?after=0 | ADVISOR |
| GET | /analytics/accounts/{id}?from=2026-12-01&to=2026-12-31 | ADVISOR |

### Phase 13-15 validation

Validated on December 24, 2026:

- 40 previous targeted automated tests passed.
- 10 real functional scenarios passed.
- 14 Docker containers healthy.
- 15 original bank accounts preserved.
- Debit, credit, idempotency and insufficient funds validated.
- Kafka publication and Kafka Streams aggregation validated.
- Real Keycloak CLIENT and ADVISOR access controls validated.

The demonstration account contains two operations:
500 MAD credited and 200 MAD debited, with a final balance
of 1300 MAD.

Documentation:

- [Operations documentation](docs/PHASE13_15_OPERATIONS.md)
- [Validation report](docs/PHASE13_15_VALIDATION_REPORT.md)

Angular analytics dashboards and monthly Spring Batch
statements are planned for subsequent phases.
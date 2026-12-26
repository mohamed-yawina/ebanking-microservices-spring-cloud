# E-Banking V3 · Spring Cloud

![Java](https://img.shields.io/badge/Java-17-102640) ![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1.3-102640) ![Angular](https://img.shields.io/badge/Angular-22-C9A34E) ![Keycloak](https://img.shields.io/badge/Keycloak-OIDC-102640) ![Kafka](https://img.shields.io/badge/Kafka-Streams-C9A34E) ![Docker](https://img.shields.io/badge/Docker-Compose-102640)

A customer deposits money, an advisor follows the operation in Kafka Streams, and a monthly statement records the change in balance. This EMSI project connects those views of the same ledger across an Angular application and Spring Cloud services. Customers can also apply for credit through the web or a linked Telegram account.

[![Customer dashboard with personal balances and banking shortcuts](docs/screenshots/customer-dashboard.png)](docs/screenshots/customer-dashboard.png)

**Mohamed Yawina** · EMSI · Academic defense on 29 December 2026

[Features](#banking-workflows) · [Architecture](#system-architecture) · [Security](#security-architecture) · [APIs](#api-overview) · [Setup](#getting-started) · [Validation](#testing-and-quality-assurance) · [Gallery](#screenshots-gallery) · [Limitations](#known-limitations)

## Banking workflows

| Customer · CLIENT | Banking advisor · ADVISOR |
| --- | --- |
| View a personal profile, balances and account details | Manage customers and accounts, inspect operation history |
| Confirm a deposit to an owned account | Review ledger entries and account analytics by date |
| Apply for credit and follow a reference across channels | Filter applications, record decisions and review credit statistics |
| Open monthly statements and download PDFs | Trigger statement generation |
| Ask the assistant about accessible resources | Use banking tools within advisor permissions |

### Deposits and credit

A deposit sends a positive `CREDIT` with an operation UUID. The ledger checks ownership and accepts up to two decimal places. If the network response is uncertain, retry the pending request in the same form. The UUID identifies the original operation. After a reload, check the balance and history before starting another deposit.

Credit Service resolves the customer from the authenticated session. It assigns a reference, records the channel and opens a pending request. An advisor can accept or refuse it. The customer can inspect the outcome in their personal history.

### AI assistant and Telegram

Spring AI connects the assistant to Gemini. A request-scoped MCP client carries the user's access token to banking tools. The tools call predefined Gateway routes and downstream services enforce access. [Transport and identity controls](docs/CHATBOT_MCP_SECURITY.md)

A signed-in customer can generate a single-use pairing code under Credits. Send `/lier` with the code to the configured bot within five minutes. Use `/credit`, enter the amount and term, then send the complete `/confirmer` command from the summary or `/annuler` to stop. Use `/statut` to review requests. The bot delegates this workflow through MCP to Credit Service using a dedicated machine identity and a signed message.

### Analytics and statements

Kafka Streams groups ledger events by account and day. The advisor dashboard queries totals over a date range. Spring Batch reads operations for a closed month, checks balance continuity and stores statements in PostgreSQL. Customers can download a PDF from the statement details page. [Kafka operating notes](docs/PHASE13_15_OPERATIONS.md)

[See the Angular and Telegram credit sequences, Kafka pipeline and monthly batch job](docs/FINAL_VALIDATION_REPORT.md#workflow-verification-notes).

## System architecture

```mermaid
flowchart LR
  Web["Angular and Nginx"] -->|OIDC| KC[Keycloak]
  Web -->|/api| GW[API Gateway]
  GW --> Customers[Customer]
  GW --> Ledger[Ebank]
  GW --> Credit[Credit]
  GW --> AI[AI Chatbot]
  GW --> Analytics
  GW --> Statements
  AI --> Gemini
  Telegram --> AI
  AI --> MCP
  MCP -->|Web tools| GW
  MCP -->|Telegram delegate| Credit
  Ledger -->|Feign| Customers
  Credit -->|Feign| Customers
  Statements -->|Feign| Customers
  Statements -->|Internal REST| Ledger
  Ledger --> Kafka --> Analytics
  Credit --> CDB[(Credit DB)]
  Statements --> SDB[(Statement DB)]
  KC --> KDB[(Identity DB)]
  Config[Config Server] --> Repo[Configuration files]
  GW -->|Discovery| Eureka
```

### Technology stack and service ports

The Angular 22 client uses TypeScript, a navy and gold interface and Nginx in Compose. Java 17 services use Spring Boot, Spring Security, Spring Cloud, OpenFeign and Maven. Eureka supplies service locations to the Gateway. Config Server reads the mounted [configuration repository](ebanking-config-repo/).

| Compose service | Port | Responsibility |
| --- | --- | --- |
| angular | 4200 → 80 | SPA and API proxy |
| gateway-service | 8080 | Route allowlist, JWT validation and role checks |
| keycloak | 8180 → 8080 | OpenID Connect and realm roles |
| discovery-service / config-service | 8761 / 8888 | Eureka registry and shared configuration |
| customer-service / ebank-service | 8081 / 8082 | Profiles and ownership / accounts and ledger |
| credit-service | 8083 internal | Credit applications, decisions and Telegram links |
| ai-chatbot-service / mcp-server-service | 8084 / 8085 internal | Gemini, channels and authenticated tools |
| analytics-service / kafka | 8086 / 9092 internal | Streams queries and event broker |
| statement-service | 8087 internal | Monthly jobs, statement retrieval and PDFs |
| keycloak-db / credit-db / statement-db | 5432 each, internal | Separate PostgreSQL 17 instances |

### Repository structure and persistence

The one-shot operations-topic container creates the Kafka topic. Each Java module contains its own `pom.xml`, sources and tests. [Angular](ebanking-angular/) contains role guards, pages and API clients. [Deployment](ebanking-docker/) contains Compose, database initialization and identity provisioning. [Tests](tests/scripts/) and [reports](docs/) capture end-to-end scenarios.

Customer uses **in-memory H2**. Restarting it clears its runtime data. Ebank uses file-backed H2 on `ebank-data`. PostgreSQL, Kafka and analytics state use named volumes. Preserve the existing Compose project and its volumes during demonstrations.

## Security architecture

```mermaid
sequenceDiagram
    actor User
    participant SPA as Angular
    participant KC as Keycloak
    participant GW as Gateway
    participant API as Resource service
    User->>SPA: Sign in
    SPA->>KC: Authorization code request with S256 challenge
    KC-->>SPA: Redirect with code and state
    SPA->>KC: Code and PKCE verifier
    KC-->>SPA: Tokens in memory
    SPA->>GW: Bearer access token
    GW->>GW: Check signature, issuer, audience, time and role
    GW->>API: Forward allowed request with bearer
    API->>API: Validate token and resource access
    API-->>GW: Scoped result or refusal
    GW-->>SPA: HTTP response
    User->>SPA: Sign out
    SPA->>KC: End session
```

The realm is `ebanking-realm` and the API audience is `ebanking-api`. Route guards control navigation. Resource services enforce role and ownership checks using the authenticated subject. Missing or invalid credentials yield HTTP 401. Role violations yield 403 and some personal lookups use 404 to hide foreign records. [Keycloak setup](docs/KEYCLOAK_SETUP.md) · [Security regression evidence](docs/SECURITY_REGRESSION_REPORT.md)

## API overview

Paths below are relative to the Gateway on port 8080. The web application uses the `/api` proxy.

| API | Representative requests | Access |
| --- | --- | --- |
| Customers | `GET /customers/me`, `GET /customers` | Personal profile / advisor directory |
| Accounts | `GET /accounts/customer/{id}`, `GET /accounts/{id}/details` | Owner or advisor |
| Ledger | `POST /accounts/{id}/operations`, `GET /accounts/{id}/operations` | Owner credit or advisor operation / advisor history |
| Credit | `POST /credits`, `GET /credits/me`, `GET /credits/{reference}` | Personal submission and history, scoped details |
| Decisions | `PATCH /credits/{reference}/accept` or `/refuse` | Advisor |
| Telegram | `POST` or `DELETE /credits/me/telegram` | Client pairing and revocation |
| Assistant | `GET /chat?message=...` | Authenticated banking roles |
| Analytics | `GET /analytics/accounts/{id}?from=YYYY-MM-DD&to=YYYY-MM-DD` | Advisor |
| Statements | `GET /statements/me`, `GET /statements/{id}/pdf`, `POST /statements/generate` | Personal reads / advisor generation |

## Getting started

Use Docker Desktop with Linux containers, Compose v2, Git and Node.js 22+ for identity provisioning. Run the following PowerShell commands on a **fresh installation**.

```powershell
git clone https://github.com/mohamed-yawina/ebanking-microservices-spring-cloud.git
Set-Location ebanking-microservices-spring-cloud
Copy-Item ebanking-docker/.env.example ebanking-docker/.env
```

### Environment configuration

Edit the ignored `ebanking-docker/.env` locally. Replace the placeholders in the [environment template](ebanking-docker/.env.example). Compose checks required values even when starting a subset of services.

| Group | Configuration |
| --- | --- |
| Identity | `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD`, `KEYCLOAK_DB_*` |
| Business storage | `CREDIT_DB_*` and `STATEMENT_DB_*` including JDBC URLs, application credentials and bootstrap passwords |
| External integrations | `GEMINI_API_KEY`, `TELEGRAM_BOT_TOKEN`, `TELEGRAM_ALLOWED_USER_ID`, `DISCORD_BOT_TOKEN` and Discord allowlists |
| Machine identities | Provision the Telegram and statement clients below. Their scripts populate local secrets and service subjects. Keep the Telegram proof key local. |

### Docker deployment

Start the identity provider first. After provisioning the service clients, create test users using the [identity guide](docs/KEYCLOAK_SETUP.md). Set `CUSTOMER_KEYCLOAK_ASSOCIATIONS` in the local environment with semicolon-separated `customerId=subject` pairs from the [Customer configuration](ebanking-config-repo/customer-service.properties). Wait for realm discovery to succeed before running the provisioning scripts. Keep the local issuer at `localhost:8180`.

```powershell
$composeArgs = @('--env-file','ebanking-docker/.env','-f','ebanking-docker/compose.yaml')
docker compose @composeArgs config --quiet
docker compose @composeArgs up -d keycloak-db keycloak
Invoke-RestMethod http://localhost:8180/realms/ebanking-realm/.well-known/openid-configuration | Select-Object issuer
node ebanking-docker/keycloak/provision-statement.cjs
node ebanking-docker/keycloak/provision-telegram.cjs
# Complete the user mapping described above before starting the remaining services.

docker compose @composeArgs --parallel 1 build
docker compose @composeArgs up -d
docker compose @composeArgs ps
```

Open [Angular](http://localhost:4200) and check the [Eureka registry](http://localhost:8761). On a running demo, use `ps` for inspection and keep Customer running.

## Testing and quality assurance

Run Maven wrappers one module at a time with JDK 17. Use a Node.js version compatible with the [Angular workspace](ebanking-angular/package.json).

```powershell
Push-Location gateway-service
.\mvnw.cmd "-Dtest=GatewayAuthorizationTest,GatewayJwtValidationTest" test
Pop-Location
Push-Location ebank-service
.\mvnw.cmd "-Dtest=EbankAuthorizationTest" test
Pop-Location
Push-Location ebanking-angular
npm ci
npm test -- --watch=false --include=src/app/pages/banking-interfaces.spec.ts --include=src/app/auth/jwt.interceptor.spec.ts
npm run build
Pop-Location
```

### Validation results

| Evidence | Result |
| --- | --- |
| Local Maven XML inventory | 406 passed across 35 reports |
| Targeted release checks | 161 backend and 142 Angular tests passed |
| Angular production build | 403.97 kB initial bundle, 105.42 kB estimated transfer |
| Running Compose stack | 16 healthy services, 8 Eureka registrations up |
| Gateway probes | 10 anonymous and 10 invalid-token requests returned 401 |

The [final validation report](docs/FINAL_VALIDATION_REPORT.md) distinguishes historical campaigns, targeted reruns and implementation reviews.

## Screenshots gallery

Open any image to inspect the original PNG. The customer dashboard appears at the top of this page.

### Sign-in and personal banking

[![Keycloak sign-in screen](docs/screenshots/login.png)](docs/screenshots/login.png)

| Personal accounts | Account details and activity |
|:---:|:---:|
| [![Personal accounts](docs/screenshots/personal-accounts.png)](docs/screenshots/personal-accounts.png) | [![Account details and activity](docs/screenshots/account-details.png)](docs/screenshots/account-details.png) |

| Deposit confirmation | Personal profile |
|:---:|:---:|
| [![Deposit confirmation](docs/screenshots/bank-deposit.png)](docs/screenshots/bank-deposit.png) | [![Personal profile](docs/screenshots/personal-profile.png)](docs/screenshots/personal-profile.png) |

| Profile details | New credit application |
|:---:|:---:|
| [![Profile details](docs/screenshots/personal-profile-details.png)](docs/screenshots/personal-profile-details.png) | [![New credit application](docs/screenshots/credit-request.png)](docs/screenshots/credit-request.png) |

### Advisor workspace

| Advisor dashboard | Advisor dashboard indicators |
|:---:|:---:|
| [![Advisor dashboard](docs/screenshots/advisor-dashboard.png)](docs/screenshots/advisor-dashboard.png) | [![Advisor dashboard indicators](docs/screenshots/advisor-dashboard-details.png)](docs/screenshots/advisor-dashboard-details.png) |

| Customer directory | Bank account management |
|:---:|:---:|
| [![Customer directory](docs/screenshots/customer-management.png)](docs/screenshots/customer-management.png) | [![Bank account management](docs/screenshots/bank-accounts.png)](docs/screenshots/bank-accounts.png) |

| Advisor view of account activity | Credit review queue |
|:---:|:---:|
| [![Advisor view of account activity](docs/screenshots/advisor-account-details.png)](docs/screenshots/advisor-account-details.png) | [![Credit review queue](docs/screenshots/credit-management.png)](docs/screenshots/credit-management.png) |

| Credit application details | Credit dashboard |
|:---:|:---:|
| [![Credit application details](docs/screenshots/credit-details.png)](docs/screenshots/credit-details.png) | [![Credit dashboard](docs/screenshots/credit-dashboard.png)](docs/screenshots/credit-dashboard.png) |

| Credit statistics | Banking analytics overview |
|:---:|:---:|
| [![Credit statistics](docs/screenshots/credit-dashboard-details.png)](docs/screenshots/credit-dashboard-details.png) | [![Banking analytics overview](docs/screenshots/banking-analytics-overview.png)](docs/screenshots/banking-analytics-overview.png) |

[![Account analytics and operation totals](docs/screenshots/banking-analytics-details.png)](docs/screenshots/banking-analytics-details.png)

### Assistant and Telegram

| Banking assistant | Assistant response |
|:---:|:---:|
| [![Banking assistant](docs/screenshots/ai-assistant.png)](docs/screenshots/ai-assistant.png) | [![Assistant response](docs/screenshots/ai-response.png)](docs/screenshots/ai-response.png) |

| Telegram pairing and credit prompt | Credit dialogue and confirmation instructions |
|:---:|:---:|
| [![Telegram pairing and credit prompt](docs/screenshots/telegram-conversation-1.png)](docs/screenshots/telegram-conversation-1.png) | [![Credit dialogue and confirmation instructions](docs/screenshots/telegram-conversation-2.png)](docs/screenshots/telegram-conversation-2.png) |

| Credit status lookup | Telegram identity checks |
|:---:|:---:|
| [![Credit status lookup](docs/screenshots/telegram-conversation-3.png)](docs/screenshots/telegram-conversation-3.png) | [![Telegram identity checks](docs/screenshots/telegram-conversation-4.png)](docs/screenshots/telegram-conversation-4.png) |

### Statements

| Monthly statement list | Statement balances and entries |
|:---:|:---:|
| [![Monthly statement list](docs/screenshots/bank-statements.png)](docs/screenshots/bank-statements.png) | [![Statement balances and entries](docs/screenshots/statement-details.png)](docs/screenshots/statement-details.png) |

[![Monthly statement PDF](docs/screenshots/statement-pdf.png)](docs/screenshots/statement-pdf.png)

## Known limitations

- A page reload loses the in-memory retry identifier for an uncertain deposit.
- The demonstration runs a single Kafka broker and one analytics instance.
- The monthly schedule, interrupted job recovery and full Telegram cancellation flow still need live verification. External AI and messaging depend on provider credentials.

## Author

**[Mohamed Yawina](https://github.com/mohamed-yawina)** · EMSI · Software Engineering · E-Banking V3

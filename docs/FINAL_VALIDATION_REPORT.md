# E-Banking V3 · Final validation report

**26 December 2026 · Mohamed Yawina · EMSI**

## Executive summary

**Phase 24 — PARTIAL.** The targeted security, deposit and UI checks passed. The running stack served Angular and rejected unauthenticated API access. Existing reports support real multi-user banking, credit and analytics flows. The official V3 assignment was unavailable in the repository, so academic conformity remains open. The largest evidence gaps concern live Telegram cancellation, statement access across customers and scheduled job recovery.

**Phase 25 — Documentation and packaging.** The [project guide](../README.md) covers architecture, ports, installation, APIs and the original screenshots. GitHub branch verification is a separate release gate. This report records the application evidence available before publication.

## Evidence and measurements

| Scope | Result | Evidence and boundary |
| --- | --- | --- |
| Backend inventory | 406 tests, 0 errors, 0 failures, 0 skipped | 35 local Maven Surefire XML files across 10 modules. Inventory includes the targeted runs. |
| Backend rerun | 161/161 | GatewayAuthorizationTest 107, GatewayJwtValidationTest 14, EbankAuthorizationTest 40. Maven wrappers in offline mode, serial execution. |
| Angular baseline | 237 tests in 13 suites, 0 failures or skips reported | Phase 24.3 handover. Full Angular result file unavailable. The reported 643 combines this figure and the 406 backend results. |
| Angular rerun | 142/142 in seven files | 69 in banking interfaces and JWT interceptor, 24 in auth.service.spec.ts and 49 in customer and advisor dashboards, credit and analytics. Tests count toward the existing scope. |
| Production build | PASS | Angular CLI completed in 4.763 s. Initial bundle 403.97 kB, estimated transfer 105.42 kB. These are build measurements. |
| Deployment | PASS | Repository Compose configuration validated. All 16 running containers healthy, eight Eureka registrations UP. Angular HTTP 200. The topic initializer runs to completion separately. |
| Live security probes | PASS | Correct realm issuer and S256 advertised. Gateway returned 401 on all 10 anonymous and 10 invalid-bearer probes. |
| Images | PASS | 28 source PNGs, 28 byte-identical additions and 28 distinct embedded images. The nine earlier screenshots remain in the repository. |

### E2E evidence

- [Keycloak](KEYCLOAK_TEST_REPORT.md) records real client1, client2 and advisor1 code exchanges, JWT signatures, distinct subjects and HTTP 401 from UserInfo after natural expiry. The final recorded campaign passed 48 checks with zero failures or blocked cases, including expiry. [Angular OIDC](ANGULAR_OIDC_REPORT.md) covers the browser callback, state and PKCE. [Phase 5](PHASE5_VALIDATION_REPORT.md) records 102/102 historical browser checks.
- [Customer](GATEWAY_CUSTOMER_E2E_REPORT.md) and [Ebank](EBANK_E2E_REPORT.md) cover identity forwarding and cross-customer refusals. [Credit](PHASE7_VALIDATION_REPORT.md) records an initial 51 passes and five failures, resolved in a 25/25 targeted rerun, including concurrent decisions. [Chatbot and MCP](CHATBOT_MCP_E2E_REPORT.md) includes a real Gemini response, injection attempts and cross-account refusals.
- [Ledger and Kafka](PHASE13_15_VALIDATION_REPORT.md) records 10/10 functional scenarios. The fixture opened at 1,000 MAD, received 500 and paid 200. The two operations closed at 1,300 MAD. Replaying the debit preserved the count. Analytics returned 403 for CLIENT and 200 for ADVISOR.
- This release used read-only discovery, anonymous and invalid-token probes. The ten anonymous paths covered customers, accounts, operation submission, personal and global credit, analytics, personal statements, PDF, chat and MCP. The ten invalid-bearer probes covered customer, account details, operations, credit, pairing, statement list and PDF, analytics and chat. Authentication precedes resource lookup. A 401 alone cannot establish ownership or routing.
- No new interactive login or banking write was needed for the targeted checks. The existing [Keycloak runner](../tests/scripts/test-keycloak.ps1) supports `-ApiSmoke` and natural expiry. Run it on a configured test stack with manual login and `-LoginTimeoutSeconds 300`. It appends to the historical report. The Ebank circuit-breaker scenario stops Customer and is unsuitable for the live demo. Apply the current CLIENT credit rule when interpreting earlier role matrices.

## V3 traceability matrix

The scope comes from the supplied mission and repository reports. An original professor-issued V3 specification was unavailable. PASS requires execution evidence for the stated behavior. PARTIAL identifies incomplete coverage. FAIL denotes an observed unresolved failure. NON TESTÉ means the result has no execution evidence.

| Exigence | Fonctionnalité | Microservice | Preuve | Statut |
| --- | --- | --- | --- | --- |
| Academic specification | Match original requirements line by line | Project | Official brief unavailable | NON TESTÉ |
| Service discovery and deployment | Registry, configuration, live health | Discovery, Config, Gateway | Compose and Eureka observations above | PASS |
| Identity | OIDC, PKCE, issuer, audience, RS256, expiry | Keycloak, Gateway | Keycloak report and GatewayJwtValidationTest | PASS |
| Sessions | Renewal, logout, change of subject | Angular | [Phase 5](PHASE5_VALIDATION_REPORT.md), interceptor tests, AuthService review. AuthService tests cover refresh failure and local logout. Full logout across tabs unverified | PARTIAL |
| Customer isolation | Profile, accounts, details and foreign access denial | Customer, Ebank | Historical E2E and banking-interfaces.spec.ts | PASS |
| Advisor operations | Customer and account management, history | Gateway, Customer, Ebank | Phase 5, Ebank E2E and ledger authorization tests | PASS |
| Deposit | Owned account, explicit confirmation, positive credit, reject foreign accounts and client debits | Angular, Gateway, Ebank | EbankAuthorizationTest and banking-interfaces.spec.ts | PASS |
| Replay protection | Same operation UUID, duplicate clicks and uncertain response | Angular, Ebank | Retry and idempotency tests. Full reload recovery unverified | PARTIAL |
| Credit | Submission, owner history, decisions, reasons and conflicts | Credit | Phase 7 and credits.spec.ts | PASS |
| Credit indicators | Advisor statistics and channel views | Angular, Credit | [Dashboard](screenshots/credit-dashboard.png), dashboard tests. No independent channel reconciliation | PARTIAL |
| Assistant | Gemini, MCP authorization, user isolation | AI Chatbot, MCP, Gateway | Chatbot MCP E2E report | PASS |
| Telegram | Pairing, confirmation, cancellation, status and web consistency | AI Chatbot, MCP, Credit | [Conversation](screenshots/telegram-conversation-3.png), credits.spec.ts, CreditRequestServiceTest, TelegramCredit code. Live negative cases outstanding | PARTIAL |
| Streaming | Publication, deduplication, debit and credit totals, count | Ebank, Kafka, Analytics | Phases 13–15, AnalyticsTest.realBrokerReplayAndRestore | PASS |
| Analytics UI | Date filters and net flow | Angular | analytics.spec.ts and [advisor view](screenshots/banking-analytics-details.png). Live refresh after a new event unverified | PARTIAL |
| Batch calculation | Opening and closing balances, duplicate operation rejection | Statement | StatementItemProcessorTest and StatementItemReaderTest | PASS |
| Monthly schedule | First day at 02:00 UTC for prior month | Statement | MonthlyStatementScheduler source only | NON TESTÉ |
| Batch rerun | One row per account and month | Statement | Unique constraints and writer upsert. No repeated production job observed | PARTIAL |
| Interruption | Restart an interrupted statement job | Statement | No controlled interruption evidence | NON TESTÉ |
| Statement delivery | List, details, PDF and ownership | Statement, Gateway | StatementPdfServiceTest, StatementCustomerContextTest, source review, 401 probes and [PDF](screenshots/statement-pdf.png). Authenticated foreign PDF refusal unverified | PARTIAL |
| Persistence | Ledger, identity, applications and statements | Ebank, Keycloak, Credit, Statement | Compose mounts, phase 7 and phase 13–15 evidence. Statement recovery unverified, Customer is volatile | PARTIAL |

## Security and release changes

The incoming workspace contained the CLIENT deposit implementation, tests, session changes and a Keycloak report update. The release includes those changes. The Gateway permits both roles to reach the operation endpoint. Ebank requires a CLIENT credit to an owned account and checks ownership through Customer. A missing mapping or Customer outage blocks the write. The advisor ledger route retains its separate authorization. The targeted Gateway JWT tests include a signed expired token, wrong issuer, audience and signature.

The form checks finite positive amounts and cent precision. Ledger checks decimal scale after stripping trailing zeros. Angular binds the operation to the current subject, checks the acknowledgement and retains the same UUID after an uncertain response. A reload or navigation can lose that in-memory state. A second request with a fresh UUID is a new deposit. No live double deposit was attempted.

The repository scan covered tracked and candidate files, Git objects reachable from both integration tips, selected credential patterns, local credential comparisons and screenshot OCR. Local environment files are ignored. No matching active credential was identified. The Telegram images include demonstration pairing and confirmation strings. Pairing consumes the code and the dialog expires in five minutes. BotFather previews show a message excerpt without a bot credential. OCR and pattern checks have limited detection coverage.

## Workflow verification notes

### Angular credit request

```mermaid
sequenceDiagram
    actor Client
    participant UI as Angular
    participant G as Gateway
    participant C as Credit
    participant U as Customer
    participant DB as Credit PostgreSQL
    actor Advisor
    Client->>UI: Confirm amount and term
    UI->>G: POST /credits with bearer
    G->>C: Forward CLIENT request
    C->>U: GET /customers/me via Feign
    U-->>C: Linked customer
    C->>DB: Insert pending request with ANGULAR channel
    C-->>G: Server reference
    G-->>UI: Creation result
    Advisor->>G: PATCH decision by reference
    G->>C: Forward ADVISOR request
    C->>DB: Record decision on pending request
    UI->>G: GET /credits/me
    G->>C: Resolve personal history
    C-->>G: Customer requests and status
    G-->>UI: Updated history
```

### Telegram credit request

```mermaid
sequenceDiagram
    actor Client
    participant Web as Angular
    participant G as Gateway
    participant C as Credit
    participant Bot as AI Chatbot
    participant KC as Keycloak
    participant MCP as MCP Server
    Client->>Web: Request pairing code
    Web->>G: POST /credits/me/telegram
    G->>C: Forward CLIENT identity
    C-->>G: Short-lived code
    G-->>Web: Display once
    Client->>Bot: Send pairing command via Telegram
    Bot->>KC: Request delegate credentials grant
    KC-->>Bot: Service access token
    Bot->>MCP: Delegate with signed event
    MCP->>C: POST /internal/telegram/credit
    C->>C: Consume code and bind Telegram identity
    loop Each subsequent command via Telegram
        Client->>Bot: Send command or input
        Bot->>MCP: Authenticated tool call
        MCP->>C: Forward token and proof
        alt Amount and term collected
            C-->>MCP: Summary and confirmation challenge
        else Valid explicit confirmation
            C->>C: Create pending TELEGRAM request
        else Cancellation or expiry
            C->>C: Clear dialogue
        else Status
            C->>C: Query linked customer's applications
        end
        MCP-->>Bot: Tool response
        Bot-->>Client: Reply on Telegram
    end
```

Credit uses a shared application service for the two channels. The internal handler checks proof, expiry and message ordering, locks the link and tests the confirmation hash. The [Telegram handler](../credit-service/src/main/java/ma/emsi/creditservice/telegram/TelegramCredit.java) and [pairing controller](../credit-service/src/main/java/ma/emsi/creditservice/telegram/TelegramLinks.java) define these checks. A full cross-channel test would compare one confirmed reference with the web history, cancel a second draft and check a different customer's access. This exercise remains open.

### Kafka Streams

```mermaid
flowchart LR
    Op[Authorized operation] --> Ledger[(H2 ledger)]
    Ledger --> Relay[LedgerRelay]
    Relay -->|Account key| Topic[bank.operations.v1]
    Topic --> Streams[Kafka Streams]
    Streams --> Seen{Seen account and UUID?}
    Seen -->|Yes| Skip[Skip replay]
    Seen -->|No| Daily[(Daily UTC totals)]
    Daily --> Query[Analytics date range]
    Advisor[Angular advisor] --> Gateway --> Query
    Query -->|Count and debit and credit totals| Gateway
```

The relay marks a committed entry after Kafka acknowledgement. Verify a controlled fixture by comparing the advisor operation list and analytics over the same UTC dates. Allow for relay delay and state restoration. The [operations guide](PHASE13_15_OPERATIONS.md) describes migration and replay. Single-broker operation limits resilience.

### Monthly Spring Batch statements

```mermaid
flowchart TD
    Schedule[Monthly scheduler] --> Job[Monthly statement job]
    Advisor[Advisor via Gateway] -->|Generate for month| Job
    Job --> Reader[Item reader]
    Reader -->|Machine JWT and paginated REST| Ledger[Ebank internal operations]
    Ledger --> Processor[Check ownership, sequence and balance chain]
    Processor --> Writer[Upsert statement and replace operation rows]
    Writer --> DB[(Statement PostgreSQL)]
    Client[Client via Gateway] --> Context[Resolve customer via Feign]
    Context --> Query[Query by customer and statement ID]
    DB --> Query
    Query --> Detail[JSON details]
    Query --> PDF[PDF rendering]
```

The [scheduler](../statement-service/src/main/java/ma/emsi/statementservice/scheduler/MonthlyStatementScheduler.java) targets the previous UTC month. The reader uses a dedicated machine identity. The processor verifies that opening balance plus credits minus debits equals closing balance. The writer uses a unique account/month key and replaces its operation rows. The PDF controller calls the owner-scoped query before rendering. Five PDF tests cover validity, amounts, metadata, pagination and decimal precision.

To close the remaining batch evidence on a disposable stack, compare account/month counts and operation IDs across two runs, interrupt a controlled job and inspect its restart, then exercise the PDF endpoint as owner and as a second customer. Retain the scheduled execution record separately.

## Verdict

**READY WITH RESERVATIONS** for an academic demonstration. The recorded tests cover authentication, ownership, the core ledger, advisor decisions and analytics. The missing rubric and unobserved channel, PDF and batch scenarios limit the scope of the sign-off.

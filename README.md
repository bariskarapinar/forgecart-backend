<div align="center">
  <img src="docs/assets/forgecart-banner.svg" alt="ForgeCart — Modular Commerce Backend" width="100%" />
  <br />
  <a href="#features"><img src="https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21" /></a>
  <a href="#features"><img src="https://img.shields.io/badge/Spring%20Boot-4.2.0-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 4.2" /></a>
  <a href="#database-design"><img src="https://img.shields.io/badge/PostgreSQL-17-4169E1?style=for-the-badge&logo=postgresql&logoColor=white" alt="PostgreSQL" /></a>
  <a href="#run-tests"><img src="https://img.shields.io/badge/Tests-JUnit%205-25A162?style=for-the-badge&logo=junit5&logoColor=white" alt="JUnit 5" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg?style=for-the-badge" alt="MIT License" /></a>
  <p><strong>A production-minded reference backend for commerce workflows.</strong></p>
  <p>Catalog · Inventory · Checkout · Orders · Security · Idempotency · Transactional Outbox</p>
</div>

---

## Contents

- [1. Overview](#1-overview)
- [2. Why ForgeCart?](#2-why-forgecart)
- [3. Features](#3-features)
- [4. Technology Stack](#4-technology-stack)
- [5. Architecture](#5-architecture)
- [6. Request Lifecycle](#6-request-lifecycle)
- [7. Checkout and Consistency](#7-checkout-and-consistency)
- [8. Order Lifecycle](#8-order-lifecycle)
- [9. Transactional Outbox](#9-transactional-outbox)
- [10. Database Design](#10-database-design)
- [11. Security Model](#11-security-model)
- [12. API Reference](#12-api-reference)
- [13. Getting Started](#13-getting-started)
- [14. Configuration](#14-configuration)
- [15. Running Tests](#15-running-tests)
- [16. Observability](#16-observability)
- [17. Project Structure](#17-project-structure)
- [18. Design Decisions](#18-design-decisions)
- [19. Operational Notes](#19-operational-notes)
- [20. Roadmap](#20-roadmap)
- [21. Contributing](#21-contributing)
- [22. License](#22-license)

---

# 1. Overview

**ForgeCart** is a backend-only commerce platform built to demonstrate how a larger Java service can be structured without turning a portfolio repository into a collection of unrelated CRUD endpoints.

The application models a compact but meaningful commerce domain. Customers can create accounts, browse a product catalog, submit orders and inspect their order history. Administrators can manage products, change inventory levels and move orders through their fulfilment lifecycle.

The interesting engineering work lives behind those endpoints:

- Checkout is a single database transaction.
- Inventory rows are locked while stock is being consumed.
- Order requests are idempotent when the caller supplies an `Idempotency-Key`.
- The request fingerprint prevents accidental reuse of a key for a different cart.
- Price and product details are snapshotted into order lines.
- Stock movements are recorded as an audit trail.
- Domain events are written to an outbox in the same transaction as the aggregate change.
- Authentication is stateless and uses signed JWT access tokens.

ForgeCart is intentionally implemented as a **modular monolith**. It keeps one deployable application and one transactional database, while separating the catalog, inventory, order, identity and outbox responsibilities into clear modules. This is a deliberate starting point: operational complexity stays low, while the internal boundaries remain visible and testable.

> **Scope note:** ForgeCart is a portfolio/reference implementation, not a payment processor or a ready-made production commerce service. The default outbox publisher logs events; it is the adapter seam for a real broker integration. Payment capture, refunds, tax calculation, shipping integrations and customer-facing UI are outside the current scope.

## What the project demonstrates

| Concern | Implementation |
|---|---|
| Authentication | JWT bearer tokens, BCrypt password hashing |
| Authorization | Customer and Admin roles |
| Catalog | Search, pagination, activation/deactivation |
| Inventory | Pessimistic row locking, non-negative stock invariant |
| Checkout | Transactional order creation and stock deduction |
| Retry safety | Per-customer idempotency keys and SHA-256 request fingerprints |
| Order lifecycle | Explicit, validated state transitions |
| Auditability | Immutable inventory movement records |
| Async integration seam | Transactional outbox with retry tracking |
| Schema evolution | Versioned Flyway migrations |
| Operations | Actuator health and metrics, request correlation IDs |

---

# 2. Why ForgeCart?

A useful backend portfolio project should show more than framework familiarity. It should expose decisions around consistency, failure handling, access control, persistence and API design.

A typical demonstration app might implement:

```text
POST /products
GET  /products
PUT  /products/{id}
DELETE /products/{id}
```

Those endpoints are useful, but they do not prove that the application handles two customers trying to buy the final unit, a client retrying after a network timeout, or an order cancellation that needs to restore inventory.

ForgeCart uses those cases as first-class design inputs.

### The domain in one picture

```mermaid
flowchart LR
    Customer([Customer]) -->|register / login| Identity[Identity & Access]
    Customer -->|browse| Catalog[Product Catalog]
    Customer -->|checkout| Orders[Order Management]
    Admin([Administrator]) -->|manage| Catalog
    Admin -->|adjust| Inventory[Inventory Management]
    Admin -->|fulfil| Orders
    Orders <-->|lock / decrement / restore| Inventory
    Catalog -->|product data| Orders
    Orders -->|domain event| Outbox[(Transactional Outbox)]
    Outbox --> Publisher[Outbox Publisher Adapter]
    Identity --> Database[(PostgreSQL)]
    Catalog --> Database
    Inventory --> Database
    Orders --> Database
    Outbox --> Database
```

---

# 3. Features

## Identity and access

- Customer registration and login.
- BCrypt password hashing with a work factor of 12.
- Signed JWT access tokens with issuer, subject, issue time, expiry, email, display name and role claims.
- Stateless Spring Security resource-server validation.
- Role-based access for administrative endpoints.
- Optional first-admin bootstrap through environment variables.

## Product catalog

- Unique SKU values, normalized to uppercase.
- Product name, description, price and ISO-style three-character currency code.
- Active/inactive product lifecycle instead of destructive deletion.
- Text search over product name and SKU.
- Pageable catalog queries with a server-side maximum page size.
- Optimistic version field for detecting concurrent product updates.

## Inventory

- One inventory record per product.
- Non-negative stock invariant enforced in both the domain model and database schema.
- Pessimistic row locking for checkout and administrative stock adjustments.
- Movement history for manual changes, order placement and order cancellation.
- Quantity-after snapshot on every movement.

## Orders and checkout

- Multi-line orders with a maximum of 50 distinct items per request.
- Server-side price calculation; client-supplied prices are never accepted.
- Currency consistency validation across all order lines.
- Immutable product name, SKU and unit-price snapshots on the order.
- Customer-scoped order history and ownership checks.
- Explicit order status transitions.
- Cancellation restores stock while the order is still eligible for cancellation.
- Admin order listing and status advancement.

## Reliability and operability

- Idempotent checkout protected by a database unique constraint and a per-customer lock.
- Transactional outbox records committed alongside order changes.
- Scheduled outbox relay with attempt tracking and terminal failure state.
- Standardized Problem Details responses for application errors.
- `X-Request-Id` response header for request correlation.
- Actuator health and metrics endpoints.
- Docker image using a separate build stage and non-root runtime user.
- GitHub Actions build workflow.

---

# 4. Technology Stack

| Area | Choice | Reason |
|---|---|---|
| Language | Java 21 | LTS baseline and modern language features |
| Framework | Spring Boot 4.2.0 | Application lifecycle, auto-configuration and production integrations |
| Web | Spring MVC | Straightforward HTTP API and validation model |
| Security | Spring Security + OAuth2 Resource Server | Standard bearer-token validation and authorization |
| Token format | JWT / HS256 | Signed, stateless access tokens |
| Persistence | Spring Data JPA / Hibernate | Repository abstraction and transaction management |
| Database | PostgreSQL 17 | Relational constraints, locking and transactional durability |
| Migrations | Flyway | Repeatable, version-controlled schema evolution |
| API docs | springdoc-openapi | OpenAPI document and interactive Swagger UI |
| Operations | Spring Boot Actuator + Micrometer | Health, readiness and application metrics |
| Tests | JUnit 5 + AssertJ | Domain behaviour and regression tests |
| Local environment | Docker Compose | Reproducible PostgreSQL and API runtime |
| CI | GitHub Actions | Automated Java build and test execution |

The Spring Boot 4 line uses the `spring-boot-starter-webmvc` starter rather than the older `spring-boot-starter-web` name. The project pairs Spring Boot 4.2 with springdoc-openapi 3.2.x.

---

# 5. Architecture

## 5.1 Style: modular monolith

ForgeCart is not split into independently deployed microservices. All domain modules run in one Spring Boot process and participate in the same PostgreSQL transaction when a use case needs atomicity.

```mermaid
flowchart TB
    subgraph Edge[HTTP Edge]
      Controllers[REST Controllers]
      Validation[Bean Validation]
      Security[JWT Authentication / RBAC]
      Errors[Problem Details Handler]
    end

    subgraph Modules[Application Modules]
      Auth[Identity & Auth]
      Products[Catalog]
      Stock[Inventory]
      Sales[Orders]
      Events[Outbox]
    end

    subgraph Infra[Infrastructure]
      JPA[Spring Data JPA]
      Flyway[Flyway Migrations]
      Actuator[Actuator / Micrometer]
      Scheduler[Scheduled Outbox Relay]
    end

    subgraph Data[Persistence]
      PG[(PostgreSQL)]
    end

    Controllers --> Validation --> Security
    Controllers --> Auth
    Controllers --> Products
    Controllers --> Stock
    Controllers --> Sales
    Sales <--> Stock
    Sales --> Events
    Auth --> JPA
    Products --> JPA
    Stock --> JPA
    Sales --> JPA
    Events --> JPA
    Scheduler --> Events
    JPA --> PG
    Flyway --> PG
    Actuator -. observes .-> Modules
```

## 5.2 Dependency direction

The HTTP layer delegates to application services. Services coordinate domain entities and repositories. Domain entities enforce their own invariants instead of relying exclusively on controller validation.

```mermaid
flowchart TD
    A[REST Controller] --> B[Application Service]
    B --> C[Domain Entity]
    B --> D[Repository Port]
    D --> E[Spring Data JPA]
    E --> F[(PostgreSQL)]
    B --> G[Other Module Service]
    G --> C
```

### Architectural rules

1. Controllers do not contain business workflows.
2. Request DTOs are not JPA entities.
3. Services define transaction boundaries.
4. Domain objects reject invalid state transitions.
5. Repositories are scoped to the module that owns the aggregate or table.
6. Cross-module calls use explicit service or domain interfaces where practical.
7. External side effects must not be performed before the database transaction commits; use the outbox seam for such integrations.

## 5.3 Why not microservices?

A checkout spanning order and inventory needs a clear consistency model. In a single PostgreSQL transaction, stock deduction and order persistence can succeed or fail together. Extracting those modules into separate services would require distributed workflow orchestration, compensating actions and more operational infrastructure.

The modular monolith keeps that complexity out of the first implementation. If scale or team boundaries later justify extraction, the outbox and module boundaries provide a migration path.

---

# 6. Request Lifecycle

A request travels through the servlet filter chain, security, controller validation, application service, transaction manager and persistence layer.

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Filter as RequestIdFilter
    participant Sec as Spring Security
    participant API as REST Controller
    participant App as Application Service
    participant DB as PostgreSQL

    Client->>Filter: HTTP request
    Filter->>Filter: Generate request UUID
    Filter->>Sec: Continue with X-Request-Id
    Sec->>Sec: Validate JWT / check authority
    Sec->>API: Authenticated request
    API->>API: Validate DTO
    API->>App: Invoke use case
    App->>DB: Begin transaction / read / write
    DB-->>App: Result
    App-->>API: Response DTO
    API-->>Client: HTTP response + X-Request-Id
```

## Error response format

Errors are returned using the Spring `ProblemDetail` representation. Validation errors also include a map of invalid fields.

```json
{
  "type": "about:blank",
  "title": "Business rule conflict",
  "status": 409,
  "detail": "Insufficient stock for 'SKU-42'. Available: 1, requested: 2.",
  "instance": "/api/v1/orders",
  "timestamp": "2026-12-19T12:00:00Z"
}
```

Validation error example:

```json
{
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more request fields are invalid.",
  "errors": {
    "email": "must be a well-formed email address",
    "password": "size must be between 12 and 72"
  }
}
```

The exact message text can vary by validation provider and locale. Clients should rely on the HTTP status and the `errors` property rather than parsing prose.

---

# 7. Checkout and Consistency

Checkout is the most important workflow in the application. It protects the inventory invariant and makes client retries safe.

## 7.1 Checkout sequence

```mermaid
sequenceDiagram
    autonumber
    actor Customer
    participant API as OrderController
    participant Service as OrderService
    participant User as UserRepository
    participant Product as ProductRepository
    participant Stock as InventoryRepository
    participant Order as OrderRepository
    participant Outbox as OutboxRepository
    participant DB as PostgreSQL

    Customer->>API: POST /orders + Idempotency-Key
    API->>Service: placeOrder(customer, key, cart)
    Service->>DB: BEGIN
    Service->>User: SELECT customer FOR UPDATE
    User-->>Service: Locked customer
    Service->>Order: Find by customer + key
    alt Matching request already exists
        Order-->>Service: Existing order
        Service-->>API: Existing order response
        API-->>Customer: 201 Created (same order representation)
    else New checkout
        loop Each unique order line
            Service->>Product: Load active product
            Product-->>Service: Current product and price
            Service->>Stock: SELECT inventory FOR UPDATE
            Stock-->>Service: Locked stock row
            Service->>Service: Check availability and calculate line total
            Service->>Stock: Decrement on-hand quantity
        end
        Service->>Order: Insert order + immutable line snapshots
        Service->>Outbox: Insert OrderPlaced event
        Service->>DB: COMMIT
        Service-->>API: Order response
        API-->>Customer: 201 Created
    end
```

## 7.2 Transaction boundary

The following operations are part of one transaction:

```text
BEGIN
  Lock customer row
  Check idempotency key
  Lock each inventory row
  Validate product state and stock
  Decrement inventory
  Append inventory movement rows
  Insert customer order
  Insert order line snapshots
  Insert outbox event
COMMIT
```

If any check or database write fails, the transaction rolls back. The order is not persisted and all inventory changes made earlier in that transaction are rolled back as well.

## 7.3 Preventing overselling

A simple `SELECT quantity` followed by `UPDATE quantity` is unsafe under concurrent checkouts. Two requests could both read the same stock value before either writes.

ForgeCart obtains a pessimistic write lock on the inventory row:

```sql
SELECT i.*
FROM inventory_items i
JOIN products p ON p.id = i.product_id
WHERE p.id = :productId
FOR UPDATE;
```

The lock serializes competing mutations for the same product. Multi-item carts acquire inventory locks in sorted product-ID order, reducing deadlock risk when concurrent carts overlap. The domain method then enforces the non-negative invariant:

```java
public void changeQuantity(int delta) {
    int next = quantityOnHand + delta;
    if (next < 0) {
        throw new BusinessConflictException("Insufficient stock...");
    }
    quantityOnHand = next;
}
```

The database also has a `CHECK (quantity_on_hand >= 0)` constraint. The application-level rule gives a useful business error; the database constraint is the final integrity guard.

## 7.4 Idempotency

Clients must send a unique `Idempotency-Key` header for each logical checkout attempt. A key is scoped to the authenticated customer.

Two safeguards are used together:

- A pessimistic lock on the customer row serializes concurrent checkout attempts by the same customer.
- A unique database constraint on `(customer_id, idempotency_key)` protects the invariant at persistence level.

ForgeCart stores a SHA-256 fingerprint of the canonicalized cart. Reusing the same key with the same cart returns the original order. Reusing the key with a different cart returns `409 Conflict`.

```mermaid
flowchart TD
    A[Checkout request] --> B[Validate Idempotency-Key]
    B --> C[Lock customer row]
    C --> D{Key exists?}
    D -- No --> E[Fingerprint cart]
    E --> F[Create order and stock movements]
    F --> G[Commit]
    D -- Yes --> H{Fingerprint matches?}
    H -- Yes --> I[Return original order]
    H -- No --> J[409 Conflict]
```

## 7.5 Price integrity

The client submits product IDs and quantities only. The backend reads current product prices from PostgreSQL and calculates line totals using `BigDecimal`.

Each order line stores:

- Product ID reference
- SKU snapshot
- Product-name snapshot
- Quantity
- Unit-price snapshot
- Line-total snapshot

A later product rename or price update does not rewrite historical order lines.

---

# 8. Order Lifecycle

Order status transitions are explicit. The domain entity rejects transitions that are not part of the state machine.

```mermaid
stateDiagram-v2
    [*] --> PLACED
    PLACED --> CONFIRMED: Admin confirms
    PLACED --> CANCELLED: Customer/Admin cancels
    CONFIRMED --> PROCESSING: Fulfilment starts
    CONFIRMED --> CANCELLED: Customer/Admin cancels
    PROCESSING --> SHIPPED: Shipment created
    SHIPPED --> DELIVERED: Delivery completed
    DELIVERED --> [*]
    CANCELLED --> [*]
```

| Current state | Allowed next state(s) | Notes |
|---|---|---|
| `PLACED` | `CONFIRMED`, `CANCELLED` | Initial state after checkout |
| `CONFIRMED` | `PROCESSING`, `CANCELLED` | Cancellation restores stock |
| `PROCESSING` | `SHIPPED` | Cancellation is no longer allowed |
| `SHIPPED` | `DELIVERED` | Terminal fulfilment path |
| `DELIVERED` | — | Terminal state |
| `CANCELLED` | — | Terminal state |

Cancellation is only allowed before processing begins. The inventory is restored by locking the relevant inventory rows and recording `ORDER_CANCELLED` movements. The cancellation and stock restoration share one transaction.

---

# 9. Transactional Outbox

Publishing an event directly to a broker inside a database transaction creates a dual-write problem. The database might commit while the broker publish fails, or the broker might accept an event while the database later rolls back.

ForgeCart writes an outbox row in the same transaction as the order change. A scheduled relay reads pending rows and hands them to an `OutboxPublisher` adapter.

```mermaid
sequenceDiagram
    autonumber
    participant Order as OrderService
    participant DB as PostgreSQL
    participant Relay as OutboxRelay
    participant Adapter as OutboxPublisher

    Order->>DB: INSERT customer_order
    Order->>DB: INSERT order_items
    Order->>DB: INSERT inventory movements
    Order->>DB: INSERT outbox_events (PENDING)
    Note over Order,DB: All writes commit together
    Relay->>DB: SELECT pending events FOR UPDATE
    DB-->>Relay: Batch of events
    loop Each event
      Relay->>Adapter: publish(event)
      alt Publish succeeds
        Adapter-->>Relay: success
        Relay->>DB: Mark PUBLISHED + published_at
      else Publish fails
        Adapter-->>Relay: exception
        Relay->>DB: Increment attempts, save last_error
      end
    end
```

## Event envelope

An outbox row contains:

| Field | Meaning |
|---|---|
| `id` | Unique event identifier |
| `aggregate_type` | Aggregate family, e.g. `CustomerOrder` |
| `aggregate_id` | Aggregate identifier |
| `event_type` | Event name, e.g. `OrderPlaced` |
| `payload` | Event payload serialized as JSON text |
| `status` | `PENDING`, `PUBLISHED` or `FAILED` |
| `attempt_count` | Number of unsuccessful attempts |
| `published_at` | Successful publication timestamp |
| `last_error` | Most recent publication error |

## Delivery semantics and production extension

The relay is designed around **at-least-once delivery**. A process can publish successfully and stop before the database transaction marks the row as published; a later relay attempt can therefore publish the same event again. A real consumer must be idempotent, usually by storing processed event IDs.

The included `LoggingOutboxPublisher` is intentionally a local adapter. Replace it with a Kafka, RabbitMQ or cloud-event publisher while keeping the persistence and relay contract. The project does not claim to ship with a broker or exactly-once delivery.

---

# 10. Database Design

PostgreSQL is the system of record. Schema changes are applied through Flyway migrations in `src/main/resources/db/migration`.

## 10.1 Entity relationship diagram

```mermaid
erDiagram
    USERS ||--o{ CUSTOMER_ORDERS : places
    USERS ||--o{ INVENTORY_MOVEMENTS : performs
    PRODUCTS ||--|| INVENTORY_ITEMS : tracks
    PRODUCTS ||--o{ INVENTORY_MOVEMENTS : records
    CUSTOMER_ORDERS ||--|{ ORDER_ITEMS : contains
    PRODUCTS ||--o{ ORDER_ITEMS : snapshots

    USERS {
      uuid id PK
      varchar email UK
      varchar password_hash
      varchar display_name
      varchar role
      boolean enabled
      timestamptz created_at
      timestamptz updated_at
    }
    PRODUCTS {
      uuid id PK
      varchar sku UK
      varchar name
      numeric price
      varchar currency
      varchar status
      bigint version
    }
    INVENTORY_ITEMS {
      uuid id PK
      uuid product_id FK,UK
      integer quantity_on_hand
      bigint version
    }
    INVENTORY_MOVEMENTS {
      uuid id PK
      uuid product_id FK
      uuid performed_by FK
      varchar type
      integer quantity_delta
      integer quantity_after
    }
    CUSTOMER_ORDERS {
      uuid id PK
      uuid customer_id FK
      varchar status
      numeric total
      varchar currency
      varchar idempotency_key
      varchar request_fingerprint
      bigint version
    }
    ORDER_ITEMS {
      uuid order_id PK,FK
      integer line_number PK
      uuid product_id FK
      varchar product_sku
      varchar product_name
      integer quantity
      numeric unit_price
      numeric line_total
    }
    OUTBOX_EVENTS {
      uuid id PK
      varchar aggregate_type
      uuid aggregate_id
      varchar event_type
      text payload
      varchar status
      integer attempt_count
      timestamptz published_at
    }
```

## 10.2 Tables at a glance

| Table | Responsibility | Important constraints |
|---|---|---|
| `users` | Identity and roles | Unique email, role check |
| `products` | Product catalog | Unique SKU, positive price |
| `inventory_items` | Current stock | Unique product, non-negative quantity |
| `inventory_movements` | Stock audit trail | Product FK, non-negative resulting quantity |
| `customer_orders` | Order header and idempotency | Unique customer/key, valid status |
| `order_items` | Immutable order-line snapshots | Composite primary key, positive quantities and prices |
| `outbox_events` | Durable event handoff | Valid status and attempt count |

## 10.3 Index strategy

Indexes target the read and coordination patterns used by the application:

- Product status and name for active catalog browsing.
- SKU for administrative lookup.
- Product and creation time for inventory movement history.
- Customer and creation time for order history.
- Order status and creation time for operations queues.
- Outbox status and creation time for pending-event polling.
- Unique `(customer_id, idempotency_key)` for safe retry detection.

For a real workload, index decisions should be validated with production-like data and `EXPLAIN (ANALYZE, BUFFERS)`. This repository does not include synthetic benchmark claims.

## 10.4 Migration policy

- Never edit a migration that has already been applied to a shared database.
- Add a new migration such as `V2__add_shipping_address.sql` for subsequent schema changes.
- Keep application and migration changes in the same pull request.
- Use database constraints for invariants that must survive application bugs or concurrent requests.

---

# 11. Security Model

## 11.1 Roles

| Role | Capabilities |
|---|---|
| `CUSTOMER` | Browse products, create orders, view own orders, cancel eligible own orders |
| `ADMIN` | All admin catalog operations, stock adjustments, movement history, order operations |

## 11.2 Endpoint access matrix

| Endpoint family | Anonymous | Customer | Admin |
|---|:---:|:---:|:---:|
| `POST /api/v1/auth/register` | ✓ | ✓ | ✓ |
| `POST /api/v1/auth/login` | ✓ | ✓ | ✓ |
| `GET /api/v1/products/**` | ✓ | ✓ | ✓ |
| `POST /api/v1/orders` | — | ✓ | ✓ |
| `GET /api/v1/orders/**` | — | Own data | ✓ (through admin endpoints for all orders) |
| `POST /api/v1/orders/{id}/cancel` | — | Own eligible order | ✓ (admin transition endpoint) |
| `/api/v1/admin/**` | — | — | ✓ |
| `/actuator/health/**` | ✓ | ✓ | ✓ |

## 11.3 JWT claims

Example decoded payload (illustrative; signature omitted):

```json
{
  "iss": "forgecart",
  "sub": "9c8eb67f-8bb8-4e8e-b46b-d55b3cd25b74",
  "email": "customer@example.com",
  "name": "Example Customer",
  "roles": ["ROLE_CUSTOMER"],
  "iat": 1797681600,
  "exp": 1797683400
}
```

Tokens are signed with HMAC-SHA256. The signing secret must be a Base64-encoded value that decodes to at least 32 bytes. Use a cryptographically random value generated specifically for each environment.

## 11.4 Security checklist before deployment

- Replace the local JWT secret with a secret-manager-backed value.
- Do not commit `.env` files or production credentials.
- Use TLS at the ingress/load balancer.
- Set strong database credentials and restrict database network access.
- Configure CORS explicitly if a browser frontend is introduced.
- Add token refresh/revocation strategy if long-lived sessions are required.
- Add rate limiting and abuse detection at the edge.
- Review retention and deletion requirements for customer data.
- Replace bootstrap credentials and disable admin bootstrap after initial provisioning.
- Consider asymmetric signing keys and key rotation for multi-service token verification.

ForgeCart is a demonstration codebase and has not undergone an independent security audit.

---

# 12. API Reference

Base path: `/api/v1`

Interactive documentation is available at `http://localhost:8080/swagger-ui.html` after startup. The OpenAPI JSON is available at `/v3/api-docs`.

## 12.1 Authentication

### Register

`POST /api/v1/auth/register`

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{
    "email": "alex@example.com",
    "password": "A-Strong-Password-123!",
    "displayName": "Alex Morgan"
  }'
```

### Login

`POST /api/v1/auth/login`

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"alex@example.com","password":"A-Strong-Password-123!"}'
```

The response contains an `accessToken`. Send it on protected requests:

```http
Authorization: Bearer <accessToken>
```

## 12.2 Products

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/products` | Public | Browse active products |
| `GET` | `/products/{id}` | Public | Read product details |
| `GET` | `/admin/products` | Admin | Browse all products |
| `GET` | `/admin/products/{id}` | Admin | Read any product, including inactive products |
| `POST` | `/admin/products` | Admin | Create product and zero-stock inventory |
| `PUT` | `/admin/products/{id}` | Admin | Update product details |
| `PATCH` | `/admin/products/{id}/status?active=true` | Admin | Activate/deactivate product |

Search and pagination example:

```bash
curl 'http://localhost:8080/api/v1/products?q=keyboard&page=0&size=20&sort=name,asc'
```

Create a product (admin token required):

```bash
curl -X POST http://localhost:8080/api/v1/admin/products \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "sku": "KEYBOARD-MECH-001",
    "name": "Mechanical Keyboard",
    "description": "Hot-swappable mechanical keyboard",
    "price": 129.90,
    "currency": "EUR"
  }'
```

## 12.3 Inventory

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/admin/inventory/{productId}` | Admin | Read current quantity |
| `PATCH` | `/admin/inventory/{productId}` | Admin | Apply a signed stock adjustment |
| `GET` | `/admin/inventory/{productId}/movements` | Admin | Read latest 50 stock movements |

Adjustment example:

```bash
curl -X PATCH "http://localhost:8080/api/v1/admin/inventory/$PRODUCT_ID" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"delta": 25, "note": "Initial warehouse intake"}'
```

A positive `delta` adds stock; a negative `delta` removes stock. Zero is rejected. The final quantity cannot become negative.

## 12.4 Orders

| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/orders` | Customer | Place an order; requires `Idempotency-Key` |
| `GET` | `/orders` | Customer | List own orders |
| `GET` | `/orders/{orderId}` | Customer | Read own order |
| `POST` | `/orders/{orderId}/cancel` | Customer | Cancel eligible own order |
| `GET` | `/admin/orders` | Admin | Browse all orders |
| `PATCH` | `/admin/orders/{orderId}/status` | Admin | Advance order state |

Checkout example:

```bash
curl -X POST http://localhost:8080/api/v1/orders \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H 'Idempotency-Key: web-checkout-2026-001' \
  -H 'Content-Type: application/json' \
  -d '{
    "items": [
      {"productId": "11111111-1111-1111-1111-111111111111", "quantity": 1},
      {"productId": "22222222-2222-2222-2222-222222222222", "quantity": 2}
    ]
  }'
```

Admin status transition example:

```bash
curl -X PATCH "http://localhost:8080/api/v1/admin/orders/$ORDER_ID/status" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"status":"CONFIRMED"}'
```

## 12.5 Operations

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/actuator/health` | Public | Application health |
| `GET` | `/actuator/health/readiness` | Public | Readiness probe |
| `GET` | `/actuator/metrics` | Authenticated by default | Available metric names |
| `GET` | `/actuator/metrics/forgecart.orders.placed` | Authenticated by default | Order placement counter |

The application adds a generated `X-Request-Id` response header to help correlate a client report with application logs.

---

# 13. Getting Started

## Prerequisites

- JDK 21 or later.
- Maven 3.9+.
- Docker Engine and Docker Compose for the containerized path.
- A terminal and an HTTP client such as `curl` or Postman.

## Option A — Run everything with Docker Compose

1. Clone the repository.

   ```bash
   git clone https://github.com/<your-username>/forgecart-backend.git
   cd forgecart-backend
   ```

2. Create a local environment file.

   ```bash
   cp .env.example .env
   ```

3. Edit `.env`. Change the database password, JWT secret and bootstrap admin password. Generate a new JWT secret with:

   ```bash
   openssl rand -base64 48
   ```

4. Start PostgreSQL and the API.

   ```bash
   docker compose up --build -d
   ```

5. Check service health and logs.

   ```bash
   docker compose ps
   docker compose logs -f api
   curl http://localhost:8080/actuator/health
   ```

6. Open the API docs:

   - Swagger UI: `http://localhost:8080/swagger-ui.html`
   - OpenAPI JSON: `http://localhost:8080/v3/api-docs`

Stop the stack:

```bash
docker compose down
```

Remove the local database volume as well (destructive):

```bash
docker compose down -v
```

## Option B — Run the API from your IDE or Maven

1. Start only PostgreSQL:

   ```bash
   docker compose up -d postgres
   ```

2. Export the required variables (or use a local `.env` loader in your shell/IDE):

   ```bash
   export DB_URL=jdbc:postgresql://localhost:5432/forgecart
   export DB_USERNAME=forgecart
   export DB_PASSWORD=change-me-local-only
   export JWT_SECRET="$(openssl rand -base64 48)"
   export BOOTSTRAP_ADMIN_EMAIL=admin@example.com
   export BOOTSTRAP_ADMIN_PASSWORD='ChangeThis-Admin-Password-123!'
   export BOOTSTRAP_ADMIN_NAME='ForgeCart Admin'
   ```

3. Build and run:

   ```bash
   mvn clean verify
   mvn spring-boot:run
   ```

Flyway applies the database migrations at startup. Hibernate validates the resulting schema; it does not create or mutate tables automatically.

## First-use flow

```mermaid
flowchart TD
    A[Start PostgreSQL] --> B[Start ForgeCart]
    B --> C[Flyway migrates schema]
    C --> D[Optional admin bootstrap]
    D --> E[Admin logs in]
    E --> F[Create product]
    F --> G[Adjust inventory]
    G --> H[Customer registers / logs in]
    H --> I[Customer browses products]
    I --> J[Customer checks out]
    J --> K[Order and stock movement committed]
```

---

# 14. Configuration

All environment variable overrides are optional unless your environment requires a non-default value. The defaults are intended for local development only.

| Variable | Default | Description |
|---|---|---|
| `SERVER_PORT` | `8080` | HTTP listen port |
| `DB_URL` | `jdbc:postgresql://localhost:5432/forgecart` | JDBC URL |
| `DB_USERNAME` | `forgecart` | Database username |
| `DB_PASSWORD` | `change-me-local-only` | Database password |
| `DB_POOL_SIZE` | `15` | Hikari maximum pool size |
| `JWT_SECRET` | Local-only development value | Base64-encoded HMAC secret, 32 decoded bytes minimum |
| `JWT_TTL_MINUTES` | `30` | Access-token lifetime |
| `BOOTSTRAP_ADMIN_EMAIL` | Empty | Optional administrator account email |
| `BOOTSTRAP_ADMIN_PASSWORD` | Empty | Optional administrator password |
| `BOOTSTRAP_ADMIN_NAME` | `ForgeCart Administrator` | Bootstrap display name |
| `OUTBOX_RELAY_DELAY_MS` | `5000` | Outbox polling delay |

### Configuration precedence

Spring Boot resolves configuration from its normal property sources. Environment variables override the values in `application.yml`. For local development, keep secrets in an ignored `.env` file or your IDE run configuration; never store deployment secrets in source control.

---

# 15. Running Tests

Run the complete verification lifecycle:

```bash
mvn clean verify
```

Run tests only:

```bash
mvn test
```

Run one test class:

```bash
mvn -Dtest=OrderLifecycleTest test
```

## Current test coverage

| Test class | What it verifies |
|---|---|
| `ProductDomainTest` | SKU/currency normalization, activation lifecycle and price invariant |
| `InventoryItemTest` | Stock increments/decrements and non-negative quantity invariant |
| `OrderLifecycleTest` | Valid order transitions and cancellation rules |
| `OrderServiceIdempotencyTest` | Same-cart retry behaviour, mismatched payload rejection and canonical cart fingerprinting |

The tests focus on domain invariants and state-machine behaviour. A next iteration should add PostgreSQL-backed integration tests for repository locking, concurrent checkout, JWT endpoint authorization, Flyway schema validation and outbox relay recovery.

## CI workflow

The GitHub Actions workflow runs on pushes and pull requests. It installs Temurin Java 21, caches Maven dependencies and executes `mvn --batch-mode --no-transfer-progress verify`.

---

# 16. Observability

## Health

- `/actuator/health` — aggregate health.
- `/actuator/health/readiness` — readiness probe.

The database health contributor is provided by Spring Boot Actuator and the configured datasource. Health details are hidden from anonymous callers.

## Metrics

ForgeCart registers application counters:

- `forgecart.orders.placed`
- `forgecart.orders.cancelled`

Standard Micrometer and JVM metrics are available through Actuator. For a deployed environment, add a metrics registry/exporter such as Prometheus and configure dashboards and alerts.

## Request correlation

Every request receives a generated `X-Request-Id` response header. The ID is also placed in SLF4J MDC during request processing. A production logging configuration can include `%X{requestId}` in the log pattern and forward it to a centralized log platform.

---

# 17. Project Structure

```text
forgecart-backend/
├── .github/
│   └── workflows/
│       └── ci.yml
├── docs/
│   ├── adr/
│   │   ├── 0001-modular-monolith.md
│   │   ├── 0002-transactional-outbox.md
│   │   └── 0003-checkout-idempotency.md
│   └── assets/
│       └── forgecart-banner.svg
├── src/
│   ├── main/
│   │   ├── java/io/forgecart/
│   │   │   ├── catalog/       # Products, search and catalog lifecycle
│   │   │   ├── common/        # Shared errors, API handling and persistence base
│   │   │   ├── config/        # OpenAPI, pagination, request ID and metrics
│   │   │   ├── inventory/     # Stock, movements and adjustments
│   │   │   ├── orders/        # Checkout, order aggregate and lifecycle
│   │   │   ├── outbox/        # Durable event handoff and relay
│   │   │   └── security/      # JWT, auth endpoints, users and roles
│   │   └── resources/
│   │       ├── application.yml
│   │       └── db/migration/
│   └── test/java/io/forgecart/
│       ├── catalog/
│       ├── inventory/
│       └── orders/
├── .editorconfig
├── .env.example
├── .gitignore
├── compose.yaml
├── Dockerfile
├── LICENSE
├── Makefile
└── pom.xml
```

### Module ownership

| Module | Owns | Exposes |
|---|---|---|
| `security` | User accounts, roles and tokens | Authentication API and user repository |
| `catalog` | Products and catalog visibility | Product browse/admin API and repository |
| `inventory` | Current stock and stock movement history | Inventory query/adjustment API and stock service |
| `orders` | Order aggregate, lines and lifecycle | Checkout, order history and fulfilment API |
| `outbox` | Outbox event persistence and relay | Event recording service and publisher port |
| `common` | Shared cross-cutting primitives | Error and timestamp abstractions |
| `config` | Application integration configuration | Security-independent configuration beans |

---

# 18. Design Decisions

The decisions below are documented as lightweight Architecture Decision Records (ADRs):

- [ADR-0001 — Modular Monolith](docs/adr/0001-modular-monolith.md)
- [ADR-0002 — Transactional Outbox](docs/adr/0002-transactional-outbox.md)
- [ADR-0003 — Checkout Idempotency](docs/adr/0003-checkout-idempotency.md)

## 18.1 Pessimistic stock locking vs optimistic locking

Inventory is a high-contention resource during checkout. A pessimistic lock makes the critical section explicit: one transaction at a time can mutate a particular stock row. The `@Version` column remains as an additional optimistic concurrency guard for normal entity updates.

For high-volume deployments, alternatives include atomic conditional SQL updates, reservation tables with expiration, or partitioning inventory by fulfilment location. Those approaches need workload evidence and more extensive integration testing.

## 18.2 Soft deactivation vs product deletion

Products are deactivated rather than deleted. Historical order lines preserve their own SKU/name/price snapshots, but keeping the product record also preserves referential integrity for inventory movements and historical queries.

## 18.3 Why a request fingerprint?

A key-only idempotency store cannot distinguish a safe retry from a caller accidentally reusing the same key for a changed cart. The fingerprint makes that misuse explicit and returns a conflict instead of silently returning an unrelated order.

---

# 19. Operational Notes

## Known limitations

This is intentionally a substantial portfolio foundation, not a claim that every production concern is complete.

1. **Outbox transport:** the default publisher logs events. Broker connectivity, schema registry, consumer groups and dead-letter queues are not included.
2. **Integration tests:** current tests validate core domain invariants; they do not yet exercise concurrent PostgreSQL checkout or full HTTP flows.
3. **JWT lifecycle:** access tokens expire, but refresh-token rotation, revocation and signing-key rotation are not implemented.
4. **Payment:** no payment authorization/capture/refund workflow is included. An order being `PLACED` does not imply that a payment has been collected.
5. **Shipping and tax:** no carrier, tax, address validation or jurisdiction-specific compliance integration is included.
6. **Rate limiting:** should be enforced at an API gateway or added as an application component before exposing public registration/login endpoints.
7. **CORS:** no browser-origin policy is enabled by default. Add explicit trusted origins when a frontend is introduced.
8. **Inventory location:** stock is represented as one quantity per product, not per warehouse or bin.
9. **Outbox relay scale:** the current scheduled relay is adequate as a reference adapter. A high-throughput multi-instance deployment should use a broker-backed publisher and a proven claim/lease strategy.

## Troubleshooting

### `Connection refused` on startup

Make sure PostgreSQL is healthy:

```bash
docker compose ps
docker compose logs postgres
```

### Database schema validation fails

Do not set `ddl-auto` to `update` to hide the issue. Check Flyway migration history and compare the database schema with the entity mapping.

### JWT token is rejected

Check that the same `JWT_SECRET` is used by the issuing and validating application instances, that it is Base64 encoded, and that the token has not expired.

### Admin endpoints return `403`

Confirm that the token contains `"roles": ["ROLE_ADMIN"]`. Customer registration always creates a `CUSTOMER`; administrator privileges are only assigned through bootstrap or controlled database provisioning.

### Checkout returns `409`

Typical causes include insufficient stock, inactive products, mixed currencies, reused idempotency keys with a different request body, or an invalid order transition.

---

# 20. Roadmap

The following improvements would make a strong next development iteration:

- [ ] PostgreSQL Testcontainers integration suite.
- [ ] Concurrent checkout test proving the final unit cannot be oversold.
- [ ] Full MockMvc/Spring Security API tests for customer/admin boundaries.
- [ ] Outbox relay integration with RabbitMQ or Kafka.
- [ ] Consumer inbox/deduplication table for idempotent event handling.
- [ ] Order status history table with actor and transition metadata.
- [ ] Inventory reservations with expiration and scheduled release.
- [ ] Payment provider port, fake adapter and webhook signature validation.
- [ ] Address and shipping modules.
- [ ] Refresh-token rotation and key management.
- [ ] Rate limiting, CORS configuration and security headers.
- [ ] Prometheus registry, dashboards and alert rules.
- [ ] OpenTelemetry traces and structured JSON logging.
- [ ] Kubernetes manifests and deployment runbook.
- [ ] Architecture tests with ArchUnit.

---

# 21. Contributing

Contributions are welcome. Before opening a pull request:

1. Create a focused branch.
2. Keep business rules in the relevant domain/application module.
3. Add or update tests for changed behaviour.
4. Add a Flyway migration for schema changes; never rewrite an applied migration.
5. Run `mvn clean verify`.
6. Describe the motivation, design choice and validation performed in the pull request.

Suggested commit style:

```text
feat(orders): add order status history
fix(inventory): guard concurrent stock adjustments
refactor(auth): isolate token issuance
 test(orders): cover idempotent checkout retry
```

Please avoid committing secrets, database dumps, IDE state or generated build output.

---

# 22. License

ForgeCart is distributed under the MIT License. See [LICENSE](LICENSE) for details.

---

<div align="center">
  <strong>ForgeCart</strong><br />
  A practical Java backend foundation focused on correctness, clarity and operational thinking.
</div>

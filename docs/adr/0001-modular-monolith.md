# ADR-0001: Use a modular monolith

- Status: Accepted
- Date: 2026-12-19

## Context

ForgeCart needs to demonstrate multiple business capabilities (identity, catalog, inventory, order management and event publication) without introducing infrastructure that obscures the domain logic. Checkout also requires stock deduction and order creation to be atomic.

## Decision

Build one Spring Boot application with clear package-level module boundaries and one PostgreSQL database. Services own application use cases and transaction boundaries. Controllers expose module APIs; repositories are kept next to the domain that owns the data.

## Consequences

### Positive

- Checkout can use a single ACID transaction.
- Local development and CI remain straightforward.
- Fewer deployment and operational concerns than a distributed system.
- Modules can be extracted later if scale or team ownership justifies it.

### Trade-offs

- Modules share a JVM and database lifecycle.
- Module boundaries are enforced by conventions and tests rather than a separate deployment boundary.
- Scaling modules independently is not possible without future extraction.

## Revisit when

A module has a distinct scaling profile, release cadence or team ownership that outweighs the operational cost of extracting it.

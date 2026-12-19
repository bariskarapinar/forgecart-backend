# ADR-0002: Use a transactional outbox for domain events

- Status: Accepted
- Date: 2026-12-19

## Context

Order changes may need to notify downstream systems. Publishing directly to an external broker in the middle of a database transaction creates a dual-write failure window.

## Decision

Persist an outbox row in the same transaction as the order and inventory changes. A scheduled relay reads pending rows and delegates publication to an `OutboxPublisher` adapter. The included adapter logs events and is intended to be replaced by a real transport integration.

## Consequences

### Positive

- The business transaction and event intent commit atomically.
- Event delivery can be retried after process restarts.
- Transport-specific code is isolated behind an interface.

### Trade-offs

- Delivery is at-least-once, not exactly-once.
- Consumers must deduplicate by event ID.
- The polling relay and log publisher are reference implementations, not a substitute for a broker deployment design.

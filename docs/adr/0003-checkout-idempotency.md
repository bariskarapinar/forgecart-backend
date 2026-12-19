# ADR-0003: Make checkout idempotent per customer

- Status: Accepted
- Date: 2026-12-19

## Context

A client may retry checkout after a timeout without knowing whether the server committed the original request. Without idempotency, a retry can create another order and consume stock twice.

## Decision

Require an `Idempotency-Key` header for checkout. Scope the key to the authenticated customer, persist a SHA-256 fingerprint of the normalized cart, lock the customer row while checking/creating the order, and add a unique constraint on `(customer_id, idempotency_key)`.

## Behaviour

- Same customer + same key + same cart: return the original order.
- Same customer + same key + different cart: return `409 Conflict`.
- Different customers may use the same key independently.

## Consequences

The customer lock serializes checkout requests for one customer, not all customers. Product inventory locks independently serialize stock mutations for each product. The approach is straightforward for this single-database modular monolith; a distributed deployment with separate order and inventory databases would need a different idempotency and reservation design.

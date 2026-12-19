# Contributing

Thanks for considering a contribution to ForgeCart.

## Development workflow

1. Create a focused branch from `main`.
2. Keep changes inside the module that owns the affected behaviour.
3. Add domain tests for new invariants and regression tests for bug fixes.
4. Add a new Flyway migration for schema changes. Do not edit a migration that has been applied to a shared environment.
5. Run `mvn clean verify` before opening a pull request.
6. Include a short explanation of the design and how you validated the change.

## Pull request checklist

- [ ] Scope is clear and narrowly focused.
- [ ] Validation and error cases are covered.
- [ ] No secrets or personal data are committed.
- [ ] Database migration is backward-compatible where practical.
- [ ] README/API documentation is updated when behaviour changes.
- [ ] Build and tests pass locally.

## Code conventions

- Prefer constructor injection.
- Keep controllers thin.
- Put transaction boundaries on application services.
- Use `BigDecimal` for monetary values.
- Use UTC `Instant` timestamps.
- Prefer explicit domain methods over public setters.
- Do not expose persistence entities directly from API endpoints.

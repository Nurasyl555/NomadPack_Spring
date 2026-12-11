# ADR 0002: Stateless HS256 JWT Validation at Gateway and Resource Servers

## Status
Accepted

## Context
NomadPack exposes four backend services behind a single Spring Cloud Gateway entry point and enforces three roles (`ROLE_HIKER`, `ROLE_GUIDE`, `ROLE_ADMIN`) plus resource ownership rules (users may only read or mutate their own trips, wardrobes, and rental orders).

## Decision
We adopt **stateless HS256 JWT authentication** with defense-in-depth validation:

1. `identity-service` hashes passwords with BCrypt and issues signed HS256 JWTs (`iss = "nomadpack"`, `sub = userId`, `roles = [...]`) using an environment-injected secret (`JWT_SECRET`, minimum 32 characters).
2. `api-gateway` validates JWT signature, issuer, and expiration at the edge, rejecting missing or invalid tokens with RFC 7807 `401 application/problem+json` before routing, and propagates `X-Correlation-Id`.
3. Every downstream microservice independently configures Spring Security OAuth2 Resource Server (`NimbusJwtDecoder`) and `@EnableMethodSecurity`, trusting only verified JWT claims (never raw `X-User-Id` headers) and enforcing ownership via `kz.nomadpack.common.security.Ownership`.

## Consequences
- **Positive:** Zero network round-trips to `identity-service` on authenticated requests; compromised internal network paths still cannot spoof user identity.
- **Negative / Trade-offs:** Role changes take effect on next login when a fresh token is issued, and all services must share `JWT_SECRET` via environment configuration.

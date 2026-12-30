# Token Vault: Scoped Payments for AI Agents

A backend service that lets an AI agent make payments within strict limits, without ever receiving the card number.

Built with Java 21, Spring Boot and PostgreSQL. This is a learning project and is not intended for real card data.

## Features
- **Tokenisation:** replaces a card number with a random token.
- **Scoped permissions:** each agent is limited to one merchant, a total amount and an expiry date.
- **Signed requests:** every payment is verified using the agent's public key.
- **Revocation:** the shop can withdraw permission at any time.
- **Audit trail:** token changes and payment decisions are recorded.

## Reliability
- A retried payment is charged only once.
- Concurrent payments cannot exceed the spending limit.
- Verified with a test of 100 simultaneous payments against a limit that allows 50: exactly 50 were approved.

## Getting Started
Run these in Git Bash. The second command is needed only once.

    docker compose up -d
    keytool -genseckey -alias hmac-v1 -keyalg HmacSHA256 -keysize 256 -storetype PKCS12 -keystore vault.p12
    export VAULT_KEYSTORE_PASSWORD='your-password'
    ./mvnw spring-boot:run

## Performance Analysis
I ran 500 payments, 20 at a time, against a single mandate on my laptop (three runs).

| Password hashing (BCrypt) | Requests/sec | p50 | p95 |
|---|---|---|---|
| Default strength | 24–25 | 774–795 ms | 952–984 ms |
| Reduced strength (test only) | 59–66 | 296–317 ms | 329–597 ms |

**Finding:** password verification on each request is a major cost.

**Planned improvement:** short-lived access tokens, while keeping passwords strongly hashed.

## Future Improvements
- HTTPS with OAuth 2.0 or mutual TLS in place of Basic authentication.
- Key storage in a hardware security module or cloud key service.
- Logging of failed logins and invalid requests.
- Rate limiting, currency support and a separate test database.
# Spring Security OAuth Hands-On

A Spring Boot sample application for browser-based OAuth 2.0/OIDC login and JWT-protected API access. It demonstrates Google OIDC login, configuration-driven OAuth 2.0 login providers, JWT validation against multiple trusted issuers, and persistence of login profiles in MongoDB.

## What it includes

- **OAuth2 client:** Google (OpenID Connect) and OAuth 2.0 providers such as GitHub; additional OAuth 2.0 providers can be configured without provider-specific Java code.
- **Provider user handling:** login profiles are mapped from provider claims/attributes and created or updated in MongoDB.
- **OAuth2 resource server:** Bearer JWTs from configured trusted issuers are validated.
- **Health probes:** Spring Boot Actuator liveness and readiness endpoints.
- **Redis configuration:** Redis connection settings and the Spring Data Redis dependency are included; the application does not currently implement a Redis-backed feature.

## Architecture and request flows

The application is a single Spring Boot service. The main packages are:

| Package | Responsibility |
|---|---|
| `config` | Spring Security filter chain and route protection |
| `controller` | HTTP endpoints for browser login results and bearer-token inspection |
| `service` / `service.impl` | Authentication responses, configurable OAuth2 profile mapping, and account upsert |
| `dto` | Provider profile and token response data |
| `entity`, `repository`, `enums` | MongoDB user document, repository, and application roles |
| `properties` | Trusted JWT issuer and OAuth2 profile-mapping configuration |

### Google OIDC login

OIDC is an identity layer on top of OAuth 2.0. Google returns an ID token in addition to the OAuth access token.

```mermaid
sequenceDiagram
    actor Browser
    participant App as Spring Boot App
    participant Google
    participant OIDC as OidcLoginUserService
    participant Mongo as MongoDB

    Browser->>App: GET /oauth2/authorization/google
    App->>Google: Redirect to authorize
    Google->>Browser: Redirect with authorization code
    Browser->>App: GET /login/oauth2/code/google?code=...

    App->>Google: Exchange code, validate ID token, fetch user info
    App->>OIDC: Load authenticated OIDC user
    OIDC->>Mongo: Upsert by provider and provider user ID
    Mongo-->>OIDC: Saved user account
    OIDC-->>App: Return OIDC user

    App-->>Browser: Redirect to /web/current-client
```

`OidcLoginUserService` is wired through Spring Security's OIDC user-service hook. It runs after OIDC authentication and persists the provider, subject, and selected profile fields. A MongoDB failure currently fails the login.

### GitHub OAuth 2.0 login

GitHub is configured as OAuth 2.0, not OIDC. It returns an access token and user-info response, but no OIDC ID token. `OAuth2UserService` extends Spring Security's default OAuth2 user service and reads each provider's attribute mapping from `app.oauth2.profile-attributes` in `application.yaml`. It maps GitHub's `id`, `email`, `name`, and `avatar_url` attributes into the shared profile DTO, then upserts the profile in MongoDB. GitHub may return `email` as `null` when the account does not expose a public email through the configured user-info endpoint.

For OAuth 2.0 providers that return a user-info JSON response, adding another provider (for example Facebook) requires configuration only: add its client registration and provider endpoints under `spring.security.oauth2.client`, then map its user-info fields under `app.oauth2.profile-attributes`. Set `user-name-attribute` to the stable provider account ID; it becomes the MongoDB identity key together with the registration ID. Profile field paths can use dot notation for nested JSON objects, such as Facebook's `picture.data.url`. The provider must offer an OAuth2-compatible authorization-code and user-info flow; provider-specific protocol extensions may require code changes.

```mermaid
sequenceDiagram
    actor Browser
    participant App as Spring Boot app
    participant GitHub
    participant OAuth2 as ConfigurableOAuth2UserService
    participant Mongo as MongoDB
    Browser->>App: GET /oauth2/authorization/github
    App->>GitHub: Redirect to authorize
    GitHub->>Browser: Redirect with authorization code
    Browser->>App: GET /login/oauth2/code/github?code=...
    App->>GitHub: Exchange code for access token
    App->>GitHub: Fetch user info
    GitHub-->>App: OAuth2 user attributes (no ID token)
    App->>OAuth2: Load authenticated OAuth2 user
    OAuth2->>Mongo: Upsert by provider and GitHub user ID
    Mongo-->>OAuth2: Saved user account
    OAuth2-->>App: Return OAuth2 user
    App-->>Browser: Redirect to /web/current-client
```

### Bearer JWT request

The resource-server flow is independent of browser login. The issuer resolver selects a configured issuer, validates the JWT, then Spring Security makes the authenticated JWT available to the controller.

```mermaid
sequenceDiagram
    actor Client
    participant App as Spring Boot app
    participant Resolver as Trusted issuer resolver
    Client->>App: GET /api/id-token + Authorization: Bearer JWT
    App->>Resolver: Resolve issuer and authenticate JWT
    Resolver-->>App: Authenticated JWT or reject request
    App-->>Client: JWT claims and token value
```

The example endpoint returns token material for learning. The configured issuer list demonstrates issuer-based trust; it does not add audience checks or application-specific authorization rules.

## Requirements

- Java 21
- Maven 3.9+ (optional when using the included Maven Wrapper)
- Docker and Docker Compose (for containerized runs and/or Redis)
- A Google OAuth client and/or a GitHub OAuth App
- A MongoDB instance for persisting login profiles after login

## Configure OAuth providers

Register each callback URL with its provider. Spring Security's default callback pattern uses the registration ID:

| Provider | Callback URL |
|---|---|
| Google | `http://localhost:8081/security-sys/login/oauth2/code/google` |
| GitHub | `http://localhost:8081/security-sys/login/oauth2/code/github` |

Set the corresponding client ID and secret in the environment. Google is configured for `openid`, `profile`, and `email`; GitHub is configured for `read:user` and `user:email`. The GitHub registration is OAuth 2.0 (not OIDC), so it does not provide an ID token.

### Adding an OAuth 2.0 provider with configuration only

For a provider such as Facebook, add a registration/provider entry and a profile attribute mapping. This example shows the configuration shape; replace the Graph API version and endpoints with the values supported by your provider app:

```yaml
spring:
  security:
    oauth2:
      client:
        registration:
          facebook:
            provider: facebook
            client-id: ${FACEBOOK_CLIENT_ID:}
            client-secret: ${FACEBOOK_CLIENT_SECRET:}
            client-authentication-method: client_secret_post
            authorization-grant-type: authorization_code
            redirect-uri: "{baseUrl}/login/oauth2/code/{registrationId}"
            scope: email, public_profile
        provider:
          facebook:
            authorization-uri: https://www.facebook.com/v<version>/dialog/oauth
            token-uri: https://graph.facebook.com/v<version>/oauth/access_token
            user-info-uri: https://graph.facebook.com/me?fields=id,name,email,picture
            user-name-attribute: id

app:
  oauth2:
    profile-attributes:
      facebook:
        email: email
        full-name: name
        picture-url: picture.data.url
```

The provider's `user-name-attribute` is required and must identify the account consistently. The `email`, `full-name`, and `picture-url` mapping paths are optional; leave one out if that field is unavailable. Credentials belong in environment variables, not YAML. After adding this configuration and registering the callback URL, start login at `/oauth2/authorization/facebook`.

## Configuration

Create a `.env` file in the project root for Docker Compose. Use real provider credentials and a reachable MongoDB URI; the example below assumes MongoDB runs on the Docker host:

```dotenv
GOOGLE_CLIENT_ID=
GOOGLE_CLIENT_SECRET=
GITHUB_CLIENT_ID=
GITHUB_CLIENT_SECRET=
FACEBOOK_CLIENT_ID=
FACEBOOK_CLIENT_SECRET=
MONGODB_URI=mongodb://host.docker.internal:27017/kyc
MONGODB_DATABASE=kyc
REDIS_HOST=redis-stack
REDIS_PORT=6379
```

MongoDB and Redis must be running separately; this project's Compose file does not start MongoDB, and Redis is optional. For local app runs, use `MONGODB_URI=mongodb://localhost:27017/kyc` and `REDIS_HOST=localhost`. For Compose, `host.docker.internal` lets the app container reach a MongoDB instance published on the host. If MongoDB is elsewhere, use its network-reachable URI instead. The application listens on port `8081` with context path `/security-sys`.

The trusted JWT issuers are configured in `src/main/resources/application.yaml`:

- `https://accounts.google.com`
- `https://token.actions.githubusercontent.com`

Only JWTs whose issuer matches this list are accepted by the resource-server filter. Update `spring.security.oauth2.resource-server.trusted-issuers` to trust additional issuers.

## Run with Docker Compose

1. Create and fill in the root `.env` file. Keep `REDIS_HOST=redis-stack` to use the optional Redis service.
2. Start MongoDB on the host and set `MONGODB_URI` in `.env` to a URI reachable from the container.
3. Start the application and Redis:

   ```bash
   docker compose --profile with-redis up --build
   ```

To start only the application container, omit `--profile with-redis` and set `REDIS_HOST` to a reachable Redis service. The application is available at `http://localhost:8081/security-sys`.

## Run the application container separately

Build the image:

```bash
docker build -t spring-security-oauth-hands-on:latest .
```

Run it with host services published on the Docker host. Override the Compose-only Redis hostname for this standalone container:

```bash
docker run --env-file .env \
  -e MONGODB_URI=mongodb://host.docker.internal:27017/kyc \
  -e REDIS_HOST=host.docker.internal \
  -p 8081:8081 spring-security-oauth-hands-on:latest
```

For Linux or remote databases, replace `host.docker.internal` with a hostname/IP reachable from the container.

## Run locally

Start MongoDB and Redis separately. For example, with Docker:

```bash
docker run --name mongo -p 27017:27017 -d mongo:7
docker run --name redis-stack -p 6379:6379 redis/redis-stack:latest
```

Spring Boot does not load the `.env` file automatically for a local process. Set the environment variables in your shell or IDE run configuration. In Windows PowerShell, for example:

```powershell
$env:MONGODB_URI = "mongodb://localhost:27017/kyc"
$env:MONGODB_DATABASE = "kyc"
$env:REDIS_HOST = "localhost"
$env:REDIS_PORT = "6379"
$env:GOOGLE_CLIENT_ID = "your-google-client-id"
$env:GOOGLE_CLIENT_SECRET = "your-google-client-secret"
$env:GITHUB_CLIENT_ID = "your-github-client-id"
$env:GITHUB_CLIENT_SECRET = "your-github-client-secret"
.\mvnw.cmd spring-boot:run
```

On macOS/Linux, set the same variables in your shell or IDE run configuration, then run:

```bash
./mvnw spring-boot:run
```

Alternatively, use `mvn spring-boot:run` if Maven is installed.

## Login

Start an authorization flow by opening one of these URLs in a browser:

- Google: `http://localhost:8081/security-sys/oauth2/authorization/google`
- GitHub: `http://localhost:8081/security-sys/oauth2/authorization/github`

After a successful login, the application redirects to `/web/current-client` and returns information about the authorized client.

## Debugging and troubleshooting

- **Inspect startup configuration:** confirm port `8081`, context path `/security-sys`, MongoDB URI, and Redis host in the active environment.
- **Check service readiness:** open `http://localhost:8081/security-sys/actuator/health/liveness` and `http://localhost:8081/security-sys/actuator/health/readiness`.
- **OAuth callback errors:** confirm the provider callback URL exactly matches the table above, and check that the client ID and secret are set in the process environment.
- **MongoDB connection errors during login:** verify the URI is reachable from the app's network. Profile persistence is performed as part of the OIDC or OAuth2 user-service flow.
- **JWT request rejected:** verify the bearer token's issuer matches one of the configured trusted issuers. This sample does not configure audience validation.
- **Follow the flow in code:** start with `SecurityConfig`; Google uses `OidcLoginUserService`, while non-OIDC providers use `OAuth2UserService` and its `OAuth2ProfileProperties` mappings. Both paths use `UserAccountServiceImpl` and `UserAccountRepository` for persistence.
- **Dependency versions:** Spring Boot's parent POM manages Spring dependencies, including `spring-security-test`; only override a managed version when deliberately testing a different compatible version.

## Endpoints

All paths below are relative to the `/security-sys` context path.

| Endpoint | Purpose |
|---|---|
| `GET /web/id-token` | Returns the authenticated OIDC ID token and its claims (for OIDC logins such as Google). |
| `GET /web/access-token` | Returns the authenticated OAuth2 access token, type, expiry, and scopes. |
| `GET /web/current-client` | Returns the current authorized OAuth2 client; also the post-login redirect target. |
| `GET /api/id-token` | Returns the claims and token value of an authenticated bearer JWT. Send it in `Authorization: Bearer <token>`. |
| `GET /actuator/health/liveness` | Liveness health probe; permitted without authentication. |
| `GET /actuator/health/readiness` | Readiness health probe; permitted without authentication. |

The token inspection endpoints return credential material. Use them only for development and do not expose them publicly in production.

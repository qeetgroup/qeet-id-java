# Changelog

All notable changes to the Qeet ID Java SDK are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- **Webhook events for account rights and consent.** `WebhookEventTypes` names `USER_ERASED` (an account
  erased at its owner's request), `CONSENT_WITHDRAWN` (a person withdrew an application's access), and
  `CONSENT_PURPOSE_GRANTED` and `CONSENT_PURPOSE_WITHDRAWN` (a person answered a consent purpose), as the API now
  sends them.
- **Test organizations:** `qeetId.organizations().testOrganizations()`, with `list(organizationId)` and
  `get(organizationId, testOrganizationId)`. `Organization` gains `parentOrganizationId`, set only on a test
  organization. Creating, joining, resetting and deleting one refuse API keys, so they aren't wrapped.
- **`test_organization`:** `AccessTokenClaims.testOrganization()` and `Introspection.testOrganization()`, true on a
  token issued in a test organization.
- **Delegation chains (RFC 8693).** `AccessTokenClaims.delegationChain()` and `Introspection.delegationChain()` list the
  actors (`DelegationActor`: `sub`, `actorType`, `agentId`) from the first to act for the person to the current one;
  `delegated()` says whether anyone acts, and `Introspection.exchangeDepth()` how deep the token is.
  `oauth().introspect(token, client, hint, true, options)` asks for `Introspection.delegation()`, the chain explained
  hop by hop with each scope removed and why, a summary and trace lines.
- **`applications().delegation()`:** `getPolicy` and `setPolicy` (`DelegationPolicyParams`, `MayAct`) for the
  organization's ceilings, and `explain` for one delegated token by its jti.
- **MCP servers:** `ProtectedResourceMetadata` (RFC 9728, `of(...)` and `toJson()`) and `BearerChallenge`
  (`header(...)`, RFC 6750 §3 and RFC 9728 §5.1; `forError(...)` turns a `TokenGuard` or `TokenVerifier` refusal into
  the status and `WWW-Authenticate` header MCP clients follow), in `com.qeetgroup.qeetid.jwt`.
- **`OAuth.registerClient`:** RFC 7591 registration of a public client, without the API key and never retried; its
  refusals are `OAuthException`s `invalid_redirect_uri` and `invalid_client_metadata`.
- **Self-registered applications:** `Applications.approve`, `getSelfRegistrationPolicy` and `setSelfRegistrationPolicy`
  (`SelfRegistrationPolicy`, `SelfRegistrationPolicyParams`); `Application` gains `registration`, `externalClientId`,
  `verified`, `pendingApproval`, `approvedAt`, `approvedBy` and `lastUsedAt`.
- **Sign-in by phone.** `authPolicies().getPhoneSignIn` and `authPolicies().updatePhoneSignIn` read and replace an
  organization's sign-in by SMS or WhatsApp (`PhoneSignInSettings`); second-factor types include `"whatsapp"`.
- Dormant-admin and grant-spike alerts: `AuditAnomalies.getPrivilegeAlertSettings` and
  `updatePrivilegeAlertSettings` (`PrivilegeAlertSettings`, `PrivilegeAlertSettingsUpdateParams`), and
  `AuditAnomalies.suspend`, which suspends the account an anomaly is about and resolves it (`AnomalySuspension`).
  `AuditAnomaly` gains `details` and `resolution` (its record constructor takes two more components), and the
  reasons `dormant_admin`, `admin_reactivated` and `grant_spike`.

### Security

- **`TokenVerifier.Builder.organizationIds(...)`.** Every organization's tokens share one issuer, and tokens asked for
  without a resource (a service principal's always) share the audience `qeet-id`, so a verifier checking only the
  issuer and audience took another organization's token. With `organizationIds(ids...)`, a token whose
  `organization_id` isn't one of them, or has none, is refused with the new `TokenVerificationException.Reason`
  `INVALID_ORGANIZATION` (code `invalid_organization`). No ID, or a blank one, is refused when set.
  `TokenVerifier.organizationIds()` lists them. The README and Javadoc examples pass it.

## [0.2.0] — 2026-12-17

Follows the API's rename of tenant to organization, and its single OAuth token endpoint. The API accepts no old names
alongside the new ones, so 0.1.0 can't call it: upgrade, then rename in your code as below.

### Changed (breaking)

- **Email templates follow the API's new template shape.** The server's email templates take a template's words as
  `content` (subject, preheader, heading, message, button text), with `translations` and `default_locale`, instead of
  `subject` and `body`, so `emailTemplates().update(…)`, `preview(…)` and `sendTest(…)` failed against it.
  `EmailTemplateContent` is now `(content, translations, defaultLocale)`, `EmailLocalizedContent` is
  `(subject, preheader, heading, message, buttonText)`, `EmailTemplate` gains `content()`, `translations()`,
  `defaultLocale()` and `kind()` in place of `subject()`, `body()` and `options()`, `EmailTemplatePreview` gains
  `preheader()`, `emailTemplates().list(…)` returns an `EmailTemplateList` with the server's `capabilities()`, and
  `EmailTemplateOptions` is gone. To update your code, replace
  `new EmailTemplateContent(subject, body, options)` with
  `new EmailTemplateContent(new EmailLocalizedContent(subject, preheader, heading, message, buttonText))`.
- **Organization, not tenant, everywhere.** `qeetId.tenants()` is `qeetId.organizations()`, and the classes `Tenants`,
  `Tenant`, `TenantUpdateParams`, `TenantDeletion`, `TenantBranding` and `TenantRateLimits` are `Organizations`,
  `Organization`, `OrganizationUpdateParams`, `OrganizationDeletion`, `OrganizationBranding` and
  `OrganizationRateLimits`. Every path under `/v1/tenants/{id}/…` is `/v1/organizations/{id}/…`, and
  `/v1/users/{id}/tenants/{id}/…` is `/v1/users/{id}/organizations/{id}/…`. Every `tenantId` parameter, builder method
  and record component is `organizationId` (`organization_id` on the wire); `User.homeTenantName` is
  `homeOrganizationName`; the rate limits' `tenant` bucket is `organization` (`RateLimitsUpdateParams.Builder.organization`).
  A decision's `decidedBy().model()` and an email template's `deliveryScope()` say `organization`.
- **Access tokens and introspection:** `AccessTokenClaims.organizationId()` and `Introspection.organizationId()` read the
  `organization_id` claim, in place of `tenantId()` and `tenant_id`.
- **Webhooks:** `WebhookEvent.organizationId()` replaces `tenantId()`, and the verifier requires `organization_id` in the
  event. `WebhookEventTypes.TENANT_SUSPENDED`, `TENANT_REACTIVATED` and `TENANT_DELETED` are `ORGANIZATION_SUSPENDED`,
  `ORGANIZATION_REACTIVATED` and `ORGANIZATION_DELETED` (`organization.suspended`, …).
- **One token endpoint.** The authorization-code, refresh, token-exchange, device and CIBA grants post to
  `POST /v1/oauth/token`, with `grant_type` choosing the grant; `/v1/oauth/token-code` is gone.
- **Agent tokens** (`agents().createToken`) are the client-credentials grant at `POST /v1/oauth/token`, with the agent's
  id as `client_id` and its secret as `client_secret`, in place of a JSON body to `/v1/agents/token`. A refusal is an
  `OAuthException` (`invalid_client`, or `unauthorized_client` for an agent that isn't active); like every grant, it is
  never retried. `AgentToken` gains `expiresAt`.
- `OrganizationUpdateParams` has `logoUrl` and no longer `plan`, which the API refuses there; `Organization` gains
  `logoUrl`, and its plan may be `starter`.
- `GroupCreateParams` no longer has `organizationId`: the API takes a new group's organization from the credential and
  documents no such field.
- Every request body field, query parameter and enum value the SDK sends or expects was compared with the API documents,
  and these follow them:
  - `UserListParams.mfa` takes `"on"` or `"off"`: a boolean was sent as `true`/`false`, which the API refuses with 400.
    It also takes the API's newer filters `adminsWithoutMfa`, `inGroup`, `ids` and `emails` (sent as repeated `id` and
    `email`), `includeDeleted`, `sort` (`created`, `name`, `last_seen`) and `order` (`asc`, `desc`).
  - `User` gains `deletedAt`, and its status may be `deleted`, on a member listed with `includeDeleted`.
  - `AuditAnomalies.updateSettings` takes `AuditAnomalySettingsUpdateParams`, with `enabled`, `scoreThreshold` and
    `minBaselineEvents` all required (an update replaces all three); `AuditAnomalySettings` gains `organizationId`.
  - `SecurityPolicyUpdateParams` drops `passwordMinLength` and `passwordComplexity`, which the API retired and ignores,
    and `mfaEnforcedSince`, which is read-only; `SecurityPolicy` drops the two password fields.
  - `BotActivity`'s verdicts are `items()`, as the API sends them, not `recent()`.
  - `IpRuleList` gains `truncated`.
  - `SamlConnectionUpdateParams` takes `allowIdpInitiated`, and `SamlServiceProviderCreateParams` and
    `SamlServiceProviderUpdateParams` take `status`.
  - Enum values the API added (`audit.chain_checkpoint_gone`, `audit.chain_checkpoint_unsigned`, an export's
    `expired`) are documented, and `ip.enforcement_disabled` is no longer listed for `IpRuleCheck.Rules`, which never
    answers it.

### Added

- **ML-DSA tokens (post-quantum).** With `TokenVerifier.Builder.postQuantum()`, the verifier reads the key set that
  also holds the ML-DSA keys (`pq_jwks_uri`, now `DiscoveryDocument.pqJwksUri()`) and accepts the tokens of
  applications signed with ML-DSA-65 or ML-DSA-87 (FIPS 204, RFC 9964). Each key verifies only its own algorithm.
  Without a `pq_jwks_uri`, or when that key set answers 404 (post-quantum off on the server), it keeps to `jwks_uri`
  and ES256; any other failure of it fails closed, and a `pq_jwks_uri` on another origin is refused. Needs JDK 24 or
  later at run time, or a registered provider such as Bouncy Castle; elsewhere an ML-DSA token is refused with
  `UNSUPPORTED_ALGORITHM`.
- **RS256 tokens.** `TokenVerifier` also verifies RS256, for a server whose signing key is RSA: an RSA key of 2048 bits
  or more, held to RS256 alone.
- **Encryption keys.** `qeetId.encryptionKeys().get(organizationId)` reads what protects the organization's stored
  secrets: the data key's strength, custody and rotation, and how long backups are kept.
- `SigningKey` gains `activatesAt()`, when a candidate starts signing, and `retiredReason()`, `"compromised"` for a key
  withdrawn at once.

### Changed

- `TokenVerifier` caches the keys for the key set's `Cache-Control: max-age`, held between 30 seconds and an hour
  (`no-store` and `no-cache` count as 0; still five minutes without one), and stops using keys held through an outage
  once they are an hour old.
- The webhook fixtures were captured again from the server's own delivery and request signing code, with
  `organization_id` in every event.
- Javadoc and documents spell organization as the API does, and name the server's documents `identity.yaml` and
  `access.yaml` (formerly `management.yaml` and `auth.yaml`).

## [0.1.0] — 2026-11-05

### Added

- **`QeetID`**, an immutable, thread-safe client built with a builder: an API key, or a service principal's client
  credentials (the token is cached and replaced before it expires); an https base URL (http only for loopback);
  timeouts, retries and backoff; default headers; `appInfo`; a `System.Logger`; your own `HttpClient`.
- **38 resource groups and 270 API calls** across identity, access, federation, developer and operations, each checked
  against the server's OpenAPI documents. Answers are records; requests are builders that send only the fields set,
  with an explicit `null` clearing a field. Every call has an overload taking `RequestOptions` (timeout, retries,
  headers, idempotency key).
- **Typed exceptions**: `QeetIDException` and `ApiException`, with `BadRequestException`, `AuthenticationException`,
  `SessionRevokedException`, `PaymentRequiredException`, `PermissionDeniedException`, `NotFoundException`,
  `ConflictException`, `ValidationException`, `RateLimitException`, `InternalServerException`,
  `ServiceUnavailableException`, `OAuthException`, `NetworkException` and `TimeoutException`, each carrying the code,
  message, status, request ID and `Retry-After`.
- **Retries that can't do anything twice**: exponential backoff with jitter, honouring `Retry-After` up to 60 s, for
  `GET`, `DELETE`, read-only POSTs and requests carrying an `Idempotency-Key`; never `401 auth.session_revoked`.
  Idempotency keys are generated on the nine calls the API makes idempotent.
- **Pagination**: `Page` iterates and streams every item across pages; `ListResult` reports a list the API capped.
- **Webhook verification**: `WebhookVerifier`, `WebhookEvent`, `WebhookEventTypes` and `WebhookHeaders`; several
  secrets during a rotation, a five-minute replay window, and `sign` for tests.
- **Access-token verification**: `TokenVerifier`, `AccessTokenClaims` and `Discovery`, with ES256 only, a required
  issuer and audience, and a cached, rate-limited key set, using the JDK's own cryptography.
- **OAuth**: the client-credentials, authorization-code, refresh, token-exchange, device-code and CIBA grants, device
  and backchannel authorization, introspection, revocation, `TokenGuard`, consent grants, device authorizations and
  signing keys.
- A named module, `com.qeetgroup.qeetid`, with JSpecify nullness annotations throughout.

[Unreleased]: https://github.com/qeetgroup/qeet-id-java/compare/v0.2.0...HEAD
[0.2.0]: https://github.com/qeetgroup/qeet-id-java/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/qeetgroup/qeet-id-java/releases/tag/v0.1.0

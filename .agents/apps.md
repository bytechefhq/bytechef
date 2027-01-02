# Apps (EE, server side)

An **App** is a web application that reaches third-party systems only through ByteChef. ByteChef holds the credentials,
decides what the app may call, records every call, and can switch the app off. A `STANDALONE` app is built outside
ByteChef (with an AI coding tool) and hosted on Vercel or the customer's own infrastructure: each of its instances holds
one secret key that is useless anywhere but ByteChef. A `BYTECHEF` app is served and run by ByteChef from its source.

Read this before touching anything named `App*`, `/api/app/v1`, or the connection-delete guard.

Design rationale: `docs/superpowers/specs/2026-10-06-apps-governed-ai-built-apps-design.md`. Plan:
`docs/superpowers/plans/2026-10-06-apps-server.md`. This file covers sub-project A (server and admin UI), the SDK (its
**SDK** section) and the app template (its **Template** section; design
`docs/superpowers/specs/2026-10-07-apps-template-design.md`). Sub-project D, the coding-agent loop (design
`docs/superpowers/specs/2026-10-08-apps-agent-loop-design.md`), has its server half in the **Agent loop** section; the
CLI, template and plugin half is described in **CLI, template and plugin**. The CLI and the plugin skills
live on branches stacked on this one, so a statement about them holds on the branches that include them.

## Terms

An **App** (`app`) is the logical application: name, description, kind, category, status, owner. It belongs to one
**project** (`app.project_id`), as a workflow or an agent does, and takes its workspace and its visibility from that
project (section **Apps in projects**). Its **kind** (`AppKind`) is `BYTECHEF` (run by ByteChef) or `STANDALONE` (runs
elsewhere) and never changes. An **app instance** (`app_instance`) is the app deployed with its project: one row per
app and project deployment (`app_instance.project_deployment_id`), with hosting target, URL, whether it is switched on
(`enabled`), visibility, its own owner, its own secret key and its confirmed needs. Nobody creates an instance by hand:
deploying a project version that has the app inserts it (section **Deploying apps with their project**). Each app also
has one **preview**, an instance of Development that runs the draft (section **The preview**). The older design:
`docs/superpowers/specs/2026-11-16-apps-lifecycle-portal-and-access-design.md` (Designs 1 and 2). Phases 1 and 2 of
that design exist in the code: the split, the instance-keyed key authentication, facades, GraphQL, management REST, CLI
and the admin pages (Phase 1), and the access model (scopes, sharing, member removal), per-instance configuration and
the app icon (Phase 2; sections **Access scopes**, **Sharing**, **Member removal**, **Instance configuration** and
**The icon**). Phase 3, end-user sign-in, exists too (section **End-user sign-in**), and so does Phase 4, its use
from the SDK, the template and the CLI (sections **SDK**, **Template** and **CLI, template and plugin**).
Phase 5, versions and recorded deployments, exists as well (section **Versions and deployments**), and so does what is
left of Phase 6, the hosting providers (Vercel and a self-hosted deploy hook) with cancel and the status sweep (section
**Provider-driven deployments**). Versions are written by publishing the project (section **Publishing apps with their
project**); a deploy of the project queues a release of each switched-on instance hosted by a provider (section
**Deploying apps with their project**). Phase 7, the App Portal, exists too (section **App Portal**), and so does Phase 8,
audit events, metrics and the Activity tab (section **Audit, metrics and the Activity tab**). Every limit still true is
gathered in the last section, **Known limits and open decisions**.

- `AppStatus`: `DRAFT, ACTIVE, SUSPENDED, ARCHIVED`. An instance has no status of its own, only `enabled`. The key
  authenticates only when `AppKeyAccess.isAllowed(appStatus, appInstance)`: app `DRAFT` or `ACTIVE`, and the instance in
  the version of its project deployment, switched on, with its project deployment switched on (a preview needs only to be
  in the version). Suspending an app therefore stops every instance at once; switching an instance off stops only it.
- Confirmed needs (`app_connection`, `app_workflow`, `app_data_table`, `app_api_collection`, `app_agent`) and the runs
  (`app_workflow_run`) hang off `app_instance_id`. A confirmed row is keyed by `(app_instance_id, key, need_hash)`, so
  the same code runs against a development and a production instance with different fillings behind the same keys
  (section **Confirmed needs**).
- Unique constraints: `uk_app_project_name (project_id, name, removed_id)` and `uk_app_uuid (project_id, uuid)` on `app`,
  and one instance per app and project deployment on `app_instance`.
- The three changelogs under `changelog/automation/app/` were edited in place (nothing was released); a local database
  that ran the old changesets must be reset. `20261116000001_automation_app_deployment.xml` (`app_version`,
  `app_deployment` and the `app_instance.current_app_deployment_id` foreign key) is a separate changelog; see
  **Versions and deployments**.

### Apps in projects

- **The workspace is read by join.** `App.workspaceId` is `@ReadOnlyProperty`; `app` has no such column. `AppRepository`
  overrides `findById`, `findAll` and `findAllById`, and gives every other finder a `@Query`, all starting from
  `SELECT_APPS`, which joins `project`. A derived finder would return an app without a workspace, so add none.
- **One project, one name.** A name is unique among the apps in the draft of one project (`APP_NAME_ALREADY_EXISTS`).
  `uuid` is unique per project only, so look an app up with `findByProjectIdAndUuid`.
- **Removing.** `deleteApp` takes the app out of the draft: with at least one version the row stays, `removed_id` becomes
  its own id, which frees the name, and its instances keep running (`APP_REMOVED`). Without a version the row goes with
  its instances, grants, files and OAuth2 clients (`APP_DELETED`); that needs `APP_MANAGE` in the environment of every
  instance it deletes. A removed app is in no list (`getApps`, `getProjectApps`), and every read or change by app id answers
  `APP_NOT_FOUND` (`AppDraftChecks`), except `updateAppStatus`, which can still stop its instances. Operations on its
  instances keep working, `recordDeployment` included. The deploy and `recordDeployment` take `lockApp` before the
  check, as `deleteApp` does after it locked the project.
- **Deleting the project.** `AppProjectDeleteEventListener` (the CE `ProjectDeleteEventListener`) deletes every app of the
  project, removed ones included, with their source files.
- **Projects owned by a feature** (Embedded, connected users, trigger subscriptions and the others of `ProjectOwner`)
  cannot have apps: `createApp` asks `ProjectOwnershipService` and answers 400 `APP_PROJECT_NOT_SUPPORTED`.
- **Who may reach an app.** `AppProjectAccess` is asked first by every guard on an app or an instance
  (`@appProjectAccess.checkAppAccess(#id) and ...`, `checkAppInstanceAccess`, `checkProjectAccess`). A caller passes who has
  a scope in the project's workspace and can see the project; everybody else, and an unknown id, gets the same 404
  (`APP_NOT_FOUND`, `APP_INSTANCE_NOT_FOUND`, `APP_PROJECT_NOT_FOUND`), never a 403. An administrator of the workspace who cannot
  see a private project therefore neither reads nor shares its apps, nor gets their keys.
- **Using an app does not ask for the project.** The portal, `recordAppLaunch`, the sign-in check, the calls and the
  published source need `APP_USE` and the instance's own visibility only, so a user who cannot see the project keeps the
  app. `AppFacadeGuardsTest` fails for any other facade method that takes an app's or instance's id without the check.
- **Connection errors.** The two `ConnectionUsageChecker`s still report an app the caller cannot reach, as "an app you
  cannot access", so the delete is refused without a name.
- **Rights.** Reads need `APP_VIEW`, changes of an app `APP_MANAGE` in Development, both in the project's workspace. A
  status change still needs `APP_MANAGE` in every environment, because it stops every instance.
- **Dates.** Adding, renaming and removing an app move the project's `lastModifiedDate`; other edits do not (PV-10 in
  `.agents/project-versioning.md`).

## Module map

`server/ee/libs/automation/automation-app/`, wired into `server-app` only (not a distributed-EE app):

| Module | Holds |
|--------|-------|
| `automation-app-api` | `App`, `AppInstance`, `AppConnection` entities, enums (`AppKind`, `AppStatus`, `AppUserAuthMode`, `AppHostingTarget`, `AppOperationType`), `AppKeyAccess`, `AppErrorType`, DTOs (`AppDTO`, `AppInstanceDTO`, `AppSecretKeyDTO`), `AppFacade` (app level, including the icon), `AppInstanceFacade` (instances, key, configuration, switching on), `AppConfirmedNeedsFacade` (confirmed needs), `AppPreviewFacade` (the preview), the `AppNeeds` records, `AppNeedRules`, `AppDataTableOperation` and `AppServerSetValue(Type)` in package `...app.needs`, `AppReach` and `AppReachResolver` (what an instance may call now) in package `...app.reach`, `AppAgentResolver` (which workflow a confirmed agent runs now) in package `...app.agent`, `AppAgent`/`AppAgentService` (confirmed agents), `AppSharingFacade` (visibility and grants of instances), `AppPortalFacade` (the App Portal) and `AppExecutionFacade` (app-facing) interfaces, `AppFavorite`/`AppInstanceUsage` records, `AppFavoriteService`/`AppInstanceUsageService`, `PortalAppDTO`/`PortalAppInstanceDTO`/`AppCategoryDTO`, `AppDeploymentFacade`, the `AppVersion`/`AppDeployment` entities, `AppDeploymentStatus`, `AppDeploymentProviderType`, the provider SPI in package `...app.deployment` (`AppDeploymentProvider`, `ProviderDeploymentRequest`, `ProviderDeployment`, `ProviderDeploymentRef`, `AppDeploymentSettingsException`), `AppPublishReviewFacade`, `AppPublishReviewDTO`, `AppVersionDTO`, `AppDeploymentDTO`, `AppVersionService`/`AppDeploymentService`, `AppIconDTO`, `AppService`/`AppInstanceService`/`AppConnectionService`, `AppSecretKeys`, `AppBindingKeys`, `AppPrincipal`, `ProxyRequest`/`ProxyResponse` |
| `automation-app-service` | the service and facade impls, repositories, the visibility/ownership/environment resolvers (`AppVisibilityProvider`, `AppOwnershipResolver` for `"App"`; `AppInstanceVisibilityProvider`, `AppInstanceOwnershipResolver`, `AppInstanceEnvironmentResolver` for `"AppInstance"`), `AppProjectAccess`, `AppReachResolverImpl` and `AppLiveVersions` in package `...app.reach`, `AppProjectDeleteEventListener`, publishing and carrying (`facade/AppProjectPublisher`, `AppPublishReviews`, `AppProjectContents`, `AppContentFiles`, `AppRemover`, `ByteChefAppDraftFiles`; `listener/AppProjectPublishPreListener`, `AppProjectVersionDeleteEventListener`; `contributor/AppProjectContentContributor`, `AppProjectContentChangeChecker`), `AppConnectionUsageChecker`, `AppSharingFacadeImpl`, `AppWorkspaceUserRemovalListener`, the audit events (`audit/AppAuditEvent`, `audit/AppAuditPublisher`), and the proxy (`AppProxyExecutor`, `ProxyPathValidator`, `ProxyHeaders`). Liquibase: `changelog/automation/app/20261006000001_automation_app_init.xml` (`app`, `app_instance`, `app_connection`), `..._automation_app_workflow.xml`, `..._automation_app_api_collection.xml`, `..._automation_app_deployment.xml` (`app_version`, `app_deployment`); `AppDeploymentFacadeImpl`; `deployment/AppDeploymentSynchronizer` and `deployment/AppDeploymentStatusJob`; `security/AppDeploymentConnectionUsageChecker`; `AppPortalFacadeImpl`; the `JdbcClient` repositories `AppFavoriteRepository` and `AppInstanceUsageRepository`; `..._automation_app_portal.xml` (`app_favorite`, `app_instance_usage`); `20261230000001_automation_app_agent.xml` (`app_agent`) |
| `automation-app-file-storage/automation-app-file-storage-api` | `AppFileStorage` |
| `automation-app-file-storage/automation-app-file-storage-impl` | `AppFileStorageImpl`, wired by `AppFileStorageConfiguration` |
| `automation-app-deployment/automation-app-deployment-vercel` | `VercelAppDeploymentProvider` (hosting target `VERCEL`); calls the `vercel` component's actions only |
| `automation-app-deployment/automation-app-deployment-hook` | `DeployHookAppDeploymentProvider` (hosting target `SELF_HOSTED`); calls the HTTP Client component's `post` and `get` actions only |
| `server/libs/modules/components/vercel` (component, not under `automation-app`) | the `vercel` component the Vercel provider calls: connection `BEARER_TOKEN`, actions `listProjects`, `createDeployment`, `getDeployment`, `cancelDeployment` |
| `automation-app-rest` | the hand-written, session-authenticated icon endpoints `AppIconApiController` (see **The icon**) and `AppPortalApiController` (see **App Portal**), and `ByteChefAppCallApiController` (see **Calls of apps run by ByteChef**), which also serves the icon to a running app |
| `automation-app-service`, package `...app.chat` | the chats of apps run by ByteChef (see **Chats of apps run by ByteChef**): `AppChatAgentReader`, `AppChatJobStopper`, `AppChatJobStatusListener`, `AppChatPauseHandler`, `AppChatAnswerFinisher`, `AppChatFileAddresses`, `AppChatAnswerRegistry` with `AppChatLiveAnswer`, `AppChatStreamBridge`, `AppChatFileAddressFilter` and `AppChatTexts` for the live text, `AppChatAnswerSweepJob`, `AppConversationRemover`, `AppConversationRetentionJob`; served by `ByteChefAppConversationApiController` in `automation-app-rest` |
| `automation-app-graphql` | admin UI surface (`app.graphqls`; `AppSharingGraphQlController` for visibility and grants, `AppGraphQlController` for apps, `AppDraftGraphQlController` for needs and accepting, `AppInstanceGraphQlController` for instances and key, `AppConfirmedNeedsGraphQlController` for confirmed needs, `AppPreviewGraphQlController` for the preview, `AppWorkflowGraphQlController`, `AppApiCollectionGraphQlController`, `AppDeploymentGraphQlController` for deployments; they only delegate to the facades) |
| `automation-app-public-rest` | two OpenAPI specs and generators: the app-facing `/api/app/v1` (`AppConnectionApiController`, `AppToolApiController`, `AppProxyApiController`) and the management `/api/automation/v1` (`AppApiController` under `/apps`; `AppInstanceApiController`, and the read-only `AppWorkflowBindingApiController` and `AppApiCollectionBindingApiController` under `/app-instances/{id}/...`; `AppReleaseApiController` for `/app-instances/{id}/releases`; `AppEnvironmentScope`); both extend `AbstractAppApiController`. Both generator tasks set `supportingFilesConstrainedTo=[ApiUtil.java]` so they do not collide on `org.openapitools.configuration.*` |
| `automation-app-tool` | the app tools of AI Hub (`ByteChefAppReadTools`, `ByteChefAppTools`) with their `AgentToolCallbackContributor`, and the specialist behind `buildByteChefAppUi` (see **Building apps in AI Hub**) |

Touched outside the module:

- `automation-security-web-impl`, package `...security.web.app`: `AppApiKeySecurityConfigurer` (+ its
  `Contributor`), `AppApiKeyAuthenticationProvider` (looks the instance up by key hash), `AppAuthenticationToken`.
- `platform-security-web-api`: `AbstractApiKeyAuthenticationToken` gained one protected constructor taking an
  arbitrary principal and authorities (the existing authenticated constructors require a Spring `User`).
- `automation-configuration-service` (EE): `AppPermissionScope { APP_VIEW -> VIEWER, APP_USE -> VIEWER, APP_DEPLOY -> EDITOR, APP_MANAGE -> ADMIN }` and its
  provider (`@ConditionalOnEEVersion`, checked by `PermissionScopeProviderEditionGatingTest`).
- `automation-configuration-service` (CE): `WorkspaceConnectionFacadeImpl.delete` now runs the connection delete
  (which the guard can refuse) before cancelling the scheduled OAuth refresh, since the cancel reaches an external
  scheduler that no rollback undoes; `platform-connection-api`/`-service`: `ConnectionUsageChecker` SPI and
  `ConnectionFacadeImpl` wiring.
- `platform-external-invocation-api` (`server/libs/platform/platform-external-invocation`):
  `ExternalInvocationSource.APP_ACTION|APP_TOOL|APP_PROXY|APP_WORKFLOW|APP_API|APP_DATA_TABLE|APP_AGENT`,
  `ExternalInvocationKind.HTTP_PROXY`, `ExternalInvocationEvent.appId`, `appInstanceId` and `userId` (written through
  `ExternalInvocationRecorder`). `platform-external-invocation-log-*` (EE): `app_id` column
  (`20261114000001_external_invocation_log_added_app_id.xml`), `app_instance_id` and `user_id` columns
  (`20261116000001_external_invocation_log_added_app_instance_id_and_user_id.xml`), an `appId` filter on
  `externalInvocationLogs`. Reads go through `ExternalInvocationLogFacade`:
  `workspaceExternalInvocationLogs(workspaceId, environmentId, ...)` needs a platform user holding `WORKFLOW_VIEW` on
  that workspace (`@PreAuthorize` on `ExternalInvocationLogFacadeImpl`; the query always adds `workspace_id` and
  `environment`, and shows a row of an app instance only to a caller who may view that instance) and is what the
  automation External Invocations page (`client/src/pages/automation/external-invocations`) and the app page's Activity
  tab call; the tenant-wide `externalInvocationLogs` is `isTenantAdmin()` and serves the embedded External Invocations
  page (`EmbeddedExternalInvocations`) and Connected User sheet. Its optional `environmentId` narrows it to one
  environment (null means all): the embedded page passes the current embedded environment and remounts on a switch, the
  Connected User sheet filters by `connectedUserId` alone (a connected user lives in one environment), and the embedded
  public REST `/{externalUserId}/external-invocations` passes the environment it resolves the connected user in. A row
  with a null environment matches no environment, so it never appears on the environment-filtered embedded page. Rows
  without a workspace (the embedded surfaces) are visible only through the tenant-admin `externalInvocationLogs` query.
  The embedded writers (`EmbeddedMcpToolFacade`, embedded `ActionFacadeImpl`, `ToolFacadeImpl`) record the row's
  `connectedUserId` (the MCP one leaves it null when no connected user exists yet for the external user), which is what
  the Connected User sheet and the public REST endpoint filter on. The Activity tab filters by `appId` and by the
  `appInstanceId` of the app's preview (see **Audit, metrics and the Activity tab**). Enum ordinals are persisted:
  append only.
- `platform-user-api`/`-service` (CE): `UserService.getUsers(Collection<Long> ids)`, the batch lookup behind the Activity
  tab's User column; the EE `RemoteUserServiceClient` asks api-gateway-app for it over gRPC.
- `platform-file-storage-*`: `TempFileStorage.deleteFile(FileEntry)`.
- `app-config`: `ApplicationProperties.App` (below). `server-app` and `microservice-config` yml: the
  `openapi.openAPIDefinition.base-path.app` entry and `bytechef.app.*` defaults.
- Client: `client/src/pages/automation/apps`: the app page, the apps of a project and the Apps tab of a project
  deployment; an App filter on the External Invocations page (`?appId=`).

## The key

The key belongs to an **app instance**, not to the app: one key per instance, so instance secrets stay isolated and
rotating or leaking one touches only that instance. `AppSecretKeys.generate()` returns a `TenantKey.of()` (so the
tenant is readable from the key before any lookup), its hex SHA-256 (`app_instance.secret_key_hash`, 64 chars, unique
index `uk_app_instance_secret_key_hash`) and a hint (last 8 characters, `=` padding stripped; not the first
characters, which encode the tenant id and are identical for every key of a tenant). The hash is **unsalted on
purpose**: the key has 24 bytes of CSPRNG entropy and the request-path lookup is an equality `SELECT` on the hash,
which a salt would defeat. This is the first hashed secret in the codebase; `api_key` and `mcp_server.secret_key` are
plain. An inserted instance has no key. The key is returned only by `rotateSecretKey` and, for the preview, `AppPreviewFacade.rotateKey` (`AppSecretKeyDTO`, GraphQL `AppInstanceSecretKey`, REST `AppInstanceSecretKey`). Rotation replaces
hash and hint; the old key is dead on its next request (no overlap window). `secret_key_last_used_date` is written by
`AppInstanceService.touchSecretKeyLastUsedDate`, a targeted `UPDATE` throttled by its own
`secret_key_last_used_date < :cutoff` predicate, so the whole cluster writes at most once per instance per minute,
best-effort (a failing `UPDATE` is logged at WARN and does not change the request outcome; the method is
`REQUIRES_NEW`, so a failure to begin or commit that transaction escapes the catch, see **Known limits and open decisions**); it bumps
neither `version` nor the audit columns.

**The lookup is not cached.** Caches here are per-replica Caffeine with no eviction broadcast, so a cache would make
disable and rotate take effect on one node only. Do not add one.

## App-facing authentication

`/api/app/v1/**` is a root of its own, not under `/api/automation/v1`: `AutomationApiKeySecurityConfigurer` claims
every `^/api/automation/v[0-9]+/.+` path for user API keys, and the two credential types must never be accepted on
each other's endpoints. The base path is `${openapi.openAPIDefinition.base-path.app:/api/app}/v1`; the default is
deliberately non-empty (the sibling `${...:}` pattern would mount at `/v1/**`, outside the `/api/**` chain, if the
property went missing).

- `AppApiKeySecurityConfigurer` matches `^/api/app/v[0-9]+/.+`, ignores CSRF on that pattern (without it every POST
  is rejected), and ignores `X-ENVIRONMENT`: an instance's environment belongs to its row.
- The converter turns every malformed-key failure (a `TenantKey.parse` `RuntimeException`, an invalid tenant id) into
  `BadCredentialsException`. The filter switches to the key's tenant before the provider runs, outside its
  authentication-failure handling, so a tenant `TenantContext` would reject must be refused in the converter or it
  surfaces as a 500.
- The provider hashes the key and looks the **app instance** up (`AppInstanceService.fetchAppInstanceBySecretKey`),
  then its app, and answers an unknown key as 401. A key that `AppKeyAccess` does not allow (app `SUSPENDED` or
  `ARCHIVED`, instance switched off or out of the version, project deployment switched off) is a `DisabledException`, which the API key filter maps to
  **401**. `AppExecutionFacadeImpl` re-checks the status and answers **403 `APP_DISABLED`** for an app or instance
  disabled between authentication and execution. Both are intentional; the 401 is the common case.
- The principal is `AppPrincipal(tenantId, appId, appInstanceId, workspaceId, environment, user)`; `workspaceId` and
  `environment` are the **instance's**. `AppAuthenticationToken` carries
  `ROLE_APP`. Every app-facing facade reads the confirmed needs of `appInstanceId`, so two keys of one app see only their
  own instance's fillings. The principal also carries an optional `AppUser(id, login)`, set only when the call carries a
  valid user token (see **End-user sign-in**). The app is not a user: `SecurityUtils.extractPrincipal` returns null for
  it, so writes made during an app call are audited as `SYSTEM`, and `SecurityUtils.getCurrentUserLogin()` throws,
  signed-in user or not. Attribution is the invocation log's job (`app_id`, `app_instance_id`, `user_id`), not the
  audit columns.
- `AppApiKeyFilterChainTest` runs both key configurers in one real filter chain with CSRF on: each key type is 401 on
  the other's endpoints, an app POST needs no CSRF token, and disabled, unknown, rotated-out and malformed keys are
  401.

## End-user sign-in

Design: `docs/superpowers/specs/2026-11-16-apps-lifecycle-portal-and-access-design.md`, Design 3. The server half is
described here; the SDK (`auth`, `context`), the TanStack Start adapter and the template use it, and the CLI sends
the sign-in mode (see **SDK**, **Template** and the CLI part of **CLI, template and plugin**).

### The three identities

| Identity | In ByteChef | Credential |
|----------|-------------|------------|
| User | A Studio user who is a workspace member | An access token from the authorization server |
| Application | The `app` and `app_instance` rows | None of its own: it is what the other two are checked against |
| Service | The app's server-side code | The instance's secret key (`AppPrincipal`) |

The app's server runs the flow (backend for frontend): it redirects the browser to `/oauth2/authorize`, exchanges the
code at `/oauth2/token` with the PKCE verifier and keeps the tokens in its own session. The browser never holds a
token or the key.

### The per-instance OAuth2 client

`AppInstanceFacade` registers one OAuth2 client per instance through `RegisteredClientService.registerClient`,
updates it through `updateClient` and deletes it through `deleteClient`; `AppInstanceClients` (`automation-app-service`)
is the helper that builds the request.

- Client id `app-<instance uuid>`, stored in `app_instance.registered_client_id` (the client id, not the row id of the
  client table). `AppInstanceClients.parseInstanceUuid` reads the uuid back.
- A public client (no client secret) that must use PKCE, with grant types `authorization_code` and `refresh_token`,
  scopes `openid profile app:use`, consent off.
- Redirect URIs: `<instance url>/auth/callback`, plus `http://localhost:3000/auth/callback` for a DEVELOPMENT instance
  only (`AppInstanceClients.DEVELOPMENT_REDIRECT_URIS`).
- The client name is the app name, with the instance name in parentheses when it has one.
- For a deployed instance it is registered when sign-in is on and the instance has a URL, updated when `url` or `name` change, and deleted
  when the URL is cleared, when the instance or its app is deleted and when the mode is switched to `NONE`. A deployed instance without a URL has no client. The preview has no URL: its client carries the
  localhost callback alone and is registered when its key is rotated or its sign-in is switched on. Only a client made by `registerClient` can be updated
  (it carries a registration marker), and `updateClient` refuses to change scopes (`SCOPES_NOT_UPDATABLE`).
- Token lifetimes are Spring's defaults (5 minutes for the access token, 60 minutes for the refresh token), so an app's
  session lasts at most an hour without a new sign-in.
- Refresh tokens rotate (`reuseRefreshTokens(false)`): every refresh returns a new refresh token and the one sent is
  spent. **Reuse grace** (`AppRefreshTokenReuseAuthenticationProvider`, `platform-oauth2-authorization-server`, wrapping
  Spring's `OAuth2RefreshTokenAuthenticationProvider` on the token endpoint): for an app client (scope `app:use`,
  public, rotating) a refresh runs under a `SELECT ... FOR UPDATE` lock on the `oauth2_authorization` row, and a
  rotation records the SHA-256 of the spent refresh token and the rotation time in that row's attributes. The spent
  token presented again within `APP_REFRESH_TOKEN_REUSE_GRACE` (10 seconds) answers the authorization's current access,
  refresh and ID tokens (the pair the first request received), with `expires_in` the access token's remaining
  lifetime; nothing is issued and no lifetime grows. Refused with `invalid_grant`: after the grace, a token from two
  rotations back, another client's id, a DPoP proof, other scopes, or an inactive current token. A refused replay
  only fails that request; Spring has no replay detection, so the grant and its current refresh token stay valid.
  App refresh tokens carry the authorization id (`TenantKeyedTokenValues.generate(tenantId, authorizationId)`) so the
  row is found by primary key; the hash check, not the id, authorizes the reuse. MCP and other clients keep Spring's
  behaviour: a replay is `invalid_grant`, and concurrent refreshes are not serialised.

### `user_auth_mode`

`AppUserAuthMode`: `NONE`, `OPTIONAL`, `REQUIRED`. An instance inserted by a deploy, and a preview, gets `REQUIRED` when
the authorization server is available and `NONE` when it is not (`AppInstanceByteChefRules.resolveDefaultUserAuthMode`,
which uses the same `isAvailable` test as `checkAvailable`); the column default is `NONE`. `AppFacade.isUserAuthAvailable(workspaceId)` (GraphQL `appUserAuthAvailable(workspaceId): Boolean!`,
workspace `APP_VIEW`) answers the same test; the sign-in setting offers only `None` from it and says that sign-in is
unavailable because the authorization server is off. It is not the
`oauth2.authorizationServer.enabled` application-info flag, which also requires a self issuer. The mode can be changed with `updateAppInstanceUserAuth`
(GraphQL mutation of the same name, and REST `PUT /app-instances/{id}/user-auth`; `APP_MANAGE`; both work in every
environment; audited as `APP_USER_AUTH_CHANGED`); the preview's with
`AppPreviewFacade.updateUserAuth`. Any mode but `NONE` needs the authorization server: with it off, the update answers 409
`APP_USER_AUTH_UNAVAILABLE` (`AppInstanceClients.checkAvailable`); only `NONE` works.

### Where the authorization server is switched on

`bytechef.oauth2.authorization-server.enabled`. It is `false` in the shared
`server/apps/server-app/src/main/resources/config/application-bytechef.yml` (so a stock boot, which is EE, and a CE boot
have it off), `true` in `application-dev.yml`, and `true` in the EE Helm overlay `kubernetes/helm/bytechef/values-ee.yaml`
and the compose override `docker-compose.cluster.ee.yml`. `application-prod.yml` and the `testint` profile do not set
it; a test that needs the server turns it on itself. **`bytechef.public-url` must be set**: the token issuer is
compared with it (`AppUserTokenVerifier.getIssuer`), and when it is blank every user token is invalid. The dev profile
sets it to `http://127.0.0.1:5173`, which is therefore the issuer on a local server. `docker-compose.cluster.yml`
defaults `BYTECHEF_PUBLIC_URL` to `http://localhost:8080`. The Helm overlay carries a commented
`BYTECHEF_PUBLIC_URL` placeholder next to the authorization server setting; it is set there or in `values.yaml`.

### The check at sign-in

`AppInstanceClientAccessChecker` implements the `OAuth2ClientAccessChecker` extension point of
`platform-oauth2-authorization-server`, which the authorization endpoint applies once the user has a session and before
any code is issued (the module itself knows nothing of apps). It supports every client that holds the `app:use` scope (`AppClients.isAppClient`).
It refuses (the user is sent back to the app's redirect URI with `access_denied`) when: the client id does not resolve
to an instance, the instance's mode is `NONE` or its `registered_client_id` is not this client, the app is not `DRAFT`
or `ACTIVE` or the instance is switched off or out of the version (`AppKeyAccess`), the user is unknown or not activated, or the user does
not hold `APP_USE` on the instance. A checker that throws counts as a refusal.

### The two credentials on `/api/app/v1`

Every call carries `Authorization: Bearer <instance key>` and, for a signed-in user, `X-ByteChef-User-Token: <access
token>`. `AppApiKeyAuthenticationProvider` runs the key step (the key section above) and then the user step, in this
order:

1. No user token: the call has no user. If the instance is `REQUIRED`, 401 `APP_USER_REQUIRED`. The exceptions are
   the read-only requests that describe the instance and carry nothing of any user: `GET /context`, so an app can read
   its sign-in settings, and the discovery lists `GET /connections`, `/actions`, `/tools`, `/workflows`,
   `/api-collections` and `/tables`, so `bytechef:status` and a coding agent can see what the app may call (one anchored regex in
   `AppApiKeySecurityConfigurer`). Every call that runs something, `/me`, `/workflow-runs/{id}` and the app API path stay
   refused without a user.
2. A user token: `AppUserTokenVerifier` decodes it with the authorization server's `JwtDecoder` and requires a valid
   signature and expiry, issuer equal to `bytechef.public-url` (trailing slash removed), the tenant claim equal to the
   key's tenant, an audience that contains the instance's `registered_client_id`, the scope `app:use`, a subject, and a
   token that is not revoked. Any failure, and an absent authorization server or revocation checker, is 401
   `APP_USER_TOKEN_INVALID`.
3. It loads the user by login (an unknown or deactivated user is 403) and checks `APP_USE` on the instance **as that
   user** (`SecurityUtils.runAs`). Failure is 403 `APP_USER_FORBIDDEN`.

`AppApiSecurityErrorHandler` writes the three codes: `APP_USER_REQUIRED` 401, `APP_USER_TOKEN_INVALID` 401,
`APP_USER_FORBIDDEN` 403. **An invalid token is refused in every mode, `OPTIONAL` and `NONE` included; it is never
treated as "no user".** The per-call check in step 3 is the only enforcement after sign-in: refreshing a token
re-checks nothing, so a role change, a revoked grant or a narrowed visibility takes effect on the next call, not at token
expiry.

### `GET /context` and `GET /me`

Both are in the app-facing OpenAPI (`AppContextApiController`, `AppExecutionFacade.getContext` and `getCurrentUser`).

- `GET /context` needs only the key. It returns app id and name, instance id and name, environment,
  `configuration`, `userAuthMode`, and the sign-in settings `issuer`, `clientId`, `authorizationEndpoint` and
  `tokenEndpoint`. The four settings are null while the instance has no client; the endpoints are also null when the
  authorization server is off. `maxFileSizeBytes` is the largest file ByteChef takes, 0 when uploads are off.
- `GET /me` needs a user token and answers 401 `APP_USER_REQUIRED` without one, whatever the mode. It returns the
  user's `id`, `login`, `firstName`, `lastName`, `email`, `workspaceRole` (the built-in role name in the instance's
  environment, null for a custom role or none) and `scopes` (the ones of `APP_VIEW`, `APP_USE`, `APP_DEPLOY`,
  `APP_MANAGE` that the user holds on the instance).

### What the user identity changes

It is recorded (`external_invocation_log.user_id`), it gates the call (step 3) and the app can read it. It does not
change what runs: actions and tools still run as the system on `appExecutor`, workflow jobs still run as the project
deployment, and the confirmed needs are still the allow-list. Per-user connections and per-need user rules are not built.

### What the authorization server issues to an app client

`AppClients` (in the authorization server module) recognises an app client by its `app:use` scope. An ID token is issued (the
`openid` scope) with the user's name and email, added by `AppUserIdTokenCustomizer`. The access token's audience is the
client id (`McpResourceAudienceTokenCustomizer` leaves app clients alone), and it carries the tenant claim and the scope
`app:use`. There is no OIDC discovery document (`/.well-known/openid-configuration` answers 404); use the RFC 8414
document `/.well-known/oauth-authorization-server` or the endpoints from `GET /context`, and validate the ID token
against `/oauth2/jwks`. `/userinfo` is off. An app token is refused on the MCP endpoints (a 403 from the scope check).

### Revocation

`AppInstanceClients.revokeGrants` revokes every grant of a client when an instance is switched off and when its app is
suspended or archived. `AppWorkspaceUserRemovalListener` revokes the removed member's grant on each of the
workspace's instance clients after the removal commits. Rotating the instance key does not touch user tokens. Revocation
makes the token fail step 2 (401); withdrawing access without a removal (role, visibility, grant) leaves the token valid
and is cut by step 3 (403). A tenant admin can also inspect and revoke per user on the Registered Clients settings page. That page cannot delete
an app instance's client: `RegisteredClientService.deleteRegisteredClient` refuses a programmatically registered client
with `REGISTERED_CLIENT_MANAGED_BY_SERVER`, because the instance would keep `registered_client_id` and sign-in would
break; the client goes away with the instance, its URL or `NONE`.

## Execution lane

`AppExecutionFacadeImpl` does the identity, allow-list and connection checks on the request thread and runs only the
component call on **`appExecutor`** (a bulkhead of its own, limit `bytechef.app.execution.concurrency-limit`, default
10, so a burst from apps takes no permit from scheduled runs on `workerExecutor` nor from the API Platform sync path
and the editor's Test button on `syncWorkerExecutor`), bounded by `bytechef.app.execution.timeout` (read and validated
before submit: once a component has started, its side effects cannot be undone, so a missing timeout must fail the
request, not the component). The facade is deliberately not transactional. Waiting for a lane permit counts against
that timeout: a fair `Semaphore` sized to the same concurrency limit sits in front of `appExecutor` (taken with
`tryAcquire(timeout)`, released when the lane task ends, including a task cancelled before it ran), so a saturated lane
answers 504 `APP_EXECUTION_TIMEOUT` ("No app execution slot became free within …") instead of parking the request
thread in `SimpleAsyncTaskExecutor`'s throttle. The component gets whatever remains of the timeout. A timeout cancels
the future with interrupt and answers 504 `APP_EXECUTION_TIMEOUT`.

The call runs under `SecurityUtils.runAsSystem`, like components in workflow workers. Why: `ContextPropagatingTaskDecorator`
carries the `AppPrincipal` onto the lane, and OAuth2 token refresh (`TokenRefreshHandler` ->
`ConnectionServiceImpl.validateOwnerOrAdmin`) throws for a non-user principal. Consequence: component code on the lane
sees the system principal with admin authority; none branch on caller identity for automation execution today.

The only connection check on the path is `checkAvailable`: the connection exists, is in the instance's workspace
(`workspace_connection`), is in the instance's environment, and is `ACTIVE`; otherwise 409 `APP_CONNECTION_UNAVAILABLE`.
`executePerform` and `executeTool` trust whatever connection id they are given.

An unknown operation answers 403 `APP_OPERATION_NOT_ALLOWED` with a message that lists the binding's allowed
operations of that type (`'x' is not allowed on binding 'crm'; allowed actions: a, b`) so a coding agent can
self-correct. Typed bindings and an instructions endpoint were deliberately not built.

## Tool names

Tools are addressed by `(bindingKey, toolName)` in the URL. The listing returns a flat `name` for LLM function
calling, `<BINDING_KEY>__<TOOL_NAME>`: the binding key through `AppBindingKeys.toFlatKey` (non-alphanumeric runs ->
`_`, upper case) and the tool name camel-to-UPPER_SNAKE (`SALES_SLACK__SEND_MESSAGE`). Clients never parse a flat
name; they map it back through the listing.

**Collision rule:** the binding key regex (`^[a-z][a-z0-9_-]{0,63}$`) lets `support-crm` and `support_crm` both
exist, and both flatten to `SUPPORT_CRM`. Saving needs (`AppNeedNormalizer`) therefore rejects a key whose flat form
collides with another need of the app (`APP_BINDING_KEY_ALREADY_EXISTS`).

## Action listing

`GET /api/app/v1/actions` (tag `app-connection`, so it lands on `AppConnectionApiController` beside `executeAction`;
model `AppAction`: `bindingKey`, `componentName`, `actionName`, nullable `description`, `inputSchema`) returns every
allowed action of the app's bindings with its input JSON Schema. `AppExecutionFacadeImpl.getActions()` resolves each
binding's component at its **latest version** (what `actions.execute` uses without a `componentVersion`) and keeps the
allowed names; a component that cannot be resolved, or an allowed name missing from the latest version, is skipped,
as `getTools()` skips an unresolvable component. The listing is not written to the invocation log, and it is
authenticated as the app, like `GET /tools`.

- **`ActionInputSchemaGenerator`** (`platform-component-api`, `component/util`) builds the schema recursively from the
  platform `Property` tree: nested objects and array items, static options as `enum` (DATE/DATE_TIME/TIME options as
  ISO strings), `default`, `format` for the date types, `DYNAMIC_PROPERTIES` as an open object, and a property with a
  display condition never in `required`. **Hidden properties are excluded everywhere in the tree**, as are options that
  come from a data source. Tools keep the flat `JsonSchemaGeneratorUtils.generateInputSchema`; it flattens objects and
  arrays and must not be used for actions. A follow-up may move tools over.
- **No component visibility filtering on this line.** There is no `ComponentVisibilityProvider` SPI here, so the
  listings and execution offer every allowed operation of a resolvable component, and no component- or
  action-disabled 403 exists (see **Known limits and open decisions**).
- **Listings do not gate on connection state.** `getBindings`, `getTools` and `getActions` list a binding's allowed
  operations whatever the connection's status; only execution answers 409 `APP_CONNECTION_UNAVAILABLE`.
- **One bad definition does not fail a listing.** `getActions()` and `getTools()` catch a `RuntimeException` from
  schema generation per definition, list that action or tool with `{"type": "object"}`, and log a WARN naming the
  component and the action or tool.

## The proxy

`POST /connections/{bindingKey}/proxy` sends a raw HTTP request through a bound connection with the connection's
credentials attached. The credentials must only ever reach the connection's own base URI.

- **Pinning.** `ProxyPathValidator.validate` accepts only a plain absolute path; `pin(baseUri, path)` joins it to the
  connection's `executeBaseUri` and proves scheme, host and port equal the base's and the path stays under the base
  path (a base with userinfo, query or fragment is rejected). The executor sends the **pinned absolute URI**, not the
  relative path: `HttpClientExecutor` passes any URL containing `://` through unchanged while still attaching
  credentials, so the string validated is exactly the string sent. Redirects are never followed; a 3xx goes back to
  the app.
- **Path rules.** ASCII punctuation allow-list; `? # @ \` whitespace and control characters rejected; percent-encoded
  `/ \ ? # @ %` rejected (no second decoding layer); empty inner segments (`//`) rejected. Each decoded segment is cut
  at the first `;` (decoded `%3b` included: upstreams drop path parameters before resolving dot segments), trimmed,
  NFKC-normalised, and re-checked against `.`, `..`, `/`, `\`, `@`, `;`. Beyond ASCII only letters, digits and
  combining marks are allowed (U+3002 and similar look-alikes are not folded by NFKC). Cost: legitimate non-ASCII
  punctuation or symbols (euro sign, em dash) in upstream paths are unreachable through the proxy.
- **Not covered:** combining marks on bare dots, and IIS-style trailing dot/space trimming. Decide whether IIS
  upstreams are in scope before relying on the proxy for them.
- **Headers.** Request side drops `authorization`, `proxy-authorization`, `cookie`, `host`, `content-length`,
  `expect`, hop-by-hop headers, `forwarded`, `x-real-ip`, `x-original-url` and anything starting `x-forwarded-`,
  case-insensitively. Response side drops `set-cookie`, `set-cookie2` and hop-by-hop headers. Names must be RFC 9110
  tokens and values free of control characters, else 400 `APP_PROXY_REQUEST_INVALID`; the content type must parse as
  `type/subtype`.
- **Credentials.** The proxy sets `disableAuthorization(true)` and applies credentials itself
  (`ConnectionDefinitionService.executeAuthorizationApply`), removing app headers and query keys that collide
  case-insensitively with the applied ones. The client's own authorization path installs an error interceptor that
  turns every 4xx/5xx into an exception before the body is read, which would hide upstream errors from the app. A
  connection with no base URI or no `authorizationType` answers 409 `APP_PROXY_UNSUPPORTED`.
- **Token refresh.** Refresh lives in `TokenRefreshAspect` around `@WithTokenRefresh` beans, which the proxy does not
  pass through, so the proxy refreshes itself: exactly once, when the connection `canCredentialsBeRefreshed()` and
  the upstream status matches the authorization's refresh-on rules; it then rebuilds the context, re-resolves and
  re-pins the base URI and resends. A failed refresh answers 409 `APP_CONNECTION_UNAVAILABLE` with a fixed message.
  The refresh itself still has a pre-existing race (the identity-provider call is unlocked).
- **Spool files.** The response is requested BINARY so the client spools it to temp file storage; the client
  aborts the exchange as soon as the body passes `bytechef.app.proxy.max-response-bytes` (the SDK's
  `Http.Configuration` `maxResponseBytes`, counted while spooling; `HttpResponseTooLargeException` in the cause chain
  becomes 502 `APP_PROXY_RESPONSE_TOO_LARGE`), the read-back keeps the same cap as a backstop, and the request body
  cap is checked up front (413 `APP_PROXY_REQUEST_TOO_LARGE`). Request spool `proxy-request-<uuid>`, response spool
  `proxy-response-<uuid>[.<ext>]` (the upstream's Content-Disposition name is never used). Unique names matter
  because some storage providers (AWS) delete temp files by name alone. Both spools are deleted in `finally`.
- **In-flight cap.** `HttpClientExecutor` wraps a BINARY body in a counting stream when the configuration carries
  `maxResponseBytes`; past the limit the stream closes the upstream (cancelling the exchange) and reports end of
  stream, the client deletes the partial spool (a delete failure is logged and never masks the size error) and throws
  `HttpResponseTooLargeException`. No spool survives an oversized response on any storage provider.
- **Errors.** An `IOException` or `HttpTimeoutException` anywhere in the cause chain is an upstream transport
  failure: 502 `APP_PROXY_UPSTREAM_UNAVAILABLE` with a fixed message (the original can carry upstream body text).
  Message-text matching is not used. A local spool
  read/store failure is `ProxyStorageException`, rethrown by the facade as 500 `APP_PROXY_STORAGE_FAILED` (123). Upstream
  status codes, including 4xx/5xx, come back as a 200 proxy response with `status` set.
- The invocation log records `"<METHOD> <path without query>"` only; never the query, headers or body.

## Error mapping

Controller-local `@ExceptionHandler`s in `AbstractAppApiController`, not an advice: `GlobalResponseEntityExceptionHandler`
is `HIGHEST_PRECEDENCE` and would answer `AccessDeniedException` with 500 and every `AbstractException` with 400, and
a standalone MockMvc test hides that. Spring consults the controller's own handlers first. Every new app-facing
controller must extend it. Body is `{"code", "message"}`. A component failure is an `ExecutionException` (not a
`ConfigurationException`), so the controller handles `AbstractException` too: any non-App `AbstractException` is 422
`COMPONENT_ERROR` with the message only, never the input parameters the global handler would echo.
`ActionDefinitionServiceImpl` wraps every perform failure, `ProviderException` included, in `ExecutionException`, so
`translate` walks the cause chain: a `ProviderException` anywhere in it answers 422 `PROVIDER_ERROR` with that
exception's message only. App errors are decided before that walk. A
bean-validation failure on a management body (`maxLength` on name and url) is 400 `INVALID_REQUEST`.

The keys of `AppErrorType` (pinned by `AppErrorTypeTest` and the `AppApiControllerIntTest` mapping table; the status
column is `AppErrorStatuses.toHttpStatus`, which is the source: any key it does not list is 400). The two
sign-in 401s and the 403 are described under **End-user sign-in**.

| Key | Name | Status |
|-----|------|--------|
| 100 | `APP_NAME_ALREADY_EXISTS` | 409 |
| 101 | `APP_NOT_FOUND` | 404 |
| 102 | `APP_DISABLED` | 403 |
| 103 | `APP_CONNECTION_NOT_FOUND` | 404 |
| 104 | `APP_OPERATION_NOT_ALLOWED` | 403 |
| 105 | `APP_CONNECTION_UNAVAILABLE` | 409 |
| 106 | `APP_PROXY_PATH_REJECTED` | 400 |
| 107 | `APP_PROXY_UNSUPPORTED` | 409 |
| 108 | `APP_EXECUTION_TIMEOUT` | 504 |
| 109 | `APP_BINDING_KEY_INVALID` | 400 |
| 110 | `APP_BINDING_KEY_ALREADY_EXISTS` | 409 |
| 111 | `APP_CONNECTION_NOT_BINDABLE` | 400 |
| 112 | `APP_PROXY_REQUEST_TOO_LARGE` | 413 |
| 113 | `APP_PROXY_RESPONSE_TOO_LARGE` | 502 |
| 114 | `APP_VISIBILITY_UNSUPPORTED` | 400 |
| 115 | `APP_PROXY_REQUEST_INVALID` | 400 |
| 116 | `APP_PROXY_UPSTREAM_UNAVAILABLE` | 502 |
| 117 | `APP_FIELD_TOO_LONG` | 400 |
| 118 | `APP_WORKFLOW_NOT_FOUND` | 404 |
| 119 | `APP_WORKFLOW_UNAVAILABLE` | 409 |
| 120 | `APP_WORKFLOW_INPUT_INVALID` | 400 |
| 121 | `APP_WORKFLOW_RUN_NOT_FOUND` | 404 |
| 122 | `APP_WORKFLOW_NOT_BINDABLE` | 400 |
| 123 | `APP_PROXY_STORAGE_FAILED` | 500 |
| 124 | `APP_API_COLLECTION_NOT_FOUND` | 404 |
| 125 | `APP_API_COLLECTION_NOT_BINDABLE` | 400 |
| 126 | `APP_API_COLLECTION_UNAVAILABLE` | 409 |
| 127 | `APP_API_ENDPOINT_NOT_FOUND` | 404 |
| 128 | `APP_EXECUTION_FAILED` | 500 |
| 129 | `APP_INSTANCE_NOT_FOUND` | 404 |
| 132 | `APP_OPERATION_DEVELOPMENT_ONLY` | 403 |
| 133 | `APP_INSTANCE_CONFIGURATION_INVALID` | 400 |
| 134 | `APP_INSTANCE_CONFIGURATION_TOO_LARGE` | 413 |
| 135 | `APP_ICON_INVALID` | 400 |
| 136 | `APP_USER_AUTH_UNAVAILABLE` | 409 |
| 137 | `APP_USER_REQUIRED` | 401 |
| 138 | `APP_USER_TOKEN_INVALID` | 401 |
| 139 | `APP_USER_FORBIDDEN` | 403 |
| 140 | `APP_VERSION_NOT_FOUND` | 404 |
| 141 | `APP_DEPLOYMENT_NOT_FOUND` | 404 |
| 144 | `APP_DEPLOYMENT_TERMINAL` | 409 |
| 145 | `APP_DEPLOYMENT_URL_INVALID` | 400 |
| 146 | `APP_LIST_LIMIT_INVALID` | 400 |
| 147 | `APP_DEPLOYMENT_PROVIDER_UNAVAILABLE` | 409 |
| 148 | `APP_DEPLOYMENT_IN_PROGRESS` | 409 |
| 149 | `APP_DEPLOYMENT_PROVIDER_FAILED` | 502 |
| 150 | `APP_DEPLOYMENT_SETTINGS_INVALID` | 400 |
| 151 | `APP_CATEGORY_INVALID` | 400 |
| 152 | `APP_INSTANCE_URL_INVALID` | 400 |
| 167 | `APP_CALL_INVALID` | 400 |
| 168 | `APP_CALL_LIMIT_EXCEEDED` | 429 |
| 169 | `APP_CALL_TOO_LARGE` | 413 |
| 170 | `SOURCE_NOT_ACCEPTED` | 409 |
| 171 | `SOURCE_FILE_NOT_FOUND` | 404 |
| 172 | `SOURCE_INVALID` | 400 |
| 173 | `SOURCE_TOO_LARGE` | 413 |
| 174 | `SOURCE_CHANGED` | 409 |
| 175 | `SOURCE_PUBLIC_LINK_NOT_ALLOWED` | 409 |
| 176 | `SOURCE_NOT_PUBLISHED` | 404 |
| 180 | `APP_DRAFT_NOT_ACCEPTED` | 409 |
| 181 | `APP_NEEDS_NOT_CONFIRMED` | 409 |
| 182 | `APP_SWITCHED_ON` | 409 |
| 183 | `APP_VERSION_IN_USE` | 409 |
| 184 | `APP_PROJECT_NOT_FOUND` | 404 |
| 185 | `APP_PROJECT_NOT_SUPPORTED` | 400 |
| 186 | `APP_NEEDS_INVALID` | 400 |
| 187 | `APP_COMMIT_INVALID` | 400 |
| 188 | `APP_FILE_INVALID` | 400 |
| 189 | `APP_PREVIEW_NOT_SUPPORTED` | 400 |
| 193 | `APP_DATA_TABLE_TIMEOUT` | 504 |
| 194 | `APP_DATA_TABLE_LINKED_ROW_NOT_FOUND` | 400 |
| 195 | `APP_DATA_TABLE_ROW_IN_USE` | 409 |
| 196 | `APP_DATA_TABLE_DELETE_NOT_ALLOWED` | 409 |
| 197 | `APP_NEEDS_CHANGED` | 409 |
| 198 | `APP_FILE_NOT_FOUND` | 404 |
| 199 | `APP_FILE_UPLOAD_NOT_FOUND` | 409 |
| 200 | `APP_FILE_TOO_LARGE` | 413 |
| 201 | `APP_FILE_EMPTY` | 400 |
| 202 | `APP_FILE_NAME_INVALID` | 400 |
| 203 | `APP_FILE_SPACE_EXCEEDED` | 507 |
| 204 | `APP_FILE_NOT_STORED` | 500 |
| 205 | `APP_FILE_NOT_READ` | 500 |
| 206 | `APP_FILE_NOT_RECEIVED` | 400 |
| 209 | `APP_AGENT_NOT_FOUND` | 404 |
| 210 | `APP_CONVERSATION_NOT_FOUND` | 404 |
| 211 | `APP_CHAT_ANSWER_RUNNING` | 409 |
| 212 | `APP_CHAT_MESSAGE_INVALID` | 400 |
| 213 | `APP_CHAT_DAILY_LIMIT_REACHED` | 429 |

Keys 130, 131, 142, 143 and 177 to 179 are not used and must not be given out again. Keys 153 to 166 and 190 to 192 are
listed in `AppErrorType`.

Outside the table: 401 for an unknown, malformed or disabled key (the filter, not a controller); 422 `COMPONENT_ERROR`
(a component's own error, message only) and `PROVIDER_ERROR` (a `ProviderException` itself or in the cause chain,
message only); 400 `INVALID_REQUEST` (bean validation) and 400 for an `IllegalArgumentException` such as a blank version
name. `APP_API_COLLECTION_NOT_FOUND` is mapped but not thrown today.

## Calls of apps run by ByteChef

`POST /api/automation/internal/bytechef-app-instances/{id}/calls` (`ByteChefAppCallApiController`) is how the screen of
an app with hosting target `BYTECHEF` reaches the server. It takes the ByteChef session and its CSRF token, never an app
key. `ByteChefAppCallAuthorizer` checks `APP_USE` as the signed-in user, then the hosting target, then `APP_MANAGE` for
a Development instance, then the rate limit; a missing scope, an unknown instance, one hosted elsewhere and a
Development instance without `APP_MANAGE` all answer the same 403. Development is for building only, so colleagues
with `APP_USE` alone can't open it by its address. Only then is the body read. The
facade call runs through `SecurityUtils.runAs` with an `AppPrincipal` in a new security context, because the session's
own context object is shared by its parallel requests.

- Methods: `runWorkflow`, `getRun`, `list`, `options`, `summarize`, `insert`, `update`, `delete`. The body is strict:
  an unknown, missing or wrongly typed field is 400 `APP_CALL_INVALID`.
- Reading stops at `bytechef.app.bytechef-hosting.max-request-bytes` counted bytes, whatever `Content-Length` says: 413
  `APP_CALL_TOO_LARGE`. A query takes at most 20 condition groups, 100 filters in all, 10 sorts and 500 values in one
  filter, else 400.
- A number that a `NUMBER` column (`DECIMAL(38,9)`) cannot hold, or number text over 1000 characters, is refused by
  `NumberColumnValues` of `platform-data-table-api` before it is expanded: 400 `APP_DATA_TABLE_REQUEST_INVALID`.
- `APP_DISABLED` is 409 here and 403 on `/api/app/v1`. Other statuses come from `AppErrorStatuses`.
- `AppTableCallResults` sends dates as ISO 8601 text, and a number that a JavaScript number cannot hold exactly, row
  ids included, as decimal text. That includes every whole number beyond 9007199254740991 in either direction, and a
  decimal number with more digits than a JavaScript number keeps. `rowId` accepts both forms. The calls of a standalone
  app get the same answers.
- The rate limit (`bytechef.app.bytechef-hosting.calls-per-minute`) counts per user and instance in a fixed one-minute
  window on each node, failed calls included; 429 carries `Retry-After`. The table calls of a standalone app are counted by
  the same `AppCallRateLimiter` (**Data tables of standalone apps**).
- A row holds `id` and the columns the table need names, no others, and a filter or a sort may name only those. The owner
  rule applies also when the need does not name the owner column.

### Chats of apps run by ByteChef

A person chats with an agent that the app needs (**Agent needs**). The routes stand beside `/calls`, take the same session
and CSRF token, and are checked by the same `ByteChefAppCallAuthorizer`. The two reads count as calls of the app (600 per
person and app in a minute), which leaves room for a page that asks every 2 seconds while an answer runs. Opening the live
text counts as one call, however long it stays open. A message and a stop do not count: messages have their own limits.

| Route under `/api/automation/internal/bytechef-app-instances/{id}` | Answer |
|---|---|
| `GET /agents/{agentKey}/chat` | the agent's label, whether it remembers, the person's latest conversation, the longest message, the limits of files |
| `POST /agents/{agentKey}/conversations/{conversationId}/messages` | body `{clientMessageId, text, fileIds?}`; 202 with the row of the answer |
| `GET /conversations/{conversationId}` | the conversation with its last 200 messages |
| `GET /conversations/{conversationId}/events` | the live text of the running answer (**Live text**) |
| `POST /conversations/{conversationId}/stop` | 204 |
| `GET /agents/{agentKey}/conversations` | the last 50 conversations `{id, title, lastMessageDate, isRunning}` |
| `DELETE /conversations/{conversationId}` | 204; does not count as a call |
| `POST /agents/{agentKey}/chat-files` | the bytes, as for `/uploads`; 201 and `{id, name, size, type}` (**Files of messages**) |
| `GET /chat-files/{fileId}`, `DELETE /chat-files/{fileId}` | the bytes as an attachment; 204, only before the file is sent |

**Flow of a message** (`AppConversationFacadeImpl.sendMessage`):

1. The client makes the ids of the conversation and of the message (UUIDs). A message that is already stored gives its
   answer back, before any limit, so a repeat never starts a second run.
2. The key is resolved through `AppReachResolver` and `AppAgentResolver`, as for every other need.
3. The limits: per minute in memory (`AppChatRateLimiter`), per day in `app_chat_usage`, running answers in the database.
4. One transaction stores the conversation (when it is new), the message and the answer in the state `RUNNING`.
   `running_message_id` of the conversation is the lock: a second message while an answer runs is 409.
5. `WebhookWorkflowExecutor.executeStreamed` starts the agent's workflow as the `AppPrincipal`. Its callback writes the job
   id on the answer before the job starts.

**Who writes the end.** Only the job. `AppChatJobStatusListener` hears every `JobStatusApplicationEvent`, hands it to
`appChatExecutor` and leaves when the job has no `STARTED_FROM_APP`. At most `event-concurrency-limit` jobs (8) are checked
at the same time on a server; an event that finds no free place is dropped, and the sweep does its work. `AppChatAnswerFinisher` writes the end from the real
state of the job. Never take the end from the bridge: `onComplete` can come twice, and nothing comes after `onSuspend`.
`AppChatAnswerSweepJob` runs every minute and finishes what the events missed: an answer without a job after 2 minutes, a
job that ended or is gone, and an answer over the time limit. An answer whose end cannot be read is tried again until it is
older than the time limit, then it ends `FAILED`. `finishAnswer` changes only a `RUNNING` row, so a second end
changes nothing. An answer that ends `STOPPED` or `FAILED` keeps the text that is stored: `finishAnswer` without a text does
not touch the column, so a text stored after the row was read is not lost.

| Job | Answer | `end_reason` |
|---|---|---|
| `COMPLETED` | `COMPLETED` with the live text and the agent's reply, joined by `AppChatTexts.join` | none, or `TOO_LONG` when the text was cut; the reason of a stop that came too late is removed |
| `COMPLETED`, but its output has no reply | `FAILED` | none |
| `STOPPED`, `CANCELLED` | `STOPPED` with the text so far | the stored one, else `PERSON`; `TOO_LONG` when the live text passed the limit |
| `PAYMENT_REQUIRED` | `FAILED` | `PAYMENT_REQUIRED` |
| `FAILED` | `FAILED` with the text so far | none; the error stays in the execution |

The job output holds only the last reply of the agent, not what it wrote before a tool. So the text of a completed answer
is the live text, followed by the part of the reply that the live text does not end with.

**Live text.** `AppChatStreamBridge` takes only pieces of text from the run; tool calls, approvals and questions are dropped.
`AppChatAnswerRegistry` keeps the text of each running answer in memory on the server that took the message and gives it to
the readers of the route `/events`:

| Event | Data | When |
|---|---|---|
| `snapshot` | `{message}` | first, once; `message` has the text so far |
| `text` | `{offset, text}` | new text; `offset` is its place in the whole text, in UTF-16 units as in a JavaScript string |
| `working` | `{}` | every 15 seconds while the answer runs |
| `done` | `{message}` | the answer ended `COMPLETED` or `STOPPED`; `message` has the final text, which replaces what was shown |
| `failed` | `{message}` | the answer ended `FAILED` |

- `done` and `failed` come from the stored row, after the job wrote the end, never from the bridge. When no answer runs, the
  route sends one `snapshot` of the last answer and closes.
- A run never waits for a reader. The bridge only adds to the text; each reader has its own task on `appChatExecutor`, which
  runs while there is something to send and reads from the one shared text by position. A slow reader gets larger pieces, a
  reader that is gone is removed at the next send, at the latest after 15 seconds.
- The text is stored every `save-interval` (2 seconds) when it changed, at the end of the stream, when the answer ends and
  when the server stops. Without a change the row gets a sign of life every 15 seconds.
- An address of a file can arrive in pieces, so `AppChatFileAddressFilter` holds text back from a possible start of an
  address until it is clear. It also holds back half of a surrogate pair.
- Before each `working` the access is checked again as the person who opened the stream. Without access the stream closes.
- A person can have 5 streams (`max-open-streams`) on a server over all apps; the next one is 429 with `Retry-After: 5`. A
  stream lives as long as an answer may take, plus a minute.
- Text over the length limit is cut, the readers get no more, and the job is stopped with `TOO_LONG`.

**On another server.** The live text exists only on the server that took the message. There, and after that server is gone,
`/events` reads the row every `save-interval`, so the text comes in larger pieces and the end up to 2 seconds later. When
the job ends on another server than the one with the live text, `AppChatJobStatusListener` waits up to one `save-interval`
until the last text is stored, without a thread or a place of `event-concurrency-limit`. The sweep leaves such an answer to
it for 10 seconds.

**What the page does when the stream breaks.** Do not rely on `EventSource` to connect again: it also does so after a
normal end.

1. On `done`, on `failed`, and on a `snapshot` whose state is not `RUNNING`, close the `EventSource`. The answer is final.
2. On an error, close it and read `GET /conversations/{conversationId}` once. When the last answer is not `RUNNING`, show it.
3. Else open `/events` again after 1, 2, 4, 8, then every 15 seconds. The new `snapshot` replaces the shown text.
4. When `/events` cannot be opened (429, or a proxy that lets no stream through), read the conversation every 5 seconds
   until the answer has ended. `EventSource` does not show the status, so this is the way after two failed tries.
5. A `text` whose `offset` is not the length of the shown text means a gap: open the stream again.

The addresses of files (`/file-entries/...`) are replaced by `[file]` before a text is stored, because such an address
opens the file for everybody who has it.

**In the browser** the viewer page draws the chat (`viewer/chat`), never the frame. `<Chat>` of `@bytechef/app` draws nothing;
it only sends the agent's key, the side, the width and the suggestions to the viewer, and `useChatAnswered` hears that an
answer ended, without its text. `openChat({draft})` travels in the same request as a counter (`opening`), so it cannot
arrive before the chat. The app never gets a message and cannot press anything: `useEarlyInputGuard` ignores
clicks and Enter in the chat for 500 ms after each change that the app can cause, so every button there is a
`ChatButton`. `chatClient.ts` sends and reads, `useAppChat.ts` follows the live text and falls back to reading every 5
seconds after three gaps, `useChatFiles.ts` uploads chosen files one after the other, and `ChatText.tsx` shows pictures as links and HTML as text.

**Moving the chat.** The iframe must never move in the page, because a moved iframe loads again. The chat is a portal into
one `div` (`chatHost.ts`) that `ChatSlot` puts before or after the frame, and the host keeps the focus and the scroll
position. `useShownView` keeps what the person chose for a panel and for the whole page apart.

**Pauses.** Nobody can answer an approval or a question in this chat yet, so `AppChatPauseHandler` stops the answer with
`APPROVAL` or `QUESTION`. A wait for a called agent or workflow and a timer go on. When a called job waits for a person,
the handler walks up to the answer, at most 20 jobs, through `AgentSubflowLink` or the parent task execution.
`AppChatJobStopper` stops with `cancelApproval`, then `cancelSuspendedJob`, then `stopJob`, so the approval is closed too.
Whether a stopped job closed its approval is `JobSuspends.isStoppedWhileWaiting`; `hasOpenApproval` stays true.

**Limits** (`bytechef.app.chat.*`): 10 messages per person and app in a minute (each node counts for itself), 200 per
person, app and day, 2000 per app and day, 3 running answers per person over all apps, 8000 characters in a message, 200000 in an
answer, 5 files in a message (`max-files-per-message`), 4 MB for a picture, 128 KB for the text files of a message together, 10 minutes for an answer, 5 open streams per person on a server, 90 days without a message until a conversation is deleted. A body has at most 64 KB, except a file.

**Tables.** `app_conversation` belongs to one person, one instance, one agent key and one agent workflow: a key that is
bound to another agent starts a new conversation. `app_conversation_message` holds both sides; `client_message_id` stands
on the row of the answer. `app_chat_usage` counts messages per day.

**Files of messages.** A person uploads a file first (`AppChatFileFacadeImpl`) and sends its id with the message.
`AppChatFileTypes` decides the type from the bytes, never from the name alone: JPEG, PNG, and UTF-8 text with the ending
`.txt`, `.md` or `.csv`. The viewer redraws pictures (`prepareFile`), so WebP never reaches the server.

- `app_conversation_file` holds a file: without `message_id` it is unsent, at most 10 per person and app; the next upload deletes the oldest. `sendFiles` claims
  the files in the transaction of the message, so a file belongs to one message only. An unsent file is deleted
  after a day by `AppChatAnswerSweepJob`: the row first, then the bytes, in one transaction that rolls back when the storage
  fails.
- The bytes are in `app_chat_files` of the app file storage. For the run, `AppChatFileStore.copyForRun` puts a copy into the
  temporary file storage, whose address the agent gets as an attachment, and keeps it in `run_file`. The finisher deletes
  the copies after the end is written; the sweep deletes what is left. A copy stays while the run waits for a called
  workflow. The original never gets an address that opens without the session.
- A list of messages reads only id, name, size and type (`AppConversationFileInfo`), in one query.
- A `STANDALONE` app uses the same facade through `/api/app/v1/agents/{agentKey}/files`; `requireAgent` checks there that the agent
  belongs to the app. The state of added files (`shared/chat/addedFiles.ts`) and the check of a file (`shared/chatFiles.ts`) are
  copied into the SDK.
- `max-total-file-size-bytes` (1 GB) limits all chat files of a workspace in one environment.

**Memory.** The agent gets a random `memory_id` as its conversation id, never the public id. For the built-in Chat Memory
(any version) with the conversation id that the agent builder sets, `memory_key` keeps the key that the component uses
(`ChatMemoryConversationKeys`), so that the memory can be deleted later. A memory of another kind, or one with its own
conversation id, works in the chat but has no key.

**Deletion.** When the person or the instance is deleted, the foreign key empties the conversation, and the sweep stops
its answer and removes it. When a person deletes a conversation, `disown` empties `user_id` in the same way and its
running answer is stopped at once, or by the sweep when its job was not linked yet; `startAnswer` refuses a conversation
without a person. `AppConversationRetentionJob` removes old ones every night. `AppConversationRemover` deletes the
memory first. When that fails, the messages go at once and the row stays (`deletion_start_date`) for the next night;
after 7 days it goes too, with a warning in the log. Not deleted: the executions of the agent, and what tools stored
elsewhere.

### Files of apps run by ByteChef

`ByteChefAppFileApiController` has the two routes for `FILE` columns, both under
`/api/automation/internal/bytechef-app-instances/{id}`. The session, the CSRF token, the checks of who calls and the form
of errors are those of `/calls` (`AbstractByteChefAppApiController`), but neither route counts as a call
(`authorizeWithoutCounting`). Uploads and reads have limits of their own. The icon of the app has a third route,
`GET /icon`, in `ByteChefAppCallApiController` (**The icon**).

| Route | Body | Answer |
|---|---|---|
| `POST /uploads?key=&column=` | The bytes, as `application/octet-stream`; the name in `X-ByteChef-File-Name`, percent-encoded UTF-8 | 201 and `{uploadId, name, size, type, isPicture}` |
| `POST /files` | `{key, rowId, column, purpose}`, `purpose` is `SAVE` or `SHOW` | The bytes, always as an attachment |

- `/uploads` declares no `consumes`: it checks the type itself, so that a wrong type gets the error form of the apps, and
  only after the check of who calls. Any other type, or none, is 415. `AppFileUploadRequests.readParameters` checks the type
  before it reads a parameter, so a form body never gives one.
- `/files` declares `consumes`, as `/calls` does. So another type gets the 415 of the server, not the error form of the apps.
- `AppFileNameHeader`, `AppFileUploadRequests` and `AppFileReads` (`automation-app-api`) hold what every route for files of
  apps needs. `DataTableFileResponses` (`platform-data-table-api`) sends the headers and the bytes, also for the page of the
  data table.

**What a real server does with a body it refuses** (`AppFileIntTest`, raw sockets, 9 MB):

- 403, 409, 413, 429 and 507 are sent before the body is read, and each arrived at a client that was still sending. Tomcat
  reads at most 2 MB of what is left (`server.tomcat.max-swallow-size`), answers with `Connection: close` and closes the
  connection, so the client can't send the rest. The test runs over the loopback interface only; a browser, or a proxy in
  between, can still report a broken connection instead of the answer.
- A sender that falls silent ends after `server.tomcat.connection-timeout` (60 seconds by default). Its place is free again
  and nothing is stored. Tomcat answers this one itself: 408 with its own body, without an `errorCode`.
- A reader that stops loses its connection after the same time, and its place is free again.

**The way of the bytes.** The app only describes a field, a picture or a button. No byte ever reaches the worker. All paths
below are in `client/src/app-runtime`.

| Part | Work |
|---|---|
| `worker/FileInput.tsx`, `Picture.tsx`, `FileButton.tsx` | The three blocks. Each sends one JSON description |
| `worker/AppIcon.tsx` | The icon of the app. Sends only its size, and nothing when the app has no icon (**The icon**) |
| `worker/files.ts`, `writeRow` in `worker/hooks.ts` | Knows every `FileInput` on the page and holds the save |
| `frame/files/readDescription.ts` | Checks the descriptions, at most 5,000 characters each |
| `frame/files/createFileField.ts` | The real `input type=file`, its text and its validity |
| `frame/files/createPicture.ts`, `pictureDecoder.ts`, `pictureMemory.ts` | Asks for the pictures near the view, decodes and draws them, bounds the memory |
| `frame/files/createIcon.ts` | Asks for the icon once and shares one decoded picture among all `AppIcon`s |
| `frame/files/createSavedFiles.ts`, `fileRequests.ts` | The click on a `FileButton`; the number of each request |
| `frame/files/createPlaces.ts`, `frame/budgets.ts` | 50 file fields and 500 pictures, icons included, at once |
| `viewer/fileTransfers.ts` | Takes the requests of the frame and gives each one answer |
| `shared/readPictureFile.ts`, `pictureHeader.ts`, `preparePicture.ts`, `prepareFile.ts` | Reads the format, refuses or redraws a picture. `AppIconField` uses the first three too |
| `shared/fileChecks.ts`, `fileMessages.ts`, `fileNames.ts`, `pictureSize.ts`, `timeLimit.ts` | Sizes and their texts, the texts of a field that holds a save, cleaned names, the size of a redrawn picture, time limits |
| `viewer/uploadSender.ts`, `fileReader.ts`, `fileErrors.ts` | `/uploads` and `/files`, with the session of the person |
| `viewer/SaveBar.tsx`, `downloadFile.ts` | The bar for a stored file, its name and its bytes |

- **The App SDK has a copy** of these nine files of `shared` (**SDK**). After a change, run `npm run generate:pictures` in
  `sdks/frontend/automation/app/library`; `shared/tests/sdkCopies.test.ts` fails until then.
- **Choosing.** Only a `change` that the browser marks as trusted counts. The frame takes the `File`, empties the field at
  once and passes the `File` to the viewer. For 500 ms after the app moved the focus to the field, a click or key opens
  nothing. The frame cancels every drag, drop and paste of files (`frame/events.ts`). An app still can't make an
  `input type=file` itself.
- **Redrawing** is what removes the place, so the original of a JPEG, PNG or WebP is never sent. That holds for every
  field, not only with `pictures`. GIF, TIFF, HEIC, AVIF and CR3 are refused in every field, and so is a JPEG, PNG or WebP
  whose header can't be read, because its place would be sent. A field with `pictures` takes nothing but the three. All
  other files are sent as they are, with their place, so also a BMP and a HEIC of a brand that `HEIC_BRANDS` doesn't list.
- **The rules of `pictureHeader.ts` are those of `PictureHeaders`** (`platform-data-table-service`), which sets `isPicture`.
  Change both together.
- **The size is checked before sending,** after the redrawing, because a refusal in the middle of an upload can look like a
  broken connection. The limit is `maxFileSizeBytes` (**Links and downloads**).
- **`uploadSender.ts` sends `new Blob([file])`:** Chrome refuses the `File` of the frame itself with `ERR_ACCESS_DENIED`. The
  headless shell of Chromium hides this, so test uploads with `channel: 'chromium'`.
- **A stored file is offered, never opened.** The blob is always `application/octet-stream`, `toStoredFileName` cleans the
  name, and only a click in the bar saves it.

**Messages** (`frame/frameProtocol.ts`). Each has a `requestId`, from one counter that only rises. A request gets one final
answer, and none after `cancelFile`.

| To the viewer | Final answer | Before it |
|---|---|---|
| `chooseFile {tableKey, column, file, pictures}` | `fileUploaded {upload}` or `fileFailed` | `fileProgress {percent, state}` |
| `loadPicture {tableKey, column, rowId}` | `pictureLoaded {bytes, type, width, height}` or `fileFailed` | |
| `loadIcon`, without other fields | as for `loadPicture` | |
| `saveFile {tableKey, column, rowId}` | `fileReady` or `fileFailed` | |
| `cancelFile` | | |

- `fileFailed {message, canRetry}` holds the text for the person. `fileReady` only frees the button: it also comes when the
  person cancels, or when another file takes the bar.
- The server answers `SHOW` with 200 also for a stored file that is no picture but has the name of one. The viewer reads the
  first bytes (`hasPictureSignature` in `fileReader.ts`) and stops there, so the frame never gets such a file.
- The viewer writes `purpose` itself, `SHOW` for a picture and `SAVE` for a file. The frame can't choose it.
- The worker gets none of these. The frame tells it the state in an event `file` (`FileEventDetailType`), without bytes.

**Queues**

| | At once | Waiting | Ends after |
|---|---|---|---|
| Uploads, with the preparation | 1 | 10; one more fails and can be tried again | 60 seconds of preparation, then 130 seconds of sending |
| Pictures | 3, at most 8 starts a second | 500 with the running ones | 2 minutes |
| Files to save | 1; a new one cancels the one before | 10 | 150 seconds |

- An upload that gets 429 is sent again at most 3 times (`repeatWhileBusy` in `callSender.ts`). After a failure that can be
  repeated the person has **Try again**, at most 5 times for one file. A 408 and a broken connection count as
  `APP_FILE_NOT_RECEIVED`. A 413 without an `errorCode` comes from a proxy, and the text sends the person to whoever runs
  the server.
- When **Try again** arrives after the frame let the file go, the frame answers `canceled`, or the final failure once more.
  Otherwise the worker would hold every save.
- After 429, 408 or no answer all pictures pause, for 2 seconds and then twice as long up to 60. After a 5xx only that
  picture does. Any other 4xx is final until the picture leaves the view: it is asked for once more when it comes back.
  When the browser is online again, all go on at once.
- The icon takes one place in this queue. When it gets no answer, only the icon pauses; after 429 or 408 all pictures do.
- In the frame, a picture that failed and can be repeated is asked for again while it is near the view, one a minute.
- Drawings share 64 MB. Those out of view go first. Without enough room a picture is drawn at half or a quarter of its size,
  and after that it waits with its `alt`.

**The held save.** Many apps save from a plain button, which no form checks. So `insert` and `update` of `useTable` reject
before a call is made (`checkFileFields`):

- While a file of the table is on its way: every `insert` and `update` of that table.
- After a failed upload: every `insert`, and an `update` that names the column.
- Never `remove`, another table or a workflow. A disabled or hidden field counts too. Success, **Cancel**, **Remove** or
  taking the field off the page ends it.

A form is refused in the frame as well, and the field is focused and scrolled into view (`frame/events.ts`). Both use the
texts of `shared/fileMessages.ts`. A disabled field gives the focus to its group, which is described by the same text. When
neither can take it, because the field is hidden, the preview tells the developer once.

**The same upload twice.** The server takes an upload once, but a form that stays open still holds it after the save. So
`worker/savedUploads.ts` remembers the last upload each cell got, for 1,000 cells. A later `update` of that cell with the same
upload sends the stored file from the answer of the save, or leaves the column out when the app can't read it. With nothing
left it still sends an `update` without values: the server checks the row and answers with it, as always. While a save with an
upload is under way, later updates of the same row wait for its end, at most a minute, so that they know the stored file.

**Canceling.** The frame numbers the choices of a field and names the number in the event `file`. `canceled` in the
description is the number of the choice that ended, so a late **Cancel** never ends a newer one.

**Another row in the same field.** When `value` becomes another file from outside, an upload of the field ends as with
**Cancel** (`isSameFile` in `worker/files.ts`). A value that the field gave through `onChange`, a new object for the same file
and the stored file in place of its upload don't end it. The status of the field then says that the upload was stopped,
until the next choice, **Remove** or the next change of `value`; it holds no save. From `null` to `null` nothing can be
seen, so the guide keeps `key={row.id}`.

**To add a file block:** write the component in `worker/`, export it from `worker/appModule.ts`, and let it send one JSON
text in an attribute of its own. Add the element to `frame/allowlist.ts` and its description to `worker/protocol.ts` and
`readDescription.ts`. Make the element in `frame/renderer.ts` from a new file in `frame/files`, and give it places in
`budgets.ts` if there can be many. A new message goes into `frameProtocol.ts` and `fileTransfers.ts`, with a limit for its
queue and one final answer. Never send bytes or the `File` to the worker. The script of the frame must stay ASCII. Then
describe the block in `GUIDE.md`; `tests/guide.test.ts` limits the length of that part.

jsdom can't choose a file, decode or draw. `byteChefAppFiles.spec.ts` checks the window, a real upload, turned photos, the
memory and the saved bytes in three browsers. Files in it must be paths on disk: a file given as a buffer makes a `change`
that isn't trusted.

### Summaries

`{method: 'summarize', key, query}` counts and adds up rows in the database. The answer is `{groups: [{keys, values}],
isTruncated, timeZone}`. It goes through `AppTableExecutionFacade.summarize` to `DataTableRowService.summarizeRows`,
where `DataTableSummaryQuery` builds the SQL. In the app it is `useSummary`.

- **Rights.** `SUMMARIZE` needs the operation `READ` of the table need. It is no operation of its own: `SUMMARIZE` is
  only its name in the Activity tab. The own-rows rule and the filters are those of `list`. A group or a measure names
  only columns of the need, not `id`.
- **Limits of the query.** At most 2 group columns, 1 to 5 measures and 7 sorts. `limit` is 1 to 500, 100 by default.
  The name of a measure has 1 to 100 characters. Filters have the limits of `list`.
- **Measures.** `COUNT` counts rows, `SUM` and `AVERAGE` take numbers, `MINIMUM` and `MAXIMUM` numbers and dates. Over
  nothing `COUNT` and `SUM` are 0, the others `null`. An average is rounded to 9 digits after the point and then to 15
  significant digits, so it reaches the app as a number, unless it is a whole number beyond 9007199254740991, which
  arrives as text. A sum is exact and can arrive as text.
- **Groups.** A link column is grouped by the linked row, never by its label (**Linked data tables**). An empty text and
  no value are one group, `null`. A date without a unit is
  grouped by day, weeks start on Monday, and a key is the first day of the period. Periods without rows are missing.
- **Order.** The sorts come first, then the group columns, without a value last. The order of text groups is the one of
  the database, so it can differ between servers. When the first group column is a date and there is no sort, the newest
  periods are kept and returned in ascending order.
- **`isTruncated`** says that groups are missing. With two group columns, a value of the first one that the limit cuts
  in half is left out, unless it is the only one or the first sort names something else.
- **Places.** `AppTableSummaryPlaces` lets 4 summaries run at once per app instance and 10 per server. A call waits up
  to 5 seconds for both together, without a database connection. Then it gets 429 with `Retry-After: 2`. That leaves an
  INFO line in the log but no entry in the Activity tab, like a call over the rate limit.
- **Time limit.** `bytechef.app.data-table.summary-timeout`, 10 seconds by default, stops the query: 504
  `APP_DATA_TABLE_TIMEOUT`. A value of zero or less is a wrong server setting: every summary fails with a logged 500.
- **In the browser** (`client/src/app-runtime`) the viewer sends the summaries of an app one after the other
  (`callQueue.ts`). It repeats a 429 as long as the next wait ends within 60 seconds of the first try
  (`callSender.ts`). The per-minute rate limit counts summaries too. It answers with the seconds left in its minute, and
  the viewer waits and repeats the summary when that fits into the 60 seconds.
- **`useSummary`** has one call open at a time. A new selection or reload meanwhile is only remembered, and the newest
  one is sent after the answer. A write to the same table starts the summaries again but does not wait for them, unlike
  `useTable`. Both hooks set `error` and send nothing when the name of the table is missing.
- **After a changed filter, grouping or sort** `useSummary` keeps the old groups, sets `isLoading` and drops the old
  error until the answer for the new options. Another `limit`, `reload()` and a write leave `isLoading` false.
  `useTable` never sets `isLoading` again for the same table: an app that replaces the page while loading would take the
  focus from a search field on every key.

**The time zone.** A date and time column holds UTC and is grouped in the zone the browser names. A plain date is
grouped as it is. The answer always names the zone it used.

- The name must be one of `ZoneId.getAvailableZoneIds()`. A missing or unknown one, such as `UTC+5`, gives the totals in
  UTC and no error, because a refusal would count as a failed call of an app that works.
- PostgreSQL reads some names in another way than Java, so `PostgreSqlTimeZones` translates them. A zone with a fixed
  offset, such as `Etc/GMT-2`, is sent as an offset with the sign turned, because PostgreSQL reads `+02:00` as west of
  Greenwich. Older or ambiguous names (`CET`, `EST5EDT`, `Asia/Calcutta`) are sent under their current name from a
  constant map. The six `SystemV/*` names with summer time are refused.
- A refused zone, or one the database does not know, falls back to UTC, by asking once more. This happens for example
  with `Europe/Kyiv` on a server whose time zone data is older than 2022b.
- **The server logs each fallback:** an unknown name at info level, because the app chooses it, cut to 100 characters and
  without control characters; a zone the database doesn't know at warn level, because the server can be repaired.
- **A chart says it.** The worker compares the zone of the answer with the one it sent (`RememberedSummaryI.hasUtcDays`).
  A chart with a period or a day on its axis or as its colors then shows "Days are in UTC, not in your time zone". The
  worker doesn't know the type of a column, so the note also appears for a plain date, where nothing moved.
- **H2 has its own date expression.** On PostgreSQL the local time is `("c" AT TIME ZONE 'UTC') AT TIME ZONE ?`. H2
  refuses that form, and it turns a value with a zone into a date in the zone of the JVM, so 1 December can become 30
  November. There the value becomes text with `+00`, is moved to the zone, and loses its offset before it is cut to the
  period. H2 also starts `week` on Sunday, so the unit is `iso_week`.
- The keys are made in a subquery, because PostgreSQL takes the same expression with a parameter in `SELECT` and in
  `GROUP BY` for two expressions.
- `DataTableRowSummaryCases` holds the expected answers for both databases, tested in a JVM whose zone is not UTC. A new
  statement or unit needs a case there.

`byteChefAppSummaries.spec.ts` shows the whole path in three browsers in the zone Pacific/Auckland.

### Linked data tables

A `LINK` column holds the id of a row in another data table. An app may read and write it when its table need lists the
column in `columns` and in `links`:

```json
{
  "tableName": "requests",
  "columns": {"item": "STRING", "customer": "LINK"},
  "operations": ["READ", "CREATE"],
  "writableColumns": ["item", "customer"],
  "links": {
    "customer": {
      "tableName": "customers",
      "columns": {"name": "STRING", "city": "STRING"},
      "labelColumn": "name"
    }
  }
}
```

- **The need.** `labelColumn` is a text column of the linked table. A link inside a linked table can't be listed. A link
  column that the need leaves out is not shown, and the table can still be used. A need without links keeps its hash.
- **Reading.** In a row the column is `null` or `{id, label, values}`. `values` holds only the listed columns, and
  `label` is the id when the label column is empty or missing. A listed column of the linked table that was removed or
  has another type is left out of `values`. The external id is never sent.
- **Writing.** The app sends the id or an object with an `id`, or `null`. The server checks that the row exists.
- **Filters.** Only equal, not equal, empty and not empty, and only with ids. Rows can't be sorted by a link.
- **`options {key, column, search, limit, offset}`** returns the rows a person can choose from as `{options,
  isTruncated}`: at most 50 for one call, an `offset` of at most 10,000, a search of at most 200 characters in the label
  column. It needs a link the app may write and `CREATE` or `UPDATE`, else 403 `APP_OPERATION_NOT_ALLOWED`. A column that
  is no link gets 400 `APP_DATA_TABLE_REQUEST_INVALID`. Each of its up to three queries stops after
  `bytechef.app.data-table.summary-timeout`: 504 `APP_DATA_TABLE_TIMEOUT`. In the app it is `LinkSelect`, which always
  starts at offset 0.
- **Without its label column a table can't be searched.** `options` with a search text then answers 409
  `APP_DATA_TABLE_UNAVAILABLE`, "This list cannot be searched.", and logs one warning with the app instance, the
  table key and the column, never the search text. `LinkSelect` shows the sentence and keeps the entries it has. Without
  a search text the entries come as before, with their ids as labels.
- **Summaries** group by the linked row, so two customers with one name are two groups. The answer carries the label and
  the id: `customer` and `customerId` in `useSummary`.

**A writable link opens every row.** To choose a customer, a person has to find it. So everybody who can use the app can
search and read the listed columns of **all** rows of the linked table, also of rows that no request uses. The own-rows
rule of the main table doesn't limit this. Every screen on which a person confirms says so. For the same reason a need
is refused when it links to a table that another need of the app opens with an owner column. The ids are compared, so
another name doesn't help.

**The confirmed table is stored by id.** `app_data_table.linked_data_table_ids` holds the table each link pointed to when
a person confirmed the need, for example `{"customer": 1051}`. A row without a value has no links.
`AppLinkedTables.resolve` compares the id with the table the column points to now:

| Stored id | Without a person (deploy, preview, promotion) | A person chooses the table and confirms |
|---|---|---|
| None | The name must be the one in the need | The same |
| The table the column points to | Accepted, also after the table was renamed, while the link asks for no more than what was confirmed | The same |
| Another table | Refused | The name must be the one in the need |

In every case the linked table must be in the app's workspace and environment and have the listed columns with their
types, and the label must be a text column. Otherwise it is `APP_DATA_TABLE_BINDING_INVALID`. A promotion never copies
ids to the other environment.

**A moved link** points to another table than the stored id, or the column is no longer a link. Every call to that table
need answers 409 `APP_DATA_TABLE_UNAVAILABLE`, and nothing of the new table shows. The need counts as missing, and
`linkColumn` of `appMissingNeeds` names the first such column. Switching the app on is refused with
`APP_NEEDS_NOT_CONFIRMED` until a person confirms again. So are a new version and a promotion, but only while the app is
switched on in that deployment. Confirming works when the new table has the name in the need, for example after it was
deleted and created again. For a table with another name the need has to be changed first.

A move doesn't switch the app off. `AppInstance.movedLinks` names every moved column of the tables the live version uses,
and `AppConfirmedNeed.movedLinkColumns` those of one confirmed need. The row of the app in the deployment and its panel
show them and who can confirm again, and the **Preview** tab shows them. `AppMovedLinks` reads the links of all instances in a list
together. An app whose links didn't move costs no query of its own.

**Deleting.** A link has a rule for the deletion of the row it points to: `BLOCK` or `CLEAR`. An app deletes rows only
when every link to its table has `BLOCK`, because `CLEAR` would change rows of a table that the app may not touch. The
rule is checked when a person confirms a need with `DELETE`, and before and after each delete in its transaction. Links
in tables the app doesn't know count too. New link columns of a plan in AI Hub always get `BLOCK`.

**What the app is told.** The texts are fixed and name no table, column or id of other data. The last one stands for the
errors of the data table that have no text of their own. A value that can't be stored, the storage limit, an unknown
column and a wrong comparison of a link have one. For the first, second and last row of this list the real reason is in
the server log. The third is refused before anything is deleted, without a log line.

| Error | Text |
|---|---|
| `APP_DATA_TABLE_LINKED_ROW_NOT_FOUND` | The chosen entry no longer exists. |
| `APP_DATA_TABLE_ROW_IN_USE` | This row is still used by other data and cannot be deleted. |
| `APP_DATA_TABLE_DELETE_NOT_ALLOWED` | Rows of this table cannot be deleted here, because other data would change. |
| `APP_DATA_TABLE_REQUEST_INVALID` | The request could not be carried out. |

`byteChefAppLinks.spec.ts` shows the whole path in three browsers. The attacks are in `byteChefAppHostileApp.spec.ts`,
which compares whole answers: a new field in an answer fails there.

### File columns

A `FILE` column of a data table holds files that people upload. The code is in `platform-data-table`, not in the Apps
modules; what stores, marks and removes files is in the packages `com.bytechef.platform.data.table.file.*`.

**What works now.** People, the public API, the CLI and the tools of the assistant, `createAppDataTable` included, can
create the column, with a new table or later. Only apps add files: `AppTableExecutionFacadeImpl` calls
`DataTableFileFacade.uploadFile` for the upload routes of both kinds of apps.

| Who | Can | Can't yet |
|---|---|---|
| A person on the data table page | See name and size, save the file, clear the cell, see the space used | Add a file |
| A workflow | Read `{id, name, size, type, isPicture}`, clear the cell of a row it updates, read the content with **Get File** | Add a file |
| The public API, the tools of the assistant | Read `{id, name, size, type, isPicture}`, clear the cell of a row they update or upsert | Add a file, read its content |
| A standalone app | Upload, save in a row, read and clear files. From its server with `uploadFile` and `getFile` of the SDK (`tables.own`, `tables.all`) or over the API with its key; from the browser through the file routes of the SDK, with ready components in the template (**SDK**, **Template**) | |
| An app run by ByteChef | Upload, save in a row, show, offer and clear files with `FileInput`, `Picture` and `FileButton`, when its need lists the column (**Files of apps run by ByteChef**). It gets the column from a plan of the assistant or from a person in the needs | |

- **Creating and clearing need `DATA_TABLE_EDIT`** (a new table `DATA_TABLE_CREATE`), reading and saving `DATA_TABLE_VIEW`.
- **Clearing is `null` in the API, GraphQL and the tools,** in an update and in an upsert, also in a batch. In
  the action **Update Record** only `true` in the field "Remove the file from ..." clears it, because the editor stores
  `null` for a field that looks empty.
- **Apps take their column types from `AppColumnTypes.TYPES`** (`automation-app-api`), needs and plans of the assistant alike.
  It holds every type. Use it, not `ColumnType.values()`, wherever an app names a type. Data table code uses
  `ColumnType.values()`.
- **What a need can't do with a `FILE` column:** use it as the owner column, set it on the server, or list it for a linked
  table (`AppDataTableBindingRules`, in the client `appNeeds.ts`).
- **The needs editor offers `FILE` columns to both kinds of apps.** Choosing a table takes them all to read, and a person
  ticks those the app may write (`chooseDataTable` in `appLinkNeeds.ts`). A column that the table got later is added on its
  own under **Columns the app does not have** (`getMissingColumns`), to read only until its writing is ticked. This holds
  for every type but links, which have their own checkbox. Choosing the table again gives the app all columns, also ones
  that a person left out on purpose, except link columns they left out (`chooseDataTable` keeps to `need.links`).
- **Who can open and add files** is said wherever a person fills or confirms the need, for both kinds of apps
  (`appTableVisitorTexts.ts`, in the CLI `AppTableWarnings`), on the card of a plan (**`FILE` in plans**), and in the text of
  a promotion (`AppTableVisitors`). The note about files that only the person of a row can open speaks for one need: another
  key on the same table without an owner column opens the same files. The CLI leaves this note out.

**Get File** (`DataTableGetFileAction`) gives a workflow a copy of the file of a row:

- **Whoever may edit workflows of the workspace may read.** The table is looked up in the workspace of the workflow, the
  row in the environment of the run, without a check of the owner of the row.
  - **Table** and **File Column** take expressions, so a workflow that an app starts must not take table, column or row id
    from its input unchecked: it would open files of every table of the workspace.
  - For an app run by ByteChef the server sets `__caller` (`id`, `login`, `name`) in the input and drops what the app sent under that
    name. Read the row first (**Get Record**) and go on when `long(dataTable_1.requester) == trigger_1.__caller.id`: without `long`
    a text owner column never equals the id. For an app on its own host nothing is set, so its server checks.
  - Who edits workflows in one project reads the files of all tables of the workspace, also those behind an app they can't use.
  - An Embedded run has no resolver for its workspace and fails, as the other actions do.
- **It reads the file of now,** when the step runs. A file replaced while the run waits gives the new one, a removed one
  fails the step.
- **The only size limit is `max-size-bytes`.** The file is in memory while the step runs, and `DataTableFileReadLimiter` isn't
  used, because it counts people. On a distributed deployment the file is one gRPC answer: at most 64 MB
  (`bytechef.remote.grpc.max-inbound-message-size`), within 10 seconds (`bytechef.remote.grpc.deadline`).
  `RemoteDataTableFileFacadeClient` turns `RESOURCE_EXHAUSTED` and `DEADLINE_EXCEEDED` into a `DataTableException` with a
  text for the person and no cause, because a run shows the text of the deepest cause. Other statuses stay as they are.
- **The copy is an ordinary workflow file.** It outlives the row, and whoever has its `url` can open it at
  `/file-entries/{id}/content` without signing in. The storage address of the row's file never leaves the platform.
- **Agents get it as a tool** with risk level `LOW`. The model sees the `url` of the copy, and with `JDBC` as file storage that is
  the whole file as text.

**The address of a file** names the row and the column, never the id of the file:
`GET /api/automation/internal/data-tables/{id}/rows/{rowId}/files/{columnName}/content?environmentId=`
(`DataTableFileApiController`, module `automation-data-table-rest`).

- It ends in `/content` because the MCP endpoints take every address under `/api/automation` that ends in `/mcp`, so a
  column named `mcp` would answer 401.
- A missing row, an empty cell, another environment and a column that holds no files get the same 404, "The file does not
  exist". A storage that fails gives 500 `FILE_NOT_READ`.
- The answer is always an attachment, with `nosniff`, a sandbox policy and `no-store`, because the type of the file is the
  stored one and can be `text/html`.
- `WorkspaceDataTableFacade.getFileContent` checks the rights and records `DATA_TABLE_FILE_DOWNLOADED`. It runs without a
  transaction, so a slow storage holds no database connection.

**Limits.** The whole file is in memory during an upload and a read, so places bound the memory. Over a limit it is 429 with
`Retry-After`.

| | At once | Per minute | Waits for a place |
|---|---|---|---|
| Uploads (`AppFileUploadLimiter`) | 2 per person and app instance, 10 per node | 60 per person and app instance | No |
| Reads (`DataTableFileReadLimiterImpl`), also for the address above | 4 per person, 10 per node. All visitors of an app instance are one person | 600 per person and app instance | Up to 5 seconds |

- A body must arrive, and an answer must be taken, within 2 minutes.
- A person has at most 10 waiting uploads per app instance. The next one removes the oldest.
- `bytechef.data-table.file.max-size-bytes` is the limit of one file; `0` refuses every upload.
  `max-total-size-bytes` is the limit per workspace and environment; there `0` means unlimited.

**`FILE` in plans.** For a plan `FILE` is a type like the others: in `newColumns` of a new table, in `columns` of an existing
one, and in `writableColumns` when people may add files. A plan never adds a column to an existing table, whatever its type;
the assistant calls `addDataTableColumn` first. Confirming the plan confirms the need.

- **The review names the file columns.** The plan of an existing table holds only names of columns, so the card can't know
  their types. `ByteChefAppPlanReviewDTO.fileColumnNames` maps the key of a table to its planned file columns, in the
  spelling of the data table. A table with a problem and one without file columns have no entry. The card uses it only
  while the review is current, as it does `links`, and adds the `FILE` columns of `newColumns` itself
  (`byteChefAppPlanDescription.ts`).
- **The card** writes `photo (File)` and shows the texts of the needs dialog (`getTableVisitorTexts`). In "Readable columns"
  and "Writable columns" only the text has "(File)"; the `id` stays the name, because `comparePlans` goes by it.
- **Types have names for people**, such as Text and "Date and time": `APP_COLUMN_TYPE_LABELS` in the client and `toText` in
  `ByteChefAppPlanChanges`. Keep the two the same. The `id` of a new column keeps the type of the plan.
- **`changes` has two sentences of its own** (`ByteChefAppPlanChanges`): "the app can now also open the files in 'photo'" and
  "people can now also add files to 'photo'". The first also comes when the app gets `READ` for a file column it had
  listed before, and the second when it gets `CREATE` or `UPDATE` for one that was listed as writable.
- **The open card checks again** after a tool in the same chat changed a table or its columns: these tools refresh
  `byteChefAppPlanReview` (`aiHubResources.ts`). Tools for rows don't.
- The form of a plan is in three places that change together: `ByteChefAppToolArgumentChecks`, `toolApprovalArguments.ts` and
  the shared examples in `toolApprovalArguments.json`.

**Two tables.** `data_table_file_column` marks a column as a file column, because in the data table itself it is a
`BIGINT` with the id of a file. `data_table_file` has one row per file: name, type, size, who uploaded it and its state.

| State | Meaning |
|---|---|
| `WAITING` | Uploaded, but in no row yet. The daily job marks uploads older than 24 hours as deleted. |
| `ATTACHED` | In a cell. The save of the row claims the upload in its transaction, so after a failed save it waits again. |
| `DELETED` | No longer in use. It doesn't count for the space limit, and its content can be removed. |

**Mark, then remove.** A transaction only marks files as `DELETED`. The content goes after the commit, on
`webhookDeliveryExecutor`: at most 100 files per change, and by default at most 4 changes at once on each node. What is
left, also after an error of the storage, is removed by the daily job `DataTableFileCleanupScheduler` (02:50 by
default). If the storage has no content under the name, the row of the file is deleted all the same, with a warning.
That is normal after a failed upload, but also happens when `bytechef.file-storage.provider` was changed while files
existed: their content stays in the old storage, and nothing knows of it any more. After a change to `jdbc` there is no
warning, because files stored in the database have no name to look up.

**A copy of a table has empty file cells.** A file belongs to one cell.

**One lock order: the table first, then its files.**

- Removing a column or dropping a table runs the `ALTER` or `DROP` first, then deletes the marker row, then marks the
  files, once.
- `insertRow` with an upload touches the table (`lockTable`) before it claims the upload.

In the reverse order a save and a removal can wait for each other, and PostgreSQL stops one of them with a deadlock. H2
commits before each `ALTER` or `DROP`, so when that statement fails, files that are still in use would stay marked.

**Links to a row must not wait for its file.** A save that changes a file locks the row with `FOR NO KEY UPDATE` on
PostgreSQL. `FOR UPDATE` would block the foreign key check of every row that links to it. A link can't point to its own
table, but two tables can link to each other, and then two rows that link to each other could deadlock when both are
saved at the same moment. For the same reason the unique index of the column (`uk_dt_file_<id>`) is partial on
PostgreSQL (`WHERE ... IS NOT NULL`): with a full one the column counts as a key column, and the `UPDATE` itself takes
the strong lock. H2 has no partial indexes and uses a full one and `FOR UPDATE`.

**No `FileEntry` in the entity,** unlike `AssetFile`. When files are stored in the database, the URL of a `FileEntry`
holds the whole content, and every list of files would load it. `DataTableFile` has `storage_name` instead, a random
name that is saved before the content is stored, and files are deleted by it. The column `storage_url` is not mapped.
Rows, events, answers, errors and logs never contain the storage name or the URL: build them from `DataTableFileInfo` or
`DataTableStoredUpload`, never from `DataTableFile`.

**The daily job can take long.** It removes files one after the other, so its first run after a large delete can last.
With virtual threads, the default of `server-app`, every run has a thread of its own. With
`spring.threads.virtual.enabled=false` all scheduled jobs of `server-app` share 2 threads
(`spring.task.scheduling.pool.size`), and a long run holds one of them while the other nightly jobs wait for the second.

### Data tables of standalone apps

A `STANDALONE` app reads and writes its data tables with its instance key under `/api/app/v1/tables`
(`AppTableApiController`, module `automation-app-public-rest`). The calls go through the same `AppTableExecutionFacade` as
those of an app run by ByteChef, so columns, filters, links, summaries and their limits are the ones above. In the SDK it
is `client.tables`.

| Route | What it does | Answer |
|---|---|---|
| `GET /tables` | The tables the app may use, one entry per key and kind of rows, without rows | 200 |
| `POST /tables/{key}/rows/query` | A page of rows; conditions and sorts are in the body | 200 |
| `POST /tables/{key}/rows` | Inserts a row (`{values}`) | 201 |
| `PATCH /tables/{key}/rows/{rowId}` | Changes the sent columns | 200 |
| `DELETE /tables/{key}/rows/{rowId}` | Deletes a row | 204 |
| `POST /tables/{key}/summary` | A summary | 200 |
| `POST /tables/{key}/options` | The rows a link column may point to | 200 |
| `POST /tables/{key}/uploads?column=` | Stores a file for a `FILE` column; body and name header as in **Files of apps run by ByteChef** | 201 |
| `POST /tables/{key}/files` | Gives the file of a row (`{rowId, column, purpose?}`), always as an attachment | 200 |

**`rows` says whose rows a call means.** Every route but the first requires the query parameter `rows`, `OWN` or `ALL`; a
missing, repeated or other value is 400 `APP_CALL_INVALID`. `OWN` fits a need with an owner column, `ALL` one without. A
call that fits no need is 400 `APP_DATA_TABLE_REQUEST_INVALID`, with a text that names the other choice.

- **Why the caller says it.** The key of an app doesn't tell which version of its code calls, and ByteChef often can't know
  what the host runs, so new code can call while ByteChef still has the old version, and the other way round.
  If the server chose alone, code written for own rows would get everybody's rows in that moment. With `rows` it is refused.
- **An app run by ByteChef never sends it.** Its page and its needs come from one version. The facade gets `rows` as `null`
  there and refuses the mix of the two.

**Which need answers.** An instance with a deployment connection can have two live versions while a release runs
(`AppLiveVersions`: the online one first, then the started one). `AppTableExecutionFacadeImpl.getTableCall` chooses:

1. of the confirmed needs under the key, those that fit `rows`;
2. of these, those on the same data table as the first one, so a started release doesn't move a call to another table;
3. of these, those that allow the operation, else 403 `APP_OPERATION_NOT_ALLOWED`;
4. without a person, 401 `APP_USER_REQUIRED` when any of these has an owner column or a `CALLER_ID` value;
5. the first whose links still point to the confirmed tables. When none does, the call is 409 `APP_DATA_TABLE_UNAVAILABLE`.

**Calls without a person.** With the sign-in `NONE` or `OPTIONAL` a call can come without `X-ByteChef-User-Token`. Then only
tables without an owner column and without a `CALLER_ID` value work. With `REQUIRED` only `GET /tables` works without a
person, as the other discovery lists do. Who may see the rows of such a table is decided by the app, not by ByteChef: the
instance key is enough. So every screen and command where a person fills or confirms the need, and the dialog that changes
the sign-in to `NONE` or `OPTIONAL`, says what whoever the app lets in can do. The texts are in `appTableVisitorTexts.ts` (screens), `AppTableVisitors` (promotion)
and `AppTableWarnings` (CLI, compared with the first by `AppTableWarningsTest`).

**Files.** An upload always needs a person, else 401 `APP_USER_REQUIRED`, also on a table that visitors may use. Reading a
file follows the same rule as reading its row, so a visitor may read one from a table without an owner column. A read
without `purpose` is recorded like `SAVE`. Neither route counts as a call; the limits of uploads and of reads hold
instead, with the same 429. A failed storage is 500 `APP_EXECUTION_FAILED`.

**Filling the need** of a standalone app takes `DATA_TABLE_VIEW` on the table and on every linked table, and
`DATA_TABLE_EDIT` on the table when the need writes (`AppNeedFillings`), besides `APP_MANAGE`. A table the person may not see
answers like one that does not exist.

**The limit.** `AppCallRateLimiter` counts per tenant, instance and person on each node, 600 calls a minute by default. All
calls without a person are one caller, so all visitors of a public page share one limit. `GET /tables` is not counted; it
reads its tables in one batch. Over the limit it is 429 `APP_CALL_LIMIT_EXCEEDED` with `Retry-After`, which the SDK gives as
`retryAfterSeconds` and doesn't repeat. The settings keep the name `bytechef-hosting`, although they hold for both kinds of
app.

**Why the controller doesn't implement the generated `AppTableApi`.** With it Spring would read the body into models before
the controller runs. Then a call could not be counted before its body is read, the size could not be stopped at
`max-request-bytes`, and an unknown or repeated field could not be refused. So the controller takes the raw request and
reads it with `AppTableCallReader`, the reader that the calls of apps run by ByteChef use too. For the same reason it checks
the content type (415) and `rows` itself, without `consumes` and `@RequestParam`. A test compares the registered routes with
`openapi.yaml`, from which the types of the SDK are made.

- **Order of a call:** content type, limit, size, JSON and its fields, `rows`, row id, then the facade. `/files` has no limit
  there. `/uploads`: content type, `column`, `rows`, name, then the facade, which reads the body last.
- **Answers.** Rows and lists have `Cache-Control: no-store`. A row from an insert or a change holds only its `id` when the
  need doesn't allow `READ`. Every error has the header `X-ByteChef-App-Error: true`, a wrong method (405) and an unknown path
  (404) below `/tables` included.
- **`GET /tables`** gives `available` (whether every allowed operation would work now) and `needsUser` (whether one of them
  needs a person). `columns` and `links` are those of the need that answers `READ`.
- **Adding an owner column to a table in use.** Without a deployment connection only the deployed version counts, so the calls
  stop between the new code and the new version. A second key for the same table avoids it: the README of the SDK
  (`library/README.md`, "Data tables") has the steps. The old key keeps opening all rows with `ALL` until no live version
  has it. Rows written before have no owner, so `OWN` returns them to nobody until somebody fills the column.

## Needs and accepting a draft

`AppNeeds` (package `...app.needs`) says what an app may use, by key: workflows, data tables, connections, API
collections and AI agents. `App.needs` is the draft, `App.acceptedNeeds` what somebody accepted. `AppDraftFacade` is the only way to change
or accept either.

- **Hash.** `AppNeedRules.hash` is the SHA-256 of compact UTF-8 JSON with sorted object keys. Lists that are sets
  (operations, actions, tools, proxy methods, endpoints, writable columns) are sorted and without duplicates, a missing owner
  column or value is left out, and a number is `{"number": "<plain decimal text>"}` without trailing zeros, so `10` and
  `10.0` are the same and the text `"10"` is not. A workflow counts with
  `projectUuid` and `workflowUuid` only, so a changed schema keeps the hash. `AppNeedRulesTest` pins one hash: confirmed needs
  are compared with it later, so the form must not change.
- **Within.** `isWithin` says whether a need asks for no more than a confirmed one. `match` prefers an equal need and
  finds nothing when the needs that fit have different fillings. `match` and `missing` count only rows that can serve the
  need: with a filling, except for a workflow or an agent of the app's own project, which needs a row without one. So both take the
  uuid of the app's project.
- **Accepting** is one act. For an app run by ByteChef both hashes must match what is stored now, for a `STANDALONE` app
  the hash of the needs, and a source hash is refused. Otherwise it is `SOURCE_CHANGED`. The caller also sends
  `acceptedSourceSha256`, the accepted source the draft was compared with (`acceptedSha256` of the diff, null when nothing was
  accepted yet). It must still be the accepted one: whoever saw only the difference to another text did not read the whole
  change, and accepting must not make it count as read. `accept` hashes the bytes it
  reads itself and stores a copy of them (`accepted_source_file`), which survives deleting or replacing the draft
  file. The replaced copy is deleted after the commit, the new one on a rollback.
- **Saving needs** (`updateNeeds`) accepts them, never the source. A caller whose user may not have seen them (import, Git,
  CLI without `--accept`) passes `NeedsAcceptance.LEAVE_UNACCEPTED`. `AppService.updateNeeds` never accepts.
- **The commit** of a `STANDALONE` app (`setCommit`, `APP_DEPLOY` in Development, 40 or 64 hexadecimal characters) needs no
  acceptance. It becomes the accepted commit at once while the draft's needs are the accepted ones, otherwise with the next
  acceptance. Bring the needs first, then the commit. Saving needs that are not the accepted ones never moves the accepted
  commit.
- **`acceptedNeeds` is always what to publish.** When saved needs have the hash of the accepted ones (only a schema
  changed, or the draft came back to them), `App.setNeeds` writes them to `acceptedNeeds` and the draft's ref and commit to the
  accepted ones, so "accepted" always means that the draft and what was accepted are equal.
- **Checks on saving** (`AppNeedNormalizer`): keys, `AppDataTableBindingRules` for tables, closed input schemas and no
  connections or API collections for an app run by ByteChef. A `STANDALONE` app may use all kinds. A workflow of the app's
  project must be in the project's draft and callable. One of another project is only recorded; a caller who adds or
  changes such a need must have access to that project, and an unknown one answers the same `APP_PROJECT_NOT_FOUND`. An
  unchanged one (same key, uuids and schemas) may stay or go without access.
- **Answers.** `setCommit` returns the commit and whether the needs are accepted, never the needs: `APP_DEPLOY` is enough for
  it. A draft file that cannot be read gives a null source hash and does not undo the change.

### Agent needs

`AgentNeed(projectUuid, workflowUuid, label)`. An agent is a project workflow of type `ProjectWorkflowType.AI_AGENT`; a
workflow that has an agent step stays a workflow. The same agent may be a workflow need and an agent need of one app.
The settings, GraphQL, the management API, the CLI and the project files carry them. The app's assistant can
plan one that exists, and nothing starts a conversation yet.

- **Hash.** `agents` is left out of the JSON and of the hash when it is empty, so needs without agents keep the hash they
  had. `label` is never in the hash: renaming an agent takes no confirmation back and is no change to publish. The server
  sets the label from the agent's workflow when a need is new or changed, whatever the caller sent. Afterwards it is only
  what to show when the agent can no longer be read, and what a duplicate finds the new agent by.
- **Who may choose an agent.** The permission on the app, plus `AppProjectAccess.isAgentVisible`: the project is accessible
  and the caller has `AGENT_VIEW` in it. That method is the only place that decides who may see an agent, so rules per
  agent can be added there. It is asked when a need is new or names another agent, for the app's own project too, and when
  somebody chooses a deployment for another project's agent. It is not asked when a stored need is saved again (same key,
  project and workflow), when an own agent is confirmed without a choice, on publish, on deploy and on promotion.
  Otherwise a person who manages the app but not agents could not change a table. A project that the caller cannot access
  is answered as one that does not exist. In an accessible project without `AGENT_VIEW` the answer names the missing right.
- **Copying needs.** Code that builds an `AppNeeds`, a `ConfirmedNeeds` or an `AppNeedChoices` from another one must use the
  constructor with all five kinds. The shorter one exists for tests and would drop the agents without a word.
  `AppNeedsCopyTest` fails for a short call in the service, GraphQL and public REST modules.
- **A needs file without `agents`** (REST and CLI). `AppDraftFacade.updateNeeds(appId, needs, needsAcceptance, keepAgents)`
  keeps the stored agents as they are, without checking them again, and answers their keys as `keptAgents`; the CLI prints
  them. An empty object removes them. The rule is applied under the lock of the save. GraphQL requires `agents`, and in a
  project file a missing `agents` means none.
- **Saving keeps the row.** Accepting needs in the preview leaves a confirmed row alone that already fits, so its id
  stays; sessions of an agent will refer to it.
- **An agent that is gone.** The need and the confirmed row stay. Saving the needs by hand is refused until the agent is
  taken out, and confirming is refused for an own agent that the confirmed version does not have; a change of the plan and a duplicate keep it. Publishing shows it as `AGENT_MISSING`.
- **What an agent can do** (`AppAgentAbilitiesReader`). It reads the generated definition of the agent: tools, MCP servers
  (one line each, the server is not asked), skills, knowledge bases, web search of the model and nested agents with their
  own lines, each agent once. `depth` says under which agent a line stands, because two agents can have one name
  (`viaAgent`). An element that the reader does not know is listed as a tool. `Approval` is `ASKS` for a tool in the approval gate and for a rule whose
  condition is `true`, `MAY_ASK` for any other condition and for an MCP server whose permissions differ per tool.
  `Block` works the same way, and a block wins over an approval. Rules in observe mode do not count. If the rules
  cannot be read, `rulesRead` is false and the list is still shown. The reader never throws for a broken agent and caches
  nothing, because the settings promise the current list. `UNAVAILABLE` means that the agent is gone, `UNREADABLE` that
  its definition could not be read this time.
- **Which definition.** `source` says `DEPLOYED`, `DRAFT` or `PUBLISHED`. In the settings and the preview it is the
  deployment of the confirmed row, else the draft for the app's own project or the last published version for another one.
  On a deployed instance an own agent is never read from the draft. The dialog that confirms the needs of a version passes
  `projectVersion` and `choices` to `appInstanceAgents`: an own agent is read from that version, and another project's
  agent from the chosen deployment, or from the last published version while none is chosen. So the list is what the
  person confirms. The dialog does not confirm while the list is missing, could not be loaded or is `UNREADABLE`; `HIDDEN`
  is no obstacle.
- **Who sees the abilities.** `APP_VIEW` on the app and `isAgentVisible` for the agent's project. Everybody else gets the
  state `HIDDEN` with the label of the need. A nested agent of a project the caller cannot see is one hidden line. No
  route of `/api/app/v1` gives any of this. `AppAgentFacade` answers for the draft (`getAppAgents`) and for an instance
  (`getAppInstanceAgents`). `getAppAgents` also answers for agents that are not saved yet, when they are passed, so the
  person sees the tools before accepting them.
- **Lists to choose from** have no tools, because each reading parses a definition, looks up rules and loads components.
  `workspaceAppAgents` needs `APP_VIEW` in Development and has no deployments. `appBindableAgents` needs `APP_MANAGE` on
  the instance and lists the deployments of its environment in which the agent is switched on.
- **Agents used as workflows.** `getBindableWorkflows` leaves agents out, so the settings no longer offer them as
  workflows. Nothing else changed for an app that has one: it runs, can be confirmed again, exported and published. The
  settings show what that agent can do too (`usedAsWorkflow`). `getCallableWorkflows` leaves agents out too, and a
  workflow need that names an agent is still accepted through the API and the CLI.
- **Lists for assistants.** `AppAgentFacade.getWorkspaceAgentDeployments` needs `DEPLOYMENT_VIEW` in Development, as
  `getCallableWorkflows` does. It gives one entry per deployment in Development in which the agent is switched on, and one
  entry without a deployment for an agent that has none. `listByteChefAppAgents` (AI Hub) and `listAppAgents` (Management
  MCP server) return it. It has no tools of the agents, for the reason above.
- **The environment header** of the management API is checked in
  `AppInstanceFacade.requireAppInstanceInEnvironment(id, environmentName)`, so `AppAgentApiController` has only facades.

## Deploying apps with their project

`AppProjectDeployments` runs inside the project deployment's own transaction (the CE project deployment change
listeners), so a refusal leaves the deployment unchanged.

- **Inserting.** Deploying a project version inserts an instance for every app the version has and the deployment does
  not, switched off, `WORKSPACE` visible, owned by the deploying user, hosting target `BYTECHEF` for an app of that kind
  and `SELF_HOSTED` otherwise, and no key (`APP_INSTANCE_CREATED`). In Development it copies the confirmed needs of the
  app's preview (`AppNeedFillings.copy`). An instance of an app the version no longer has stays, out of the version
  (`isInVersion` false), so its key stops working.
- **Checking** (`checkChange`). Moving a deployment to or from a version that has apps, the first deploy included, needs
  `APP_DEPLOY` on the project in that environment; saving it with the same version does not. The apps, then the
  instances, are locked in id order. Every switched-on instance must have confirmed every need of its app's new version,
  otherwise 409 `APP_NEEDS_NOT_CONFIRMED` names each app and need. Then `confirmFittingNeeds` moves each confirmed row
  whose filling still fits to the hash of the new need; it never fills a new need.
- **Releases.** When the project version changes, each switched-on instance in the version with a provider hosting target
  gets a release queued (`AppReleaseQueue.queueIfNotOnline`); any other instance has its waiting release canceled. When
  the online release already has the commit of the new version, nothing is built: a second `READY` release with the same
  provider, provider id and URL is recorded for the new version, so that version is live at once.
- **Switching on** (`AppInstanceFacade.enableAppInstance`, `APP_DEPLOY`) needs the app's version of the instance's project
  version and every need confirmed (`APP_NEEDS_NOT_CONFIRMED`), and queues a release. Switching off cancels the waiting
  release and revokes the sign-in grants. Neither works on a preview (`APP_PREVIEW_NOT_SUPPORTED`).
- **Deleting.** Deleting a project deployment deletes its instances, refused with 409 `APP_SWITCHED_ON` while one that
  is in the version is switched on. An instance out of the version never blocks it. `deleteAppInstance` (`APP_MANAGE`)
  deletes an instance that is out of the version only (409 `APP_VERSION_IN_USE` otherwise).
- **Promotion.** `AppProjectDeploymentPromotionExtension` adds the apps to the preview of a project deployment promotion:
  which apps are created, updated or leave the version, and which needs somebody still has to confirm in the target. A
  table that the same promotion creates or updates is shown as such. `getDataTableNames` names the tables of the apps,
  the confirmed one of the source or else the one of the need, so they are promoted with the project. It confirms nothing and copies no filling, and promoting a
  version with apps needs `APP_DEPLOY` in the target environment.
  For a standalone app each table of the change also says what whoever the app lets in can do with its rows, and that it
  needs sign-in when it has an owner column or a `CALLER_ID` column and the target's sign-in is `NONE`
  (`AppTableVisitors`; an app without an instance in the target counts with the mode a new instance gets).
- **Sign-in in the deployment review.** `appVersions` names the tables each version needs (`neededTables`: key,
  operations, owner column, `CALLER_ID` columns, never a constant), with the right of the version itself. The review of a deployment warns
  about sign-in from it, also when every need is confirmed, and that warning does not block the deployment. For a
  switched-off app the sentence goes on: "This table needs sign-in, which is switched off for this app, so its calls will
  fail once the app is switched on."
- **A lost owner column in the deployment review.** For each table key that has an owner column in a live version
  (`getLiveProjectVersions`, the rule of `AppLiveVersions`) and none in the new one, the review says who can then see,
  change or delete the rows people saved as their own. It does so for apps run by ByteChef too, and doesn't block the
  deployment.
- **Save waits for these warnings.** Until `appVersions` has loaded, nobody can save the deployment, not even when the
  app is switched off, because both warnings come from it. When it can't be loaded, the review says that the app could
  not be checked, and saving is possible again.
- **The same sentences in four places.** What visitors can do with a table is worded in `appTableVisitorTexts.ts` and
  `appLinkTexts.ts` of the client, `AppTableVisitors` of the promotion and `AppTableWarnings` of the CLI.
  `AppTableVisitorsTest` and `AppTableWarningsTest` read the constants of the client files and fail when a sentence
  differs. The CLI and the promotion leave out the longer form for a switched-off app.

## The preview

Each app has one preview, an instance of Development that has no project deployment and runs the draft (`AppPreviews`,
`AppPreviewFacade`, `APP_MANAGE` in Development). It is made on first use. `setChoices` fills the draft's needs like a
confirm (`AppPreviewFacade.setChoices`, `APP_PREVIEW_CHOICES_SET`), `rotateKey` returns its key and `updateUserAuth`
sets its sign-in mode. When the draft's needs change, `AppPreviews` moves each confirmed row whose filling still fits to
the new hash and withdraws the others. A deploy to Development starts the new instance from the preview's choices.

- **A key left out of the choices keeps what fills it.** So a screen sends only what the person edited, and an old screen
  does not undo someone else's choice. Over GraphQL a workflow deployment left out is kept too; over REST its absence
  clears it.
- **Agents.** An agent of the app's own project is confirmed in the preview as soon as the need is accepted. It runs in the
  deployment that the preview runs the project's workflows in, and has none until there is one. An agent of another project
  waits for a chosen deployment.
- **The choices belong to the needs the person read.** `appDraft` carries `acceptedNeedsSha256`, and a caller that showed
  the needs sends it back with the choices. When the accepted needs have another hash by then, nothing is stored and the
  answer is `APP_NEEDS_CHANGED` (409). A need that is saved but not accepted changes nothing here. A caller that never
  showed the needs (`automation app preview set`, the app builder, which checks `expectedPlanSha256`) sends no hash.

## Confirmed needs

What an instance may use is what somebody with `APP_MANAGE` confirmed and filled for it, need by need. There is no other
way to give an instance a connection, a workflow, a data table, an API collection or an agent. Direct binding is gone from
GraphQL, the management REST API, the CLI and the agent loop tools.

- **Rows.** One row per `(app_instance_id, key, need_hash)` in the table of the need's kind, holding the need as JSON
  and the filling (connection, project deployment, data table or API collection id). A workflow or an agent of the app's
  own project has a row without a filling. A new version whose need still fits keeps the row (the deploy and the preview move
  its hash); an older version can keep using its own row.
- **Who writes them.** Only `AppConfirmedNeedsFacadeImpl` (confirm and withdraw), `AppNeedFillings` (fill,
  `confirmFittingNeeds` at deploy, `copy` from the preview) and `AppPreviews`. `AppConfirmedRowWritersTest` fails for any
  other main source that calls `bind`, `confirm`, `unbind` or `withdraw` of the five row services, and checks that the
  services have no `bind` or `unbind` and that `withdraw` always names the row's hash.
- **`AppConfirmedNeedsFacade`** (`APP_VIEW` to read, `APP_MANAGE` to change, on the instance). `getConfirmedNeeds`,
  `getMissingNeeds(appInstanceId, projectVersion)`, `confirm(appInstanceId, projectVersion, AppNeedChoices)` and
  `withdraw(appInstanceId, kind, key, needHash)`. GraphQL: `appConfirmedNeeds`, `appMissingNeeds`, `confirmAppNeeds`
  and `withdrawAppNeed`, whose `kind` is the enum `AppNeedKind`. `appMissingNeeds` returns each missing need with the
  version's own need (`kind`, `key`, `needHash`, `need`) and its `label` ("table stock"), so a client works from the
  version's need, not from an older confirmed one under the same key. Confirm publishes `APP_NEEDS_CONFIRMED`, withdraw
  `APP_NEED_WITHDRAWN`.
- **Checks on filling:** a connection must be of the need's component and connection version, in the workspace and
  environment of the instance, with `CONNECTION_EDIT` for the caller (`APP_CONNECTION_NOT_BINDABLE`); a workflow must be
  callable by an app in the chosen deployment of the needed project, in the instance's workspace and visible to the
  caller, with a closed input schema for an app run by ByteChef (`APP_WORKFLOW_NOT_BINDABLE`); a data table must pass
  `AppDataTableBindingRules` (owner column, writable columns, no conflicting owner columns between needs), an API
  collection must be bindable (`APP_API_COLLECTION_NOT_BINDABLE`). An agent of another project must run in the chosen
  deployment, in the instance's workspace and environment, both switched on, and `isAgentVisible` must allow it
  (`APP_AGENT_NOT_BINDABLE`); the input schema of an agent is not checked. For a standalone app the caller also needs rights on the
  table (**Data tables of standalone apps**). Keys and schemas were already checked when the needs
  were saved (**Needs and accepting a draft**).
- **At call time** (`AppReachResolver`) the instance may use what its live versions need. `AppLiveVersions` says which
  those are: the version of the project deployment, or, for an instance with a deployment connection, the version that
  is online and the one whose release is running. The preview uses the accepted needs of the draft. Each need takes the
  confirmed row that matches it (`AppNeedRules.match`). When no row is equal and the wider ones have different fillings,
  none is taken and the call fails as not bound. `ConfirmedNeedDTO.usedByLiveVersion` says whether a live version uses a
  row, and `liveNeeds` lists the needs of those versions as they declare them (for the preview the accepted need of the
  draft), in GraphQL and in REST. They can differ from the confirmed need: a version that only adds an owner column is
  still covered by the need confirmed before. The dialog of the sign-in mode, the panel of a deployed standalone app,
  `app status` and `app confirm` therefore describe `liveNeeds`. The dialog, the panel and `app confirm` describe a row no
  live version uses by its own need. The dialog appears for a change to `NONE` or `OPTIONAL` and says one sentence per
  table where one is enough: what several versions open is joined, and a table that needs a person has only the sentence
  about sign-in. The panel's title and details of a row stay those of the confirmed need. `app status` lists the data
  tables to see whether a connected one still exists. When that answers 403, the table is `not checked`, in JSON
  `"checked": false`, and `filled` only says that a table is connected. A filling
  that no longer fits (a deleted connection, an undeployed workflow, a changed table) answers the kind's `*_UNAVAILABLE`.
- **Agents at call time.** `AppReach.getAgents(key)` has the confirmed agents of the live versions; a need that nobody
  confirmed is not in it, and callers answer that like a key that was never declared (404). `AppAgentResolver.getAgent` then
  finds what runs now: it asks `AppCallableWorkflowResolver.resolve`, and also checks the type and the project, which that
  method does not. It throws 409 `APP_AGENT_UNAVAILABLE` when the instance has no deployment for the agent or the
  deployment cannot run it. A new version of the agent runs as soon as its deployment is updated, without a confirmation.
- **A new instance outside Development** has no confirmed rows, not even for an agent or a workflow of its own project.
  Somebody confirms them once, without choosing anything.

## Source of apps run by ByteChef

The draft is one asset file (`App.sourceAssetFileId`) of the app's workspace in Development, at most 262144 bytes of
valid UTF-8. `ByteChefAppSourceFacade` needs `APP_MANAGE` for every method. `setDraft` refuses an app of kind
`STANDALONE` (`BYTECHEF_HOSTING_NOT_ALLOWED`). Accepting the source is part of accepting the draft (section **Needs and
accepting a draft**).

- Every read of the draft refuses a file whose stored size is over the limit before opening its content, because some
  storage providers load the whole object. The size of the bytes read still decides.
- `setDraft` refuses a file of another workspace like a missing one, a file outside Development and a file that has a
  public link. The accepted source stays, whichever file is set: acceptance belongs to the text, so another file with the
  same text counts as accepted. Setting the same file again is not audited.
- `getDraftDiff` takes the accepted text from the stored copy. It runs without a transaction, because a failed read would
  roll back the whole query. `acceptedSourceAvailable` is false when the copy cannot be read.
- `getRunnableDraft`, served by `GET /api/automation/internal/bytechef-app-instances/{id}/source` as JSON with
  `no-store`, hashes and returns the same read. A missing scope and another hosting target answer the same 403 as the call
  endpoint. An unknown instance, or one in a project the person cannot see, is 404 `APP_INSTANCE_NOT_FOUND`. Outside
  Development, without an acceptance or after an edit it is 409 `SOURCE_NOT_ACCEPTED`.
- `AssetFilePublicLinkGuard` (asset file API, CE) is asked by `AssetFileFacadeImpl.enablePublicLink`, the only place that
  creates a link token. `ByteChefAppSourcePublicLinkGuard` refuses the draft of an app. The guard, `setDraft` and the
  deletion listener take the same lock per file (`AppService.lockSourceAssetFile`: an advisory lock on PostgreSQL, the row of
  the file on H2), so a link and a draft cannot be set at the same time.
- `ByteChefAppAssetFileDeletedListener` clears the draft when the file is deleted. The accepted source stays.
  A workspace cannot be deleted while it has projects, so it never has apps then.

### The person in the chat as an input of a tool

`AppConversationFacadeImpl.startRun` puts `__caller` (`JobInputConstants.CALLER_INPUT`, `{id, login}`) at the top level of the
job inputs. Workflow calls of an app put theirs inside the input of the trigger instead, with a `name`.

- An author sets an input of an agent's tool to exactly `${__caller.id}` or `${__caller.login}`.
  `AiAgentFacadeImpl.validateCaller` refuses `__caller` everywhere else in an agent (`CALLER_NOT_ALLOWED`), because a missing
  name stays in the text as it is and would be used as a value.
- `AiAgentWorkflowUtils.buildToolElement` marks such a tool with `callerRequired`. `ClusterElementToolCallbacks` then wraps it in a
  `CallerRequiredToolCallback`, which asks `CallerUtils.isCallerKnown` before each call: the job must have been started from an app
  and have a `__caller` map. It never looks at the evaluated value. Everything else is refused: the editor, evals, the
  test chat, channels, MCP, A2A and called agents, whose job has no caller.
- A login that holds `fromAi(` or `${`, or starts with `=`, is not passed on, because the tool facade would read it as an
  expression. The tools are then refused for this person.
- `${__caller.login}` typed into a tool in the workflow editor has no mark. The wrapper is then added when the evaluated
  parameters still hold `__caller` (`JobInputUtils.containsCaller`), and the test of a single tool in the editor refuses it.
- A run whose trigger is named `__caller` has no caller, because the input of the trigger would take its place.

### In-app apps over MCP

`ByteChefAppMcpTools` (`automation-app-tool`) gives an assistant outside ByteChef `listApps`, `createApp`,
`proposeAppNeeds`, `getApp`, `getAppSource`, `saveAppSource`, `undoAppSource`, `getAppPreviewErrors` and
`getAppSelection`.
`ByteChefAppMcpContributorConfiguration` registers them in the area `BYTECHEF_APPS` ("In-app apps") through
`WorkspaceScopedFlatToolCallback`, only when the app module is present.

- DEVELOPMENT only; the app has to be in the workspace of the call. The facades check the rights (`APP_MANAGE`), so a tool
  adds none of its own. `saveAppSource` has the same name as the specialist's tool, which is never on the MCP server.
- A refusal is an `ExecutionException`, whose message the wrapper returns as `{"error": ...}`. A `ConfigurationException`
  would lose its message there, so `toRefusal` converts it and adds what to do next. Foreign messages never go out: only
  the class name does, and after a failed save the note that it is not known whether the source was stored.
- Names, descriptions, schemas and source are marked as data in the answers. No tool returns table rows.
- A save is accepted at once and stays unread. `publishProject` over MCP refuses an unread source
  (`AppErrorType.APP_SOURCE_UNREAD`), and `publishProjectWithApps`, which confirms it, is not on the server.
- `createApp` and `proposeAppNeeds` never accept anything, not even empty needs or a plan the user confirmed in the chat with
  the assistant. `ByteChefAppBuilderFacade.createProposedApp` and `proposeNeeds` write the needs of the draft and one row of
  `app_needs_proposal`: who proposed them, the choices for the preview and the plan in the form the tool takes. The row
  counts only while its `needs_hash` is the hash of the current needs and these are not accepted, so needs saved in another
  way make it meaningless.
- `needsWithSchemasSha256` of the draft (`needsSha256` in the tools) covers the schemas of workflows, `needsSha256` of the
  draft does not. `proposeNeeds` needs the first one and the hash of the plan, `AppDraftFacade.accept` and
  `discardProposal` the first one, `updateNeeds` takes it optionally; another value is `APP_NEEDS_CHANGED` or
  `SOURCE_CHANGED`. Proposed needs that differ only in a schema wait too, while needs a person saves with only another
  schema stay accepted.
- Accepting fills the preview from the row after the acceptance is stored (`AppNeedsProposals.fillPreview`): all choices at
  once and, when that fails, the deployment and each key alone. A choice that fails is logged and stays missing. It does
  not run inside a transaction of the caller, so an acceptance never fails because of it.
- The audit events are `APP_NEEDS_PROPOSED` and `APP_NEEDS_PROPOSAL_DISCARDED`.
- `AppAuditPublisherImpl` adds `origin: MCP` to the audit events of these calls, and `apiKeyId` for a key. A call that
  reaches the app module from another service is not marked.
- **The open preview** (`useSourceChanges.ts`) asks `GET /{id}/source-state` every three seconds for the hash of the
  accepted source and starts a new one. It asks only while the page is visible, not inside another page (AI Hub's frame
  starts new sources itself), not while the app loads and not after the person stopped the app; after a 401 or 403 it stops.
  These requests keep the session of the person active.
- `getAppPreviewErrors` reads the report of the person whose key or sign-in is used, so the same person has to open the
  preview.

### Reports of the preview

`POST /api/automation/internal/bytechef-app-instances/{id}/preview-reports` takes `{sha256, state, errors}` from the viewer
page in preview mode and answers 204. `ByteChefAppPreviewReportFacade` keeps the newest report per person and app in the
table `app_preview_message` for one hour, so every node can read it; `AppConversationRetentionJob` deletes rows older than
a day. `getReport(appId, sha256)` answers only for the same
person, app and source.

- `report` needs `APP_MANAGE` and takes preview instances of ByteChef apps only; others get the same 403 as on the call
  endpoint. An unknown instance, or one in a project the person cannot see, is 404 `APP_INSTANCE_NOT_FOUND`. The body may
  have 65,536 bytes. A report does not count as a call of the app.
- The text of an error comes from the app, so it is untrusted. The server keeps at most 10 errors, removes line breaks and
  control characters and cuts `detail` to 200 characters. A code, line or column it cannot use is left out.
- `RUNNING` is sent once the frame has drawn something (its `rendered` message, which carries no data), never in a run
  that already failed. "Start again" begins a new run, whose reports replace those of the run before. An app that draws
  nothing has no report, which means "not seen running", not "failed".
- `FAILED` with the place `CALL` is also sent when the app handles the failed call. It covers calls refused by the frame
  (its error message with `where: 'call'`, which the app itself cannot send), by the viewer or by the server, and answers of
  `runWorkflow` and `getRun` with the status `FAILED`, which carry the code `WORKFLOW_FAILED`. An ended session, an
  unreachable server and a call that the worker cannot even post, such as one with a function in it, are not reported.
- `ENDED` means ByteChef stopped the app because of a limit, named in the `BUDGET` error. Nothing is sent when the person
  stops it.
- `ASKING` means that the tab waits for the person, who has to press "Start anyway" for an app that did not end normally
  the last time. It has no errors and never replaces the errors reported for the same source. The viewer page sends it, never the
  code of the app. A server that does not know the state refuses the report with 400, and the viewer goes on.
- The viewer writes a refused report to the console of the browser, with the status only.
- A report that fails for a network error, a timeout or a 5xx is sent once more, unless a newer one took its place.

### The view of an app in Claude

`automation-app-mcp-server` is an MCP server of its own, at `/api/management/mcp/apps` and
`/api/management/{secretKey}/mcp/apps`, scope `mcp:apps`. It is separate from the management server because a
view can call every tool of its own server: here it reaches five tools only.

- **Tools** (`AppMcpTools`). `openApp` is for the model and opens `ui://bytechef/app-viewer`. `readAppView`,
  `getAppViewState`, `reportAppView` and `selectInAppView` are for the view. A host may show them to the model as well, so
  their descriptions say what they are for and each checks the rights itself, through the facades of the preview. All of
  them follow the switch of the area `BYTECHEF_APPS`.
- **The page** is `client/src/mcp-apps/app-viewer`, built by `npm run build:mcp-app-viewer` into one file. Gradle copies it
  to `mcp-apps/app-viewer.html` and builds it first with `-PbuildMcpApps`. The build fails above 1.6 MB, and when the chat
  of apps gets into it. `vite.config.mcp-app.mts` takes the languages of zod and the styles of other pages out.
- **One viewer.** `Viewer.tsx` is shared with the page `app-viewer.html`; everything that talks to a server is behind
  `ViewerBackendI`: `httpBackend.ts` for the page, `viewBackend.ts` for Claude. The app runs in the same sandboxed frame
  and worker, with the same budgets. The page has no storage, cookies or origin in Claude, and needs none.
- **Sample data** (`client/src/app-runtime/sample`) answers the calls from the accepted needs, in memory. No call of the
  app reaches the server, and a new source starts with the rows of the beginning. Files and chats are refused, and such a
  refusal is not reported as an error of the app.
- **Following.** The view asks for the hash of the source while it is visible and stops ten minutes after the last call
  of the app, selection or load.
- **What Claude reads from the view.** The text about a selected part has names from the source and a column only when a
  needed table has it, never a text of the app. `updateModelContext` may be missing in a host; the selection is stored
  first, so `getAppSelection` still finds it.

### Select a part in the preview

**Select** in the viewer page tells the assistant which part of the app a person means.

- **Lines.** Only the preview compiles with `withLines`: `compileSource` then returns the JSX elements of the source
  (`sourceElements.ts`: line, name, parent) and passes the line of each element to `createElement`. `worker/sourceLines.ts`
  keeps it in a WeakMap from the props to the line, so the app never sees it. Published apps have none of this.
- **Which part.** The layer over the frame (`SelectLayer.tsx`) takes the pointer and the keyboard, so the app gets no
  events; `frame/events.ts` pauses its listeners too. A move of the pointer is answered by the frame alone, with the
  rectangle. On a click or an arrow key the frame asks the worker (`locate`), which walks its own tree to the next
  line (`worker/locate.ts`) and, in a table, to the column of the cell.
- **What the app can fake.** The app runs in the same worker, so it can answer `located` itself. The frame accepts one
  answer for each open question and counts every other one as a message of the app. The viewer takes only a line and a
  column from it and looks up the names in its own list of elements, so an app can at most point at another of its parts.
- **Storage.** `POST /api/automation/internal/bytechef-app-instances/{id}/preview-selection` takes
  `{sha256, line, names, parents, column?}`, `GET` reads it, so that a page that loads again shows it, and `DELETE`
  removes it. `ByteChefAppPreviewSelectionFacade` stores it as
  `AppPreviewMessageType.SELECTION` for one hour per person and app. It refuses a source that is not the accepted one, a
  line outside it and names that are no identifiers, and drops a column that no accepted table need has. Rights and
  refusals are those of the reports.
- **Reading.** `fetchSelectedPart(appId)` answers only the same person and only for the accepted source, with up to five
  lines of the source from that line on. `getAppSelection` returns it over MCP. In the AI Hub
  `ByteChefAppUiAgentToolCallback` adds it to the request itself, marked as data, so it also works after an approval and a
  retry. A selection that cannot be read is left out there.
- **Buttons in the AI Hub.** A preview inside another page (`isInPanel` in `Viewer.tsx`) shows neither its bar nor the
  line of the selected part. It posts `appViewerButtons` with the state of its buttons, `AiHubAppViewerButtons` draws
  them beside Undo with the same `ViewerButtons`, and a press comes back as `pressAppViewerButton`. Both sides check the
  origin and the source window, so neither the app nor its frame can send them. `focusAppViewerButton` returns the focus,
  and the panel follows it only while its frame has the focus. A published app keeps its bar everywhere.
  The lines of the viewer follow the dark mode of the page around it (`usePanelDarkMode`), the app and its chat stay light.
- **AI Hub page.** The viewer page posts `appSelection` to its parent, and `useAppSelection` puts it into
  `useAiHubAppSelectionStore` for the chip. The state of the chat carries only `selectedAppId`, from which the system
  message says that a part is selected. `removeAppSelection` deletes the stored one when the run that could use it has
  settled (not while a tool call waits for an approval or a question for an answer), when the tab goes while no run is
  active, and with the chip. A frame that loads again with the same source reads the selection from the server.

### The published source

`ByteChefAppPublishFacade` only reads. An app run by ByteChef has no releases: it is online once its instance is
switched on, with the source of the app version of the instance's project version, so `current_app_deployment_id` of such
an instance is empty.

- `getPublishedSource` (`APP_USE`, and `APP_MANAGE` for a Development instance), served by `GET
  /api/automation/internal/bytechef-app-instances/{id}/published-source` as JSON with `no-store`, returns the source of
  the version of the instance's project version in every environment. Without one it is 404 `SOURCE_NOT_PUBLISHED`, for a suspended app
  or instance 409 `APP_DISABLED`, for a file that cannot be read 404 `SOURCE_FILE_NOT_FOUND` and for bytes that do not
  match `source_hash`, or a missing hash, 409 `SOURCE_CHANGED`. Denials are the same 403 as on the call endpoint.

### Links and downloads

The code of an app runs in a worker, a sandboxed frame draws it, and the viewer page (`client/src/app-runtime`) hosts the
frame. The worker is never trusted, and the viewer does not trust the frame either. Two messages go from the frame to the
viewer, and neither reaches the server:

- **`openLink {address}`** is made by the frame, never by the worker: the frame ignores a message of this kind from the
  worker. The worker only sets `linkAddress` on an `a`; `href` stays refused.
- **`download {id, fileName, columns, rows}`** or **`{id, fileName, text}`** is made by the worker. The frame checks it and
  passes it on, and a `result` with the same `id` answers it.

Where each check lives:

| Check | Place |
|---|---|
| Form of an address: `https:`, `http:`, `mailto:`, 2,000 characters, no user name or password | `shared/linkAddress.ts`, used by all three |
| A real click or Enter (`isTrusted`), not within 500 ms after the app focused the link, not from a control inside it | `frame/events.ts`, `frame/personEvents.ts`, `frame/renderer.ts` |
| Not the host name of ByteChef | `viewer/openableAddress.ts` |
| The question, with Cancel focused | `viewer/LinkDialog.tsx` |
| No early click or key in the question and the bar; the mouse has moved before Open | `viewer/useEarlyInputGuard.ts` |
| Focus that goes to the app while the question is open comes back to Cancel | `viewer/LinkDialog.tsx` |
| Form and size of a file | `shared/download.ts`, in the frame and again in the viewer; the bytes in `viewer/downloadFile.ts` |
| Five files in ten seconds | `frame/main.ts` |
| Names of files and formulas in CSV | `viewer/downloadFile.ts` |

- **The question is the boundary, not the checks of the frame.** The frame draws what the app sends, so its checks (a
  real click, 500 ms after the app moved the focus, no control inside the link) only reduce questions that nobody asked
  for. What keeps a page from opening is that the viewer opens it only after the person clicks Open.
- **The guard of the question and the bar** (`useEarlyInputGuard`) refuses a click, Enter or Space until 500 ms have
  passed. In the bar the count starts when it is on the screen, in the question when its fade-in of 200 ms is over
  (`FADE_IN_TIME` in `LinkDialog.tsx`, next to the class of the fade).
  - Every press or key that is too early starts the 500 ms again, so a run of taps, clicks or keys never gets through
    and one after a pause does. The repeats of a key that is held down are always refused and don't start the count
    again. Escape always closes the question.
  - A click counts from its press. A click without a press seen by the window, as a screen reader or voice control can
    make it, counts from its own time and needs no movement of the mouse. On a device with a touch screen
    (`navigator.maxTouchPoints` above 0) the first one per question and per file is refused and starts the 500 ms again;
    without a touch screen only if its `pointerType` is missing or anything but `mouse` or empty. A click by touch or
    pen after a press of the mouse counts as a click without a press, because it isn't the click of that press. The
    browser picks the target of a tap when the finger lifts, so a finger that was already down on the app when the
    question or the bar appeared clicks what is under it then, and the window never sees that press. A mouse clicks a
    button only if the press was on it too, and such a press is always seen: the guard listens in a layout effect,
    before the question or the bar is painted. The `pointerType` alone is not enough, because the WebKit of Playwright
    names the click of a tap `mouse`. The held touch is proved only in the headless shell of Chromium, in
    `byteChefAppHeldTouch.spec.ts`. Full Chromium (`channel: 'chromium'`, the default of `byteChefAppTest`) sends the
    viewer no click for a finger that went down in the frame of the app, so there is nothing to refuse there.
    Playwright can't hold a touch in Firefox or WebKit, and nobody has tried it in Safari on an iPhone or iPad.
  - Open under a mouse also needs a movement of 10 px since the question appeared. Touch, pen and keys don't.
  - After a refused click on Open the question says "Move the pointer or wait a moment, then choose Open again." The
    line has its place from the start, so that Open never moves. Every second message ends with a non-breaking space,
    because a screen reader reads the line again only when its text changes.
- **Focus.** When the app takes the focus while the question is open, the page only gets a `blur` of the window, and
  Firefox names the frame as the active element after that event. So `LinkDialog` looks one task later.
- **`loadAll()`** of `useTable` (`worker/hooks.ts`) reads every row that matches the filter, 200 at a time, and throws
  above 5,000 rows (`MAXIMUM_DOWNLOAD_ROWS`). It sorts by `id` and asks for the rows with an `id` greater than the last
  one it got, not by offset, so that rows added or deleted meanwhile don't make it skip or repeat others. The order of
  `sort` is made in the worker at the end. The worker doesn't know the type of a column: it sorts by value when at least
  one value is a JavaScript number, so a number column whose values all arrive as text is sorted as text. This rests on the server: `id` can be filtered and sorted without being a
  column of the need, also as text, and the own-rows rule applies to every page.
  `AppTableExecutionFacadeIntTest.testListPagesByIdThroughOwnRows` tests that.
- **A file made from a part of the rows says so.** `toDownloadContent` (`worker/downloads.ts`) asks `findNote` whether the
  rows are a page of `useTable` or cut groups, and sends `isPartial: true`. The app is not trusted, so only `true` passes
  `readDownload`, and the viewer words it: "There are more rows than this file holds." beside Save and in the text
  for screen readers. Saving isn't blocked. Rows of `loadAll()` never get the note. Rows the app copied into new objects and a
  `{text}` file can't be recognized, so they get none.
- **`publicUrl`** comes with the source of the app (`ByteChefAppSourceDTO`, from `bytechef.public-url`), because the page
  can be open at another address than the public one. The viewer refuses the host names of both, whatever the port:
  cookies belong to a host name, not to a port.
- **`maxFileSizeBytes`** comes the same way (`ByteChefAppSources`, from `bytechef.data-table.file.max-size-bytes` through
  `DataTableFileFacade.getMaxFileSizeBytes()`). It is 0 when that bean is missing, and `loadApp.ts` reads anything but a
  positive whole number as 0. With 0 every upload fails with "Files cannot be uploaded on this server".
- **`hasIcon`** comes the same way. `loadApp.ts` reads anything but `true` as `false`, so an older server means no icon
  (**The icon**).
- **A file needs no click in the app to be offered,** because the content is often ready long after the click, and a
  click can't be proved across the worker. Offering only shows the bar, which names the app as the source. **Saving needs
  a click in the bar,** which belongs to the viewer, so the app can't make it. The bar stays above the reports, so that an
  error thrown by the app can't move Save under the mouse.
- A link opens with `noopener,noreferrer` in a new tab, `mailto:` too, so that a mail service in the browser does not
  replace the app.
- jsdom can't make a trusted event. `byteChefAppLinksDownloads.spec.ts` and `byteChefAppIsolation.spec.ts` prove the
  clicks, the taps, the keys, the saved bytes and the isolation in Chromium, Firefox and WebKit. Run them against the
  built client served by the server, because the Vite dev server sends no Content Security Policy.

### Charts

`Chart` draws bars, lines and pies from a `useSummary` result or from a small list of rows. No chart library is used.

| Part | Work |
|---|---|
| `worker/Chart.tsx`, `worker/chart*.ts` | Shapes the data: missing periods, "Other", labels, colors, notes, mistakes |
| `frame/charts/readChartDescription.ts` | Checks the description and cuts its texts |
| `frame/renderer.ts`, `frame/budgets.ts` | Gives out the places and marks and counts the work |
| `frame/charts/chartLayout.ts`, `chartScale.ts` | Plain numbers for a width, without the DOM |
| `frame/charts/createChart.ts`, `drawChart.ts` | Draws, and draws again after a new width |
| `frame/charts/chartValues.ts` | The box with the values, the keys and the spoken text |

- **The worker shapes, the frame checks and draws.** The script of the frame is the security boundary, so it stays
  small. The worker sends one element `chart` with one attribute, also called `chart`. The frame makes the `svg` and
  the texts itself. An app still can't make an `svg` element, and `TAGS` doesn't list `chart`.
- **The description is one JSON text,** because the length of a text can be checked before anything is read. An object
  could hold the same list a thousand times or a list with four billion empty places. The price: the whole text counts
  towards the 500,000 characters of an app, not only the labels.
- **A description reaches the page only as text nodes and numbers.** A color is a number from 0 to 8. A format is
  `number`, `percent` or three capital letters. Fields the frame doesn't know are ignored, every other attribute is
  refused and reported, and so is a child. After a description that isn't valid the last valid chart stays.

**Limits.** None of these ends the app; a sentence stands in place of the chart.

| What | Limit | Text |
|---|---|---|
| One chart | 500 categories, 2,000 marks, 200,000 characters | "This chart has too many points to show" |
| Series | 8 | "This chart has too many series to show", or "Other" |
| All charts of an app | 50 charts, 10,000 marks | "The app shows too many charts at once" |

- A mark is one place for a value: categories times series, also for a gap or a 0. A title, note or sentence is cut to
  200 characters, a label to 100.
- Every chart takes one of the 50 places, also one that shows a sentence of its own, such as "Nothing to show yet". A
  chart refused with "The app shows too many charts at once" takes none and is drawn when a place becomes free. So 50
  is no limit for elements: hundreds of refused charts can stand on a page, up to the 5,000 elements of an app.
- A new description costs `work`: 500 and 10 per mark, or 10 for a sentence. An app that sends hundreds a second is
  ended by `messages`, and large ones end it by `work`.
- A new width never costs `work`, so that a person who drags the edge of the window can't end the app. The chart is
  drawn once the width has been still for 100 ms. An allowance of 20,000 marks a second delays more than that.
- A chart that is hidden has no width. It is drawn when it is shown.

**What the worker decides**

- Months, days and other periods without rows are added to a `summary`, unless it is sorted by a measure. `data` is
  never filled. For a count or a sum they are 0, otherwise a gap. A value that may be one of the groups that were cut
  off is a gap too, never 0. This rests on the server, which leaves out a first group that was cut in the middle
  unless it is the only one (`DataTableSummaryQuery.dropCutValue`).
- With more periods than fit, the newest are drawn, with "Not all groups are shown" and the range of all groups. So
  one row with a day in the year 202 leaves a chart per day working.
- A split of a `summary` into more than 8 values becomes the 7 largest and "Other", but only for a count or a sum:
  eight averages can't be made into one. "Other" is a gap when one of its parts may be missing. A split of `data` into
  more than 8 values shows a sentence.
- A pie with more than 8 slices shows the 7 largest and "Other". It leaves out rows without a number and says "Rows
  without a number are not shown". A pie of a summary that was cut off shows only a sentence, because its shares would
  be wrong. It is reported as a mistake that says what to do, since the app can raise `limit` or use bars.
- A line leaves out the group without a date and says "Rows without a date are not shown".
- While a changed filter loads, the old chart stays with the note "Loading…", so the focus isn't lost. This works only
  with `summary`: `data` doesn't know that it is loading.
- A mistake in the code of the app, such as a column that doesn't exist, shows "This chart can't be shown" and is
  reported. It isn't thrown, because an error while rendering would take away the whole page.

**Colors.** 0 to 7 are given out in order, 8 is grey and only for "Other". `chartColors.ts` remembers the color of a
value per column for the whole app, so "Open" has the same color in every chart, unless another value of that chart
already has it. It remembers 1,000 values and forgets the ones that were away the longest, but never one of a chart on
the page (`holdColors`). Only the shapes and the small squares beside the names have these colors, never a text.

**Drawing.** The plot is 240 px high, and every scale contains 0, for lines too. Ticks are short from 1,000 on (`1K`,
`9.5K`), because a tick doesn't know the others; the box and the table have the whole number. Numbers and dates follow
the language of the browser, the texts of the runtime are English. Labels are HTML above the `svg`, at most 144 px
wide, so that "Week of Oct 12, 2026" fits.

In a bar chart a value that isn't 0 is at least 2 px high, also below 0. A gap is a short grey dashed line at 0, and a
0 leaves its place empty. A gap in a line breaks the line.

**Width.** `Chart` puts the class `app-chart` around the element. It fills a row, and `frame.css` gives it a smallest
width in a table cell. Charts belong in cards, stacks and columns. A cell beside a long text is only about 38 px wide
on a phone, too narrow for a chart. The frame allows the class like `app-card`, because the worker sets it.

**Values.** The plot is one Tab stop with the role `group`. Left, Right, Home and End move between the categories, and
the frame doesn't send these keys to the app, which could otherwise count where the person is. Escape reaches the app.
The box with the values is hidden from screen readers. They get a hidden table with all values, and a polite region
that is written 200 ms after the last key and never by the pointer.

**To add a kind of chart:** add it to `ChartTypeType` in `worker/protocol.ts` and to `CHART_TYPES` in
`worker/chartOptions.ts` and in `readChartDescription.ts`, each with its checks. Shape it in `chartDescription.ts`,
lay it out in `chartLayout.ts` as plain numbers, and draw it in `drawChart.ts`. An element that isn't used yet needs a
place in `CHART_ELEMENTS` of `byteChefAppIsolation.spec.ts`. `findCategory` in `chartValues.ts` must find the category
under the pointer, and the table must hold every value. Then describe it in `GUIDE.md`.

jsdom has no widths, so `byteChefAppCharts.spec.ts` checks the numbers, the keys, a hidden chart and a window that
gets narrower in three browsers. `byteChefAppIsolation.spec.ts` runs an honest and a hostile app with charts.

## Building apps in AI Hub

The assistant plans an app, builds its workflows and has a specialist write its source, in Development only. The
facades check the rights: `APP_MANAGE` in Development, except that opening the tab needs `APP_VIEW`, and the publish
review and the publish `PROJECT_PUBLISH`.

- **Plan.** `ByteChefAppBuilderFacade` reviews a plan (`reviewNewPlan`, `reviewChangedPlan`), creates the project, the
  new tables and the app from it (`createApp`), changes it (`updatePlan`) and gives the app the workflows built for it
  (`deployWorkflows`). The plan in the state is always the app as it is now, also for an app made by hand
  (`ByteChefAppCurrentPlan`): name and description of the app, tables and workflows of the accepted needs with the
  choices of the preview. Only screens, purposes and the workflows still to be built come from the stored plan. So
  `updatePlan` replaces everything, and sending the plan back unchanged changes nothing. What a plan can't show, a table
  or a workflow of another project that nothing is chosen for in the preview, stays in the needs, and a plan that uses
  its key is refused. The state holds `planSha256`, a hash of that plan. `updatePlan` and `reviewChangedPlan` need it as
  `expectedPlanSha256`: when the app was changed since, also while the card was open, the review reports it as a problem
  and `updatePlan` refuses after it holds the lock (`APP_PLAN_CHANGED`, 409). The review of an existing app lists in
  `changes` what a plan takes away or opens up: a table or workflow no longer used, another deployment for a workflow,
  an agent added or no longer used, a restriction removed or loosened, a newly read column, files that the app can now
  open or people can now add, a changed column type, a cleared description. For an entry that keeps its key and table it
  also lists what the app loses: an operation, a column it read, a column it could write. Rights count per key, so an
  entry that keeps its key and table is compared with itself, and any other entry with the closest current one of its
  table; an owner limit that is added is not listed, nor a lost column of a linked table. An unchanged workflow keeps
  its need even when its deployment, project or workflow is gone; `missingNeeds` then names it, and it blocks no other
  change. Only a plan keeps such a workflow of the app's own project
  (`NeedsAcceptance.ACCEPT_KEEPING_REMOVED_WORKFLOWS`); saving the needs in Studio still refuses it. The plan holds the
  server-set values, so the model sees a `CONSTANT`; it is written to rows as plain text and must not hold a secret. The
  plan is stored per app (`AppBuilderPlan`), and `createApp` and `updatePlan` refuse one with problems
  (`APP_PLAN_INVALID`). `workflowsDeployed` in the state says whether the preview's deployment is on and runs every
  needed workflow of the project, each switched on and with the definition of the draft. After a change of a needed
  workflow it is false until the project is deployed again; `AppBuilderPlan.planDeploymentDone` is another thing, the
  one deployment that the plan allows without approval. `planPublishOpen` and `planDeploymentOpen` in the state and in
  the review of a changed plan say which of the two steps can still go without another card, and the card names only
  that one. `ByteChefAppWorkflowDeployer.getOpenPlanSteps` decides both with the reasons that `deploy` uses, so add a
  new reason there and nowhere else. The open choices of a workflow (a connection, a required input, a trigger of its
  own) are the exception: `deploy` asks because of them, but they close neither flag, because the assistant can edit
  them away and then deploy without a card. The card says that the deployment asks again if a workflow still needs a
  connection or a value. Neither read looks at connections, so an unknown component cannot fail them. The card of
  `updateByteChefAppPlan` reads the review, which looks at the changed plan; the card of `requestByteChefAppChange`
  reads the state. `deployWorkflows` publishes and deploys only when that needs no approval; otherwise its outcome is
  `PUBLISH_NEEDS_APPROVAL` or `DEPLOYMENT_NEEDS_APPROVAL` and its message names the tools to call first. The outcome is
  `NOTHING_TO_DEPLOY` when the app needs no workflow of its project.
- **Agents in a plan.** `agents` holds `key`, `workflowUuid` and, for an agent of another project,
  `projectDeploymentId`. The assistant chooses an agent that exists and never builds one here. A plan sent without
  `agents` takes the agents away and says so in `changes`. As with workflows, an unchanged agent keeps its need when the
  agent is gone, and an agent of another project without a chosen deployment stays in the needs without being in the
  plan (`hiddenAgentNeeds`). The review gives the abilities of every planned agent (`ByteChefAppPlanAgents`), and the
  state those of the app's agents. The card takes the label and the tools from the review and shows the uuid until it is
  loaded, never a text from the arguments. A new or changed agent whose abilities are not `AVAILABLE` is a problem of
  the plan, so nobody can allow it unseen; an unchanged one passes, also when it is `HIDDEN`. A read that fails, also in
  the database, becomes `UNREADABLE` and leaves the transaction usable. `createApp` and `updatePlan` use
  `reviewForBuild`, which reads the abilities of new and changed agents only and lists no `changes`. While an open card
  checks again it keeps the last tools and Allow stays off. A decided card asks `byteChefAppPlanNames` for the names of
  the app, the project, the tables, the workflows and the agents, because the review of a plan that was applied no
  longer fits the app. That query leaves out what the caller may not see and what is gone, and needs `APP_MANAGE`; the
  card then shows the ids. The names are those of today, and the tools as they were at the decision are not stored, so
  the card says that. An agent of the app's project is deployed with its workflows. Its first deployment asks a person
  when a connection has to be chosen, which the model of an agent usually needs.
- **Tools.** Build has the reads, the plan, deploy, preview and publish tools and `buildByteChefAppUi`; Ask only
  `listByteChefApps`, `getByteChefApp` and `listByteChefAppAgents`; both have
  `openByteChefAppTab`. The Management MCP server has none of them; it has its own, see
  [In-app apps over MCP](#in-app-apps-over-mcp).
  The tools return columns and schemas, never table rows or the source.
- **Saving.** Of the tools only the specialist's write the source, through `ByteChefAppSourceFacade.saveSource`. The save
  names the hash it started from (`SOURCE_CHANGED` when that is no longer the accepted one), needs accepted needs, and
  accepts the text at once, so the preview runs it. `buildByteChefAppUi` answers `saved`, `sourceSha256` and `summary`;
  the first two come from the server, the last from the model, with notes the server adds. Without a changed source the
  summary starts with the server's sentence: nothing was saved, or the last save holds the same source as before. The
  reason of the last failed save is quoted as the specialist's, without the hints for its own tools; what the calling
  assistant can do next follows "Your next step:". When a save ended in an unexpected way and the accepted source
  cannot tell whether it was stored, the summary says that this is not known and names the hash to compare. A last save
  that failed after a good one is named too. A save whose draft file was deleted meanwhile is refused with
  `SOURCE_FILE_NOT_FOUND`: a person has to choose a source file first.
- **Other writers.** `updateAssetFileContent` is the only asset file tool that changes an existing file. It asks every
  `AssetFileToolChangeGuard` (asset file API, CE) after it found the file and before it writes, and
  `ByteChefAppSourceToolChangeGuard` refuses the source of an app in the draft, also in a chat that may change the app,
  and names `buildByteChefAppUi`. Somebody who cannot see the app reads only that the file is the source of an app. A
  lookup that fails refuses too. The refusal holds wherever the tool is offered: AI
  Hub, the Files assistant and the Management MCP server. The facades have no such check, so a person edits the file in
  Files as before. The actions of the Asset File component need a workflow, so a chat cannot run them directly; a
  workflow run can still change the file, and its text then needs an acceptance.
- **Undo.** `ByteChefAppSourceFacade.undo` puts the source accepted before the current one back, as a new version of the
  draft file. It fails with `SOURCE_FILE_NOT_FOUND` when there is none or its file version is no longer stored.
  `sourceUndoable` in the state is true when the draft is accepted and an earlier accepted source is recorded; it does not
  check whether the file version is still stored.
- **Accepting in the app tab.** The tab beside the chat runs the preview only while the source (`draftAccepted`) and the
  needs (`needsAccepted`) are both accepted. Otherwise it shows the draft with **Accept**, or, for an app that never had
  a source, the needs with **Save and accept needs**. The refusals of the tools name these buttons.
- **First change of an app in a chat.** `buildByteChefAppUi` and `deployByteChefAppWorkflows` change an app only in a chat
  that may change it; otherwise they refuse before a model runs or anything is written, and name the two ways on:
  `createByteChefApp` for a new app, `requestByteChefAppChange` for this one. The approved `requestByteChefAppChange`
  changes nothing in the app, it only allows the change. `createByteChefApp` and `updateByteChefAppPlan` allow it too,
  since a person approved their card; when that cannot be stored they still succeed, and answer `changeAllowed` false with
  a `nextStep` that names `requestByteChefAppChange`. The consent belongs to
  one chat and one app and is deleted with the chat (`ai_hub_chat_change_consent`). Opening, listing or reading an app,
  and picking it in the chat, allow nothing. It is no permission: the rights are checked first and stay the same. The
  tools use `ToolChangeConsents` (`ai-tool-api`); AI Hub implements it, and without AI Hub `NoOpToolChangeConsents`
  allows nothing. A missing thread, user or chat, or a failed lookup, counts as not allowed. Chats that made an app
  before this table existed ask once.
- **Unread mark.** Saving marks the source unread (`App.sourceUnread`) unless that exact text was read before or is the
  latest published one. Accepting the draft does not clear the mark. A publish that names the unread key does, for a
  caller with `APP_MANAGE` on the app in Development, and so does going back to a text that was read (see **Unread
  source** below).
- **Preview.** `getByteChefAppPreviewErrors` waits up to 30 seconds for a report of the given source (section **Reports of
  the preview**; with several nodes see **Known limits**). Stopping the chat interrupts the wait, which is answered as
  `INTERRUPTED`. `WAITING_FOR_PERSON` is the report `ASKING`. `NOT_OPENED` means that no report came: the tab may be
  closed, may show an error or may wait for the person.
- **Approval.** `createByteChefApp`, `updateByteChefAppPlan`, `requestByteChefAppChange` and `publishProjectWithApps`
  always show an approval card. The contributor marks them with `ContributedToolCallback.withApprovalNotExemptible`;
  `AiHubToolApprovalPolicy` ignores an `EXEMPT` rule for them and `createRule` refuses one. The approved tool runs with the
  rights of the person who started the chat, so approving `publishProjectWithApps` without `APP_MANAGE` publishes nothing while a source is unread.
  A model sometimes sends a list or an object as JSON text. Before the card is raised, `ToolArgumentNormalizer` replaces
  such a text by its value where the input schema of the tool declares exactly that type, so the card, the stored call and
  the execution use the same arguments. Any other text stays as sent.
  The contributor also attaches a `ToolArgumentCheck` to these four tools (`ByteChefAppToolArgumentChecks`). The gate runs
  it on the normalized arguments: what the card could not read is answered to the model with the place and the expected
  form, and no approval is stored. The check and the schemas of the card (`toolApprovalArguments.ts`) must agree; both
  are tested with `toolApprovalArguments.json`, so change all three together. Only an id the tool cannot read as a number
  (too large, or `7.0` in a plan) is refused by the server alone.
  `publishProjectWithApps` needs both lists, also when they are empty, and they must be the keys of the current
  `AppPublishReviewFacade.review` (`ByteChefAppTools.findPublishProblem`); otherwise the answer names
  `getProjectPublishReview`, which answers them ready to use as `publishArguments`. The card compares them again, for
  changes made while it is open.
- **Arguments of catalog tools.** AI Hub offers a tool that `toolSearchTool` found only in the next request to the model.
  After another tool call its schema is gone, and `RunCatalogToolCallingManager` runs a catalog tool also when its schema
  was never sent. So the prompt or the answer that names a catalog tool must name its arguments too.
- **Exempting.** A rule can exempt `publishProject`, which passes no keys. Without a card it then publishes only accepted
  and read source with accepted needs, leaves out apps that were never accepted, and deploys nothing.

## Publishing apps with their project

Publishing the project is the only way to get an app version. `AppProjectPublishPreListener` (the CE
`ProjectPublishPreListener`) calls `AppProjectPublisher` inside the transaction of the publish, so a refusal leaves the
project unpublished. `PROJECT_PUBLISH` is enough, except for source nobody has read yet: confirming it also needs
`APP_MANAGE` on that app in Development.

- **What a version holds.** One `app_version` row per accepted app, with the number of the project version that becomes
  published: the accepted needs, the accepted commit and, for an app run by ByteChef, its own copy of the accepted source
  (`source_file`, `source_hash`). It is always the accepted copy, never the draft. Publishing does not read the draft file.
- **`accepted_source_revision`** tells that the draft file changed without reading it: the SHA-256 of the stored-file
  reference of the asset file when its text was accepted (`ByteChefAppDraftFiles`). A storage that writes every save to a
  new file therefore counts a draft edited back to the accepted text as changed until somebody accepts it or sets the file
  again. `AppDraftDTO.sourceAccepted` and the `accepted` flag of the diff use the same rule.
- **Review.** `AppPublishReviews` gives one row per app, or more when an app has several problems: `PUBLISHED`,
  `LEFT_OUT` (never accepted; published without it, never an error), `CHANGED` (key `app:<uuid>:outdated:<sha256>`),
  `SOURCE_UNREAD` (key `app:<uuid>:unread:<sha256>`, see **Unread source**), `WORKFLOW_MISSING` (key
  `app:<uuid>:workflow:<workflow uuid>:<sha256>`, a needed workflow of the project that is gone or cannot be called) and
  `AGENT_MISSING` (key `app:<uuid>:agent:<workflow uuid>:<sha256>`, a needed agent of the project that is gone or is no
  agent). Needs on another project are not checked.
  `AppPublishReviewFacade` needs access to the project and `PROJECT_PUBLISH` and returns neither source nor needs. It is
  served by `GET /projects/{id}/app-publish-review` (management REST, DEVELOPMENT only) and over GraphQL. The hash in a
  key is that of the accepted content, so an acknowledgement does not cover content accepted later.
  `needsAcceptedAfterSource` warns that the needs were accepted after the source, so the two may not fit together.
- **Acknowledging.** A publish with a problem is refused, 409 `APP_DRAFT_NOT_ACCEPTED`, `APP_WORKFLOW_UNAVAILABLE` or,
  when only agents are missing, `APP_AGENT_UNAVAILABLE`,
  unless `ProjectPublishOptions.acknowledgedContentKeys` names the key of every problem. The keys travel through
  `ProjectFacade.publishProject`, `publishProjectWithDraftWorkflows`, `ProjectCodeWorkflowFacade.save` and the REST
  inputs `acknowledgedContentKeys`. An acknowledged `CHANGED` app is published with its last accepted copy.
- **Unread source.** Text the assistant saved is accepted for the preview and marked with `App.sourceUnread`.
  `AppProjectPublisher`, the only place that creates an app version, refuses it with 409 `APP_SOURCE_UNREAD` on every
  path that publishes a project. Only `ProjectPublishOptions.acknowledgedUnreadKeys` gets past it, and only for a caller
  with `APP_MANAGE` on the app in Development. The internal REST API of Studio and the AI Hub tool
  `publishProjectWithApps`, after its approval, fill that set, never the public API, the CLI, Git or `ProjectTools`; an
  unread key among the `acknowledgedContentKeys` does not count, and the public review shows the state without a key. An
  app that is both `CHANGED` and `SOURCE_UNREAD` needs both keys. The hash in the unread key also covers the schemas of
  the workflow needs (`AppNeedRules.hashWithSchemas`), because the person confirms those too; the other keys leave them
  out.
- **Refusing unread source.** The error names the apps. For an app the caller cannot manage it says that this permission
  is missing, whether a key was sent or not. A caller who cannot access the project, such as a connected user, reads "an
  app you cannot access".
- **Embedded user tokens.** The API keys do not reach `/api/automation/internal`, but the token of a connected user
  does, and connected users may publish their own project. The `APP_MANAGE` check stops them from confirming a source
  there: `ConnectedUserAccessDeciderImpl` denies every scope on `App`.
- **Reading for the confirmation.** `ByteChefAppPublishFacade.getPublishSource` (`APP_MANAGE`) returns the accepted
  source and needs, those of the latest published version and the key. When the published source cannot be read,
  `publishedSource` is null and `publishedSourceMissing` true, so the whole accepted source is shown as new.
- **Confirming.** The publisher locks the project and its apps, compares the keys, calls `AppService.acknowledgeSource`,
  publishes `APP_SOURCE_ACKNOWLEDGED` per app and creates the versions in one transaction, so a publish that fails
  leaves the source unread.
- **Deleting a project version** (`AppProjectVersionDeleteEventListener`, `AppRemover`) deletes its app versions and their
  files. It is refused with 409 `APP_VERSION_IN_USE` while an instance has one of them current or a deployment of one is
  `QUEUED` or `BUILDING`. An app that is out of the draft goes with its last version when it has no instance.
- **Locks.** The order is the project row, then the apps in the order of their ids, then an instance. Every path that also
  writes the project (publish, create, rename, remove, restore, import, pull, deleting a project or one of its versions)
  calls `AppService.lockProject` before it touches an app, because the date rules write the project at the end. A Git pull, a
  restore and a deploy of a code project have written the project before they reach its apps, so any other order can
  deadlock with them. The lock is `FOR NO KEY UPDATE`, not `FOR UPDATE`: PostgreSQL checks the foreign key again when one
  transaction updates an app twice, as accept does, and that check would wait for a `FOR UPDATE` while it holds the app. H2
  knows neither that clause nor advisory locks, so `AppLockRepositoryImpl` uses `FOR UPDATE` on the project and on the asset
  file there (`AppProjectFacadesH2IntTest`). Paths that only touch the app (accept, needs, commit, source, description) lock
  just the app and never write the project. `AppProjectLockIntTest` covers both groups.

## Carrying apps with their project

`AppProjectContentContributor` (the CE `ProjectContentContributor`) and `AppProjectContents` carry apps through
duplicate, export, import, Git push and pull, and restore.

- **Code projects.** `ProjectContentContributor.isCodeProjectSupported()` is false by default, and `ProjectFacadeImpl`
  skips such a contributor for a code project. Only the apps contributor answers true; agents and data syncs do not travel
  with a code project.
- **Order.** The contributor of the agents has `@Order(0)`, the one of the apps has none and so comes later: the agents of a
  copied or imported project must exist before the apps look for them (`ProjectContentContributorOrderIntTest`).
- **Files.** `apps/<name>/app.json` (`exportVersion` 1, uuid, name, description, kind, needs and the labels of the needed
  workflows and agents) and, for an app run by ByteChef, `apps/<name>/App.tsx`. The commit, the icon, the category, the tags, the
  instances and the acceptance are not in the files. `AppContentFiles` reads them as untrusted input: at most 500
  apps, 262144 bytes per file, no nested path, no unsafe character, known fields and `exportVersion` 1 only, otherwise 400
  `APP_FILE_INVALID`.
- **Import and pull** match an app by uuid within the project. They never accept anything. An app whose source and needs
  equal the accepted ones keeps its acceptance. A removed app comes back without one (`APP_RETURNED`). The kind cannot
  change. A name in use gets ` (2)`. An app that is not in the files stays.
- **Needs.** A need on a workflow of the project is moved to the new project's uuid and, when the workflow uuid is not
  there, to the workflow with the same label if exactly one has it. An agent follows the same rule. A need on another project is recorded as it is, without
  an access check; filling it checks access.
- **Duplicate** copies the draft with a new uuid, category and tags, never accepted, not in the portal.
- **Restore** (`WORKFLOW_EDIT`) brings back what the published version holds, accepted, because it was accepted when it was
  published (`APP_DRAFT_RESTORED`). An app the version does not have leaves the draft; without a version and an instance it
  is deleted.
- **Publishable.** `isProjectContentPublishable` is false while the review has a `CHANGED`, `SOURCE_UNREAD`,
  `WORKFLOW_MISSING` or `AGENT_MISSING` row and true for an app nobody ever accepted. `AppProjectContentChangeChecker` says whether the
  next publish would differ; it also compares the schemas of workflow needs, which the hash leaves out. A project
  without workflows can be published and deployed when a content contributor has something to publish, such as an
  accepted app.
- **Pull.** `ProjectPullResult` carries `publishBlockers`: a pull that an app stops from publishing saves the files,
  publishes nothing and names the app.
- **Git.** The push runs inside the publish and exports the rows of the version just written. A never accepted app has no
  row, so its draft is pushed.
- **Broken drafts.** Export (Git push included) and duplicate take a never accepted app without its source when the
  draft file cannot be read, is too large or is not valid UTF-8, and log a warning. The read runs in a savepoint
  (`PROPAGATION_NESTED`), because the asset file facade marks the transaction rollback-only when it throws. For an app
  that has something accepted or a version, the export or the duplicate fails, also when the draft file was deleted or
  files are switched off (except for an app without an acceptance that has no draft, for example after an import without
  a source), so nobody loses its source unnoticed. A version's source that cannot be read stops the export too.

## Admin side

- Gates: `APP_VIEW` (any workspace member) and `APP_MANAGE` (workspace admin; confirming needs and rotating hand the
  app credentials, so EDITOR is not enough); `APP_USE` (checked at sign-in and per call) and `APP_DEPLOY` (deployments; see **Versions and deployments**) are separate scopes (see **Access
  scopes**). Visibility is not changed here: see **Sharing**. The facades own authorization and the GraphQL and REST controllers only
  delegate. `AppFacade` works on the app (`createApp`, `getApp`, `getApps`, `updateApp(id, name, description, category, portalDiscoverable)`,
  `updateAppStatus`, `deleteApp`, `updateAppIcon`, `deleteAppIcon`, `getAppIcon`, `getAppCategories`, the fillable-connections and
  component-operations lookups), guarded on the `"App"` resource,
  whose workspace, owner and visibility are those of its project; `getProjectApps(projectId)` lists one project.
  `AppInstanceFacade` works on instances that deploys inserted (`getAppInstance`, `updateAppInstance`,
  `updateAppInstanceConfiguration`, `enableAppInstance`, `deleteAppInstance`, `rotateSecretKey`, and the read-only
  `getBindings` and `getBindableConnections`, which list the confirmed connections and the connections that could fill
  a need), guarded on the `"AppInstance"` resource, so `hasPermission(#id, 'AppInstance', ...)` resolves in the
  instance's own workspace. `AppWorkflowFacade` and `AppApiCollectionFacade` are keyed by instance id too and only read.
  Needs are changed through `AppConfirmedNeedsFacade` (section **Confirmed needs**).
- **Creating.** `createApp(projectId, name, description, kind, category, portalDiscoverable)` needs `APP_MANAGE` in
  Development of the project's workspace and creates the app only. Its instances come from deploying the project
  (section **Deploying apps with their project**). The hosting target belongs to an instance and is `BYTECHEF` exactly
  for the instances of an app of kind `BYTECHEF`. The CLI's `--hosting-target` only picks the kind.
- **Suspending an app** needs `APP_MANAGE` in every environment of its workspace, because it stops instances of every
  environment. A suspended app stops every instance's key; an app cannot return to `DRAFT`. Removing one is described
  under **Apps in projects**.
- **Switching an instance on and off** is described under **Deploying apps with their project**. An instance has no
  other status.
- **Instance URL.** `AppInstanceService.create` and `update` (reached through `updateAppInstance`) accept only an
  absolute `http` or `https` URL with a host and no user info; anything else is 400 `APP_INSTANCE_URL_INVALID` (an empty string on update clears the URL).
  With sign-in on, an instance outside DEVELOPMENT also needs an `https` URL, and a redirect URI the authorization
  server refuses (`INVALID_REDIRECT_URI`, for example plain `http` on a host that is not loopback) is translated by
  `AppInstanceClients` into `APP_INSTANCE_URL_INVALID` too, never a 422 `COMPONENT_ERROR`. A switched-off instance's key is
  401 at once, with no cache to expire.
- **Reads embed only what the caller may see.** `AppDTO.instances` holds the instances that pass the instance
  visibility filter and `APP_VIEW` in the instance's environment (one bulk `filterVisibleIds("AppInstance", ...)` per
  read, one scope check per environment).
- Visibility: an app has none of its own; `AppVisibilityProvider` answers with the record of its project
  (`visibilityResourceType()` `Project`), so a grant on the project is a grant on its apps, and `AppFacade.getApps`
  filters the list through `AppProjectAccess.filterAccessible`. An instance has its own, `PRIVATE` or `WORKSPACE`
  (`AppInstanceVisibilityPolicy`, default `WORKSPACE`), which says who may use it. `updateAppInstance` takes no visibility;
  it changes only through `AppSharingFacade`.
  The instance policy, the app and instance providers and ownership resolvers, and `AppInstanceEnvironmentResolver`, are
  `@ConditionalOnEEVersion`, like every bean that needs `AppService`. `AppInstanceFacade.getBindableConnections` filters through
  `ResourceVisibilityResolver.filterVisibleIds`, so a PRIVATE connection the caller cannot see is not offered; filling a
  need additionally requires `CONNECTION_EDIT` on the connection (this line has no `CONNECTION_USE` scope), and an offered
  connection's `usable` flag means valid credentials plus `CONNECTION_EDIT`. The picker does not apply the per-environment
  `environmentScopeFilter` that `WorkspaceConnectionFacadeImpl` does (APP_MANAGE on an env-resolved AppInstance already implies
  workspace ADMIN in that environment).
- **Update semantics are keep-when-null** for every field except `id` (`AppService.update`, `AppInstanceService.update`);
  an empty string clears `description`/`url`. The invariant lives in the service so each transport does not
  re-implement it. Consequence: GraphQL cannot tell absent from explicit null.
- **Component version.** Execution always runs the component's latest version, so `AppBindingDTO`,
  `AppBindableConnectionDTO`, the GraphQL `AppBinding`/`AppBindableConnection` types and the app-facing `GET
  /connections` carry `componentVersion` (latest, resolved server-side through `ComponentDefinitionService`) next to
  `connectionVersion`. The confirm dialog loads operations for `componentVersion`; `connectionVersion` is informational
  only. Listings resolve it with `fetchComponentDefinition`, never `getComponentDefinition` (which throws), so one
  unresolvable component (a deleted custom component, one dropped in an upgrade, one missing from the component index)
  cannot fail a whole listing: `getBindableConnections` leaves such connections out (so
  `AppBindableConnectionDTO.componentVersion` stays `int`), `AppExecutionFacade.getTools` leaves out their tools, and
  `AppBindingDTO.componentVersion` is a nullable `Integer`, null for them (GraphQL `AppBinding.componentVersion: Int`,
  not required in the app-facing OpenAPI). `executeAction`/`executeTool` still resolve with `getComponentDefinition` and
  fail that one call.
- Confirm and withdraw take the app instance row lock (`AppInstanceService.lockAppInstance`) as their first statement.
- `updateApp` publishes `APP_UPDATED` and `updateAppInstance` publishes `APP_INSTANCE_UPDATED` when at least one
  editable field changed: `changedFields` lists them. Instance events (`APP_INSTANCE_CREATED|UPDATED|ENABLED|DISABLED|DELETED`,
  `APP_SECRET_KEY_ROTATED`, `APP_NEEDS_CONFIRMED`, `APP_NEED_WITHDRAWN`) carry the app id with `appInstanceId` in the data; every guarded write of `AppFacadeImpl` and
  `AppInstanceFacadeImpl` is listed in `AuditDataContractTest` as recorded by `AppAuditPublisher`.
- Name (256) and url (2048) lengths are checked in `AppServiceImpl` and `AppInstanceServiceImpl` before any write (400
  `APP_FIELD_TOO_LONG`). A `DataIntegrityViolationException` on save becomes `APP_NAME_ALREADY_EXISTS` only when its
  cause chain names `uk_app_project_name`; any other violation is rethrown.
- **Connection-delete guard SPI:** `ConnectionUsageChecker` (`platform-connection-api`) lets a module outside
  platform-connection say a connection is in use; `ConnectionFacadeImpl` collects every checker through
  `ObjectProvider#orderedStream` and refuses the delete naming the consumers. `AppConnectionUsageChecker` reports
  every app instance with a confirmed need filled by the connection, whatever the app's or instance's status. `app_connection.connection_id` has no cascade, so
  without the guard the user would get a bare FK violation.
- Client-side owner name is resolved with `useWorkspaceUsersQuery`, falling back to `User <id>`; there is no
  server-side `ownerName`.
- **Client pages** (`client/src/pages/automation/apps`). `ProjectApps` lists the apps of a project and creates them. The
  app page (`App.tsx`) has the tabs Draft (`AppDraftPanel`), Needs (`AppNeedsEditor`), Preview (`AppPreviewTab`),
  Versions (`AppVersionsTab`, standalone apps only) and Activity (`AppActivityTab`). They need `APP_MANAGE` in Development; everybody else
  sees the published versions only. The header has the Active switch (`AppStatusSwitch`, `APP_MANAGE` in every
  environment) and an actions menu with Edit and Delete. The Apps tab of a project deployment (`ProjectDeploymentApps`)
  has a row per instance with its switch, its state and Set up (`AppNeedsConfirmDialog`), Retry or Open. The app's name
  opens the side panel (`DeployedAppPanel`): address, key, sign-in, sharing, configuration, hosting, confirmed needs and
  releases. `ProjectAppPublishReview` is the apps part of the publish dialog, `ProjectDeploymentAppsReview` that of the
  deployment dialog, which blocks Save while a switched-on app has unconfirmed needs in the new version.
  On the classic Deployments page the row of a deployment without workflows opens on its Apps tab. When no project has
  anything but apps (`AutomationJourneyI.onlyApps`), the empty Deployments page speaks of apps instead of workflows.

## Versions and deployments

Phase 5. A **version** is what one project version holds of an app (section **Publishing apps with their project**); a
**deployment** is the recorded fact that a version was deployed to one instance. A deployment is recorded by CI (provider
`EXTERNAL`, status `READY`, described here) or made through a hosting provider (see **Provider-driven deployments**).

- **Tables** (changelog `20261116000001_automation_app_deployment.xml`). `app_version`: `app_id` (FK, cascade),
  `project_version`, `needs` (TEXT, not null), `git_ref` (256), `git_commit_sha` (64), `source_file`, `source_hash`,
  `runtime_major_version`, audit columns and `version`; unique on `(app_id, project_version)`. `app_deployment`:
  `app_instance_id` (FK, cascade), `app_version_id` (FK, cascade: deleting a version takes its deployment history along; a version in use is refused before),
  `provider`, `provider_deployment_id`, `url` (2048), `status`, `error_message`, `metadata` (JSON through `MapWrapper`),
  `created_by`, `created_date`, `finished_date`, `version`. `app_instance.current_app_deployment_id` points at the
  current deployment with `fk_app_instance_current_app_deployment` (`ON DELETE SET NULL`); deleting an instance or an app
  cascades to its deployments and versions.
- **Enums** are stored as ordinals, so append only: `AppDeploymentStatus { QUEUED, BUILDING, READY, FAILED, CANCELED }`
  (`isTerminal()` is true for the last three) and `AppDeploymentProviderType { VERCEL, EXTERNAL, DEPLOY_HOOK, BYTECHEF }`. The
  provider type is persisted by ordinal (`app_deployment.provider INT`, no check constraint), so values are only ever
  appended; `DEPLOY_HOOK` is ordinal 2 and needed no changelog. GraphQL `AppDeploymentProviderType`, the REST and CLI
  `AppDeploymentProvider` and the client's labels mirror it.
- **A deployment is never updated after a terminal status.** `AppDeploymentService.create` sets `finished_date` for a
  terminal status; `updateStatus` is the only mutation and refuses a terminal row with 409 `APP_DEPLOYMENT_TERMINAL`. The status sweep
  and the provider-driven paths write through it (and through `AppDeploymentService.cancel`, which decides on the row it
  writes).
- **`AppDeploymentFacade`** (`AppDeploymentFacadeImpl`, `@Transactional`, `@ConditionalOnEEVersion`). It composes
  `AppVersionService`, `AppDeploymentService`, `AppInstanceService` and `AppService` and uses no repository.
  - `getDeployments(appInstanceId, limit)`: `hasPermission(#appInstanceId, 'AppInstance', 'APP_VIEW')`, newest first,
    each row marked `current` when it is the instance's pointer. Works on a switched-off instance: its history is kept.
  - `getCurrentDeployment(appInstanceId)`: `APP_VIEW` on the instance; reads only the pointed row and its version. A
    deployment that belongs to another instance is treated as no current deployment and logged at WARN.
  - `recordDeployment(appInstanceId, gitCommitSha, url)`:
    `hasPermission(#appInstanceId, 'AppInstance', 'APP_DEPLOY')`. In one transaction it refuses an instance run by
    ByteChef (400 `BYTECHEF_HOSTING_NOT_ALLOWED`) and a preview (`APP_PREVIEW_NOT_SUPPORTED`), takes the app version of
    the instance's project version (404 `APP_VERSION_NOT_FOUND` without one), writes a `READY` `EXTERNAL` deployment with
    the commit, marks it current and publishes `APP_DEPLOYMENT_COMPLETED`. It never creates a version.
  - `getDeployment(appInstanceId, appDeploymentId)` (`APP_VIEW`) and `isDeploymentProviderAvailable(hostingTarget)`.
- **Normalisation, in the facade so GraphQL and REST agree.** Blank `gitCommitSha` and `url` mean absent, and both are
  trimmed (a trailing newline from `git rev-parse` is dropped).
- **URL rule.** A non-null url must parse as a non-opaque `java.net.URI` with a host and the scheme `http` or `https`,
  otherwise 400 `APP_DEPLOYMENT_URL_INVALID`; the message does not echo the input. The check runs before any service call.
- **List limit.** `DEFAULT_LIST_LIMIT = 50`, `MAX_LIST_LIMIT = 200`; a limit outside 1..200 is 400
  `APP_LIST_LIMIT_INVALID`, checked in the facade before any read and passed to the repositories as a `Limit`.
- **GraphQL** (`AppDeploymentGraphQlController`, no `@PreAuthorize` of its own, at most one facade call per field):
  query `appReleases(appInstanceId, limit: Int = 50)` and `appVersions(appId)`; mutations `retryAppRelease(appInstanceId)`
  and `cancelAppRelease(appInstanceId, appReleaseId)`; fields `AppInstance.deployments(limit)` and `AppInstance.currentDeployment` (null without a
  facade call when the instance has no pointer). `metadata` is not exposed.
- **Management REST** (`AppReleaseApiController`, tag `app-release`): `GET|POST /app-instances/{id}/releases`
  (`getAppInstanceReleases`, `recordAppInstanceRelease`), `POST /app-instances/{id}/releases/retry`,
  `GET /app-instances/{id}/releases/{releaseId}` and `POST /app-instances/{id}/releases/{releaseId}/cancel`; the list
  takes an optional `limit`. They are allowed outside DEVELOPMENT: they never call `requireDevelopment`, because CI
  records what it released to STAGING and PRODUCTION with a key of that environment. The routes still resolve
  `X-Environment` and call `AppEnvironmentScope.requireInEnvironment`, so an instance of another environment is 404. No
  REST operation lists versions.
- **CLI.** See **CLI, template and plugin**. `AppDeploymentFacade` is the only server entry for it.
- **UI** (`client/src/pages/automation/apps`): the releases list (`AppReleasesList`) in the panel of a deployed app
  (`DeployedAppPanel`), opened from the Apps tab of a project deployment. `canDeploy` offers Cancel there, and Retry of
  a failed release on the row of the Apps tab (`ProjectDeploymentApps`). The list shows version, status, provider, who
  recorded it, created and finished time and the URL (a link only for `http` and `https`), shows a failed deployment's
  error, starts at 50 rows and offers "Show more" (100, 200). An empty list says "No releases yet". The deployment
  settings dialog is described in **Provider-driven deployments**.

## Provider-driven deployments

Phase 6. The hosting providers can deploy a version to an instance, report its status and cancel it. Moving a
project deployment to a version, switching an instance on and retrying queue a release (`AppReleaseQueue`), and
`AppReleaseStarter` starts it at the provider. Cancel, the status sweep and the settings work. `recordDeployment` never calls a provider and works on any
hosting target except `BYTECHEF`, for which no provider is ever resolved. Nothing here was run against a real Vercel account: the Vercel component and provider are built from the
documented API and tested with mocks, and the deploy hook provider is tested with mocks while the reference agent is
tested on its own in the SDK's tests.

- **The SPI** (`automation-app-api`, package `com.bytechef.ee.automation.app.deployment`). `AppDeploymentProvider`:
  `getHostingTarget()`, `getDeploymentConnectionComponentName()`, `deploy(ProviderDeploymentRequest)`,
  `getDeployment(ProviderDeploymentRef)`, `cancel(ProviderDeploymentRef)` and `validateDeploymentSettings(settings,
  environment)` (default no-op; throws `AppDeploymentSettingsException`). Records: `ProviderDeploymentRequest`
  (`connectionId`, `deploymentSettings`, `gitRef`, `gitCommitSha`, `environment`, nullable `versionName`),
  `ProviderDeploymentRef` (`connectionId`, `deploymentSettings`, `providerDeploymentId`; no environment) and
  `ProviderDeployment` (`id`, `status`, `url`, nullable `errorMessage`, the failure reason). Providers are `@Component
  @ConditionalOnEEVersion` beans, resolved through `ObjectProvider<AppDeploymentProvider>#orderedStream` by hosting
  target in `AppDeploymentSynchronizer`; nothing injects a provider directly, so the app starts without one. Both
  providers run their component actions through `ActionDefinitionFacade.executePerform` inside
  `SecurityUtils.runAsSystem` (the facade already authorized `APP_DEPLOY`, and the sweep has no user), with the
  instance's deployment connection as the component's connection. Deploy passes the environment ordinal, status and
  cancel pass null.
- **Selection.** By the instance's hosting target: `VERCEL` uses the Vercel provider (deployment provider `VERCEL`),
  `SELF_HOSTED` the deploy hook provider (`DEPLOY_HOOK`). Without a provider for the target, or without a deployment
  connection on the instance, nothing can be deployed (409 `APP_DEPLOYMENT_PROVIDER_UNAVAILABLE`). The connection component each provider needs is `vercel` and `httpClient`.
- **`AppDeploymentFacade.cancel`** (`hasPermission(#appInstanceId, 'AppInstance', 'APP_DEPLOY')`, no environment
  restriction, `@Transactional(propagation = NOT_SUPPORTED)`, so no transaction is held across a provider call).
  - `AppDeploymentService.create` allows one `QUEUED` or `BUILDING` row per instance, under a lock on the `app_instance` row
    (409 `APP_DEPLOYMENT_IN_PROGRESS`). Recording (a terminal `READY` row) is allowed while one runs.
  - `AppDeploymentSynchronizer` applies a provider's answer in a separate transaction: `QUEUED`, `BUILDING`, `READY` (which
    marks the deployment current and publishes `APP_DEPLOYMENT_COMPLETED`, the path `recordDeployment` uses) or `FAILED`. A
    provider URL that is not absolute http(s) is ignored. It never writes over a terminal row. Audit events:
    `APP_DEPLOYMENT_FAILED`, `APP_DEPLOYMENT_CANCELED`; `AppReleaseStarter` publishes `APP_DEPLOYMENT_INITIATED`.
  - **Cancel** (`cancel(appInstanceId, appDeploymentId)`): a deployment of another instance is 404
    `APP_DEPLOYMENT_NOT_FOUND`; a terminal one is 409 `APP_DEPLOYMENT_TERMINAL`. With a provider id the facade asks the
    provider first (a provider failure is 502 `APP_DEPLOYMENT_PROVIDER_FAILED` naming only the deployment id, and the row
    stays as it was), then writes `CANCELED`. A `QUEUED` row with no provider id is canceled with no provider call. The
    decision is taken on the row that is written: `AppDeploymentService.cancel(id, handledProviderDeploymentId)` loads
    the row once and writes `CANCELED` on that same entity, so its `@Version` guards the decision; a row that gained a
    provider id the caller did not cancel writes nothing and the facade tries again. The facade repeats the sequence
    (read, provider cancel, write) up to 3 times, also on an `OptimisticLockingFailureException`, and then answers 409
    `APP_DEPLOYMENT_IN_PROGRESS`. When the instance's connection is missing or of another component, or no provider bean
    exists for the row's provider type, the deployment is canceled locally with no provider call (logged at WARN)
    rather than left running.
  - **The compensating cancel** (`AppDeploymentSynchronizer.cancelAtProvider`, `NOT_SUPPORTED`, best effort, class name only
    logged) runs when the sweep fails a row at its deadline and the row has a provider id.
- **The status sweep** (`AppDeploymentStatusJob`, `@Scheduled(cron = "${bytechef.app.deployment.poll-cron:...}")`). For
  every `QUEUED` or `BUILDING` deployment with a provider id it asks the provider (`getDeployment`) on `appExecutor` and
  applies the answer. It is registered everywhere but **needs `appExecutor` and does nothing without it** (`appExecutor`
  exists only when `bytechef.app.execution.concurrency-limit` is set, which only `server-app`'s yml does), so in any
  other app a provider deployment is never advanced: it stays `BUILDING` and blocks the instance until it is canceled.
  On coordinator nodes the ShedLock lock `pollAppDeployments` lets one node sweep at a time. It expires after 10
  minutes, so a node that dies while it holds the lock delays the next sweep by at most that, and a longer sweep can
  overlap with another node's, which does no harm. Other nodes sweep without the lock.
  Each tenant is swept under its own `TenantContext`; a failing tenant is logged and skipped, one failing deployment is
  logged by class name without stopping the others, and a sweep waits for its calls at most 5 minutes so sweeps do not
  overlap. A row older than `bytechef.app.deployment.timeout` (`30m` in the yml; 30 minutes also when it is unset or not
  positive, so a deployment cannot wait forever) is failed with "The deployment did not finish within 30 minutes"
  without asking the provider for its status, and the provider is then asked to cancel it. A started release without a
  provider id fails after 5 minutes (`MAX_ANSWER_WAIT`) with a message that the provider may still have accepted it; the
  Vercel create call itself gives up after 30 seconds. A connection of the wrong component fails the row without a
  provider call. `bytechef.app.deployment.poll-cron` defaults to `*/30 * * * * *`.
- **Deployment connection and settings on the instance** (`app_instance.deployment_connection_id` and
  `deployment_settings`, both from the Phase 1 changelog; no foreign key on the connection).
  `AppInstanceFacade.updateAppInstanceDeploymentSettings(id, deploymentConnectionId, deploymentSettings)` needs
  `APP_MANAGE` on the instance and, when a connection is given, `CONNECTION_EDIT` on it and its ownership (the caller
  owns the connection or is a tenant admin), the rule of renaming or replacing a connection's credentials. It applies to
  every submitted connection id, the current one included; clearing needs no ownership. Setting needs an automation
  connection of the instance's workspace and environment (400 `APP_CONNECTION_NOT_BINDABLE` otherwise); then, **only
  when a provider exists for the instance's hosting target** (without one the save succeeds after the bindable check),
  the connection must be **of the provider's component** (400 `APP_DEPLOYMENT_SETTINGS_INVALID`, the message naming only
  the component), and the provider's `validateDeploymentSettings` must accept the settings (the same 400 with the
  provider's message, which carries key names and fixed text only). A null connection with null or empty settings
  **clears** both (no bindable or provider checks, audited without a connection id); a null connection with settings is
  400. Settings are a JSON object of at most 64 KB, like the configuration. While a deployment is in progress the update
  is refused with 409 `APP_DEPLOYMENT_IN_PROGRESS`: it takes the same `FOR UPDATE` lock on the instance row as `deploy`
  and holds it until the settings commit. Changing the instance's hosting target clears the connection and the settings,
  and is refused with the same 409 while a release waits or runs. **The settings are not secrets** and are readable by
  anyone who can view the instance, like the configuration; the credential lives in the connection, which deploy only
  uses. The deployment connection is a connection usage: `AppDeploymentConnectionUsageChecker` names `app '<app>'
  instance '<instance>' (deployment)`, so the connection cannot be deleted while an instance uses it.
- **The required component is enforced in five places**, so that no path hands a stored connection of another component
  to a provider: on save (400), at deploy start (the row fails with "The deployment connection does not belong to the
  component the hosting provider uses", no provider call), in the facade `cancel` (no provider call; the row is canceled
  locally), in `AppDeploymentSynchronizer.cancelAtProvider`, the compensating call on an already terminal row (it skips
  the provider and logs), and in the sweep (the row is failed, no `getDeployment`). A connection of the wrong component
  is never handed to a provider.
- **The failure reason.** A provider reports a failure as `ProviderDeployment.errorMessage` with status `FAILED`.
  `AppDeploymentSynchronizer` stores "The hosting provider reported that the deployment failed: <reason>" in
  `error_message`, with the reason's control, format and line or paragraph separator characters (`Cc`, `Cf`, `Zl`, `Zp`)
  replaced by a space, trimmed, and cut to 500 characters without splitting a surrogate pair; a blank or null reason
  stores only the fixed text. The reason is provider-supplied text, sanitized and bounded but not redacted. **Exception
  messages never reach stored text**, logs or responses: a provider exception becomes one of the fixed messages, and
  logs carry its class name only. `AppDeploymentStartException` picks the message of a release that cannot start: a
  refused connection (Vercel 401 or 403), a missing git ref (Vercel needs one) or a project the provider does not find
  (404); everything else gets a general one. The UI renders the text as plain text.
- **Vercel.** The `vercel` component (`server/libs/modules/components/vercel`, connection `BEARER_TOKEN`, no connection
  test) on `https://api.vercel.com`, with an optional `teamId` query: `listProjects` (`GET /v10/projects`, follows the
  pagination token up to 50 pages), `createDeployment` (`POST /v13/deployments`, GitHub git source only),
  `getDeployment` (`GET /v13/deployments/{id}`) and `cancelDeployment` (`PATCH /v12/deployments/{id}/cancel`).
  Deployment actions return `{id, url (https:// prepended), state, errorCode, errorMessage}`. Settings keys:
  `projectId` (required), `repository` (required, exactly `owner/name`, one trailing `.git` stripped), `teamId` and
  `target` (`production` or `preview`). The version needs a git ref. Target rule: a PRODUCTION instance deploys to
  `production` by default and may choose `preview`; DEVELOPMENT and STAGING deploy `preview`, and `target=production`
  on them is rejected ("Only a PRODUCTION app instance may deploy to the Vercel production target"). State mapping:
  `QUEUED` to QUEUED; `INITIALIZING` and `BUILDING` to BUILDING; `READY` to READY; `ERROR` to FAILED (reason
  `errorCode: errorMessage`); `CANCELED` and `DELETED` to CANCELED; absent or unknown to BUILDING (unknown values are
  logged, cut to 40 characters). Provider failures are `VercelDeploymentException` with fixed text and no cause.
- **The deploy hook** (`SELF_HOSTED`). ByteChef calls an HTTP endpoint the customer runs, through the HTTP Client
  component (`post` and `get`, `fullResponse`, JSON, redirects off, 10 s timeout) with the deployment connection for
  authorization (typically Bearer Token). Protocol: `POST {deployUrl}` with `{environment, gitRef?, gitCommitSha?,
  version?}` (a git ref or a commit is required) answers 2xx with a JSON object whose `id` is a string or any integer
  (at most 256 characters, not only dots); `GET statusUrl` answers `{status, url?, errorMessage?}` with `status` one of
  `QUEUED`, `BUILDING`, `READY`, `FAILED`, `CANCELED` or `CANCELLED` (case-insensitive; missing or unknown means
  BUILDING); `POST cancelUrl` with `{}` answers any 2xx. `url` is kept only when absolute http(s) with a host, no
  user-info and at most 2048 characters; `errorMessage` only for `FAILED`. A 404 on **status** fails the deployment
  with "The deploy endpoint no longer knows this deployment" (the agent forgot it after a restart); a 404 on deploy or
  cancel is an ordinary failure. Settings keys: `deployUrl` (required), `statusUrl` and `cancelUrl` (optional, each
  must contain `{id}`; defaults `{deployUrl}/{id}` and `{deployUrl}/{id}/cancel`). URL rules, checked on save and again
  at deploy: a string, absolute http(s) with a host, no user-info or fragment, at most 2048 characters; **https outside
  DEVELOPMENT**; `statusUrl` and `cancelUrl` on the same scheme, host and effective port as `deployUrl` (so the
  credential cannot be sent to another host); `{id}` may not appear in the authority; the provider id is
  percent-encoded as a path segment (everything but `A-Za-z0-9-_~`). Status and cancel check structure and origin only,
  because `ProviderDeploymentRef` has no environment; https is enforced at save and deploy. Failures are
  `DeployHookDeploymentException` with fixed text, no cause, nothing from the response.
- **The reference agent** (`sdks/frontend/automation/app/create/template/scripts/deploy-agent.mjs`, `npm run
  deploy-agent`, documented in the template's `AGENTS.md`). Node built-ins only, for one app on one machine. Configured
  by environment variables: `DEPLOY_AGENT_TOKEN` (required, at least 32 characters, never passed to the command),
  `DEPLOY_COMMAND` (required), `DEPLOY_AGENT_HOST` (default `127.0.0.1`), `DEPLOY_AGENT_PORT` (default 8787),
  `DEPLOY_AGENT_PUBLIC_URL` and `DEPLOY_AGENT_KILL_GRACE_MS` (default 10000). Every request needs `Authorization: Bearer
  <token>` (compared with `timingSafeEqual`; 401 with an empty body). `POST /` (16 KB limit, 413) validates
  `environment`, `gitRef`, `gitCommitSha` (7 to 64 hex characters) and `version` (strings of at most 255 characters
  without control characters; every field except the commit sha also must not start with `-`), answers 409 while a command runs, otherwise
  spawns `DEPLOY_COMMAND` through the shell and answers 202 `{id, status: BUILDING}`. **The request values reach the
  command only as the environment variables `BYTECHEF_ENVIRONMENT`, `BYTECHEF_GIT_REF`, `BYTECHEF_GIT_COMMIT_SHA` and
  `BYTECHEF_VERSION`**, never in its command string. `GET /{id}` answers `{id, status, url?, errorMessage?}` or 404;
  `POST /{id}/cancel` sends SIGTERM to the process group and SIGKILL after the grace period and answers 200 (also 200
  with the current state for a deployment that already ended). Exit code 0 is READY (with the public URL), anything
  else FAILED with `Exit code <n>`; the command's output is discarded. State is in memory (the last 100 deployments).
- **GraphQL** (`app.graphqls`; resolvers only delegate, the guards sit on the facades): mutations
  `cancelAppRelease(appInstanceId, appReleaseId)` (`APP_DEPLOY`) and `updateAppInstanceDeploymentSettings(id, input: AppInstanceDeploymentSettingsInput)` with
  `deploymentConnectionId: ID` and `deploymentSettings: Map`; `AppInstance` gains `deploymentConnectionId`,
  `deploymentSettings: Map!` and `deploymentProviderAvailable: Boolean!` (whether a provider bean exists for the hosting
  target; it ignores the connection, so the UI combines the two). GraphQL has no environment rule.
- **Management REST** (`openapi-management.yaml`). Every route works in every environment (`requireInEnvironment`):
  `POST /app-instances/{id}/releases/{releaseId}/cancel` (200), `GET /app-instances/{id}/releases/{releaseId}` and
  `PUT /app-instances/{id}/deployment-settings` (body `{connectionId?, settings: map<string,string>}`; no connection and
  no settings clears). `AppInstance` carries `deploymentConnectionId` and `deploymentSettings`. REST and CLI settings are
  string maps.
- **CLI** (`AutomationAppReleaseCommand`, `AutomationAppInstanceCommand`): `automation app release cancel
  [--release-id]` and `automation app instance deployment-settings`, which writes, clears
  or shows the connection and the settings. All of them work in every environment. `cancel`
  without an id cancels the single release in progress (exit 3 when there is none). Repeated `--setting` options are read from the parsed input, because Spring Shell
  returns only the first match.
- **UI** (`client/src/pages/automation/apps`). `AppInstanceDeploymentSettingsDialog`, opened by **Deployment settings**
  in the side panel of a deployed app (`DeployedAppPanel`, `APP_MANAGE` holders, not for an app run by ByteChef): a
  connection picker filtered to the provider's component, the Vercel fields (project id, team id, repository, target) or
  the deploy hook fields (deploy URL, status URL, cancel URL), a notice with every field disabled when
  `deploymentProviderAvailable` is false, and "Remove deployment configuration". Save keeps stored keys the form does
  not edit. The hosting target itself is changed in `AppInstanceDialog` (**Edit** in the same panel). The panel's
  releases have Cancel behind a confirmation, for `APP_DEPLOY` holders only. The releases and the rows of the Apps tab
  poll every 5 s while a release is `QUEUED` or `BUILDING` and stop otherwise. Server 400s reach the user through the
  global toast.

## Access scopes

`AppPermissionScope` and its provider (`automation-configuration-service`, EE) declare four scopes. The registry hands
them to the built-in roles by rank, and custom roles store scope names, so all four are selectable in the custom role
editor. Roles are per environment.

| Scope | Minimum built-in role | Gated today |
|-------|-----------------------|-------------|
| `APP_VIEW` | VIEWER | yes: reads of apps, instances, confirmed needs, the icon |
| `APP_USE` | VIEWER | yes: at sign-in and on every `/api/app/v1` call that carries a user token |
| `APP_DEPLOY` | EDITOR | yes: setting the draft's commit (on the app), and recording and canceling a deployment (on the instance); see **Versions and deployments** |
| `APP_MANAGE` | ADMIN | yes: every write, confirming needs, key rotation, configuration, icon, and sharing (see below); for an app itself the right is checked in Development |

`APP_USE` (sign in to and use an instance) is checked by the sign-in access check and by the per-call user check (see
**End-user sign-in**) rather than by a `@PreAuthorize` gate. `APP_DEPLOY` (versions and deployments, which hand out no
credentials) is gated by `AppDeploymentFacadeImpl`. No scope is exempt in `PermissionScopeRegistryTest.ShippedCatalog`
any more: `SCOPES_AWAITING_THEIR_GATES` is empty, and the test fails if a scope is added to it while it is gated. That
test scans source files that are not Gradle inputs, so run it with `--rerun`; a cached green result can be stale.

## Sharing

`AppSharingFacade` (`automation-app-api`; `AppSharingFacadeImpl` in `automation-app-service`) is the only way to change
who may use an instance: `setAppInstanceVisibility`, `grantAppInstanceAccess`, `revokeAppInstanceAccess` and
`getAppInstanceGrants`. An app has no sharing of its own: who sees it is decided by its project. GraphQL exposes them
through `AppSharingGraphQlController`; there is no management REST for sharing.

- **Who may share.** A caller who can see the project and is the instance's owner or a holder of `APP_MANAGE` on it (a
  tenant admin passes): `@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and
  (@permissionService.isResourceOwner('AppInstance', #appInstanceId) || hasPermission(#appInstanceId, 'AppInstance',
  'APP_MANAGE'))`. This is wider than projects and connections (owner or tenant admin) so that an instance whose owner
  has left can still be managed by a workspace admin. The grant listing uses the same guard, so a plain user cannot
  learn who else was given access.
- Every call passes the instance's `workspaceId`; an instance that does not belong to it answers
  `APP_INSTANCE_NOT_FOUND`.
- **A grantee must be a member of the instance's workspace.** A non-member and a non-existent user fail with the
  same message, so user ids cannot be enumerated. Revoking skips the membership check so a grant held by someone who
  has left can still be removed. Granting is idempotent.
- Only `PRIVATE` and `WORKSPACE` are accepted (`APP_VISIBILITY_UNSUPPORTED` otherwise).
- **Narrowing to PRIVATE deletes the resource's grants** (the project behavior; connections keep theirs so that
  demoting restores the audience). Deleting an instance deletes its grants too.
- Audit events through `AppAuditPublisher`: `APP_INSTANCE_VISIBILITY_CHANGED`, `APP_INSTANCE_ACCESS_GRANTED`, `APP_INSTANCE_ACCESS_REVOKED` (data: the user id,
  the visibility and `previousVisibility`; instance events add `appInstanceId`). All four facade methods are listed in
  `AuditDataContractTest`.
- Client: `AppInstanceShareDialog` (instance Share button, shown where the existing `APP_MANAGE` check passes, so an
  owner without `APP_MANAGE` is allowed by the server but sees no button).

## Member removal

`AppWorkspaceUserRemovalListener` handles `WorkspaceUserRemovedEvent` in the removing transaction. For the removed user
it revokes their `"AppInstance"` grants on the instances of that workspace (`ResourceGrantService.revokeUserGrants`);
what they see of the apps goes with their access to the projects. It changes neither owner nor visibility. For each
PRIVATE instance the removed member owned there it publishes `APP_INSTANCE_OWNER_LEFT`: once the owner has left, a
workspace admin no longer passes `APP_MANAGE` on a PRIVATE instance (visibility is a precondition), so only a tenant
admin can manage it, and the event lets them find it. A WORKSPACE-visible instance needs nothing: every workspace admin
holds `APP_MANAGE`.
Reassigning an owner is not built. There is no test of the listener's Spring wiring, only a unit test with mocks.

## Instance configuration

`app_instance.configuration` holds a JSON object per instance, exposed as `AppInstanceDTO.configuration`, GraphQL
`AppInstance.configuration: Map!` and management REST `AppInstance.configuration`. 

- Set through `AppInstanceFacade.updateAppInstanceConfiguration(id, configuration)` (GraphQL
  `updateAppInstanceConfiguration`) or the four-argument `updateAppInstance` (management `PATCH`, one transaction with
  the other fields; absent or null keeps the stored value, an empty object clears it). Both need `APP_MANAGE` on the
  instance.
- The parameter is `Object` so the facade itself refuses anything that is not a JSON object
  (`APP_INSTANCE_CONFIGURATION_INVALID`, 400) and anything over 64 KB of serialized UTF-8 JSON
  (`APP_INSTANCE_CONFIGURATION_TOO_LARGE`, 413), before any write.
- **Readable by anyone who can view the instance** (`APP_VIEW` plus the instance visibility), not only by managers.
  Audit data never carries the values: `APP_INSTANCE_UPDATED` lists `configuration` in `changedFields` and nothing
  else about it.
- **It must not hold secrets.** Credentials belong in connections that fill the app's needs. The management OpenAPI
  description and `AppInstanceConfigurationDialog` say the same.

## The icon

An app's icon is an image in ByteChef file storage, never a URL, so nothing loads an image from a host ByteChef does not
control. `AppFileStorage` (`automation-app-file-storage-api`; `AppFileStorageImpl`, built by
`AppFileStorageConfiguration` from `FileStorageServiceRegistry` and `bytechef.file-storage.provider`) wraps the core
`FileStorageService` in the directory `app_icons`; like `KnowledgeBaseFileStorage` it is called from facades, not
services. `app.icon` is a `FileEntry`.

- `AppFacade.updateAppIcon` (`APP_MANAGE`) reads at most 256 KB plus one byte and doesn't redraw anything. It decides
  the type from the content's magic bytes: PNG, JPEG or WebP. The user's file name and declared content type are never
  used; SVG, GIF and empty input fail with `APP_ICON_INVALID` (400), as does anything over 256 KB, before storage is
  touched. The file is stored under a name the storage provider makes unique
  (`storeFileContent(dir, name, content, true)`, so two apps never share a key on the AWS
  provider), then the previous file is deleted. `deleteAppIcon` and `deleteApp` delete the file too; a failed file delete
  is logged at WARN and does not fail the operation.
- Three facade methods read it: `getAppIcon` (`APP_VIEW`), `getAppInstanceIcon` for a running app and `getPortalAppIcon`
  for the portal. Each goes through `AppIcons.read`, which detects the type again from the stored bytes and refuses
  non-image bytes. A failure is logged at WARN with the id of the app and thrown again.
- Endpoint (`automation-app-rest`, `AppIconApiController`, session security, CSRF cookie token, not the API-key
  surface): `POST|GET|DELETE /api/automation/internal/apps/{id}/icon`; the POST takes a multipart field `file` and
  answers 204; the GET answers the image with the detected `Content-Type` and `X-Content-Type-Options: nosniff`, or
  404 when there is no icon.
- Read models expose only `hasIcon` (`AppDTO`, `AppInstanceDTO.AppSummary`, GraphQL `App`/`AppSummary`, management
  REST `App.hasIcon` and `AppInstance.appHasIcon`), never the `FileEntry`; a client builds the endpoint path from the
  app id. Changing the icon publishes `APP_UPDATED` with `changedFields: ["icon"]`.

**The browser redraws an icon before it uploads it** (`prepareAppIcon` in
`client/src/pages/automation/apps/appIcon.ts`), so the place in a photo is never sent.

- The dialog for editing an app is the only place that uploads one (`AppIconField`). "New App" has no icon field.
- A person can choose a PNG, JPEG or WebP of up to 50 MB and 64 million pixels. The first bytes decide the type, not the
  name.
- It uses `readPictureFile` and `preparePicture` of the viewer (`client/src/app-runtime/shared`) with steps of its own:
  at most 512 pixels on the longer side, then 256 when the result is above 256 KB. Only a picture that is still larger
  is refused. With `steps` a PNG is made smaller too; without them, as for files of rows, it is drawn only once.
- **Save** is blocked while a picture is prepared. A second choice, **Remove icon** and closing the dialog end the
  preparation. After 60 seconds (`shared/timeLimit.ts`) it fails, and the current icon stays.
- The dialog says when the current icon can't be loaded. For an app that ByteChef runs it also says when the icon has more
  than 16 million pixels (`MAXIMUM_SHOWN_PIXELS`), because the app doesn't show such an icon. The person has to upload it
  again. A running app says nothing on the page; the viewer writes one warning into the console of the browser.
- The limit of 256 KB is the server's. The server doesn't redraw, so a call of the endpoint without the dialog stores
  the original.

**A running app gets its icon** from `GET /api/automation/internal/bytechef-app-instances/{id}/icon`
(`ByteChefAppCallApiController`, `AppFacade.getAppInstanceIcon`). The two older routes don't fit: one needs `APP_VIEW`,
the other leaves out previews and apps that the portal doesn't show.

- The facade checks everything itself: `APP_USE` on the instance, then `authorizeWithoutCounting` (hosting target,
  `APP_MANAGE` in Development, the checks of a preview). Each refusal is the same 403. A switched-off app that isn't a
  preview gets 409 `APP_DISABLED`, a preview of an app that was removed from the draft 404 `APP_NOT_FOUND`.
- Unlike `getPublishedSource` it doesn't ask for a published version.
- 404 without an icon. The answer has the detected type, `nosniff`, `no-store` and `Cross-Origin-Resource-Policy:
  same-origin`.
- **It takes no place of the read limiter.** `AppFileReads` guards files of up to 10 MB with 4 places per person, and a
  logo would take one from the pictures of the same page. An icon has at most 256 KB, and the viewer asks once per run.
- A read is not in Activity, because it holds no data of a row.

**`AppIcon {size?}`** shows it on the page: 32, 64 or 128 pixels, `small` when nothing is said.

- `hasIcon` in the answer with the source goes into the worker as the last argument of `createWorkerSource` and
  `startApp`, after the code of the app, so the line numbers of errors don't move. Without an icon `AppIcon` returns
  `null`: no element, no request, no gap. So the assistant can place it without knowing whether an icon exists.
- The guide puts it into the title, not beside it. In a `Row` the icon and a title don't stand on one line.
- It is decorative: `aria-hidden`, no `alt`, and an empty place when it can't be loaded. The title names the app
  already.
- It takes the way of pictures (**Files of apps run by ByteChef**) as an element `appicon` with one attribute `icon`,
  the size. `loadIcon` names no app, so there is nothing to forge: the address has the viewer's own instance id. The
  code of the app gets neither the bytes nor the name of the app.
- The viewer asks the server once per run and answers each further `loadIcon` with a copy. The frame asks once for all
  `AppIcon`s and decodes once, at 256 pixels. That bitmap isn't counted in the 64 MB of drawings.
- With forced colors and a dark scheme the drawing gets a white ground, because a dark see-through logo can't be read
  there.

**A new icon is seen when the app is opened again,** in every environment and without publishing, because the icon
belongs to the app and not to a version. The portal can show the old one for five minutes (`max-age=300`). Promotion
moves nothing, and export, import and Git leave the icon out (**Carrying apps with their project**).

## App Portal

Phase 7 (design Design 2, "portal"). The portal lists the apps a signed-in member may open, per environment, and lets
them launch an instance. It exists in EE only; CE has no `automation-app` modules.

- **Schema.** `20261116000002_automation_app_portal.xml` (changeset `20261116000002-1`, its own commit): `app_favorite`
  (primary key `user_id, app_id`; foreign keys to `app` and `user`, both `ON DELETE CASCADE`; `idx_app_favorite_app`) and
  `app_instance_usage` (primary key `user_id, app_instance_id`; foreign keys to `app_instance` and `user`, both
  `ON DELETE CASCADE`; `use_count` defaults to 0; `last_used_date`; `idx_app_instance_usage_app_instance`). `app.category_id`
  (foreign key `fk_app_category` to the global `category` table) and `app.portal_discoverable` came with Phase 1; no column
  was added. The two repositories are `JdbcClient` classes (the composite key has no Spring Data JDBC precedent) with the
  `ResourceGrantServiceImpl` dialect split: `ON CONFLICT` on PostgreSQL, UPDATE then `INSERT ... WHERE NOT EXISTS`
  elsewhere. The non-PostgreSQL path has no test.
- **The rule.** `AppPortalFacade.getPortalApps(environment)` (`isAuthenticated()`; GraphQL `portalApps(environmentId)`)
  lists an instance only when all of these hold: its app is `ACTIVE` and `portalDiscoverable`; the instance is not a
  preview; it has a non-blank URL or, for an app run by ByteChef, a deployed version with a source outside Development;
  the instance lives in a workspace the caller belongs to (checked against the instance's workspace, not the app's; a
  tenant admin counts as a member of every workspace); it is visible to the caller
  (`ResourceVisibilityResolver.filterVisibleIds("AppInstance", ...)`, so a PRIVATE instance needs a grant or the
  creator); and the caller holds `APP_USE` in the instance's own workspace and environment (memoized per workspace and
  environment). `AppKeyAccess.isAllowed` is applied too: the instance is in the version, switched on, and its project
  deployment is on. An instance has no status of its own. This is the set-wise form of the sign-in check
  `hasResourceScope(id, "AppInstance", "APP_USE")` run by `AppInstanceClientAccessChecker`, built from the same
  primitives, and `AppPortalFacadeIntTest` (automation-app-graphql, the real EE `PermissionServiceImpl`) compares the
  two for every user (a tenant admin and an anonymous caller included), both environments and every instance: listed
  must equal "sign-in allows it" plus the portal-only conditions (discoverable, URL or source, environment). If the two
  ever diverge that test fails. Instances with `user_auth_mode` NONE are listed under the same rule even though sign-in
  does not apply to them (`APP_USE` and visibility still decide).
- **What an entry carries.** A card (`PortalAppDTO`, GraphQL `PortalApp`) is one app: id, name, description, `categoryId`,
  `categoryName`, `hasIcon`, `favorite`, `lastUsedDate` (latest over its instances) and its instances; there is no owner
  and no project. An instance entry (`PortalAppInstanceDTO`, `PortalAppInstance`) carries id, name,
  `workspaceId`, `workspaceName`, `url`, the caller's `lastUsedDate` and `useCount`. A card appears also when the caller cannot see
  the app's project. Apps sort by name
  (case-insensitive) then id; instances by workspace name, name, id. Favorites and usages are two bulk queries;
  category names are one `getCategories` call for the cards in the portal only.
- **Favorites.** `setAppFavorite(appId, favorite)` (`isAuthenticated()`) is per user and app. Adding runs the portal rule
  over the app's instances; an app with no usable instance, or an unknown one, answers the same 404 `APP_NOT_FOUND` "App
  <id> not found". Removing needs no lookup and is idempotent. A favorite of an app that left the portal stays stored but
  its card does not come back (favorites are read only for the apps in the listing).
- **Launches.** `recordAppLaunch(appInstanceId)` is guarded by `hasPermission(#appInstanceId, 'AppInstance', 'APP_USE')`
  and then requires the instance to pass the portal rule; an instance outside the portal throws
  `AuthorizationDeniedException("Access Denied")`, exactly what the guard answers for an unknown or unusable id, so a
  caller cannot tell a hidden instance from a missing one (the drift test compares the two answers through the real
  guard). The count is one atomic upsert (`use_count = use_count + 1`).
- **Last-used touch.** `AppExecutionFacadeImpl.getCurrentUser` (the `/me` call) calls
  `AppInstanceUsageService.touchLastUsedDate` for the signed-in user. The throttle is in the database:
  `AppInstanceUsageServiceImpl.TOUCH_THROTTLE` (15 minutes), an upsert that writes only `WHERE last_used_date < cutoff`
  and inserts a count-0 row when none exists, so it holds across a cluster. It runs `REQUIRES_NEW` and the facade catches
  any `RuntimeException` and logs the class name at WARN, so it cannot fail `/me`. It never changes `use_count`.
- **Member removal.** `AppWorkspaceUserRemovalListener` also deletes the removed user's usage rows for the instances
  living in that workspace and their favorites of the apps those instances belong to, in the removing transaction.
- **The icon.** `AppPortalFacade.getPortalAppIcon(appId)` (`isAuthenticated()`) serves the icon when the app has a usable
  instance in any environment of the caller's reach (the same computation as the listing). An unknown app, an app outside
  the portal and an app without an icon all answer an empty `Optional`, so the endpoint
  `GET /api/automation/internal/portal/apps/{id}/icon` (`AppPortalApiController`, session security, no guard of its
  own) answers a bodiless 404 for all three. Headers: the detected `Content-Type` (PNG, JPEG or WebP, decided from the
  stored bytes by the shared `AppIconType`), `X-Content-Type-Options: nosniff` and `Cache-Control: max-age=300, private`.
  The admin endpoints `POST|GET|DELETE /api/automation/internal/apps/{id}/icon` are in **The icon**.
- **Writing the category and the flag.** `createApp` and `updateApp` (`APP_MANAGE` in Development) take `category` and
  `portalDiscoverable`; no separate publishing scope exists, and the flag may be set in any app status (the listing
  still requires `ACTIVE`). `category` is `{id?, name?}`: an id attaches that existing global category and ignores the
  name; a name without an id attaches the category of that trimmed name, creating it when missing (over 256 characters
  is 400 `APP_FIELD_TOO_LONG`); an unknown id is 400 `APP_CATEGORY_INVALID`, checked before anything is stored. On
  create an absent category means none. On update null keeps it, and a blank name without an id clears it;
  `portalDiscoverable` null keeps the flag. Each is written only when it changed. `getAppCategories(workspaceId)`
  (`hasPermission(#workspaceId, 'Workspace', 'APP_VIEW')`, GraphQL `appCategories`) returns `{id, name}` for the
  categories of the apps in that workspace the caller can see; a portal member needs no such query because cards carry
  `categoryName`.
- **Surfaces.** GraphQL (`app.graphqls`): query `portalApps(environmentId: ID!): [PortalApp!]!` and `appCategories`;
  mutations `setAppFavorite(appId, favorite): Boolean!` and `recordAppLaunch(appInstanceId): Boolean!`
  (`AppPortalGraphQlController`, no guard of its own); types `PortalApp` and `PortalAppInstance`; `AppCategoryInput`, and
  `category` and `portalDiscoverable` on `AppInput` (absent flag means false) and `AppUpdateInput` (absent means
  unchanged); `App` exposes `categoryId` and `portalDiscoverable`. Management REST: `AppInput` and `AppUpdate` gained
  `category` (`AppCategory {id, name}`) and `portalDiscoverable`; there is no REST category list and no REST portal
  listing. The CLI has no command that updates an app, so an app is shown in the portal from the client only.
- **Client** (`client/src/pages/automation/portal`): route `automation/portal` (`PrivateRoute` ADMIN and USER,
  `EEVersion`) and an "App Portal" entry in the logo menu below Approval Tasks (`AppSidebarModeSelect`), shown in EE
  only and to any member (no scope gate). The page has a search box and a category filter (built from the returned
  cards: "All categories", names A to Z, "Uncategorized" only when a card has none, hidden when no card has a category;
  it combines with search and "Clear filters" resets both) and the sections Favorites, Recently used (newest first,
  `RECENTLY_USED_LIMIT` 6) and All apps, each omitted when empty; with no cards it shows "No Apps Yet". The environment
  is the current one from `useEnvironmentStore`. Launching ("Open", or an instance row in `PortalInstanceSelect` when
  the app has several) opens the tab synchronously in the click handler with `window.open(url, '_blank',
  'noopener,noreferrer')` for an `http` or `https` URL only (the normalised `new URL(url).href`; other schemes are a
  disabled row and nothing renders as a link), then calls `recordAppLaunch` in the background; its failure changes
  nothing beyond the global toast. Favorites are optimistic with rollback on error. Icons load from the portal icon
  endpoint when `hasIcon`, with a glyph fallback; every server string renders as plain text. The app dialog
  (`AppDialog`) has the category (`CategoryFormField`, creatable, fed by `appCategories`; an existing one is sent as
  `{id}`, a typed one as `{name}`, and an untouched one is omitted on update), the "Show in App Portal" switch and the
  icon upload when an app is edited (`AppIconField`: type read from the first bytes, redrawn, then applied after the save, see
  **The icon**; a per-app version query string refreshes the preview after a change).
- **Audit.** Publishing and unpublishing are audited; favorites and launches are deliberately not. See **Audit,
  metrics and the Activity tab**.

## Audit, metrics and the Activity tab

Phase 8. What an operator can see about an app after the fact.

### Audit events

`AppAuditEvent` (37 names) through `AppAuditPublisher`; every payload also carries `appId`, added by the publisher.
`APP_PLAN_SAVED`, `APP_SOURCE_SAVED`, `APP_SOURCE_UNDONE` and `APP_SOURCE_ACKNOWLEDGED` are recorded only after
the commit (`publishAfterCommit`, never called from an `afterCommit` callback).
Every guarded write of `AppFacadeImpl`, `AppInstanceFacadeImpl`, `AppDeploymentFacadeImpl`, `AppSharingFacadeImpl`,
`AppConfirmedNeedsFacadeImpl`, `AppPreviewFacadeImpl`, `AppDraftFacadeImpl`, `ByteChefAppBuilderFacadeImpl` and `ByteChefAppSourceFacadeImpl` is listed in `AuditDataContractTest` (server-app).

| Area | Events |
|------|--------|
| App | `APP_CREATED`, `APP_UPDATED`, `APP_REMOVED`, `APP_RETURNED`, `APP_DELETED`, `APP_ACTIVATED`, `APP_SUSPENDED`, `APP_ARCHIVED` |
| Portal | `APP_PUBLISHED_TO_PORTAL`, `APP_UNPUBLISHED_FROM_PORTAL` |
| Instance | `APP_INSTANCE_CREATED`, `APP_INSTANCE_UPDATED`, `APP_INSTANCE_ENABLED`, `APP_INSTANCE_DISABLED`, `APP_INSTANCE_DELETED`, `APP_SECRET_KEY_ROTATED`, `APP_USER_AUTH_CHANGED` |
| Deployment | `APP_DEPLOYMENT_INITIATED`, `APP_DEPLOYMENT_COMPLETED`, `APP_DEPLOYMENT_FAILED`, `APP_DEPLOYMENT_CANCELED` |
| Needs | `APP_NEEDS_PROPOSED`, `APP_NEEDS_PROPOSAL_DISCARDED`, `APP_NEEDS_CONFIRMED`, `APP_NEED_WITHDRAWN`, `APP_PREVIEW_CHOICES_SET` |
| Sharing | `APP_INSTANCE_VISIBILITY_CHANGED`, `APP_INSTANCE_ACCESS_GRANTED`, `APP_INSTANCE_ACCESS_REVOKED` |
| Draft | `APP_PLAN_SAVED`, `APP_SOURCE_DRAFT_SET`, `APP_SOURCE_SAVED`, `APP_SOURCE_UNDONE`, `APP_SOURCE_ACKNOWLEDGED`, `APP_DRAFT_NEEDS_UPDATED`, `APP_DRAFT_COMMIT_SET`, `APP_DRAFT_ACCEPTED`, `APP_DRAFT_RESTORED` |
| Member removal | `APP_INSTANCE_OWNER_LEFT` |

- **Portal events.** `APP_PUBLISHED_TO_PORTAL` is published by `createApp` when the app is created discoverable and by
  `updateApp` when `portalDiscoverable` turns on; `APP_UNPUBLISHED_FROM_PORTAL` by `updateApp` when it turns off. They
  come in addition to the `APP_CREATED` and `APP_UPDATED` payloads, not instead of them.
- **Payloads.** `APP_CREATED` carries `name`, `kind`, `projectId`, `portalDiscoverable` and `categoryId` when a
  category is attached; `APP_REMOVED` carries `projectId`. `APP_UPDATED` lists `changedFields` (`name`, `description`, `icon`, `categoryId`, `portalDiscoverable`) and
  carries the new `name`, `portalDiscoverable` and `categoryId` for the fields that changed; **`categoryId` is absent
  when the category was cleared** (the field is in `changedFields`, the key is not in the payload). Instance events carry
  `appInstanceId`; `APP_INSTANCE_UPDATED` lists field names only. Deployment events carry `appInstanceId`,
  `appDeploymentId`, `appVersionId` and `provider` (`APP_DEPLOYMENT_COMPLETED` adds
  `projectVersion`). `APP_NEED_WITHDRAWN` carries `kind`, `key` and `needHash`.
  Versions have no event of their own: the publish of the project is recorded.
- **Plan event.** `APP_PLAN_SAVED` is published when `ByteChefAppBuilderFacade` stores a plan (`createApp`, `updatePlan`). It
  carries `projectId`, `sha256` of the stored plan text and `pendingWorkflowKeys`, the keys of the workflows still to be built,
  never a screen, a purpose or other text of the plan.
- **Draft events.** `APP_SOURCE_DRAFT_SET`, `APP_SOURCE_SAVED` and `APP_SOURCE_UNDONE` carry `assetFileId` and
  `sha256` of the source, never its text;
  `APP_DRAFT_ACCEPTED` the same and `needsSha256`, for a `STANDALONE` app only the latter; `APP_DRAFT_NEEDS_UPDATED` `needsSha256`
  and `accepted`; `APP_DRAFT_COMMIT_SET` `gitCommitSha` and, when there is one, `gitRef`;
  `APP_DRAFT_RESTORED` `projectId` and `projectVersion`. `APP_SOURCE_ACKNOWLEDGED`, published once per app whose unread
  source a publish confirms, carries `projectId` and `sha256` of that source. `APP_RETURNED` carries `name` and
  `projectId`.
- **No secrets.** A payload holds ids, names and field names, never a key, key hash or hint, token, connection
  parameter, configuration value or deployment setting. `AppAuditDataAssertions` (test helper in the `audit` package)
  walks every `publish` and `publishAfterCommit` call recorded on the mocked publisher, recursively, and fails on a key
  whose name contains `secret`, `hash`, `hint`, `token`, `password`, `credential`, `authorization`, `parameters`,
  `settings` or `configuration`, on a value containing a forbidden string the test supplied, and on any string shaped
  like an app key, a SHA-256 hash or a JWT. It runs in `@AfterEach` of `AppFacadeTest`, `AppInstanceFacadeTest`,
  `AppDeploymentFacadeTest` and `AppDeploymentStatusJobTest`, so every operation those classes drive is checked;
  `AppAuditDataSecretsTest` proves the helper itself rejects each case. A new event or payload key needs no change to
  pass it, but a new secret-bearing value does.
- **Deliberately not audited:** portal favorites and launches (`setAppFavorite`, `recordAppLaunch`), which are per-user
  bookkeeping rather than changes to a governed resource, listed in
  `AuditDataContractTest.UNAUDITED_GUARDED_METHODS`; reads. The user-facing event list is
  `docs/content/docs/platform/settings/audit-events.mdx`.

### Metrics

Both counters are built from an `ObjectProvider<MeterRegistry>` read in the constructor (so an app variant without a
registry starts cleanly), as `bytechef_connection_create` is, and are guarded: a failure to count is logged by exception
class name at WARN and never fails the deployment write or the token rejection.

- `bytechef_app_deployment`, tags `provider` (`AppDeploymentProviderType`) and `status` (`READY`, `FAILED` or
  `CANCELED`). Counted once per terminal deployment, in `AppDeploymentSynchronizer.countTerminal`, right after the
  terminal write (`markCurrent` for `READY`, which a recorded deployment and a provider `READY` both reach, `fail`,
  `cancel` and the provider-answer path). A terminal row is never written again, so it counts once; inside a transaction
  the increment is registered `afterCommit`, so a rollback counts nothing.
- `bytechef_app_user_token_rejected`, tag `reason`, counted in `AppUserTokenVerifier` where a rejection is created
  (`invalidToken` and `forbidden`). The reasons are fixed lower-case strings: `decoder_unavailable`,
  `validation_failed` (the decoder rejected the signature or a claim it validates), `undecodable`, `expired`, `issuer`,
  `tenant`, `client_unregistered` (the instance has no OAuth2 client), `audience`, `scope`, `subject`,
  `revocation_unavailable`, `revoked`, `user_inactive` (unknown or deactivated user) and `forbidden` (no `APP_USE`). A
  missing token is answered before the verifier and counts nothing. No id or URL is ever a tag.

### The Activity tab and the invocation log

The app page's Activity tab (`AppActivityTab`) shows the external invocation log of the app's **preview**, filtered by
`appId` and `appInstanceId`, in Development, with a User column. The calls of a deployed app are on the External
Invocations page of its environment, with the App filter.

- **Guard.** `ExternalInvocationLogFacade.getWorkspaceExternalInvocationLogs` needs a platform user holding
  `WORKFLOW_VIEW` on the workspace (not `EXECUTION_VIEW`). The tenant-wide `externalInvocationLogs` is `isTenantAdmin()`
  and passes no instance.
- **Instance filter.** `app_instance_id` is an extra `AND` next to the always-present `workspace_id` and
  `environment`, so it can only narrow. An unknown instance id, or one of another workspace, returns an empty page, not a refusal;
  the `appId` and `mcpServerId` arguments behave the same. Changing the instance remounts the list and starts at page 0.
- **User column.** `user_id` is written by every app writer from `AppPrincipal.userId()`. The facade resolves the
  distinct ids of a page with one `UserService.getUsers` call and shows first and last name, else the email, else the
  login; null for a key-only call and for a user that no longer resolves; the table shows `-` then. `UserService` is an
  `ObjectProvider` there because the same facade bean runs in the EE `execution-app`, which has no `UserService`, where
  `userName` is always null. Only the display value is exposed, never the login separately or the role.
- **Instance visibility.** A row of an app instance follows that instance's visibility: the workspace query shows it
  only when the caller may view the instance (workspace `APP_VIEW` in that environment and `AppInstance` visibility,
  so a PRIVATE instance's rows reach its owner and its grantees). A tenant admin is not restricted: they see every
  row of the workspace and environment, those of deleted instances and of PRIVATE instances without a grant included.
  Rows without an instance are unaffected. The facade asks the optional SPI `ExternalInvocationLogAppInstanceAccess`
  (log api; `AppInstanceInvocationLogAccess` in `automation-app-service`) for a `ViewableAppInstances`: `all()` for a
  tenant admin, otherwise `only(ids)` of the existing instances the caller may view. The repository filters in SQL
  before paging, so totals and pages count only visible rows. Without the SPI bean, instance rows are hidden; no
  shipped app serves the workspace query without it, since only `server-app` has the log GraphQL module and it always
  has Apps. The tenant-wide `externalInvocationLogs` is not filtered.

## Workflow needs

An app can run workflows through `/api/app/v1/workflows`. Design: `docs/superpowers/specs/2026-10-06-apps-workflows-and-sdk-design.md`.
Plan: `docs/superpowers/plans/2026-10-07-apps-workflow-bindings.md`. Code: `AppWorkflowExecutionFacade` (app-facing),
`AppWorkflowFacade` (admin, beside `AppFacade`), `AppWorkflowService`, `AppCallableWorkflowResolver`, tables
`app_workflow` and `app_workflow_run` (`20261007000001_automation_app_workflow.xml`).

- **What can fill a workflow need.** A **Call workflow** workflow (`workflow/newWorkflowCall` trigger) of an **enabled** project
  deployment in the instance's own workspace and environment, whose project deployment workflow is enabled. Webhook-triggered
  workflows never can; they stay public endpoints. A workflow of the app's own project needs no deployment: it runs in
  the instance's own project deployment. An agent is callable too but is no longer offered here (see **Agent needs**).
  `AppCallableWorkflowResolver` is the single definition of "callable" for
  confirming, listing and execution: the three paths cannot disagree about what a confirmed workflow means.
- **Identity of a confirmed workflow.** `(project_deployment_id, workflow_uuid)`, never a workflow id. Every call
  resolves the id again through `ProjectWorkflowService.fetchProjectWorkflowWorkflowId`, so a redeploy changes what runs
  with no new confirm. Do not cache the id or store it in the row: MCP pins a version, apps deliberately do not. The key
  follows `AppBindingKeys` and is unique per app also after `toFlatKey` normalisation.
- **Availability causes.** Deployment or workflow gone, deployment disabled, deployment workflow disabled, deployment in
  another workspace or environment, trigger no longer Call workflow, trigger `inputSchema` not readable JSON or not a
  JSON Schema networknt can compile (`AppWorkflowSchemas.checkReadable`, references resolved eagerly), malformed uuid: all make `AppCallableWorkflowResolver.resolve` return empty, so confirm (400 `APP_WORKFLOW_NOT_BINDABLE`), the
  fillable list, the admin list (`available: false`), the app-facing list and execute (409 `APP_WORKFLOW_UNAVAILABLE`)
  agree. Execute's `checkInput` and `getWorkflows`' unreadable-schema branch (`available: false`, label and description
  kept, schemas null) remain as defence in depth; do not remove them. Deleting another project's deployment is not
  blocked by a confirmed need on it (no FK, no `ConnectionUsageChecker`-style guard); the need just becomes unavailable.
- **200/202 contract.** `POST /workflows/{key}` waits up to `waitSeconds` (omitted: `bytechef.app.workflow.default-wait`,
  30 s; allowed `0..max-wait`, 60 s, else 400 `APP_WORKFLOW_INPUT_INVALID`; `0` reads the job's state without waiting).
  200 when the run is `COMPLETED`/`FAILED`/`CANCELLED`, 202 for `RUNNING`/`APPROVAL_REQUIRED`. A failed workflow is run
  state, not an HTTP error: HTTP errors mean no run started. A wait that times out is not an error. Any other awaiter
  failure, or a failure recording the run, propagates without a run id while the job keeps running. The request thread
  waits (not on `appExecutor`, no cap on concurrent waits).
- **Run ownership.** `app_workflow_run` (`run_id` UUID string, `app_instance_id`, `job_id`) is the authorisation record for
  polling, written synchronously because the invocation log is asynchronous. `GET /workflow-runs/{runId}` looks up by
  `(appInstanceId, runId)`: another instance's run, an unknown run and a run whose job is gone all answer 404
  `APP_WORKFLOW_RUN_NOT_FOUND`, never 403. Rows cascade with the instance. `AppWorkflowRunRetentionJob` purges rows older than
  `bytechef.app.workflow.run-retention-days` (90) daily (`run-retention-cron`, default 02:40); a purged run polls 404.
  A retention of zero or fewer days disables the sweep rather than deleting every row. The sweep runs once per
  tenant under that tenant's context (a failing tenant is logged and skipped), as does
  `ExternalInvocationLogRetentionJob`'s. It runs on coordinator nodes only, one at a time through the ShedLock lock
  `purgeExpiredAppWorkflowRuns`.
  Withdrawing a need does not cancel runs and does not remove their rows. `AppWorkflowExecutionFacadeIntTest` pins ownership and
  the cascade against Postgres.
- **Who the job runs as.** `principalJobFacade.createJob(..., projectDeploymentId, AUTOMATION)`, as MCP and webhooks do:
  the principal is the project deployment, so licence usage, variables and the Executions list behave as for any
  deployment run. No `runAsSystem` (unlike the action lane): `createJob` has no authorization check and `createdBy`
  stays honest. Inputs are the deployment workflow's inputs plus `{<triggerName>: input, __triggerName: <triggerName>}`.
- **Whose rights the steps have.** An `AppPrincipal` has no login, so `JobPrincipalAuthenticationRunner` treats the run
  as unattended and runs its steps as the owner of the project deployment, as it does for a webhook run. Without an
  active owner they run as `system` with no authorities. Don't read `AppPrincipal` in code that a step reaches; read the
  job metadata below.
- **A run that an app starts is marked.** `AppRunMetadata.of(AppPrincipal)` puts two keys of `MetadataConstants` in the
  job metadata: `STARTED_FROM_APP` (`true`) and, when a person is signed in, `STARTED_BY` (their login). An app starts a
  run in two ways: `AppWorkflowExecutionFacadeImpl.executeWorkflow`, and an API collection call through
  `AppApiEndpointController`, which hands the metadata to `WebhookWorkflowExecutor.executeSync`. The app's
  request can't set or drop the two keys, because the server builds this metadata itself. An ordinary call of the same
  endpoint is not marked.
  - **Where the mark is copied.** Three places create the called runs of a deployed run, and each copies
    `STARTED_FROM_APP`: `SubflowChildJobLauncher` (all metadata), `AgentSubflowLaunchListener` and
    `WorkflowSubflowSyncExecutorConfiguration` (this key only). The last one refuses the call when the calling job can't
    be found, except in an editor run, whose job is only in memory. Resume and restart keep both keys. A new place that
    creates called runs must copy the mark too.
  - **What reads it.** `AppRuns` (`aiAgentUtils`): the Auto Memory tool is unavailable and the five skill actions refuse,
    also when the job cannot be read. An editor run is allowed, with or without a job. So is a call without any job,
    from the MCP server or an AI Hub chat for example.
    `ComponentRuleApprovalRouteResolver` reads `STARTED_BY`, see [component rules](component-rules.md).
  - **Tools of a nested agent.** `AiAgentToolFacade` passes the run of the outer agent on to the tools that can reach a
    skill action: an action tool, a script tool and an agent that the nested agent calls. Without it the skill actions
    would see no job and allow the change. The Request Approval tool and the tools of the Workflow component get no job on
    purpose: with it they would suspend the outer agent. A new kind of tool that can call component actions must be
    added there.
  - **Not marked, known limits.** Runs an app only sets off: a data table trigger after the app changes a row, or a
    webhook that the app's code or an action calls. Runs that an agent of an app run starts over A2A or MCP. Runs
    started by the **Run Workflow Now** action.
  - **Not covered, known limit.** The script processor of a Data Stream step: `AbstractItemStreamDelegate` creates its
    context without a job, so the code of the processor can still call a skill action in a run that an app starts.
- **Shared result mapping.** `WorkflowCallResults` (`platform-workflow-execution-api`) holds the callable-response
  output, pending-approval and approval-form-URL helpers used by both `AutomationMcpToolFacade` and
  `AppWorkflowExecutionFacadeImpl`. Change them for both or neither. Status mapping: `CREATED`/`STARTED` -> `RUNNING`,
  `WAITING` on an approval -> `APPROVAL_REQUIRED`, any other `WAITING` (a timer, a called workflow) -> `RUNNING`, because
  it continues by itself, `STOPPED`/`CANCELLED` -> `CANCELLED`.
- **Recording.** Each execute records one event through `ExternalInvocationRecorder` under
  `ExternalInvocationSource.APP_WORKFLOW` (kind `WORKFLOW`, key as `operationName`, `jobId`, the app and instance ids): outcome `ERROR` for
  `FAILED`, `APPROVAL_REQUIRED` for a waiting run, `SUCCESS` otherwise (a still-`RUNNING` run included). Polls and
  refused attempts are not recorded.
- **The approval link is a capability.** `approvalFormUrl` is the hosted form link (`/job/resume/**` is permit-all), so
  whoever holds it, including the app, may decide the approval. The API has no approve call; the app is expected to show
  the link to a person. Withholding it per need is an open follow-up.
- **Errors.** `AppErrorType` 118 `APP_WORKFLOW_NOT_FOUND` (404), 119 `APP_WORKFLOW_UNAVAILABLE` (409), 120
  `APP_WORKFLOW_INPUT_INVALID` (400), 121 `APP_WORKFLOW_RUN_NOT_FOUND` (404), 122 `APP_WORKFLOW_NOT_BINDABLE` (400 when
  saving needs or confirming, including a project the caller cannot see). `AppWorkflowFacade` only reads (`APP_VIEW`,
  and `APP_MANAGE` for the fillable list); GraphQL and REST only delegate. `AppWorkflowSchemas` validates input with networknt `json-schema-validator`.
- **`resolve` refuses system deployments.** A deployment named with an API collection, MCP server or A2A server marker,
  or one whose project is a system project (`SystemProjects.isSystemProjectName` or the `__EMBEDDED__` marker), never
  resolves, the same set `getBindableWorkflows` hides. Confirm validates through `resolve`, so such a deployment can never
  fill a need, and a confirmed need on one stops executing.

## API collection needs and the app API path

An app calls API Platform endpoints through `/api/app/v1/api/v{collectionVersion}/{contextPath}/{endpointPath}`; this
is the default path for the app's code (design `docs/superpowers/specs/2026-10-16-apps-api-platform-design.md`, plan
`docs/superpowers/plans/2026-10-16-apps-api-platform-bindings.md`; the bindings it describes are confirmed needs now). Code: `AppApiCollectionFacade` (admin),
`AppApiExecutionFacade` (app-facing), `AppApiCollectionService`, `AppApiCollectionResolver`, `AppApiEndpointController`.

- **Table.** `app_api_collection` (`app_instance_id`, `key`, `need_hash`, `need`, `api_collection_id`;
  `20261016000001_automation_app_api_collection.xml`). Rows cascade with the instance; there is no FK to
  `api_collection`, so deleting a collection leaves a need that resolves to nothing. The need names the endpoints the
  app may call (`ApiCollectionNeed(name, endpoints)`): only those are listed and matched, an unnamed one answers 404
  `APP_API_ENDPOINT_NOT_FOUND`, and an empty list allows none.
- **Resolver.** `AppApiCollectionResolver` is the single definition of "callable": a confirmed collection resolves only while the
  collection exists and its hidden project deployment (`"__API_COLLECTION__" + projectId`) exists, is enabled, is in
  the instance's environment and belongs to a project of the instance's workspace. Fillable collections are those of the
  workspace and environment whose deployment exists, disabled ones included, so an admin can confirm before enabling.
- **Facade gates.** `AppApiCollectionFacade` only reads: `getApiCollectionBindings` `APP_VIEW`,
  `getBindableApiCollections` `APP_MANAGE`. The fillable list keeps only collections whose project the caller can see
  (`ResourceVisibilityResolver.filterVisibleIds`). GraphQL (`appApiCollections`, `appBindableApiCollections`) and
  management REST (`GET /app-instances/{id}/bindable-api-collections`, `GET /app-instances/{id}/api-collections`) only
  delegate.
- **Errors.** `AppErrorType` 124 `APP_API_COLLECTION_NOT_FOUND` (404; reserved: mapped, not thrown today), 125
  `APP_API_COLLECTION_NOT_BINDABLE` (400, confirm time), 126 `APP_API_COLLECTION_UNAVAILABLE` (409: a path under a
  confirmed collection that does not resolve, or a matched endpoint whose workflow or deployment is disabled), 127
  `APP_API_ENDPOINT_NOT_FOUND` (404: no endpoint of an available confirmed collection that the need names matches; never
  says whether another collection would have). 128 `APP_EXECUTION_FAILED` (500) is a failed endpoint workflow; a timeout
  is 504 `APP_EXECUTION_TIMEOUT`.
- **Shared endpoint resolution.** `AbstractApiPlatformEndpointController` (`automation-api-platform-handler-rest`) does
  matching (`/v{collectionVersion}/{contextPath}/{endpointPath}`, collection order then endpoint order, first match
  wins) and runs the endpoint's workflow through its `apiPlatform/newApiRequest` trigger. Subclasses choose the
  searchable collections, the environment, and what an unmatched or unavailable path answers:
  `ApiPlatformHandlerController` (`/api/o/**`, platform API keys) and `AppApiEndpointController` (the app's confirmed,
  resolvable collections, the instance's own environment; `X-ENVIRONMENT` is ignored). Change matching there, for both.
- **Pass-through and the error marker.** The status, headers and body the workflow chooses pass through unchanged.
  ByteChef's own errors carry `X-ByteChef-App-Error: true`; the controller strips that header from anything a workflow
  writes, so the SDK can trust it (`api.call` throws only on marked responses).
- **Recording.** Each matched call records one event under `ExternalInvocationSource.APP_API` (kind
  `WORKFLOW`, endpoint name as tool, collection name as `operationName`, the app and instance ids); a status of 400 or above is
  recorded as `HTTP <status>`. Unmatched and unavailable paths are not recorded.
- **App-facing listing.** `GET /api-collections` lists every confirmed collection with `available`; an unavailable one has empty
  `endpoints`. Endpoints carry method, path and the trigger's request and response JSON Schemas.

## Agent loop (server half)

A coding agent writes API endpoint, scheduled and app-callable workflows itself, as files in the app's repository, and
applies them with the CLI; it creates API collections, endpoints and data tables and deploys through the management
MCP, and manages apps through the CLI, which reads the four routes below. The rule behind the split: the CLI
handles what touches the repository or a secret (app and instance keys, the code workflow bundle, applying, exporting
and publishing visual workflows); everything else goes through the MCP. See **Phase 1: the repository as the source
of truth** below. Design: `docs/superpowers/specs/2026-10-08-apps-agent-loop-design.md`, and for API endpoints and
scheduled work `docs/superpowers/specs/2026-10-16-apps-api-platform-design.md`.
Plan: `docs/superpowers/plans/2026-10-08-apps-agent-loop-server.md`. DEVELOPMENT only: every tool refuses another
`environment` with "The app loop runs in DEVELOPMENT only".

- **One definition of callable.** `AppCallableWorkflowResolver` implements the CE SPI `CallableWorkflowChecker`
  (`automation-configuration-api`, `…configuration.workflow`): `check(workflowId)` returns the problems (no
  `workflow/v1/newWorkflowCall` trigger, unreadable `inputSchema`) and the schema. The resolver is keyed by
  `(workspaceId, environment)`, not an `App`, and its listing drops system deployments
  (`SystemProjects.isSystemDeploymentName`) and system projects, as `resolve` always did.
- **Kind checks.** `ProjectWorkflowFacade.applyWorkflow`, behind the `updateWorkflow` tool and the REST apply route,
  runs the `WorkflowKindChecker` bean (`automation-configuration-api`) of the given kind: `APP_CALLABLE`
  (`AppCallableWorkflowResolver`, EE), `API_ENDPOINT` (`ApiEndpointWorkflowChecker`, EE) or `SCHEDULED`
  (`ScheduledWorkflowChecker`, CE). The kind comes from `project.json` and is not stored on the server, so this check
  is early feedback; saving the app's needs, confirming them and deploying (`createAppApiEndpoint`, `deployProject`)
  check it again and are authoritative. `applyWorkflow` refuses with a `WorkflowApplyException.Reason` (`VALIDATION`, `KIND`,
  `DISALLOWED_COMPONENTS`, `NOT_DRAFT` naming the DRAFT id, `VERSION_CONFLICT`) and the problems; under the
  app-callable flag, `deleteWorkflow` and `ScriptTools.updateScriptComponentCode` call
  `ProjectWorkflowFacade.checkDraft` after their facade read for the same DRAFT refusal.
- **The intelligent tool** keeps its own kind wrapper, `WorkspaceScopedSubAgentToolCallback`, which appends the kind's
  requirements to the request, installs the capture holder and the `APP_CALLABLE_KEY` flag in the forwarded context,
  and checks every distinct captured `workflowId` afterwards (a check that throws reports `workflowId X: could not be
  checked`, never the exception text). That tool, `buildWorkflow`, is not part of the loop: it is for people without
  a coding agent.
- **`ProjectDeploymentFacade.deployProject`** owns the deploy rules behind one guard (`DEPLOYMENT_CREATE` on the
  project in DEVELOPMENT, plus `DEPLOYMENT_EDIT` on the deployment when updating one): one DEVELOPMENT deployment per
  project, updated in place so confirmed workflow needs `(deployment id, workflow uuid)` stay valid; refuses unpublished changes (the Data Sync rule over every
  workflow); a row for every workflow of the version (`checkProjectDeploymentWorkflows` deletes rows missing from its
  list); slots from `ComponentConnectionFacade.getWorkflowComponentConnections`; candidates from
  `WorkspaceConnectionFacade.getConnections` filtered to `VALID` + `CONNECTION_VIEW`, AI-provider connections never;
  all or nothing. It writes the deployment disabled; arming is the tool's separate `enableProjectDeployment`, whose
  failure leaves it disabled and is reported as `arming failed`. Redeploying an enabled deployment reads the
  registrations of its armed triggers before the write and disarms them only after the transaction commits (a
  failure is logged at WARN); a write that fails or rolls back leaves the deployment enabled and its triggers armed.
  Its three new collaborators are `@Lazy` so the hand-assembled IntTest contexts that build the facade without them
  still boot.
- **Why deploy and confirm ask for different connection scopes.** `deployProject` offers any valid connection the
  caller can see (`CONNECTION_VIEW`): a deployment only runs the connection inside the workspace's own workflows.
  Filling an app's connection need (`confirmAppNeeds`) hands the connection to code ByteChef does not run, through the
  app's actions, tools and the credentialed proxy, so it needs `CONNECTION_EDIT`.
- **API Platform and data-table tools** `createAppApiCollection`, `createAppApiEndpoint`,
  `updateAppApiCollectionVersion`, `listAppApiCollections`, `createAppDataTable`: `AppApiPlatformLoopTools` (EE
  `automation-ai-tool`), registered beside `AppLoopTools`, DEVELOPMENT only and Copilot-independent, named apart from
  the Copilot `createApiCollection`/`listApiCollections`/`createDataTable` to avoid a registry collision. The two create
  tools enable what they create (the collection's hidden deployment, the endpoint's workflow); the admin UI and REST
  keep creating disabled. `createAppApiCollection` says, also on `arming failed`, that an app calls the collection once
  a person accepts the app's needs and fills them for its preview, in ByteChef or with `bytechef automation app needs
  set --accept` and `app preview set` (`AppLoopTools.ACCEPT_AND_FILL_NEEDS`): a disabled collection can fill a need, and
  its calls answer 409 until a `DEPLOYMENT_EDIT` holder enables it. No loop tool confirms anything: confirming hands
  credentials to the app and stays with a person who has `APP_MANAGE`. `createAppApiEndpoint` resolves each connection
  slot like `deployProject`, auto-filling only required slots (an optional slot is filled only when chosen):
  `unresolved` creates nothing and lists candidates, `arming failed` leaves the endpoint saved but disabled (enabling
  needs `API_PLATFORM_EDIT` on the endpoint and `DEPLOYMENT_EDIT` on the collection's deployment).
  `updateAppApiCollectionVersion` moves the collection to a newer published version in place and reports removed,
  disabled endpoints and the missing connections and inputs that disabled them.
- **MCP tools** `deployProject`, `listAppConnections`, `listAppCallableWorkflows`, `listAppAgents`: `AppLoopTools` (EE
  `automation-ai-tool`), registered by `AppLoopMcpContributorConfiguration` (`appLoopMcpContributor`) through
  `WorkspaceScopedFlatToolCallback`, contributed only when the app module is present. Refusals are returned as values
  (`status: refused`, `error`): the wrapper reduces a thrown exception to its class name.
- **In-app apps over MCP:** see [In-app apps over MCP](#in-app-apps-over-mcp).
- **REST for the CLI** in `openapi-management.yaml`: `GET /app-instances/{id}/bindable-connections?componentName=`,
  `GET /app-instances/{id}/bindable-workflows`, `GET /apps/component-operations`, `GET /connections` (new
  `WorkspaceConnectionApiController`, tag `workspace-connection`). Facades own the guards
  (`AppInstanceFacade.getBindableConnections`: `CONNECTION_VIEW` in the environment; `getCallableWorkflows`:
  `DEPLOYMENT_VIEW` in DEVELOPMENT); every controller extends `AbstractAppApiController` for 403 on a denial.
  `AppBindableConnectionDTO` gained `usable`. The operations on an app's draft and preview (`createApp`, needs,
  commit, preview choices, preview sign-in and preview key) and to the app itself (update, status, delete) call
  `AppEnvironmentScope.requireDevelopment` first and answer 403 `APP_OPERATION_DEVELOPMENT_ONLY` in STAGING and
  PRODUCTION, before any facade call (GraphQL, the Studio surface, is not restricted). The operations on a deployed
  instance (confirm needs, switch on, sign-in, key, deployment settings, releases) work in every environment, as in Studio. The management
  REST API has no route that binds: its connection, workflow and API collection routes only read, and an instance's
  needs are filled by confirming them. Every
  `/app-instances/{id}/...` route is scoped to the request's environment (the `environment` parameter, absent
  meaning PRODUCTION, the one the API key authenticated in): `AppEnvironmentScope.requireInEnvironment` first calls
  `AppInstanceFacade.requireAppInstanceInEnvironment`, which carries no `@PreAuthorize` of its own, so an instance of
  another environment is `APP_INSTANCE_NOT_FOUND` (404), indistinguishable from a missing one. It also answers
  `APP_INSTANCE_NOT_FOUND` when the caller lacks `APP_VIEW` on the instance, so an instance of a workspace the caller
  cannot see answers exactly like an unknown id; a caller who may view but not manage still gets 403 from the guard. A caller who may view
  none of an app's instances gets the app with an empty `instances` list.
- **End to end:** `AppLoopToolsIntTest` (`server-app`) runs build, publish, deploy, confirm the app's needs, switch
  on and call, then a rebuild through `draftWorkflowId`, and the same confirmed need runs the new definition. It also
  shows that an app cannot need a workflow that is not app-callable: saving such a need is refused.

### CLI, template and plugin

- **Commands** (`cli/commands/automation`): `AutomationAppCommand` (`automation app create|link|list|status|key
  rotate`), `AutomationAppNeedsCommand` (`automation app needs set|list`, `app commit set`, `app preview set`,
  `app confirm`), `AutomationAppReleaseCommand` (`automation app release record|list|retry|cancel`),
  `AutomationAppInstanceCommand` (`automation app instance list|update` and the deployment-settings commands) and
  `AutomationConnectionCommand` (`automation connection list`). They share `AppCommandSupport`, `AppLinkFile` and
  `EnvFile`. `needs set`, `preview set` and `confirm` join a repeated option with its comma-separated list
  (`joinValues`) and refuse a key that is listed twice. `AuthInterceptor` sends the profile's environment on every request.
- **DEVELOPMENT only, refused locally before any request** (the server's `APP_OPERATION_DEVELOPMENT_ONLY` is the rule
  that counts): `create`, `link`, `needs set`, `needs list`, `commit set`, `preview set`, `key rotate --preview` and
  `connection list`, and the options `--app-commit` and `--app-ref`. Every other command runs in every environment.
- **`create --project <id or name>`** sends `POST /apps?projectId=`. A number is a project id; anything else is looked
  up among the workspace's projects by name, ignoring case like the server, refused with the ids when several have it
  and created when none has it (only projects the key can see; a hidden one is not reported). On standard error it
  prints the project id and the next command with the flags that were passed, never the token: `workflow apply
  --project-id <id>`, or `project deploy --app-commit` for a code workflow project. The flag comes from `GET /projects`
  for a name and from `GET /projects/{id}` for an id; when that read fails, no command is printed. An error of a later
  step names the project and the app that were created. For a standalone app it then calls `POST
  /apps/{id}/preview/secret-key` and prints the key once, or with `--env-file` writes it and `BYTECHEF_URL` there
  without printing it. `--env-file` refuses a file that holds another app's key, and a directory linked to another app,
  unless `--overwrite` is given. A reply the CLI cannot read says the key may already be rotated. `create` writes no link
  file.
- **Needs and the draft.** `needs set` sends `PUT /apps/{id}/draft/needs` with the needs of `--file` (JSON, `-` for
  standard input; an unknown key is refused) and of `--connection key=component:version`, and `accept` only with
  `--accept`. `needs list` reads `GET /apps/{id}/draft`. `commit set --sha [--ref]` sends `PUT /apps/{id}/draft/commit`;
  `project publish` and `project deploy` take `--app-commit` and `--app-ref` (with `--app-id` or the link file) and set
  them before they publish, after checking that the app is in that project. `project deploy` compares names, because the
  server finds the project by the name in the file. `ProjectNameReader` reads it without running the file: the last
  value of a JavaScript or Python file must be one plain literal with a string `name`, or a variable assigned that
  literal once and used nowhere else. Every other file (a spread, a merge, an assignment, a `.jar`) is refused with the
  `commit set` command; do not add support for single override forms.
- **The preview.** `preview set` sends only the choices given (`--table`, `--deployment`, `--connection`,
  `--api-collection`, `--agent-deployment` as `key=id` lists, `--workflow-deployment`) to `PUT /apps/{id}/preview/choices`, which keeps the
  others. The workflow deployment is replaced by every write, so without `--workflow-deployment` it is read first and
  sent back; `--sign-in` sends `PUT /apps/{id}/preview/user-auth`, and when that fails the error says that the choices
  were saved. Options are parsed before any request.
- **Confirming.** `confirm --project-deployment <id> --version <n>` (with `--app-id` outside DEVELOPMENT, where the
  link file does not count) finds the app's instance through
  `GET /project-deployments/{id}/apps` and sends `POST /app-instances/{id}/confirmed-needs` with the same fill options.
  When a table is among the confirmed needs it then reads the instance and prints on standard error what visitors can do
  with each table of a standalone app, and which one needs sign-in while it is `NONE`. A row in use is described by its
  `liveNeeds`, another one by its own need. The exit code stays 0.
- **Instance resolution** (`AppCommandSupport`): `--project-deployment` names the app's instance in that project
  deployment and `--instance-id` an instance directly, the preview included. `GET /apps/{id}` never lists the preview, so
  without either option `link`, and `status` in a directory that is not linked, take it from `GET /apps/{id}/preview` in
  DEVELOPMENT, also when the project is deployed there (`getPreviewOrNamedInstance`, `resolveShownInstanceId`). The
  release commands, `instance update` and `instance deployment-settings` do not work on a preview: they take the linked
  instance only when it is a deployed one, else the app's only deployed instance in the profile's environment and
  workspace, else an error (`resolveDeployedInstanceId`).
- **Keys.** `key rotate` takes exactly one of `--preview` and `--project-deployment`; it prints the key once unless
  `--env-file` names where to write it.
- **Publishing.** `project publish --allow-outdated-content` and `--allow-missing-workflows` read `GET
  /projects/{id}/app-publish-review`, print every app in the `CHANGED`, `WORKFLOW_MISSING` or `AGENT_MISSING` state they cover and send
  exactly those apps' `contentKey`s as `acknowledgedContentKeys`. Without them such an app makes the publish fail with a
  conflict. `project deploy` takes `--allow-outdated-content` too, and `--project-id` for a file whose project name
  cannot be read. Both name the apps that are left out and warn when needs were accepted after the source. `project
  pull` exits with 2 when it saved the files but did not publish.
- **Releases.** `release record --commit [--url]` sends `POST /app-instances/{id}/releases`, `release list [--limit]`
  reads it, `release retry` and `release cancel [--release-id]` use the retry and cancel routes. `retry` releases the
  version the project deployment is on now, whatever the last release did, and exits with 1 when it fails at once;
  `record` notes a commit that is not the version's. They use `AppCommandSupport.resolve`, not `resolveDevelopment`,
  write no file, and their 401 and 403 hints name the profile's environment and the needed scope (`APP_VIEW` for the
  list, `APP_DEPLOY` for the rest). `cancel` without an id cancels the single release in progress (exit 3 when there is
  none).
- **The client** `cli/clients/automation-app` is generated from `openapi-management.yaml` itself. Run `generateClient`
  whenever the server spec changes; the generator does not delete files of removed operations.
- **`.bytechef/app.json`** (`id`, `uuid` (the instance's), `instanceId`, `workspaceId`, `environment`, `host`; no
  secret) is found by walking up like git, keyed on the file, never on a `.bytechef` directory alone: `~/.bytechef/`
  holds the CLI's `config`. A file written for another host, environment or workspace is an error. `link`
  refuses where one exists; `create` does not look at it, except for `--env-file` as above.
- **The key** goes only into the env file: only the `BYTECHEF_URL`/`BYTECHEF_APP_KEY` lines change, the write goes
  through an owner-only temporary file renamed over the target (a symlinked env file is refused), and
  `git check-ignore` decides the not-ignored warning (silent outside a repository).
- **`status`** lists the instances and their sign-in modes, then what the addressed instance may call, read from the
  `connections`, `api-collections`, `workflows` and `agents` routes (an agent used as a workflow stays under workflows, and
  a hidden agent says "not shown"); each connection's component version comes from
  `bindable-connections`, and a 403 there shows `none` (`null` in JSON). The data tables (`tables` in JSON) come from the
  confirmed and the missing needs of a deployed instance, or from the draft and the preview (`AppTableStatuses`), with the
  same sentences as `confirm`. The list of data tables gives the names and tells which table was removed. A 403 on the
  needs prints a notice and gives `null`; a 403 on the list prints a notice and leaves out the names.
- **Template:** `AGENTS.md`'s "Setting up the app with ByteChef" section carries the loop: create in a project with
  `--env-file`, link, declare and fill the needs, set the commit, record releases.
  `AppTemplateCliCommandDriftTest` (server-app, next to `PluginSkillTagDriftIntTest`) fails when it, or a README of the
  app packages or of the template, names a
  `bytechef …` command or option with no `@Command`/`@Option` under `cli/commands`. `check:template` cannot do this:
  its job has no CLI binary.
- **Plugin:** the `bytechef-app-builder` skill. It states the order of preference (API Platform endpoint →
  Call-workflow need → direct action or tool → proxy, saying why past the first), the table need for rows without further
  logic, asking the person before `--accept` for a table that visitors can reach, and the decision table, the
  CLI/MCP rule, the needs and releases, and the visual workflow loop. It has `cli` fences only: the app loop is not
  part of the management MCP server instructions; app-loop detail an MCP client needs lives in the EE tool
  descriptions (`deployProject`, `createAppApiCollection`, `updateAppApiCollectionVersion`).

### Phase 1: the repository as the source of truth

Design: the "Revision 2026-11-30" section of `docs/superpowers/specs/2026-10-08-apps-agent-loop-design.md`.

- **Two modes.** (a) Any MCP client without the CLI: ByteChef holds the workflow, and the agent writes it with the MCP
  write tools (`createProjectWorkflow`, `getWorkflow`, `updateWorkflow` with its `version`, `publishProject`; for a code
  workflow `createCodeWorkflow`, `getCodeWorkflowSource`, `updateCodeWorkflowSource`). The management MCP instructions
  and the `bytechef-workflow-builder` skill describe it. (b) The app loop in a repository: the repository holds the
  workflows and the CLI writes their effect. The template's `AGENTS.md`, the `bytechef-app-builder` skill and this
  file describe it. One workflow is never changed both ways.
- **MCP setup.** OAuth2 sign-in (authorization code with PKCE, scope `mcp:management`) is the documented default for
  every member: calls run as the member and no secret sits in the MCP configuration. An admin platform key is for
  tenant admins only. `ManagementMcpServerApiKeyAuthenticationProvider` still refuses typed keys, so a member's
  `AUTOMATION` key works for the CLI but not yet for the MCP; the spec's R6 member keys are not built here.
- **`updateWorkflow(workflowId, definition, version, kind?)`** is the authoritative check over the MCP: errors block
  the save, and it refuses a stale version (read again with `getWorkflow`), a non-DRAFT workflow, a kind problem and a
  disallowed component, each with a reason and the problems.
- **Code workflows over the MCP.** `createCodeWorkflow(workspaceId, name, language)` (`JAVASCRIPT` or `PYTHON`) →
  `getCodeWorkflowSource(projectId)`, a JSON object `{projectId, language, source, version}` →
  `updateCodeWorkflowSource(projectId, content, version)`, a JSON object `{projectId, version}`. A stale version is
  refused with a message to read the source again, and a source that does not load is refused with the loader's message.
  Without `version` the save is last-write-wins, which only the in-editor copilot relies on; agents always send it. Then
  `publishProject` and `deployProject`, as for a visual workflow. `addWorkflow` and `duplicateWorkflow` answer
  `CODE_PROJECT_WORKFLOW` for a code project, but `applyWorkflow` has no such refusal, so the rule that a code project
  changes only through its source, never a workflow tool, even when `deployProject` lists a `draftWorkflowId`, lives in
  the instructions' second rule paragraph, the `deployProject` description and the skills.
- **The first 2048 characters.** Claude Code was seen cutting the management server instructions at about 2 KB, so
  `ManagementMcpInstructions.build` leads with what an agent must not miss: the overview (`listWorkspaces` first),
  the `updateWorkflow` save rule, the code-project rule and what intelligent tools are; the loops follow.
  `McpInstructionAssemblyTest` checks those sentences end within the first 2048 characters, with and without the
  intelligent tools.
- **Files.** A visual workflow is `bytechef/workflows/<project>/<workflow>.json` (the definition only) with
  `bytechef/workflows/<project>/project.json` (committed: `bytechefUrl`, `environment`, `projectId`, and per file its
  `workflowUuid` and `kind`). `.bytechef/applied.json` (git-ignored; per workflow uuid the DRAFT `workflowId` and the
  `version` this checkout last applied, exported or published) lives at the repository root, the nearest ancestor
  holding `.git`. A publish gives each DRAFT a new id and restarts its version, so apply sends the id as
  `expectedWorkflowId` and the server answers `VERSION_CONFLICT` with the current id in `workflowId` when they differ;
  `project publish` compares the id too, and an entry without an id counts as never applied.
  `WorkflowFiles` reads and writes both, atomically (temporary file, then rename). The template's `_gitignore` lists
  `.bytechef/applied.json`, and `bytechef/workflows/README.md` documents both formats.
- **Commands** (`AutomationWorkflowCommand`, `AutomationProjectCommand.publish`): `bytechef automation workflow apply
  <dir> [--file <name>.json] [--create-new] [--replace] [--project-id <id>] [--workspace-id <id>]`, `bytechef automation
  workflow export
  <dir> --file <name>.json [--overwrite]` and `bytechef automation project publish <dir> [--description <text>]`. Exit
  codes: 0 done; 1 ending in `Not applied (refused, fix and apply again: ...)`, the definition was refused (by the CLI:
  not JSON, an unknown kind; or a 422 with the problems listed), so the agent fixes the file and applies again (there is
  no separate validate step); 2 a human must decide (a first apply without `--project-id` or `--workspace-id`, a project
  of the same name in the workspace, a `--project-id` that is not the recorded one, is a code project or has no DRAFT, a
  leftover workflow with the same label, a uuid ByteChef no longer has, a fresh clone, a version conflict, any other 409
  such as `NOT_DRAFT`, an authentication failure, a profile mismatch). Any other failure stops the agent without
  touching the file: exit 1 with `Request failed (HTTP <status>)` followed by the server's problem detail when it sent
  one (a 5xx, from `AutomationClientFactory.toCliException`) and exit 3 on a 404 outside apply. A deleted file only
  prints a notice. `--replace` discards the edits made in ByteChef to that workflow and also overrides a version
  conflict; `--replace` and `--create-new` need `--file` when the directory holds more than one workflow file. A profile
  that is not DEVELOPMENT exits 2 on these three commands, while the app commands exit 1 for the same case. The first
  apply takes `--project-id`, the app's project, so app and workflows ship together, or creates a project and needs
  `--workspace-id`. A code project comes from `project deploy`, so there the deploy runs before `app create --project
  <id>`; `codeWorkflow` of the public project API tells the CLI which projects those are. A command line that fails to
  parse exits 1 and never echoes its arguments; agents still keep the key in a profile (`bytechef configure`) rather
  than passing `--token`.
- **Concurrency.** Two applies at once in one repository race on `applied.json`, and the last writer wins. That fails
  safe: a version the file lost makes a later apply report a version conflict instead of overwriting.
- **Export** runs on the human's word only. It is also how a workflow built in ByteChef (for example by the intelligent
  tool) reaches the repository.
- **Instructions budget.** The management MCP server instructions (`ManagementMcpInstructions.build` plus the
  fragments generated into `ai-mcp-server/src/main/resources/bytechef/mcp-instructions.md` from the skills' `mcp`
  fences) lead with the rules: a client may keep only the first 2048 characters, and `McpInstructionAssemblyTest`
  fails when a rule falls outside them. Each piece of guidance appears once across the two: the base paragraphs give
  each area's tools in call order, a fence adds only what they do not say, and detail goes into the tool
  descriptions.

## SDK

`@bytechef/app` lives in `sdks/frontend/automation/app/` (npm workspace: `library/` is the package, `test-app/` a
minimal TanStack Start app). Design: `docs/superpowers/specs/2026-10-06-apps-workflows-and-sdk-design.md`, "Design —
B. SDK". Five entry points: `.` (core client, no runtime dependencies), `./tanstack-start` (middleware, sign-in handlers,
file handlers, handlers, validators, types), `./tanstack-start/server-fns` (the eleven ready-made server functions, nothing
else), `./ai-sdk` and `./files` (the browser's part of the file routes, no React and no secrets).

- **`./tanstack-start` must never reach a `createServerFn` call.** Start registers every server function declared in
  a module the app imports, used or not: when the nine lived in `./tanstack-start`, importing only
  `bytechefMiddleware` published all nine, `proxy` included, as RPC endpoints at predictable ids. Importing any one
  ready-made function registers all eleven; importing only `./tanstack-start` registers none.
  `test-app/scripts/check-bundle.mjs` follows the built `tanstack-start.js` and its `./*.js` chunks and fails on any
  `createServerFn(`, and fails unless `server-fns.js` declares all eleven at module level.

- **Types come from the server contract.** `library/src/generated/openapi.ts` is generated from
  `automation-app-public-rest/openapi.yaml` (`npm run generate:api`) and committed; `npm run check:api` regenerates and
  fails on drift, so change the spec and the generated file together. The package never declares its own wire types.
- **The `@tanstack/react-start` peer entry is load-bearing.** Start's Vite plugin treats a dependency that names it as
  a peer as a framework package and compiles it, which is what makes server functions shipped in the package work;
  `library/src/package.test.ts` pins it. Its range is `^1.168.10` (`MINIMUM_TANSTACK_START_VERSION`): 1.168.10 is the
  first `@tanstack/react-start` whose entry exports `createCsrfMiddleware` (1.168.0 to 1.168.9 ship it in
  `@tanstack/start-client-core` without re-exporting it), established by bisecting the published files.
  `bytechefRequestMiddleware` throws a message naming that version when the export is missing, so it never runs
  server functions without the CSRF check; `package.test.ts` also checks that the tested and the template's pinned
  versions are inside the range. Start compiles only module-level `x = createServerFn(…)` declarations, so
  there is no factory: eleven ready-made server functions configured from the environment, and an app that wants
  explicit options writes its own on `bytechefMiddleware(options)`. The library build stays unminified (`build.minify:
  false`) so `dist` keeps those declarations. The server functions ship in the package, opt-in. The template does **not** import them: each is a public endpoint, so it writes its own server functions on
  `bytechefMiddleware()`; only the middleware, validators and handlers come from the package.
- **Core surface.** `api.list()` and `api.call({method, path, body?, query?, headers?})` (`path`
  `v{n}/{contextPath}/{endpointPath}`, `.`/`..` segments refused) → `{status, headers, body}`: a workflow-chosen 4xx or
  5xx is data; only a response marked `X-ByteChef-App-Error: true` throws `BytechefAppError`. TanStack: `callApi`,
  `listApiCollections` ready-made server functions with `callApiHandler`/`callApiInput`. `connections.list()`, `actions.list()` (`AppAction[]`, `inputSchema` typed as `JsonSchema`) and
  `actions.execute`, `tools.list/execute/executeByName`, `proxy`, `workflows.list/execute/getRun`. `AppAction` is the
  generated schema with `inputSchema` narrowed to the SDK's `JsonSchema`, exported from `@bytechef/app`. A server that
  predates `/actions` answers 404 without a `{code, message}` body, which surfaces as `BytechefAppError` code
  `HTTP_ERROR` with status 404; callers treat that as "no action schemas on this server".
- **Data tables.** `tables.own` and `tables.all` have `list`, `insert`, `update`, `delete`, `summarize`, `options`,
  `uploadFile` and `getFile`, and send `rows=OWN` or `rows=ALL`; there is no `tables.list`, so the choice can't be
  forgotten. `tables.describe()` is `GET /tables`.
  `tables.own` without a `userToken` is sent, and the server answers `APP_USER_REQUIRED`.
- **Files.** `uploadFile` sends the bytes of a `Blob` unchanged. `getFile` reads the whole file, so that ByteChef's place is
  free at once, and gives a `Response` with six headers; one without `attachment`, `nosniff` or a policy is
  `INVALID_RESPONSE`. Both wait 130 seconds, or `timeoutMs` when that is longer. `insert` and `update` shorten a whole
  upload answer to `{uploadId}`.
- **File routes** (`src/tanstack/fileHandlers.ts`): `fileLimitHandler`, `uploadFileHandler` and `readFileHandler` take
  `{appUrl?, columns, maxFileSizeBytes?}` and are mounted by the app at `/api/files/uploads` (GET, POST) and
  `/api/files/content` (POST).
  - **Closed by default.** Only a listed `{tableKey, column}` answers, everything else is 404 `APP_FILE_NOT_FOUND`.
    `rows: 'all'` needs `mayRead`, because ByteChef opens every row the app may read; `everyRow` is the written form of
    "all rows". Only `true` opens a file. `visitors: true` lets people read without a sign-in, uploads always need a person.
    A mistake in the list throws when the handler is made. Outside of production an upload into a closed column, a
    read of a column that isn't listed and an empty list are logged once, without the file's name or the person.
  - **Order.** The origin, the column, the person, the type, the announced size and the name are checked before the body of an
    upload is read.
  - **Errors of `mayRead`:** only `APP_CALL_LIMIT_EXCEEDED` and `APP_USER_TOKEN_INVALID` pass through, everything else is
    502 `FILE_SERVICE_FAILED`.
  - **Log.** A failed call logs the table key and the column of the list and the filtered code or name of the error, never the
    person, the row, the file or a text of ByteChef. Outside of production an error of `mayRead` that is no
    `BytechefAppError` is logged whole. A body that breaks off is logged only while the browser is still there: when it
    leaves, srvx has already aborted the request.
  - **Origin.** Both `POST`s take only the app's own origin (`appUrl`, else that of the request), else 403
    `ORIGIN_NOT_ALLOWED`. A request with neither `Origin` nor `Sec-Fetch-Site` is refused too, unlike a sign-out. The first
    refusal without `appUrl` is logged once, and so is one of the app's own page whose address is not `appUrl`.
  - **Places** (`filePlaces.ts`), per process: 10 uploads (2 per person), 20 reads (4 per person, 12 for all visitors
    together), else 429. A read holds its place for at most 2 minutes, and 20 seconds without progress. The 2 minutes end
    the call to ByteChef with `TIMEOUT`: in `request.ts`, a `BytechefAppError` as the reason of the signal is kept,
    and any other reason becomes `ABORTED`.
  - **The limit** is `maxFileSizeBytes` of `/context`, 10 MB when an older server leaves it out, and at most 4 MB when
    `VERCEL` is set. The option replaces the 4 MB, never ByteChef's limit. A body that the server of the host stops with an
    error of the status 413 (`maxRequestBodySize` of srvx) is 413 with a text about the host and no code, so
    `uploadFile` prepares a picture above 4 MB once more, as for any 413 of a host.
  - A file is given out as `application/octet-stream` and `attachment`. `SHOW` gives only JPEG, PNG and WebP, by the first
    bytes, because ByteChef does not list these reads.
- **`./files`** (`src/files/`): `uploadFile`, `loadPicture` and `downloadFile` call these two addresses, which are fixed, and
  fail with a `FileError` whose message is for the person. One upload, one download and three pictures run at a time.
  Before each upload `uploadFile` sends the marked `GET` that renews the sign-in. A canceled read is aborted only after its
  headers came, or after 30 seconds, so that a renewed cookie isn't lost.
- **`src/generated/pictures/` is copied** byte for byte from `client/src/app-runtime/shared`, nine files, by
  `npm run generate:pictures`. `check:pictures` (part of `npm run check`) and `sdkCopies.test.ts` in the client compare
  them, and the CI job `sdk-app` runs when that folder of the client changes. So both kinds of apps redraw a photo, clean a
  name and word a limit the same way.
- **Environment variables.** `BYTECHEF_URL` and `BYTECHEF_APP_KEY`, read lazily on the first request, never under a
  `VITE_` prefix (Vite inlines those into the client bundle); client construction throws in a browser. Explicit
  `createBytechefClient` options win. `test-app/scripts/check-bundle.mjs` (`npm run check:test-app`) fails the build if
  the client bundle contains the variable name, `/api/app/v1`, the key's value, `BYTECHEF_SESSION_SECRET`,
  `bytechef_session`, `bytechef_login` or the session secret's value.
- **Sign-in in the core client** (`createBytechefClient`; `client.auth`, `client.context`; server runtimes only):
  - `context.get()` is `GET /context`, kept per client (closure state, nothing at module level) for `contextTtlMs`
    (default `DEFAULT_CONTEXT_TTL_MS`, 60 seconds; `0` fetches on every call after an answer; a negative or non-finite
    value throws). Concurrent callers share one fetch and a failed fetch is not kept. `context.invalidate()` drops the
    entry; `auth` does it itself after `SIGN_IN_UNAVAILABLE` and after an `invalid_client` answer.
  - `auth.createAuthorizationRequest({redirectUri})` returns `{url, state, codeVerifier}` (PKCE S256, scope
    `openid profile app:use`); `auth.exchangeCode({code, codeVerifier, redirectUri})`,
    `auth.refresh({refreshToken})` (refresh tokens rotate, so an answer without a new one is `INVALID_RESPONSE`) and
    `auth.getCurrentUser()` (`GET /me`; `APP_USER_REQUIRED` locally, without a request, when the client has no
    `userToken`). The token POST is form-encoded with `client_id` and no `Authorization` header, and redirects are not
    followed. A `userToken` client option adds `X-ByteChef-User-Token` to every request; a caller-supplied header of
    that name is dropped.
  - **The endpoints come from `GET /context`** (`authorizationEndpoint`, `tokenEndpoint`, `clientId`); no path is
    hardcoded and no discovery document is fetched, because ByteChef serves no OIDC document. The ID token is neither
    decoded nor returned: identity comes from `/me`. **The instance key is never sent to the authorization server.**
  - **There is no `revoke`.** The authorization server has `/oauth2/revoke`, but a public client has no way to
    authenticate there as configured, and `/context` offers no revocation endpoint. Sign-out clears the app's session
    only; the tokens live until they expire or an administrator revokes the grant.
  - Error codes: server-side `APP_USER_REQUIRED` (401), `APP_USER_TOKEN_INVALID` (401), `APP_USER_FORBIDDEN` (403);
    client-side `SESSION_ENDED` (the token endpoint's `invalid_grant`: the user must sign in again),
    `SIGN_IN_MISCONFIGURED` (any other 4xx of the token endpoint, a 3xx, for example a redirect URI mismatch or
    `invalid_client`), `SIGN_IN_UNAVAILABLE` (`/context` has no `clientId` or endpoints: the instance has no OAuth2
    client), `RATE_LIMITED` (429), plus `HTTP_ERROR`, `NETWORK_ERROR`, `TIMEOUT`, `ABORTED`, `INVALID_RESPONSE`. The
    message names only the OAuth error code, never the description, token, code or verifier. `isSignInRequired(error)`
    is true for `APP_USER_REQUIRED`, `APP_USER_TOKEN_INVALID` and `SESSION_ENDED`, not for `APP_USER_FORBIDDEN`.
    `isSameState` compares the `state` in constant time.
- **TanStack Start adapter** (`./tanstack-start`). Sealed cookies, both `HttpOnly; SameSite=Lax`, `Secure` unless the
  app URL's host (the request's when `appUrl` is unset) is localhost, `*.localhost`, `127.0.0.1` or `[::1]`:

  | Cookie | Holds | Path | Lifetime |
  |--------|-------|------|----------|
  | `bytechef_session` | access token, its expiry, refresh token, session expiry | `/` | `sessionMaxAgeSeconds` (3600) |
  | `bytechef_login` | PKCE verifier, `state`, redirect URI, return path | `/auth` (the `basePath`) | 10 minutes |

  - They are sealed (AES-256-GCM, a key derived per cookie name with HKDF-SHA-256) with `BYTECHEF_SESSION_SECRET`, at
    least 32 characters, read lazily, **with no fallback**: a missing or short secret throws, and only in a mode other
    than `NONE`. An unreadable or tampered cookie counts as no session and is cleared. The pending-login cookie is
    cleared on every callback outcome.
  - **Registration:** `createStart(() => ({requestMiddleware: bytechefRequestMiddleware(options)}))`. It returns two
    middlewares: a CSRF check for server function calls (`Sec-Fetch-Site`, else `Origin`, else `Referer` must be the
    app's own; a request with none is refused), then `bytechefAuthMiddleware(options)`. TanStack Start applies its
    default CSRF check only while no `requestMiddleware` is set, so **registering the bare auth middleware alone drops
    the CSRF protection**. The auth middleware throws when it runs inside a server function's `.middleware([...])`
    chain (it could not set cookies there); it is listed there only for `context` types, and Start runs it once.
  - Per request: `<basePath>` routes pass through without a user. `userAuthMode` comes from the shared client's
    `context.get()`. `NONE` never reads a cookie and adds no user token. Otherwise it reads the cookie, refreshes the tokens
    when the access token expires within `refreshMarginMs` (30 s), calls `GET /me` with a per-request client carrying the
    user token, and sets `context.user` and `context.bytechef`. `REQUIRED` without a user: a page gets a 302 to
    `<basePath>/login?returnTo=...`; a server function call, and everything that is not a `GET` or `HEAD`, gets 401
    `APP_USER_REQUIRED` as JSON, which a script can read; a forbidden user gets 403. `OPTIONAL` goes on with no user. A
    session the authorization server refuses (`invalid_grant`) is cleared and counts as none. When ByteChef refuses the
    access token in `GET /me`, the middleware refreshes once, since another process may have done it a moment before, and
    clears the session only when that is refused too. When that refresh, or `GET /me` after any refresh, can't reach
    ByteChef, the answer is 503, its code is in the log, and the cookie stays or is the renewed one. Any other error
    (for example `SIGN_IN_MISCONFIGURED`) is thrown, so a misconfigured client gives an error, not a redirect loop. Every response is
    `Cache-Control: no-store`.
  - **Before an upload** the margin is 180 seconds: a `GET` with `X-ByteChef-File-Upload: 1` that is not cross-site renews
    the token early, because a token of 5 minutes could end during an upload of 2 minutes.
  - **Handlers**, wired as routes: `loginHandler` (GET `<basePath>/login`: PKCE, state, the pending-login cookie, a 302
    to the authorization endpoint; with `NONE` it only redirects back; when sign-in is not set up, `SIGN_IN_UNAVAILABLE`
    or `SIGN_IN_MISCONFIGURED`, it answers 503 with fixed text that says to set the instance URL, never a 500;
    `basePath` must stay `/auth`, the only callback path the server registers), `callbackHandler` (GET: constant-time `state`
    check, code exchange, session cookie, redirect to the return path; `access_denied` answers 403, the rest 400 with
    fixed text) and `logoutHandler` (POST only: a GET is 405, a cross-site POST 403; it clears the cookie and answers
    303 to `/`). `signedOutSessions.ts` remembers the session for 10 minutes in this process, so that an answer still on
    its way sets no cookie for it.
  - **`appUrl` / `APP_URL`:** the public origin used for the redirect URI `<appUrl><basePath>/callback`, the cookies'
    `Secure` flag and the CSRF origin. It must be an absolute URL with a scheme (an invalid one throws); without it
    the request's own origin is used, which behind a proxy may be an internal address that does not match the
    registered callback. The template reads `APP_URL`; the SDK reads no variable for it.
  - **Return path:** `safeReturnPath` accepts only a path on the app's own origin (one leading `/`, no `//`, no
    backslash, no control character, at most 2048 characters), checked on the raw value and again after URL
    normalisation, so `/.//evil.com` and `/a/..//evil.com` give `/`. `basePath` goes through the same check.
  - **Refresh:** one refresh per session per process: concurrent requests with the same refresh token share one
    promise, and its result is reused for 30 seconds by a request still holding the old cookie. The map is per
    process; across processes (serverless, replicas) the server's reuse grace covers it: a second process that
    presents the same refresh token within 10 seconds of the rotation gets the same new tokens, so both responses set
    a cookie with the same contents. A request that reaches the token endpoint with the spent token later than that gets
    `invalid_grant` and clears its session (see **Known limits**).
  - **Per sign-in mode:** `REQUIRED` sends visitors to sign in and every page and server function sees a user;
    `OPTIONAL` renders for everyone and `context.user` is undefined without a sign-in; `NONE` reads no cookie, needs no
    session secret and calls only `GET /context`. Each signed-in request calls `GET /me`.
- **No retries anywhere.** Actions are not idempotent; a silent retry can create a record twice. Failures surface as
  `BytechefAppError` with the server's `code`, or `NETWORK_ERROR`, `TIMEOUT`, `ABORTED`, `HTTP_ERROR`,
  `INVALID_RESPONSE` client-side. A failed workflow run is data, not an exception.
- **Adapter seams.** TanStack: `handlers.ts` (plain `({data, context}) => …` functions returning JSON-serialisable
  results, since Start rejects `unknown`), `validators.ts` (plain functions that throw `TypeError`; plain objects only),
  `middleware.ts` (puts the client on `context.bytechef`) and `serverFns.ts` (the only file that calls
  `createServerFn`, re-exported only by `src/server-fns.ts`). The ready-made `executeWorkflow` does not wait (Start gives handlers no abort signal): it returns the
  run after `waitSeconds` and the browser polls `getWorkflowRun`; the core's `wait` is unbounded except by `signal`.
  `workflows.execute` rejects `waitSeconds * 1000 >= timeoutMs` with a `RangeError` before sending (a starting POST
  cut off by the client timeout leaves a started run with no `runId`). With `waitSeconds` omitted and a `timeoutMs`
  under 35 s, it sends `floor(timeoutMs / 1000) - 5` (minimum 0) so the server's 30 s default wait cannot outlast
  the client.
  AI SDK: `ai/tools.ts` builds every tool with `dynamicTool` + `jsonSchema` (validates nothing client-side; `ai` needs
  `zod` in the app), returns `BytechefAppError`s to the model as text except `ABORTED`, a 401, and a 403 that is
  `APP_DISABLED` or carries no code (rethrown to the developer; `APP_OPERATION_NOT_ALLOWED` stays model-visible since
  it lists the allowed operations), logs unavailable codes with `console.error`, tells the model a workflow `TIMEOUT`
  may have started a run, and flat names come from the
  server listing (`AppBindingKeys.toFlatKey` of the binding key, `__`, UPPER_SNAKE tool name; see Tool names) or the
  SDK's `toFlatKey` for workflows.
  Binding and workflow keys are lower-case (`^[a-z][a-z0-9_-]{0,63}$`).

## Template

`create-bytechef-app` (`sdks/frontend/automation/app/create/`, npm workspace member, same version as `@bytechef/app`)
scaffolds a TanStack Start app from the vendored `create/template/`. Design:
`docs/superpowers/specs/2026-10-07-apps-template-design.md`. The point of the template is that it is safe by default
and extensible by an AI coding agent: `AGENTS.md` says to discover with `npm run -s bytechef:status` and to reach
third-party systems only through `@bytechef/app`.

- **Two server modules, development only.** `src/server/bytechef.ts` holds only the module-level request middleware
  (`bytechefRequestMiddleware(authOptions)`, whose second element, the auth middleware, is exported as `bytechef`) and
  no `createServerFn`. `src/server/dev.ts` holds the ByteChef-calling server functions
  (`getAppOverview`, `tryAction`); `src/server/overview.ts` is the pure `buildOverview` mapping. Every client path to
  `dev.ts` is gated on `import.meta.env.DEV`: the route's loader imports it dynamically behind that check and the route
  picks the overview component on DEV, so neither the server functions nor the overview UI is in a production build,
  which renders `#placeholder`. **Why two modules and no inline gate:** Start's compiler registers only module-level
  `x = createServerFn(…)` declarations, and it registers every server function of any module the app imports, so a
  `createServerFn` cannot be declared conditionally in place. A dynamic import whose condition is
  `import.meta.env.DEV` is replaced by `false` and eliminated at build time. `NODE_ENV=development vite build` is the
  one way to ship the dev code, and `npm run check` catches it.
- **The leak check** (`scripts/check-bundle.mjs`, run by `npm run check` after `tsc` and `vite build`, and by the
  Dockerfile build) derives the dev-only server function names from `export const x = createServerFn` in `dev.ts`
  (it fails if that file is missing or declares none, so keep it) and fails when any server build file
  contains `<name>_createServerFn_handler` or imports a chunk whose base name is exactly `dev` (`./dev-<8-char
  hash>.mjs`, so a user `dev-utils.ts` does not match), or when no server build exists. It scans every build output
  that exists — client `.output/public`, `.vercel/output/static`, `dist/client`; server `.output/server`,
  `.vercel/output/functions` (Nitro writes the `.vercel/output` pair when `VERCEL=1`) — so a stale directory can only
  add failures, and the success line names the directories it scanned. It also fails when the server
  build registers any of the eleven public ready-made server functions from `@bytechef/app/tanstack-start/server-fns`
  (`<name>_createServerFn_handler`; importing one registers all eleven) unless `package.json` has
  `"bytechef": {"allowReadyMadeServerFns": true}`, which turns the failure into a warning; the template does not set
  it. The key values are those of every variable whose name ends with `BYTECHEF_APP_KEY` (so `VITE_BYTECHEF_APP_KEY`
  too), taken from `process.env` **and** from `.env`, `.env.local`, `.env.production`, `.env.production.local` parsed
  with `util.parseEnv`, and must appear in no client file; the client must also contain no `BYTECHEF_APP_KEY` and no
  `/api/app/v1`, and must contain `/_serverFn/` (a sanity check that it is a Start client build). Client code therefore
  never names the variable; setup help lives in the README and in server-side errors. The same check forbids
  `BYTECHEF_SESSION_SECRET`, `bytechef_session` and `bytechef_login` in the client, fails on the session secret's value
  in any client file (values from the environment and the same env files, never printed) and on
  `BYTECHEF_SESSION_SECRET=<value>` in a server file. `test-app/scripts/check-bundle.mjs` keeps its own copy of the
  forbidden list; `check:template` has leak cases for the secret value, its name, `bytechef_session` and
  `bytechef_login`.
- **Sign-in in the template.** The scaffolded app signs users in with no code of the author's:
  - `src/start.ts` is `createStart(() => ({requestMiddleware}))` with the composed pair from `src/server/bytechef.ts`,
    built from `authOptions = {appUrl}` where `appUrl` is the `APP_URL` server variable, read through
    `createIsomorphicFn().server(...).client(() => undefined)` so its name never reaches the client. Without
    `APP_URL` the SDK uses the request's origin. Server functions keep `.middleware([bytechef])` for the context types;
    Start runs the auth middleware once per request. `AGENTS.md` rule 9 says to keep `src/start.ts` as it is and not to
    register the sign-in middleware alone (CSRF, see **SDK**).
  - `src/routes/auth/login.tsx`, `callback.tsx` and `logout.tsx` mount the three handlers (GET, GET, POST) with the
    same options. Routes under `/auth` run without a user.
  - **What reaches the browser is a display name only.** `src/server/user.ts` (`getSignIn`, a GET server function)
    returns `{enabled, user: {name} | null}`, the name being first and last name or the login; `enabled` is
    `userAuthMode !== 'NONE'`. The root route's loader calls it and its layout renders the name with a sign-out form
    (a POST to `/auth/logout`, never a link), or a Sign in link when signed out and sign-in is on, or nothing with
    `NONE`. No token, cookie value, secret or full `context.user` is sent.
  - `.env.local` gets `BYTECHEF_SESSION_SECRET` from `create/src/env.mjs`: 48 random bytes, base64url, generated on
    every scaffold (a variable in the shell is deliberately not used), written with mode `0600`, never printed;
    `writeEnvLocal` keeps the secret of an existing file. `.env.example` lists it and `APP_URL`, both empty.
    `bytechef:status` also reports `userAuthMode` (`null` plus one stderr line when `/context` fails).
  - **The app needs ByteChef reachable to serve pages.** The middleware reads `GET /context` on every request through
    the SDK's 60-second cache (the first request, and any request after the cache expires, waits for it); when
    ByteChef is unreachable and the cache is cold, pages answer 500, in every mode including `NONE`.
- **Files in the template.** `src/routes/api/files/uploads.ts` and `content.ts` mount the three handlers with `fileOptions`
  from `src/server/files.ts`, whose `columns` is empty, so a new app opens nothing. `appUrl` there is
  `authOptions.appUrl`. Both routes list `middleware: [bytechef]`: `tsr generate` leaves out the `Register` block of
  `routeTree.gen.ts`, and without it `context` has no type in a route.
  - `src/components/files/` has `FileInput`, `Picture` and `FileButton` on `@bytechef/app/files`, with the names and most
    props of the blocks of apps run by ByteChef. They are real components of the author's app, so nothing holds a save but
    the form: while a file is pending, `FileInput` stops the `submit` event of its form in a listener on the document, in
    the capture phase, and `onBusyChange` tells the author.
  - The recipe "Files of a row" in `AGENTS.md` says what an author decides. The tests of the components are in
    `create/test/`.
- **The mock server.** `scripts/mock-bytechef.mjs` takes `--user-auth-mode=NONE|OPTIONAL|REQUIRED` (default `NONE`). With
  sign-in on it serves `/oauth2/authorize` (validating the client id, PKCE S256, `state` of at least 16 characters,
  `app:use`) and a form-encoded `/oauth2/token` with single-use codes, PKCE verification and rotating refresh tokens, plus
  `/me`; with `NONE` the endpoints in `/context` are null, as with the authorization server off. `check:template` drives
  `OPTIONAL` and a `REQUIRED` round trip (login, callback, signed-in page, sign-out) against it. For files it has one
  column, `document` of `contacts`, a `maxFileSizeBytes` of 7 MB, and `GET /__uploads` with what arrived.
- **`bytechef:status` contract** (`node scripts/bytechef-status.mjs`; the script loads `.env.local` itself with
  `util.parseEnv`, as the bundle check reads env files, and when the file is absent writes one stderr line instead of
  Node's `--env-file-if-exists` notice): JSON on stdout,
  diagnostics on stderr, exit 1 on a missing URL or key (the SDK's configuration message) or a ByteChef error
  (`BytechefAppError` code and message), with stdout empty. It is built from `/connections` first, so every allowed
  action and tool is listed even when the component is unavailable (`componentVersion: null`, `inputSchema`/
  `parameters` null; tools carry the server's flat name). `actionSchemas` is false when `/actions` failed in any way (a
  404 from an older server, a 500, a network error), and actions are then listed by name with `inputSchema: null`;
  the script adds one stderr line `Action schemas unavailable: <code or message>` and still exits 0. The development
  overview degrades the same way. A variable already in the
  environment, even an empty one, wins over `.env.local`, as it did under Node's `--env-file`.
- **Dependencies.** Every dependency is an exact version (an upstream minor release must not break every new app); the
  scaffolder rewrites only `@bytechef/app`, to its own version. `create/template/package-lock.json` locks the
  transitive dependencies; `npm run template:lock` (workspace root, `scripts/template-lock.mjs`) regenerates it from
  the template's `package.json` **without** `@bytechef/app` (published in lockstep with the scaffolder, so it cannot
  be locked ahead), and the app's first `npm install` adds that one entry and changes no locked version. The
  scaffolder keeps the lockfile for npm and deletes it for pnpm, yarn and bun with a one-line notice; with
  `--no-install` the next steps say to install before deploying, because the Dockerfile's `npm ci` needs the lockfile
  to list `@bytechef/app`. `template:lock` runs a real `npm install` plus `npm prune` (a `--package-lock-only` run left
  an `extraneous` entry) against `https://registry.npmjs.org/` with `npm_config_registry` stripped, and the
  `check:template` lock step fails on any `resolved` host other than `registry.npmjs.org`. The shadcn components import `cn` from the `cn` package
  and `Slot` from the unified `radix-ui` package, not `@/lib/utils` or `@radix-ui/react-slot`, so both stay
  dependencies; `components.json` still lists the `@/lib/utils` alias, which does not exist.
- **The generated app needs Node.js >= 22.18.0** (template `engines`; the scaffolder warns on older Node). Nitro's
  development server fails on Node 22.17 and earlier with `Vite environment "ssr" is unavailable`; 22.18.0 onward and
  Node 24 pass `check:template`. CI's `node-version: 22` resolves to the newest 22.
- **Hosting is Nitro v3 (beta).** `nitro/vite` produces `.output`; `start` is `node .output/server/index.mjs` (honours
  `PORT`/`HOST`); `vercel.json` sets `"framework": "tanstack-start"` and `"buildCommand": "npm run check"`, so every
  Vercel deploy typechecks, builds and runs the leak check against `.vercel/output`, and a failing check fails the
  deploy. The Dockerfile uses `node:24-alpine` in both stages; with a lockfile it runs `npm ci` and, if that fails,
  prints `package-lock.json does not match this npm version; falling back to npm install (locked versions are kept)`
  and runs `npm install`; without one it runs `npm install`. It runs the bundle check in its build stage, and the
  runtime stage runs as `USER node`. There are no Google Fonts. `AGENTS.md` rule 9 still has
  the agent run `npm run check` for local work.
- **The scaffolder.** No secret on the command line: there is no key flag, and `BYTECHEF_APP_KEY` is copied only from
  the environment, with a notice. `.env.local` is written with mode `0600`. `_gitignore` and `_dockerignore` are renamed
  on copy because npm strips such dotfiles from published packages; for the same reason the package's `files` list
  excludes local build output and `.env*` secrets from `template/`, and the `cpSync` filter skips the same top-level
  names. Under `npm create` the flags must follow `--`; the scaffolder refuses a second positional argument and says
  so, and it blames npm for a swallowed flag only when that flag did not reach it: `npm_config_url` non-empty, or `npm_config_install` set at all (npm writes a swallowed `--no-install` as the empty string). `--url` must be http(s); a line break in the URL or the key is refused before anything is written; `@scope/name` creates `name/` with the scoped package name. `--help`/`-h` prints the usage. Next
  steps print `npm run -s bytechef:status` for npm only (`-s` is npm's) and `<manager> run bytechef:status`
  otherwise. The workspace `.gitignore` (`sdks/frontend/automation/app/.gitignore`) carries `!create/bin/` because
  the repo-root `.gitignore` ignores `bin/`.
- **Proof in CI.** `npm run check:template` (`scripts/check-template.mjs`, mock server `scripts/mock-bytechef.mjs`,
  fixture `scripts/fixtures/app.json`) in the `sdk-app` job: it checks the formatting of the template's own files (the workspace `.prettierignore` lists the generated and starter-only ones; `npm run format` checks the same set), packs both packages, scaffolds with
  `npm exec --package=<tgz>`, checks the scaffolded lockfile against the pins and the public registry
  (`scripts/template-lockfile.mjs`; a pin bumped without `template:lock` fails), installs from the tarball and checks
  the install changed no locked version and added only `@bytechef/app` and optional peer entries (nested removals are
  reported, not failed), checks `npm ci --dry-run` passes, runs the app's `npm run check`,
  compiles every ```ts/```tsx
  block of the scaffolded `AGENTS.md` (written to `src/agents-recipes/`, `@ai-sdk/anthropic` stubbed, `ai`/`zod`
  installed `--no-save`, `tsc --noEmit`, then deleted), proves a route importing a ready-made server function and a
  `NODE_ENV=development` build each fail that check, and drives `bytechef:status` (including `/actions` answering
  404 and 500), the production server and the dev server against the mock. The run fails when the closed file routes or
  the dev server send a POST to ByteChef. The check then opens a column and tries uploads, reads, refusals, the 4 MB of
  Vercel and visitors. Linux and macOS only; needs registry access, or packages in npm's cache with
  `npm_config_offline=true`.

## Configuration

`bytechef.app.*` binds through **`ApplicationProperties`** (prefix `bytechef`, `ignoreUnknownFields=false`), as a
nested `App` class: `BytechefHosting{callsPerMinute, maxRequestBytes}`,
`Chat{answerTimeLimit, eventConcurrencyLimit, maxAnswerLength, maxMessageLength, maxRunningAnswers, messagesPerDay,
messagesPerDayOfApp, messagesPerMinute, retentionCron, retentionDays, sweepCron}`, `DataTable{summaryTimeout}`,
`Execution{concurrencyLimit, timeout}`, `Proxy{maxRequestBytes, maxResponseBytes, timeout}` and
`WorkflowRun workflow{defaultWait, maxWait, runRetentionDays, runRetentionCron}` and `Deployment{pollCron, timeout}`. A standalone
`@ConfigurationProperties` for `bytechef.app` would fail startup. No Java field initializers; defaults live in
server-app's `application-bytechef.yml` (`ApplicationPropertiesTest` covers them): 600 calls per minute and 1048576
request bytes for apps run by ByteChef and for the table calls of standalone apps; summaries of data tables 10 s; execution concurrency limit 10 and timeout
60 s; proxy 10485760 request bytes, 10485760 response bytes, 30 s timeout; workflow default wait 30 s, max wait 60 s,
run retention 90 days, retention sweep cron `0 40 2 * * *` (the `@Scheduled` placeholder repeats
that cron as its default so contexts without the yml still boot); deployment poll cron `*/30 * * * * *` and timeout
`30m` (`AppDeploymentStatusJob` falls back to 30 minutes when the timeout is unset or not positive). The values of the chats
are listed under **Chats of apps run by ByteChef**.

## Known limits and open decisions

Everything below is still true. Add a limit here, not in the section it came from.

### Sign-in and the template

- With the authorization server off, switching an instance to `NONE` or deleting it only logs a warning
  (`deleteClient`) but still clears `registered_client_id`, so a client registered while the server was on stays in
  `oauth2_registered_client`, and turning sign-in on again once the server is back fails because the id is taken.
- With the server off, an existing `REQUIRED` or `OPTIONAL` instance cannot be renamed or have its URL changed
  (`updateClient` needs the server: 409 `APP_USER_AUTH_UNAVAILABLE`).
- `workspaceRole` of `/me` is null for a custom role; the custom role's name is not exposed. Renaming the app does not
  refresh its instances' client names; only renaming an instance does. Without `bytechef.public-url`, every user token
  is invalid even though the authorization server derives its own issuer from the request.
- Sign-out does not revoke tokens: it clears the app's session cookie only (the SDK has no `revoke`), and the tokens
  stay valid until they expire (5 minutes for the access token, 60 for the refresh token) or an administrator revokes
  the grant. Per-user connections and per-need user rules are not built.
- Every page of an app needs ByteChef reachable: the SDK reads `GET /context` on every request through a 60-second
  cache, so with ByteChef down and a cold cache pages answer 500 in every mode, `NONE` included. Each signed-in request
  calls `GET /me`.
- Refresh across processes: a refresh token presented again more than 10 seconds after its rotation (for example a
  request with the old cookie that waited on a cold start that long) is refused and that response clears the session
  cookie, which signs the user out if it reaches the browser after the rotated cookie. Separately, a refresh makes the
  previous access token count as revoked at once (`AuthorizationServerTokenRevocationChecker` accepts only the
  authorization's current access token), so a request that passed the middleware with the old token just before
  another request of the same session refreshed gets `APP_USER_TOKEN_INVALID` on its next ByteChef call. The middleware
  refreshes once for its own `GET /me`, and `@bytechef/app/files` repeats a file call once; a server function fails. Both
  need requests that straddle the moment of a refresh, once per access token lifetime (5 minutes).
- A renewed cookie comes with the answer of the request that renewed it. When a person leaves the page or a server function
  is aborted just then, the answer is lost, and the person can be signed out. The calls of `@bytechef/app/files` avoid it
  only while the page is open.
- Sign-out is remembered per process. A late answer of another process that renewed the token at that moment can bring the
  session back.
- The CLI cannot set an instance's configuration; that is set in the admin UI or over GraphQL. An instance with sign-in
  on and no URL has no OAuth2 client until `instance update --url` or the admin UI sets one; a preview has the localhost
  callback from the start.
- Template lockfiles written by npm 11 drop an optional nested peer entry (`nitro/node_modules/lru-cache`, an optional
  peer of `unstorage`) that npm 10's `npm ci` requires, and npm 10's `npm install` adds it back; no single lockfile
  satisfies both. The Dockerfile (Node 24) falls back to `npm install` when `npm ci` refuses the lockfile, and CI's
  `sdk-app` job (Node 22) tolerates the re-added entry. pnpm, yarn and bun scaffolds resolve their transitive
  dependencies fresh. The devtools plugin's event bus listens on `localhost:4206` in development only and falls back to
  an OS-assigned port when that is taken.

### Versions and deployments

- Nothing was run against a real Vercel account; the deploy hook provider is tested with mocks and the reference agent
  on its own.
- The chat of an app cannot answer an approval or a question of the agent; the answer is stopped.
- A project file that was exported before apps had agents removes them when it is pulled or imported over the app.
- Deleting an agent or a workflow does not warn that an app uses it. The settings and the check before publishing show it
  afterwards.
- GraphQL `appVersions(appId)` lists the versions of an app; no REST route and no CLI command does. `release record`
  takes the commit, and the version is the one of the instance's project version.
- A draft edited back to its accepted text can count as changed (`accepted_source_revision`).
- A publish with Git sync holds the project row while it clones and pushes, and other changes of the project and its
  workflows wait for it. JGit gives up after 60 seconds without an answer (`WorkflowErrorType.GIT_SERVER_TIMEOUT`), but that
  counts per connection and read, not for the whole push, so a slow server can take longer. Git operations of a tenant also
  run one after another, so the wait can include those of other projects.
- On H2, a writer that waits for a locked project, app or file gets an error after the lock timeout (about 2 seconds by
  default) instead of queueing as on PostgreSQL.
- On H2, files cannot be written (`AssetFileWriteSupport` uses a PostgreSQL advisory lock), so an app run by ByteChef cannot
  get a source there.
- A workflow that a pull or a user adds while the project is being published can land in the version just published instead of
  the new draft: the draft's number is read before the write waits for the publish.
- A project with more than 500 apps can be exported but not imported or pulled.
- In an app run by ByteChef, a plain button that awaits something before `insert` can save the old value of a file column:
  the upload ends meanwhile, and the function still holds the value from before. A `Form` is safe, because it isn't sent
  during an upload. The guide says both.
- The memory of saved uploads (`worker/savedUploads.ts`) ends with the page, and knows nothing of a save whose answer was
  lost. Then the second save is refused with "The file is no longer there", and the person chooses the file again.
- The status sweep runs only where `appExecutor` exists (only `server-app` sets the property); elsewhere provider
  deployments are never advanced.
- A crash between claiming a release and storing the provider's answer leaves a row that blocks releases of that instance
  until the sweep fails it after 5 minutes. The provider may have accepted that release.
- The hook inherits the HTTP Client's request timeout and its response size is unbounded; the configured URLs are not
  blocked from reaching private networks, as with the HTTP Client itself.
- The sweep polls with the instance's current deployment connection, not the one the deployment started with. The
  connection picker lists connections the caller does not own; choosing one is refused by the server (toast).
- REST and CLI settings are string maps: a non-string value set over GraphQL reads back but cannot be written by the
  CLI.

### Building apps in AI Hub

- The preview reports are kept in the memory of the one server process that took them. With several nodes, the request of
  the app tab and the turn of the chat can run on different ones: `getByteChefAppPreviewErrors` then answers `NOT_OPENED`
  although the tab is open, so the assistant asks the person to open it and does not see the errors of the app. A restart
  loses the reports too. Sticky sessions help only when both requests reach the same node.
- `addDataTableColumn` changes the table at once, in the environment selected in the chat, and no card asks first. An app is
  planned in Development. So in a chat with another environment the review still says that the table has no such column.
- A column can be replaced by a `FILE` column of the same name between the review of a plan and **Allow**. When the same chat
  does it, the card checks again. When another person or chat does it, nothing notices: **Allow** computes the need again, and
  the app can open files that the card didn't name. When the column is writable, people can also add files there, and the card
  didn't say that nobody checks them for viruses. This reaches only the preview in Development, which needs `APP_MANAGE`;
  other environments confirm their needs. It holds for every type of column.
- An answered card has only the plan. It names the file columns of new tables, but not those of existing ones, and calls an
  existing table by its number.

### The icon

- An icon stored by an older version may still hold the place of a photo until it is uploaded again. So may one that a client
  sends to the endpoint itself.
- An old icon above 16 million pixels isn't shown on the page, because the viewer refuses it. Its place stays empty.
- The viewer keeps a final failure of the icon (400, 403, 404, 409, no picture, too many pixels) for the rest of the run, so
  that an app can't ask again and again. After one, the icon shows only when the app is opened again.
- A person with `APP_MANAGE` changes the logo of a running app in every environment, and nobody else looks at it before.
- The route of a running app's icon has no counter and no read limit. The viewer asks once per run, but a person with `APP_USE`
  and a client of their own can fetch the 256 KB as often as they like. The portal's route is the same. Each
  request for an icon that can't be read writes one warning into the log of the server.

### Portal

- The by-hand scenario (an administrator publishes an app, a viewer launches it signed in) was not run; the behavior is
  covered by unit, IntTest and client tests only. The non-PostgreSQL path of the two portal repositories has no test.
- The app dialog cannot clear a category (as the project dialog cannot), although the server clears on a blank name.
- Categories are global and unscoped: any existing category can be attached by id, and a name typed in the dialog can
  reuse one a project created; its name is then visible to the app's portal users. Two concurrent creates of the same
  new name can hit `uk_category_name` and answer 500, as for projects.
- A browser may keep an icon for five minutes after the caller's access is revoked (`max-age=300, private`). An app
  with a usable instance but a stored icon that is not an image answers `APP_ICON_INVALID`, as the admin read does.
- `recordAppLaunch` throws a Spring Security exception directly; its message `Access Denied` must match the guard's,
  which the drift test checks.
- Reassigning the owner of an app or instance after the owner left is not built (see **Member removal**), and the
  listener's Spring wiring has only a unit test with mocks.

### Audit and the Activity tab

- Rows of a deleted app instance appear in the workspace query only for a tenant admin; every other member, a
  workspace admin included, no longer sees them.
- In the EE `execution-app` the Activity tab's `userName` is always null (no `UserService` bean there).
- The Activity tab accumulates pages through an effect (a focus refetch can misorder rows; `useInfiniteQuery` is the
  follow-up), and its "View in External Invocations" link carries `appId` only; `?appId=` is read on mount only.

### Server and platform

- **Component visibility** (`ComponentVisibilityProvider` filtering of the listings, and the `COMPONENT_DISABLED` /
  `ACTION_DISABLED` 403s on execution) is not on this line: it arrives with `0_p_component_policies`.
- Typed bindings and an instructions endpoint were deliberately not built.
- The code-artifact plugin skills (`bytechef-code-workflow`, `bytechef-custom-component`) belong to the code_workflows
  and custom_components ports and are present only on branches that include them.
- The approval link of a workflow need (`approvalFormUrl`) cannot be withheld per need; any holder of it may
  decide the approval. Withholding it is an open follow-up.
- Action input schemas come from `ActionInputSchemaGenerator`, while tools keep the flat
  `JsonSchemaGeneratorUtils.generateInputSchema`; moving tools over is an open follow-up.
- Push to the app's `url` when scheduled results are ready (spec Decision 5) is a later follow-up: today the app reads
  them by calling the read endpoint or through a table need.

### Summaries of data tables

- The apps of one tenant can hold all 10 places of a server: three apps with four running summaries are enough. Those of
  other tenants then wait and get 429 until a place is free.
- A new selection waits behind a summary that is being retried, which can take more than a minute, and behind the
  summaries queued before it. `useSummary` keeps the old groups with `isLoading` true until its answer.
- A filter that changes on every render never matches the groups on screen, so `isLoading` stays true. The error about
  different options goes only to the bar above the app and to the report of a preview, not to the app.
- Data tables have no index on their columns except on links, so a summary usually reads the whole table.

### Data tables of standalone apps

- **From the start of a release until ByteChef sees its end** the need of the online version answers, or the one of the started
  version on the same table when only that one allows the call. A key that the new version moves to another table, or gives
  another owner column, uses the old ones until then. A column that only the new version names is refused or missing for the
  new code, and a new `CALLER_ID` value isn't set. When the code reaches the host without a release, this lasts until the
  version is switched in ByteChef.
- When the need of the online version is withdrawn while a release runs whose need has the same key and kind of rows on
  another table, the calls go to that other table.
- For an app without a deployment connection, adding or removing an owner column stops the calls for that table between the
  two steps, new code and new version, in either order.
- Code that says `all` for a table that should have an owner column shows everybody's rows. The screens and the CLI say so;
  nothing can stop it.
- Three public apps can hold all 10 places for summaries of a server (see **Summaries of data tables**).
- All visitors without a sign-in share 600 calls a minute and app, counted on each node for itself.
- Who fills a table need of an app run by ByteChef needs no right on the table, unlike for a standalone app.
- While two versions are live, `needsUser` can be true although one of the operations works without a person.
- `available` can be true while a call is refused: a list whose rows link to a table that was removed answers 409, and so does
  a summary by a link whose label column is gone.
- A request that is refused before it reaches the controller, for example for `%2F` in its path, doesn't have the error form
  of the app API.
- A multipart body, up to 80 MB, is read before its content type is refused, and that isn't counted. This holds for every
  `POST` route here, `/uploads` and `/files` included, and for the routes of apps run by ByteChef: there it is read even
  before the check of who may use the app.
- The SDK takes conditions in the form of the API (`{column, operation, value}`), not in the shorter form of `useTable`, and has
  no `loadAll`.
- **Files in a standalone app are in the memory of its server** while they pass: up to about 600 MB in one process with files
  of 10 MB, more when ByteChef's limit is higher. `maxFileSizeBytes` in the options lowers it only for uploads.
- The places for files of a standalone app count per process, and all visitors share 12 of the 20 reads.
- Every `mayRead` that lists rows is a call, and all visitors share 600 a minute. The template keeps no answers.
- On Vercel a file has up to 4 MB, known by the variable `VERCEL`. A project that hides its system variables needs
  `maxFileSizeBytes` in the options. Another host with a small limit is noticed only when it answers 413 without a code.
- With `APP_URL` set, a preview deployment under another address refuses every upload and read.
- An upload that is cut off leaves `Error: aborted` of TanStack Start in the log of the app.
- Another method on the two file routes of a template app answers with a page of the app, not with 405.
- `FileInput` of the template can't hold a save that sends no submit event, `form.submit()` and a button with `onClick`
  included, nor a field in a portal outside its form. `onBusyChange` is for these. A whole `<form method="dialog">` is held.
- In a hidden tab a picture that is already loading still repeats for up to 2 minutes.
- `automation app confirm` describes a row in use by what the live version does, not by what the confirmed version will do.
  When that version only adds an owner column, the need confirmed before still covers it. Unless `confirm` names the table
  again with `--table`, the CLI says that the table needs sign-in only in `app status` after the deployment. The review of
  the deployment in ByteChef says it before.
- A version without the owner column that a live version has opens the rows people saved as their own, and needs no new
  confirmation when a need without that column is still confirmed. Only the review of the deployment in ByteChef warns
  about it. A deployment changed by the CLI, the API or the assistant has no such warning; `app status` then says what
  whoever the app lets in can do. The review compares by table key, so it also warns when the key moves to another table.

### Chats of apps run by ByteChef

- The live text is only on the server that took the message. When that server is lost, up to 2 seconds of text
  (`save-interval`) are lost too, and the answer ends after the time limit.
- An open stream notices that the person signed out or lost the access at the next check, up to 15 seconds later. The check
  uses the person who opened the stream, so signing out alone does not close it.
- When `server-app` runs with separate coordinator, worker and execution apps, every message ends `FAILED` for now. The other
  apps do not contain the app modules.
- An approval or a question ends the answer. A question of a called agent is not asked at all (`.agents/hitl-approvals.md`).
- Only the memory of the built-in Chat Memory is deleted with a conversation.
- After a stop, an open tool call is dropped from the memory only by version 2 of Chat Memory (`SessionMemoryAdvisor`).
- `ModelUtils` of the LLM components replaces `{` and `}` in every message with spaces, so the model does not see the
  braces of code or JSON that a person writes. This is so in every chat.
- The number of messages per minute is counted per node.

### File columns

- Three keys (a person, or the visitors of one app instance) can hold all 10 places for reads of a node for 2 minutes at a
  time, with downloads they take slowly. A last piece that is stuck lasts a little longer: a blocked write ends only at the
  connection timeout of the server.
- When the storage fails after the eleventh waiting upload of a person was entered, the oldest one is already gone, for
  nothing.
- When an upload is replaced while its content is still being stored, and the node stops after storing it and before
  discarding it, the content stays in the storage, and nothing knows of it.
- Upload places count per person and app instance. So one person with several apps, or five people, can hold all 10
  upload places of a node.
- There is no quota per person. One person can fill the space for files of a workspace and environment, and then every app
  there gets 507 until files are removed.
- `SHOW` keeps a read out of the activity, and the caller chooses it. So the list of reads is only as honest as the
  caller, also for an app run by ByteChef, where a signed-in person can send the call themselves.
- A file name that the header check refuses (`AppFileNameHeader`) leaves no entry in the activity.
- A `READ_FILE` success in the activity means that the file was read, not that it arrived.
- A reader that is cut off after 2 minutes leaves three ERROR entries in the log: one for the writer and two for the
  dispatch to `/error`, which is refused. They name no file.
- A sender that falls silent gets the 408 of Tomcat after 60 seconds, without an `errorCode`, on the upload route of a
  standalone app too (**Files of apps run by ByteChef**). One that sends a byte every few seconds is stopped after about
  2 minutes with 400 `APP_FILE_NOT_RECEIVED`.
- In apps run by ByteChef, Cancel ends only the sending. The server isn't told, so an upload that had already arrived waits
  until the daily job.
- The eleventh waiting upload of a person removes the oldest, which can belong to another field of the same form. The save
  then fails, and the person has to choose that file again.
- An upload has 60 seconds for the preparation and 130 seconds for the sending. On a slow connection a file below the limit
  can be impossible to send.
- An `insert` refuses the whole value of a file from another row, so an app can't copy a file to a new row.
- The original of a photo is never stored, only the smaller one. A turned PNG can come out smaller than 2,048 px, and an
  animated WebP becomes a still picture.
- `uploadFile` of `tables.own` and `tables.all` and the API take a photo as it is, with its place. Only the browser's parts
  redraw it.
- Videos keep the place where they were taken: only JPEG, PNG and WebP are redrawn, every other accepted file is uploaded
  as it is. So do BMP, JPEG XL, unlisted brands of HEIC and some raws of cameras, which aren't recognized as pictures.
- A picture above 50 MB or 64 million pixels is refused before the redrawing (`preparePicture.ts`). A stored one above 5 MB
  or 16 million pixels isn't a picture for the server (`PictureHeaders`), so it can only be saved.
- An owner column limits only what the app shows. Members with `DATA_TABLE_VIEW` open every file on the page of the data
  table.
- `Picture` always loads the whole stored file, also for `size="small"`. There are no thumbnails.
- With more than about 30 large pictures in view, some show only their `alt`.
- The frame decodes one picture at a time. Behind one that never finishes, the others wait up to 60 seconds. The same holds
  for uploads behind a file that can't be read.
- Nobody has tried files in Safari or on a real phone yet. WebKit was tested only in Playwright.

### Linked data tables

- An app can't limit the choices of a link to a person's own rows or by a filter.
- A listed column that is removed from the linked table disappears from the rows without an error. Without its label
  column a link shows ids, and only a summary by that link is unavailable.
- A link rule that changes from `BLOCK` to `CLEAR` while an app deletes is noticed on PostgreSQL. On H2 a short gap
  stays. There a delete while a link is moved to another table can also leave a link to a row that no longer exists.
- In `options`, a search for `İ` finds every `i` on PostgreSQL, but not on H2.
- `AppPreviews` drops the row of a moved link when it refreshes the preview, for example when new workflows are deployed.
  The person then chooses the table again. When the plan uses the table under another key, a move is recognized only by
  the name: another table with the same name isn't reported, and a linked table that was only renamed is reported as
  moved.
- Choosing the same table again in the needs editor adds its new plain columns to the need. **What saving accepts** lists
  them.
- `useTable` shows a changed label only after a reload, because a write to the linked table reloads only that table.
- After a linked table is renamed, the **Preview** tab, the dialog that confirms the needs, the panel of the deployed app
  and the text of a promotion still show the name in the need. The server compares the id, so the app keeps working.
- A delete and a change of a link at the same moment can block each other when two tables link to the same table. The
  database then stops one of them. If it is the delete, the app gets the general 500, nothing is deleted, and a second try
  works.
- A chart made from `data` remembers which labels are links for the 10,000 links used last. For older ones, two rows with
  the same name become one line or give an error. A chart of a summary isn't affected.
- A select with two empty options goes back to the first one.

### Execution and proxy

- Response-spool write failures inside `http.execute` still classify as 502, and header values with chars above
  0xFF pass validation and the JDK rejects them (500, not 400). Both need a platform change.
- A non-App `ConfigurationException` from `executeAuthorizationApply` reaches the app as 422 `COMPONENT_ERROR` with
  the cause's `toString()` (same channel as the action path).
- Lane permits: the permit wait and the run share one deadline, so the timeout bounds end-to-end latency; a call that
  ignores interrupts keeps its permit until it returns. A per-app cap is a follow-up. `InterruptedException` is reported as a timeout. Refused attempts (allow-list or availability) are not
  recorded in the invocation log.
- `getTools`/`getBindings`/`getActions` read credential-store state per confirmed connection and list the operations of
  unavailable connections (see Action listing).
- `AppConnection.getAppInstanceId()` and `setProxyAllowedMethodList(null)` are NPE hazards (brief-mandated shape).
- A bearer whose tenant id contains characters outside `[A-Za-z0-9_]` (for example `base64("!!!:abc")`) is answered
  **403**, not 401, on every `/api/**` path of every key type: `TenantAwareApiKeyAuthenticationFilter`
  (`platform-security-web-api`, the MCP filter, untouched by this work) wraps the request in
  `TenantContext.runWithTenantId` before any key-type filter runs, and its `IllegalArgumentException` surfaces as an
  error dispatch. `AppApiKeyAuthenticationConverter`'s own tenant validation is correct but is not reached for that
  input on the monolith. The fix belongs in that filter (fall through on an invalid tenant id).
- The touch write's `REQUIRES_NEW` begin/commit failures escape `AppInstanceServiceImpl`'s catch (500); `AppPrincipal.current()`
  ignores `isAuthenticated()`; `AppAuthenticationToken.getName()` returns the principal's record `toString`, which
  matters if auditing ever reads it.
- `AppSecretKeyDTO`, `AppInstanceService.CreatedAppInstance`/`RotatedKey`, `AppSecretKeys.GeneratedKey` and
  `AppGraphQlMapper.AppInstanceSecretKeyResponse` redact the key in `toString`. The generated `AppInstanceSecretKeyModel` (REST)
  cannot be edited and still prints it; do not log it.
- The connection-delete DTO's used-flag builds description strings and fetches the app per confirmed connection on list pages.
- Pre-existing and out of scope: `TrialFilter` (`billing.enabled`) re-runs the chain under a session tenant when a
  session cookie accompanies an API key; AWS temp storage keys by name without a UUID; the OAuth2 refresh race.

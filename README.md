# new-api-spring

An independently maintained Spring Boot rewrite of the
[New API](https://github.com/QuantumNous/new-api) backend. This repository is
not an official QuantumNous project and is not affiliated with or endorsed by
QuantumNous.

The rewrite is based principally on upstream Go revision
[`a63364d156cf2a64f1c3d1ee4923d73d5f3222a1`](https://github.com/QuantumNous/new-api/commit/a63364d156cf2a64f1c3d1ee4923d73d5f3222a1).
It replaces the Go backend with a Java 21 and Spring Boot implementation while
preserving compatible API behavior, business rules, database semantics, and
provider integrations. Rewrite documentation lives under `docs2/`.

## License and attribution

This project is distributed under the [GNU Affero General Public License
version 3](LICENSE), including the applicable additional terms preserved from
the upstream project. See [NOTICE](NOTICE) for upstream attribution, the
required user-interface notice, and the modification statement. Direct Maven
dependency licenses are summarized in
[THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).

If you run a modified version as a network service, AGPLv3 section 13 requires
you to offer the corresponding source code of the version actually running to
users who interact with it remotely.

## Current Phase

- Phase 1 (minimum viable trunk) is complete.
- Phase 2 (Gemini / Vertex AI sync relay, runtime side-effect completion, system task scheduler, admin operation views) is complete for the current planned scope; deferred items are tracked below.
- Phase 3 (async task infrastructure) is complete for the current planned scope, including Gemini / Vertex Veo submission, polling, realtime fetch refresh, content proxy, terminal settlement and terminal event logging placeholder.
- Phase 4 is complete for the current planned scope, including Google / Qwen streaming ASR and TTS, misc compatibility, Passkey, security middleware and explicit low-priority placeholders.
- Phase 5 is complete for the current planned scope, including Anthropic / Vertex native relay, Vertex Imagen / Veo, real notification delivery and the local mock payment / redemption / subscription funding loop.
- Phase 6 is in progress. Epay live integration and OpenAI Realtime live-channel validation are deferred for lack of environments; the Realtime implementation and optional ClickHouse log-store implementation are complete in code. LinuxDO and WeChat login / binding are next.
- Phase 7 contains the deferred io.net, Discord, OIDC, Telegram and custom OAuth integrations.

## Phase 1 Delivered Capabilities

- Startable Spring Boot application with `bootstrap / web / application / domain / infrastructure / support / common` package layout.
- Request context / requestId propagation, unified response and exception mapping, `/health` and `/api/status` endpoints.
- Startup coordinator with Option, Pricing, ChannelCache and PerfMetricFlush bootstrap hooks.
- Flyway core schema baseline for Phase 1 tables and Phase 2 auxiliary schema (subscription funding, perf metrics, system task, system instance, authz).
- MyBatis-Plus entities and mappers for core tables, Option repository backed by MyBatis-Plus when the datasource is enabled.
- Option definition catalog, default value merge, environment override and local snapshot cache; Option list / get / update / refresh endpoints.
- Admin authentication backbone with HttpSession + `users.access_token` fallback; `UserAuth` / `AdminAuth` / `RootAuth` annotations, interceptors and minimal auth endpoints.
- User, Token and admin user management endpoints; token auth utility for later `TokenAuth` / `TokenAuthReadOnly` integration.
- OpenAI-compatible billing endpoints for `/dashboard/billing/subscription` and `/dashboard/billing/usage`.
- OpenAI-compatible relay model endpoints for `/v1/models` and `/v1/models/{model}`.
- OpenAI-compatible non-stream and stream relay forwarding for `/v1/chat/completions` and `/v1/completions`, including usage extraction, consume / error log persistence and refund on failure.
- Non-stream audio relay for `/v1/audio/speech`, `/v1/audio/transcriptions` and `/v1/audio/translations` (streaming ASR / TTS is out of scope for Phase 1 and Phase 2).

## Phase 2 Delivered Capabilities

- Gemini native relay: `/v1beta/models`, `/v1beta/openai/models`, `generateContent`, `streamGenerateContent` (usage, billing, log, affinity success write-back and error unwind reuse the Phase 1 relay trunk).
- Vertex AI sync relay minimum subset: `ChannelTypeVertexAi = 41` recognition, API Key / Service Account JSON auth boundary, Vertex URL builder and OAuth token cache. Claude / OpenSource sub-modes were completed later in Phase 5.
- Qwen / DashScope streaming via the OpenAI-compatible trunk (`compatible-mode` URLs, `X-DashScope-SSE`, `top_p` boundary correction).
- Automatic channel disable on relay failure (`ChannelErrorClassifier` + `ChannelRuntimeGovernanceService` + unified `ChannelDisableTrigger`), backed by `ChannelDisableExecutorBootstrap` and `LoggingRootNotifier` placeholder. Trunk (OpenAI-compatible), Gemini native and non-stream audio orchestrators all forward failure samples to the same trigger.
- Automatic channel enable on channel-test success and disable on batch channel-test failure (`ChannelEnableService` + `ChannelTestClient` + `ChannelTestService` + `ChannelTestTaskHandler`); OpenAI-compatible chat / embeddings / rerank / responses / responses compact, manual stream tests and channel-test logs are supported, while Codex-specific / non-OpenAI stream test, non-OpenAI protocol test types and real test-quota settlement are deferred to a later Step 18.x increment.
- Multi-key runtime governance (`ChannelKeyRuntimeService`): decode, polling / random selection, per-key disable and channel-test-triggered restore aligned with the Go `enableSelectedKeyWhenChannelAutoDisabled` semantics.
- Channel affinity skeleton (`ChannelAffinityService` + local/Redis cache): model / path / user-agent / value regex, gjson, request-header and controlled context key sources, preselect, per-rule TTL, success write-back, `switch_on_success`, `skip_retry_on_failure` retry-chain cutoff, `keep_on_channel_disabled=false` current-key cleanup, Go default rules (codex / claude cli trace), `param_override_template` merge execution and cache / usage stats views. Rule management UI is still deferred.
- Performance sampling (`RelayPerformanceSampler` + `PerfMetricAggregator` + `PerfMetricRedisActiveBucketStore` + `PerfMetricFlushService`): success / failure / TTFT sampling for OpenAI and Gemini trunks, in-memory hot bucket, Redis active bucket write-through, scheduled DB flush and retention cleanup.
- Model request rate limit (`ModelRequestRateLimitService`) aligned with the Go userId dual-counter and token / user group threshold override.
- System task scheduler core (`SystemTaskService`, DB lease in `SystemTaskRepository`, `SystemTaskRunner`, progress reporting and log cleanup / channel test / model update handlers); async media polling handlers were added later in Phase 3.
- Admin operation views for logs, quota data / flow quota, log cleanup, system instance heartbeat, performance management, authz catalog and administrator audit.
- Login and console core endpoints (`GET /api/setup`, `GET /api/status`, `POST /api/user/login`, `GET /api/user/self`) needed by the front-end console.

## Phase 2 Known Deferred Items

- Channel affinity rule management: OptionSnapshot-backed runtime rule editing and generic request-scoped context extension remain deferred.
- Redis-backed perf metric active bucket query merge for cross-node near-realtime query.
- Codex-specific / non-OpenAI streaming channel test and non-OpenAI protocol test type coverage.

## Phase 3 Delivered Capabilities

- Task domain model, public `task_xxx` id and private upstream task id separation, query controllers for `/api/task`, `/api/task/self`, `/v1/videos/{task_id}` and `/v1/video/generations/{task_id}`.
- OpenAI Video style submit routes for `/v1/videos`, `/v1/video/generations` and authenticated remix placeholder protection.
- Gemini Veo and Vertex Veo real async submission, full pre-consume billing, task persistence, usage accounting and channel failure governance.
- `async_task_poll` system task handler, timeout compensation, CAS status advance, Gemini / Vertex realtime fetch refresh and OpenAI Video conversion.
- Terminal failure refund, success quota delta settlement and legacy timeout no-refund compatibility.
- Video content proxy for data URI and SSRF-protected remote content.
- Terminal event logging placeholder published only after a winning terminal CAS transition.

## Phase 3 Current Gap

- The Spring-specific generic task terminal notification publisher remains a logging placeholder; Go has no equivalent generic task terminal user notification flow.
- Sora real submission, query, multipart rewrite, remix upstream orchestration and content download remain outside the current phase plan.
- Suno / Midjourney / other video platform full chains are not part of the current Phase 3 increment.

## Current Notes

- The project target is Java 21 and Spring Boot 3.5.12.
- Local compilation and verification should use JDK 21.
- `local` profile keeps datasource and Flyway excluded so the skeleton can start without MySQL.
- `dev` profile enables datasource and Flyway for real migration execution.
- Authenticated management APIs require `New-Api-User` header to match the authenticated user id.
- Admin permission persistence now loads `authz_roles` / `casbin_rule`; the current catalog is the Go-compatible channel permission matrix, with broader resource catalogs left incremental.
- Token key storage is isolated behind `TokenKeyCodec`; production encryption boundary is still to be replaced.
- `channel_info` (JSON) fields such as `is_multi_key`, `multi_key_size`, `multi_key_status_list`, `multi_key_polling_index`, `multi_key_mode` are parsed on demand by `ChannelKeyRuntimeService` / `ChannelQueryService` rather than mapped as first-class `ChannelEntity` columns, matching the Go behavior.

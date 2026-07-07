# Discord API Coverage Expansion Spec

Date: 2026-07-07

## Goal

Expand `discord-mcp` into an agent-safe Discord administration MCP server with broad Discord API coverage, while prioritizing the APIs needed to configure and maintain a Discord server without using the Discord UI.

## Background

The current MCP server uses Spring Boot, Spring AI MCP, and JDA.
It already exposes tools for common guild administration work such as channels, categories, roles, channel permission overwrites, messages, invites, forums, scheduled events, moderation, emojis, webhooks, and voice channel member movement.
It does not currently expose important Discord server customization APIs such as guild settings, Community feature setup, welcome screen management, onboarding, AutoMod, audit logs, guild templates, stage instances, stickers, soundboard sounds, advanced thread management, pins, polls, and richer message operations.
Discord's official HTTP API contains several resource families that are not central to server customization but should still be classified and wrapped when they are feasible with the configured bot token or application token.

## Chosen Approach

Use a hybrid JDA plus raw Discord REST architecture.
Keep JDA for endpoints it supports well and add a small shared REST client for endpoints that JDA does not expose or does not expose with the needed request fields.
Expose low-level Discord resource wrappers for completeness and high-level idempotent tools for agent-driven server setup.
Add a coverage matrix that classifies every relevant Discord API resource as implemented, intentionally unsupported, or blocked by OAuth or platform constraints.

## Delivery Phases

Phase 1 is the server setup MVP.
It includes the shared REST foundation, guild settings, Community features, welcome screen, onboarding, Community invites, idempotent role and channel setup, permission tools, audit logs, and AutoMod.
Phase 2 completes broad bot-token Discord resource coverage.
It includes advanced messages, threads, media channels, stickers, soundboard, stage instances, templates, scheduled event depth, integrations, webhooks, application-adjacent APIs, and the coverage matrix.
Phase 3 is future-only OAuth and interaction work.
It includes user OAuth-token operations, full application command and interaction management, incoming interaction handling, Social SDK APIs, RPC APIs, and Discord voice media transport.

## Project-Wide Constraints

Java version is 17.
Spring Boot version is 4.0.2.
Spring AI version is 2.0.0-M4.
JDA version is 6.4.1.
Discord REST API version is v10.
The bot token is read from `DISCORD_TOKEN`.
The optional default guild ID is read from `DISCORD_GUILD_ID`.
Existing MCP tool names and parameter semantics remain backward compatible unless a tool is explicitly documented as extended.
No user OAuth token storage is added in this spec.
Endpoints that require a user OAuth token are classified in the coverage matrix and are not exposed as write-capable MCP tools.
All mutating tools that support Discord audit log reasons include a `reason` parameter.
All permission-facing tools accept Discord permission names as the primary interface and may continue to accept raw string bitfields for compatibility.
Permission values are parsed and formatted with Java `BigInteger`, not Java `long`.
Do not modify `CHANGELOG.md` or any auto-generated files.

## Functional Requirements

1. The server provides a shared Discord REST client that can call Discord API v10 with the bot token, JSON bodies, query parameters, multipart requests where needed, audit-log reasons, Discord error mapping, and rate-limit retry handling.
2. The server preserves all existing MCP tools and existing documented behavior.
3. The server exposes guild settings tools for reading and modifying guild metadata, moderation defaults, system channels, Community channel fields, mutable guild features, guild widget settings, vanity URL reads, and incident actions.
4. The server exposes Community setup tools for enabling or disabling Community features when Discord permits it and for setting rules, public updates, safety alerts, preferred locale, and description fields.
5. The server exposes welcome screen tools for reading and modifying enabled state, welcome channels, and description.
6. The server exposes onboarding tools for reading onboarding, validating onboarding plans, and modifying prompts, options, default channels, enabled state, and mode.
7. The server enforces Discord onboarding constraints before enabling onboarding and returns a clear validation report when constraints are not met.
8. The server extends invite support for role-granting invites and targeted-user invites where Discord's API supports them.
9. The server exposes audit log tools with filtering by user, action type, target, pagination cursor, and limit.
10. The server exposes Auto Moderation tools for listing, getting, creating, modifying, and deleting guild AutoMod rules.
11. The server exposes member administration tools for getting members, listing members, searching members, reading role member counts, reading individual bans, bulk banning, previewing prune counts, and beginning a prune.
12. The server exposes integration tools for listing guild integrations and deleting a guild integration.
13. The server exposes advanced channel tools for setting voice channel status, following announcement channels, triggering typing indicators, bulk channel position updates with `lock_permissions`, media channel support, and creating or modifying all guild channel fields that are supported by Discord and relevant to guild channels.
14. The server exposes thread lifecycle tools for starting threads from messages, starting standalone threads, starting forum or media posts, joining and leaving threads, adding and removing thread members, getting thread member data, listing thread members, and listing archived thread pages.
15. The server exposes advanced message tools for rich message send and edit, embeds, attachments, allowed mentions, crossposting, bulk delete, pins, reaction listing, reaction deletion, and attachment metadata.
16. The server exposes poll tools for creating poll messages, getting answer voters, and ending polls.
17. The server exposes webhook completion tools for getting, editing, deleting, executing, and reading or editing webhook messages when supported by Discord.
18. The server exposes sticker tools for listing, getting, creating, modifying, and deleting guild stickers, plus reading public sticker and pack data.
19. The server exposes soundboard tools for listing default sounds, listing guild sounds, getting, creating, modifying, deleting, and sending soundboard sounds where Discord permits bot-triggered sending.
20. The server exposes stage instance tools for creating, reading, modifying, and deleting live stage instances.
21. The server exposes guild template tools for getting templates, listing guild templates, creating, syncing, modifying, and deleting templates.
22. The server improves scheduled event coverage by adding get-single-event support, recurrence fields where Discord supports them, cover image support, and stricter status transition validation.
23. The server exposes role management depth for role positions, role member counts, role icons, unicode emoji, and the role colors object where Discord supports them.
24. The server exposes application and application-adjacent APIs that are feasible with the bot or application token, including current application reads, allowed current application edits, application emoji, application role connection metadata, entitlements, SKUs, and subscriptions.
25. The server classifies OAuth-only user APIs, Social SDK APIs, RPC APIs, full voice media transport APIs, incoming interaction handling, and application command management as outside the MCP server's write-tool scope unless a future OAuth or interaction subsystem is explicitly added.
26. The server exposes idempotent agent-safe tools for ensuring roles, categories, channels, permission overwrites, onboarding configuration, and Community configuration.
27. The server exposes snapshot and diff tools that let an agent preview the guild state and proposed changes before mutating a guild.
28. The README documents each new tool family, required bot permissions, required privileged intents, and limitations.
29. The repository includes tests for request construction, permission parsing, validation behavior, Discord error handling, rate-limit handling, and each new service's tool-level behavior.

## Architecture

### REST Client Layer

Create a support package under `src/main/java/dev/saseq/services/support`.
The package owns Discord REST request construction, response parsing, error mapping, rate-limit handling, audit-log reason encoding, and permission parsing.
The REST client uses Java 17 `HttpClient` and Jackson through Spring Boot's configured JSON support.
The REST client never logs the bot token.
The REST client preserves route bucket metadata from Discord rate-limit headers and distinguishes global, shared, and user-scoped 429 responses.

### Service Layer

Each Discord resource family gets a focused Spring service with MCP `@Tool` methods.
Services use JDA for existing and strongly typed operations where it is adequate.
Services use the shared REST client for endpoints or fields that JDA does not expose.
Services return concise human-readable output that is still structured enough for an agent to parse.

### Agent-Safe Operations

Agent-safe tools are named with `ensure_`, `preview_`, `export_`, `diff_`, or `apply_`.
These tools prefer idempotence, preflight validation, and explicit no-op responses over blind mutation.
The implementation must not delete channels, roles, templates, stickers, sounds, or messages as part of an `ensure_` tool.
Every agent-safe mutating workflow supports `dry_run`.
Every agent-safe mutating workflow returns a before and after diff for resources it creates or updates.
Deterministic matching is by Discord ID when present and by normalized name plus resource type when ID is absent.

### Coverage Matrix

Add `docs/discord-api-coverage.md`.
The matrix lists each official Discord API resource family and each endpoint group considered by this spec.
Each entry has a status of `implemented`, `intentionally unsupported`, or `blocked`.
Each unsupported or blocked entry includes a reason.

## Tool Families

### Guild Settings and Community

Tools include `get_guild_settings`, `edit_guild_settings`, `set_community_features`, `get_guild_widget_settings`, `modify_guild_widget`, `get_guild_widget`, `get_guild_vanity_url`, and `modify_guild_incident_actions`.
Community setup must support `COMMUNITY`, `DISCOVERABLE`, `INVITES_DISABLED`, and `RAID_ALERTS_DISABLED` feature changes only when Discord permits them.
Enabling or disabling `COMMUNITY` requires the bot to have `ADMINISTRATOR`.
Other mutable guild features use the permissions required by Discord for that feature.
The implementation must surface Discord permission failures clearly.

### Welcome Screen and Onboarding

Tools include `get_welcome_screen`, `modify_welcome_screen`, `get_onboarding`, `validate_onboarding_plan`, and `modify_onboarding`.
Onboarding prompt and option payloads are accepted as JSON strings to avoid dozens of fragile positional parameters.
Validation checks channel existence, role existence, prompt option references, default channel count, and `@everyone` send-message availability before enabling onboarding.

### Invites

Existing invite tools remain available.
New tools include `create_role_granting_invite` and `create_targeted_invite`.
The targeted invite tool accepts target user IDs as a comma-separated string or newline-separated string and internally builds the multipart CSV payload expected by Discord.

### Integrations, Webhooks, and Channel Positioning

Tools include `list_guild_integrations`, `delete_guild_integration`, `bulk_update_channel_positions`, `get_webhook`, `edit_webhook`, `execute_webhook`, `get_webhook_message`, `edit_webhook_message`, and `delete_webhook_message`.
Slack-compatible and GitHub-compatible webhook execution endpoints are classified in the coverage matrix and may be implemented only if the request and response behavior can be represented safely through MCP.
Bulk channel positioning supports `lock_permissions` when moving channels between categories.

### Audit, AutoMod, and Member Administration

Tools include `get_guild_audit_log`, `list_auto_moderation_rules`, `get_auto_moderation_rule`, `create_auto_moderation_rule`, `edit_auto_moderation_rule`, `delete_auto_moderation_rule`, `get_member`, `list_members`, `search_members`, `get_role_member_counts`, `get_ban`, `bulk_ban`, `get_prune_count`, and `begin_prune`.
AutoMod rule trigger metadata and action metadata are accepted as JSON strings.

### Channels, Messages, Threads, and Polls

Tools include `set_voice_channel_status`, `follow_announcement_channel`, `trigger_typing`, `start_thread_from_message`, `start_thread`, `join_thread`, `leave_thread`, `add_thread_member`, `remove_thread_member`, `get_thread_member`, `list_thread_members`, `list_public_archived_threads`, `list_private_archived_threads`, `list_joined_private_archived_threads`, `send_rich_message`, `edit_rich_message`, `crosspost_message`, `bulk_delete_messages`, `list_channel_pins`, `pin_message`, `unpin_message`, `get_reactions`, `delete_user_reaction`, `delete_all_reactions`, `delete_all_reactions_for_emoji`, `create_poll_message`, `get_poll_answer_voters`, and `end_poll`.
Tools that require message content access document the `MESSAGE_CONTENT` privileged intent requirement.
Channel tools explicitly support Discord media channels where the endpoint is shared with forum channels.

### Stickers, Soundboard, Stage Instances, Templates, and Scheduled Events

Tools include guild sticker CRUD, sticker pack reads, soundboard CRUD, soundboard send, stage instance CRUD, guild template CRUD and sync, and scheduled event improvements.
The bot configuration documents `GUILD_EXPRESSIONS` when expression cache or event behavior is needed.

### Application and Commerce APIs

Tools include current application reads, allowed current application edits, application emoji CRUD, application role connection metadata read and update, entitlement reads and test entitlement management, SKU listing, and subscription reads.
Tools that require application ownership or special monetization eligibility return clear Discord errors when the bot token lacks access.
User OAuth-only operations are classified in the coverage matrix rather than implemented as MCP write tools.
Application command and interaction APIs are classified in the coverage matrix and deferred to a future interaction subsystem.

## Error Handling

Discord 400, 401, 403, 404, 409, and 429 responses are mapped to user-readable MCP tool errors.
Permission errors include the likely Discord permission when it can be inferred.
Rate-limit responses use `Retry-After` or `retry_after`.
The REST client performs bounded retries for 429 responses and never retries non-idempotent mutating requests more than once unless Discord explicitly returns a retry delay before processing.

## Testing Requirements

Unit tests cover permission-name parsing and raw bitfield compatibility.
Unit tests cover Discord REST request construction for JSON, query strings, audit-log reasons, and multipart targeted invites.
Unit tests cover rate-limit retry parsing.
Unit tests cover onboarding validation failures and success conditions.
Service tests use mocked JDA objects or a mocked Discord REST server and do not call the live Discord API by default.
Optional E2E tests may run against a disposable test guild only when `DISCORD_TOKEN` and `DISCORD_GUILD_ID` are explicitly set.
E2E tests create resources with a `discord-mcp-test-` prefix and clean them up after verification.

## Documentation Requirements

README tool listings are updated for every new tool family.
README setup instructions include required bot permissions and optional privileged intents.
`docs/discord-api-coverage.md` is added and kept current with each implemented group.
Documentation clearly distinguishes bot-token supported tools from OAuth-only or platform-only APIs.

## Acceptance Criteria

1. `mvn test` passes.
2. `mvn -DskipTests package` passes.
3. Existing MCP tools remain registered.
4. New MCP services are registered in `DiscordMcpConfig`.
5. The coverage matrix exists and classifies all official HTTP API resource families from Discord's documentation index.
6. README documents new tools and setup requirements.
7. No secrets are logged or committed.
8. No `CHANGELOG.md` or auto-generated file is modified.











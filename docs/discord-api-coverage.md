# Discord API Coverage

This matrix describes how this MCP server maps Discord API resource families into bot-token MCP tools.
It is intentionally conservative for agent use.
Destructive helper workflows are limited to explicit Discord mutation tools, `bulk_delete_messages` requires exact `CONFIRM`, and planning tools reject delete or remove operations, preserve existing permission overwrite fields that callers omit, and only enable `COMMUNITY` when requested explicitly.

| Resource family | Status | MCP coverage | Notes |
| --- | --- | --- | --- |
| Application | Implemented | `get_current_application` and `edit_current_application` cover `GET /applications/@me` and allowed `PATCH /applications/@me` fields. | Bot-token current application routes are exposed. |
| Application Emojis | Implemented | `list_application_emojis`, `get_application_emoji`, `create_application_emoji`, `edit_application_emoji`, and `delete_application_emoji` cover application-owned emoji CRUD. | Image data URI size and name validation run before mutation. |
| Application Role Connection Metadata | Implemented | `get_application_role_connection_metadata` and `update_application_role_connection_metadata` cover metadata read and replacement. | The five-record Discord limit is validated before mutation. |
| Audit Logs | Implemented | Audit log reads expose documented filters for user, action type, cursor, and limit. | Read-only bot-token audit log access is supported. |
| Auto Moderation | Implemented | AutoMod list, get, create, edit, and delete tools cover guild Auto Moderation rules. | Trigger and action metadata are accepted as JSON. |
| Channels | Implemented | Channel, category, forum, media, thread, pin, reaction, permission overwrite, and bulk position tools cover the channel family. | Bulk position channel IDs are validated as Discord snowflakes before mutation. |
| Emoji | Implemented | Guild emoji CRUD and application emoji CRUD are exposed. | Guild emoji permissions still depend on Discord server-side checks. |
| Entitlement | Implemented | Entitlement list, get, consume, create test, and delete test tools are exposed. | Entitlement filters are validated and serialized as Discord query parameters. |
| Guild | Implemented | Guild reads, settings edits, widget settings, vanity URL reads, incident actions, Community setup, and agent-safe planning helpers are exposed. | `export_guild_snapshot`, `preview_guild_layout_plan`, and `apply_guild_layout_plan` help agents plan changes without learning the Discord UI; Community enablement requires an explicit request. |
| Guild Scheduled Event | Implemented | Scheduled event create, edit, delete, list, get, users, and status-transition paths are exposed. | Status changes use REST PATCH so audit reasons can be passed. |
| Guild Template | Implemented | Guild template get, list, create, sync, edit, and delete tools are exposed. | Template code is treated as an opaque string. |
| Invite | Implemented | Invite create, list, delete, and public invite detail tools are exposed. | Community invite helper role and user IDs are validated as Discord snowflakes before mutation. |
| Lobby | Intentionally unsupported | No Lobby MCP tools are exposed. | Discord Lobby and Social SDK flows are not appropriate for bot-token server customization. |
| Message | Implemented | Send, edit, delete, read, rich message, crosspost, bulk delete, pin, reaction, and poll message tools are exposed. | Bulk delete requires exact `CONFIRM`; message content availability still depends on Discord privileged intent configuration. |
| Poll | Implemented | Poll creation, voter reads, and poll ending are exposed through message and poll tools. | Poll operations use documented channel message routes. |
| SKU | Implemented | `list_skus` exposes application SKU reads. | SKU reads are bot-token application commerce routes. |
| Soundboard | Implemented | Default sound reads, guild sound CRUD, and sound send tools are exposed. | Sound upload payloads are validated before mutation. |
| Stage Instance | Implemented | Stage instance create, get, edit, and delete tools are exposed. | Topic, privacy level, and scheduled event references are validated. |
| Sticker | Implemented | Public sticker reads, sticker pack reads, and guild sticker CRUD are exposed. | Sticker upload payloads are validated before mutation. |
| Subscription | Implemented | Subscription list and get tools are exposed for SKU-scoped routes. | Bot-token subscription list calls require `user_id`; OAuth subscription queries are intentionally unsupported. |
| User | Partial | User lookup, direct messages, private message reads, and bot-token user operations are exposed. | Raw user OAuth tokens and user role connection OAuth routes are intentionally unsupported. |
| Voice | Partial | Voice region reads and guild voice state get and patch tools are exposed. | Voice state patch tools follow Discord stage-channel caveats and do not disconnect users; full voice media transport is intentionally unsupported by this MCP server. |
| Webhook | Implemented | Native webhook get, list, create, edit, delete, execute, and webhook message tools are exposed. | Slack and GitHub compatible webhook execution routes are intentionally unsupported because native Discord webhook payloads are clearer for agents. |

## Explicit Exclusions

Application command registration and management are intentionally unsupported in this coverage pass.
Incoming interaction handling is intentionally unsupported because it requires a public endpoint and request verification flow, not a simple MCP tool wrapper.
User OAuth authorization, raw user tokens, and user role connection mutation routes are intentionally unsupported.
Social SDK, Lobby, RPC, activity instances, and full voice media transport are intentionally unsupported.
Webhook Slack and GitHub compatibility endpoints are intentionally unsupported because native webhook execution is already exposed.
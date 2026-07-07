# Discord API Coverage Expansion Task Plan

**Goal** - Expand `discord-mcp` into an agent-safe Discord administration MCP server with broad Discord API coverage, while prioritizing the APIs needed to configure and maintain a Discord server without using the Discord UI.

**Architecture** - Keep JDA for supported operations and add a shared Discord REST client for API v10 endpoints that JDA does not expose.
New service classes expose focused MCP tools by Discord resource family, while high-level idempotent tools provide safer agent workflows.
Documentation includes a coverage matrix that classifies implemented, intentionally unsupported, and blocked endpoint groups.

**Tech Stack** - Java 17, Spring Boot 4.0.2, Spring AI 2.0.0-M4, JDA 6.4.1, Discord REST API v10, Java 17 `HttpClient`, Jackson JSON support from Spring Boot, Maven.

**Global Constraints**

- Java version is 17.
- Spring Boot version is 4.0.2.
- Spring AI version is 2.0.0-M4.
- JDA version is 6.4.1.
- Discord REST API version is v10.
- The bot token is read from `DISCORD_TOKEN`.
- The optional default guild ID is read from `DISCORD_GUILD_ID`.
- Existing MCP tool names and parameter semantics remain backward compatible unless a tool is explicitly documented as extended.
- No user OAuth token storage is added in this spec.
- Endpoints that require a user OAuth token are classified in the coverage matrix and are not exposed as write-capable MCP tools.
- All mutating tools that support Discord audit log reasons include a `reason` parameter.
- All permission-facing tools accept Discord permission names as the primary interface and may continue to accept raw string bitfields for compatibility.
- Permission values are parsed and formatted with Java `BigInteger`, not Java `long`.
- Do not modify `CHANGELOG.md` or any auto-generated files.

### Task 1: Shared Discord REST and Tool Support Foundation

**Agent:** implementer

**Files:** create `src/main/java/dev/saseq/services/support/DiscordApiClient.java`, create `src/main/java/dev/saseq/services/support/DiscordApiRequest.java`, create `src/main/java/dev/saseq/services/support/DiscordApiResponse.java`, create `src/main/java/dev/saseq/services/support/DiscordApiException.java`, create `src/main/java/dev/saseq/services/support/GuildResolver.java`, create `src/main/java/dev/saseq/services/support/PermissionParser.java`, create `src/main/java/dev/saseq/services/support/ToolResponseFormatter.java`, modify `src/main/java/dev/saseq/configs/DiscordMcpConfig.java`, create `src/test/java/dev/saseq/services/support/DiscordApiClientTest.java`, create `src/test/java/dev/saseq/services/support/PermissionParserTest.java`, create `src/test/java/dev/saseq/services/support/GuildResolverTest.java`.

**Interfaces:** Produces `DiscordApiResponse request(String method, String path, Map<String, String> query, Object body, String auditLogReason)`, `DiscordApiResponse multipart(String method, String path, Map<String, String> query, Map<String, String> fields, Map<String, byte[]> files, String auditLogReason)`, `String resolveGuildId(String guildId)`, `String permissionsBitfieldFromNamesOrRaw(String permissionNames, String rawBitfield)`, and `String formatDiscordError(Throwable error)`.

**Acceptance criteria:**

1. `DiscordApiClient` sends `Authorization: Bot <token>` and never exposes the token in returned strings or exceptions.
2. `DiscordApiClient` encodes query parameters, JSON bodies, multipart fields, multipart files, and `X-Audit-Log-Reason`.
3. `DiscordApiClient` parses successful JSON, empty success responses, Discord JSON errors, and non-JSON errors.
4. `DiscordApiClient` retries Discord 429 responses using `Retry-After` or `retry_after`, preserves route bucket metadata, distinguishes global, shared, and user-scoped rate limits, and stops after the configured bounded retry count.
5. `PermissionParser` accepts comma-separated Discord permission names and raw string bitfields.
6. `PermissionParser` uses `BigInteger` internally and returns a stable decimal string bitfield compatible with existing role and channel permission tools.
7. `GuildResolver` centralizes `DISCORD_GUILD_ID` fallback behavior without changing existing tool semantics.
8. Existing services still compile after adopting shared helpers where they are touched.

**Tests to cover:** `DiscordApiClientTest.sendsBotAuthorizationWithoutLeakingToken` proves auth header use and token redaction.
`DiscordApiClientTest.encodesAuditLogReason` proves audit reason header encoding.
`DiscordApiClientTest.retriesRateLimitedRequestOnceAfterRetryAfter` proves bounded 429 retry behavior.
`DiscordApiClientTest.parsesDiscordErrorBody` proves structured Discord errors become `DiscordApiException`.
`PermissionParserTest.parsesCsvPermissionNames` proves name-based permission conversion.
`PermissionParserTest.preservesRawBitfieldCompatibility` proves raw string input still works.
`PermissionParserTest.rejectsUnknownPermissionName` proves unknown names fail before mutation.
`PermissionParserTest.parsesPermissionAboveLongRange` proves `BigInteger` behavior for high permission bits.
`GuildResolverTest.usesDefaultGuildIdWhenInputMissing` proves existing default guild behavior.

**Verify with:** `mvn test -Dtest=DiscordApiClientTest,PermissionParserTest,GuildResolverTest` exits with `BUILD SUCCESS`.
`mvn -DskipTests package` exits with `BUILD SUCCESS`.

- [x] implemented, reviewed, complete

Task 1 ledger: implementation commit `19ff4d8`.
Task 1 review: reviewer Nash found base URI preservation, token redaction, Discord permission name handling, rate-limit metadata preservation, and audit reason encoding issues.
Task 1 fixes: all reviewer findings were amended into `19ff4d8` before completion.
Task 1 verification: `mvn test -Dtest=DiscordApiClientTest,PermissionParserTest,GuildResolverTest` exited with `BUILD SUCCESS` and ran 18 tests.
Task 1 verification: `mvn -DskipTests package` exited with `BUILD SUCCESS`.

### Task 2: Server Setup MVP for Guild Settings, Community, Welcome Screen, Onboarding, and Community Invites

**Agent:** implementer

**Files:** create `src/main/java/dev/saseq/services/GuildSettingsService.java`, create `src/main/java/dev/saseq/services/WelcomeScreenService.java`, create `src/main/java/dev/saseq/services/OnboardingService.java`, modify `src/main/java/dev/saseq/services/InviteService.java`, modify `src/main/java/dev/saseq/configs/DiscordMcpConfig.java`, create `src/test/java/dev/saseq/services/GuildSettingsServiceTest.java`, create `src/test/java/dev/saseq/services/WelcomeScreenServiceTest.java`, create `src/test/java/dev/saseq/services/OnboardingServiceTest.java`, create `src/test/java/dev/saseq/services/CommunityInviteServiceTest.java`.

**Interfaces:** Consumes `DiscordApiResponse request(String method, String path, Map<String, String> query, Object body, String auditLogReason)`, `DiscordApiResponse multipart(String method, String path, Map<String, String> query, Map<String, String> fields, Map<String, byte[]> files, String auditLogReason)`, `String resolveGuildId(String guildId)`, and `String permissionsBitfieldFromNamesOrRaw(String permissionNames, String rawBitfield)`.
Produces MCP tools `get_guild_settings`, `edit_guild_settings`, `set_community_features`, `get_guild_widget_settings`, `modify_guild_widget`, `get_guild_widget`, `get_guild_vanity_url`, `modify_guild_incident_actions`, `get_welcome_screen`, `modify_welcome_screen`, `get_onboarding`, `validate_onboarding_plan`, `modify_onboarding`, `create_role_granting_invite`, and `create_targeted_invite`.

**Acceptance criteria:**

1. Guild settings tools cover guild reads, guild setting edits, mutable feature updates, widget settings, vanity URL reads, and incident actions.
2. Community setup can set rules channel, public updates channel, safety alerts channel, preferred locale, description, and mutable guild features when Discord permits them.
3. Community setup reports that `ADMINISTRATOR` is required when enabling or disabling `COMMUNITY`.
4. Welcome screen tools can read and modify enabled state, welcome channel entries, and description.
5. Onboarding tools can read onboarding, validate an onboarding plan, and modify prompts, prompt options, default channels, enabled state, and mode.
6. `validate_onboarding_plan` fails before mutation when default channel count, send-message availability, channel existence, role existence, or prompt option references violate Discord constraints.
7. `validate_onboarding_plan` reports the exact channel IDs that lack `VIEW_CHANNEL` or `SEND_MESSAGES` for `@everyone`.
8. Role-granting invite support sends `role_ids` and preserves existing invite parameters.
9. Targeted invite support accepts comma-separated or newline-separated user IDs and sends Discord's expected multipart CSV file.
10. All mutating tools include a `reason` parameter when the Discord endpoint supports audit-log reasons.

**Tests to cover:** `GuildSettingsServiceTest.buildsModifyGuildPayloadWithCommunityFields` proves correct guild patch payload construction.
`GuildSettingsServiceTest.rejectsCommunityEnableWithoutRequiredChannels` proves local validation catches missing Community channels.
`WelcomeScreenServiceTest.modifiesWelcomeChannels` proves welcome screen payload shape.
`OnboardingServiceTest.validateOnboardingRequiresSevenDefaultChannelsWhenEnabled` proves onboarding constraint enforcement.
`OnboardingServiceTest.validateOnboardingRequiresFiveEveryoneSendableChannelsWhenEnabled` proves permission-aware onboarding validation.
`OnboardingServiceTest.validateOnboardingReportsViolatingChannelIds` proves actionable onboarding failure output.
`OnboardingServiceTest.modifyOnboardingAcceptsPromptJson` proves prompt JSON passthrough and validation.
`CommunityInviteServiceTest.createRoleGrantingInviteAddsRoleIds` proves role invite payload construction.
`CommunityInviteServiceTest.createTargetedInviteBuildsCsvMultipart` proves targeted invite multipart construction.

**Verify with:** `mvn test -Dtest=GuildSettingsServiceTest,WelcomeScreenServiceTest,OnboardingServiceTest,CommunityInviteServiceTest` exits with `BUILD SUCCESS`.
`mvn -DskipTests package` exits with `BUILD SUCCESS`.

- [x] implemented, reviewed, complete

Task 2 ledger: implementation commit `2de1258`.
Task 2 review: reviewer Descartes found targeted invite multipart contract issues, unsafe guild feature replacement, advanced onboarding count handling, `ADMINISTRATOR` permission handling, and EOF whitespace issues.
Task 2 fixes: all reviewer findings were amended into `2de1258` before completion.
Task 2 verification: `mvn test -Dtest=GuildSettingsServiceTest,WelcomeScreenServiceTest,OnboardingServiceTest,CommunityInviteServiceTest` exited with `BUILD SUCCESS` and ran 12 tests.
Task 2 verification: `mvn -DskipTests package` exited with `BUILD SUCCESS`.
Task 2 verification: `git diff --check` exited clean after EOF whitespace cleanup.

### Task 3: Audit Logs, Auto Moderation, Integrations, Member Administration, and Moderation Depth

**Agent:** implementer

**Files:** create `src/main/java/dev/saseq/services/AuditLogService.java`, create `src/main/java/dev/saseq/services/AutoModerationService.java`, create `src/main/java/dev/saseq/services/MemberAdminService.java`, create `src/main/java/dev/saseq/services/IntegrationService.java`, modify `src/main/java/dev/saseq/services/ModerationService.java`, modify `src/main/java/dev/saseq/services/RoleService.java`, modify `src/main/java/dev/saseq/configs/DiscordMcpConfig.java`, create `src/test/java/dev/saseq/services/AuditLogServiceTest.java`, create `src/test/java/dev/saseq/services/AutoModerationServiceTest.java`, create `src/test/java/dev/saseq/services/MemberAdminServiceTest.java`, create `src/test/java/dev/saseq/services/IntegrationServiceTest.java`, create `src/test/java/dev/saseq/services/ModerationServiceExtendedTest.java`.

**Interfaces:** Consumes `DiscordApiResponse request(String method, String path, Map<String, String> query, Object body, String auditLogReason)`, `String resolveGuildId(String guildId)`, and `String formatDiscordError(Throwable error)`.
Produces MCP tools `get_guild_audit_log`, `list_auto_moderation_rules`, `get_auto_moderation_rule`, `create_auto_moderation_rule`, `edit_auto_moderation_rule`, `delete_auto_moderation_rule`, `get_member`, `list_members`, `search_members`, `get_role_member_counts`, `list_guild_integrations`, `delete_guild_integration`, `get_ban`, `bulk_ban`, `get_prune_count`, and `begin_prune`.

**Acceptance criteria:**

1. Audit log reads support Discord-documented filters `userId`, `actionType`, `before`, `after`, and `limit`.
2. AutoMod tools support list, get, create, edit, and delete.
3. AutoMod tools accept trigger metadata and action metadata as JSON strings and return Discord validation errors clearly.
4. Member tools support get, list, search, and role member counts.
5. Integration tools support list guild integrations and delete guild integration.
6. Moderation extensions support get ban, bulk ban with up to 200 user IDs, prune preview, and prune execution.
7. Prune execution requires an explicit confirmation parameter whose accepted value is exactly `CONFIRM`.
8. Role tools support role positions, role member counts, role icons, unicode emoji, and role colors object where Discord supports them.
9. Role and moderation changes preserve hierarchy and insufficient-permission error behavior from existing services.

**Tests to cover:** `AuditLogServiceTest.buildsFilteredAuditLogQuery` proves filter and pagination query construction.
`AutoModerationServiceTest.createRuleSendsTriggerAndActionMetadata` proves JSON metadata payload construction.
`AutoModerationServiceTest.deleteRuleSendsAuditReason` proves audit reason handling.
`MemberAdminServiceTest.searchMembersRequiresQuery` proves required query validation.
`MemberAdminServiceTest.getRoleMemberCountsFormatsCounts` proves role-count output.
`IntegrationServiceTest.listGuildIntegrationsUsesManageGuildRoute` proves integration list route construction.
`IntegrationServiceTest.deleteGuildIntegrationSendsAuditReason` proves integration delete audit behavior.
`ModerationServiceExtendedTest.bulkBanRejectsMoreThanTwoHundredUsers` proves Discord bulk limit enforcement.
`ModerationServiceExtendedTest.beginPruneRequiresConfirm` proves destructive prune guard.

**Verify with:** `mvn test -Dtest=AuditLogServiceTest,AutoModerationServiceTest,MemberAdminServiceTest,IntegrationServiceTest,ModerationServiceExtendedTest` exits with `BUILD SUCCESS`.
`mvn -DskipTests package` exits with `BUILD SUCCESS`.

- [x] implemented, reviewed, complete

Task 3 ledger: implementation commit `9d28ec7`.
Task 3 review: reviewer Carver found incorrect prune payload shape, incomplete page-local role counts, missing advanced role safeguards, missing bulk-ban confirmation, unsupported audit-log `target_id`, and unsupported AutoMod edit `trigger_type`.
Task 3 fixes: all reviewer findings were amended into `9d28ec7`, with `targetId` removed because Discord does not expose a `target_id` audit-log query parameter.
Task 3 verification: `mvn test -Dtest=AuditLogServiceTest,AutoModerationServiceTest,MemberAdminServiceTest,IntegrationServiceTest,ModerationServiceExtendedTest,RoleServiceAdvancedTest` exited with `BUILD SUCCESS` and ran 18 tests.
Task 3 verification: `mvn test` exited with `BUILD SUCCESS` and ran 48 tests.
Task 3 verification: `mvn -DskipTests package` exited with `BUILD SUCCESS`.
Task 3 verification: `git diff --check` exited clean.

### Task 4: Advanced Channels, Media Channels, Messages, Threads, Pins, Reactions, Polls, and Webhooks

**Agent:** implementer

**Files:** create `src/main/java/dev/saseq/services/AdvancedChannelService.java`, create `src/main/java/dev/saseq/services/AdvancedMessageService.java`, create `src/main/java/dev/saseq/services/ThreadManagementService.java`, create `src/main/java/dev/saseq/services/PollService.java`, modify `src/main/java/dev/saseq/services/MessageService.java`, modify `src/main/java/dev/saseq/services/ThreadService.java`, modify `src/main/java/dev/saseq/services/WebhookService.java`, modify `src/main/java/dev/saseq/configs/DiscordMcpConfig.java`, create `src/test/java/dev/saseq/services/AdvancedChannelServiceTest.java`, create `src/test/java/dev/saseq/services/AdvancedMessageServiceTest.java`, create `src/test/java/dev/saseq/services/ThreadManagementServiceTest.java`, create `src/test/java/dev/saseq/services/PollServiceTest.java`, create `src/test/java/dev/saseq/services/WebhookServiceExtendedTest.java`.

**Interfaces:** Consumes `DiscordApiResponse request(String method, String path, Map<String, String> query, Object body, String auditLogReason)`, `DiscordApiResponse multipart(String method, String path, Map<String, String> query, Map<String, String> fields, Map<String, byte[]> files, String auditLogReason)`, `String resolveGuildId(String guildId)`, and `String formatDiscordError(Throwable error)`.
Produces MCP tools `set_voice_channel_status`, `follow_announcement_channel`, `trigger_typing`, `bulk_update_channel_positions`, `create_media_channel`, `edit_media_channel`, `start_thread_from_message`, `start_thread`, `join_thread`, `leave_thread`, `add_thread_member`, `remove_thread_member`, `get_thread_member`, `list_thread_members`, `list_public_archived_threads`, `list_private_archived_threads`, `list_joined_private_archived_threads`, `send_rich_message`, `edit_rich_message`, `crosspost_message`, `bulk_delete_messages`, `list_channel_pins`, `pin_message`, `unpin_message`, `get_reactions`, `delete_own_reaction`, `delete_user_reaction`, `delete_all_reactions`, `delete_all_reactions_for_emoji`, `create_poll_message`, `get_poll_answer_voters`, `end_poll`, `get_webhook`, `edit_webhook`, `execute_webhook`, `get_webhook_message`, `edit_webhook_message`, and `delete_webhook_message`.

**Acceptance criteria:**

1. Thread tools cover public, private, message-based, standalone, forum, and media thread workflows supported by Discord.
2. Media channel tools cover create and edit for Discord `GUILD_MEDIA` fields that overlap forum channel behavior.
3. Bulk channel positioning supports `lock_permissions` and parent changes.
4. Archived thread list tools support pagination inputs documented by Discord.
5. Rich message tools accept content, embeds JSON, allowed mentions JSON, components JSON, attachments, and poll JSON where Discord supports them.
6. Bulk delete rejects empty lists, more than 100 message IDs, and messages older than Discord's bulk-delete limit when the timestamp can be inferred from snowflakes.
7. Pin tools use the current pin endpoints and do not rely on deprecated endpoints.
8. Reaction tools support list, delete own reaction, delete user reaction, delete all reactions, and delete all reactions for one emoji.
9. Poll tools support poll creation through message creation, answer voter listing, and poll ending.
10. Webhook tools cover get, edit, execute, get message, edit message, and delete message.
11. Slack-compatible and GitHub-compatible webhook endpoints are either implemented or marked intentionally unsupported in `docs/discord-api-coverage.md`.
12. README configuration notes state when `MESSAGE_CONTENT` privileged intent affects message reads.

**Tests to cover:** `AdvancedChannelServiceTest.followAnnouncementChannelUsesWebhookChannelId` proves announcement follow payload construction.
`AdvancedChannelServiceTest.bulkUpdateChannelPositionsSupportsLockPermissions` proves bulk position payload construction.
`AdvancedChannelServiceTest.createMediaChannelBuildsGuildMediaPayload` proves media channel payload construction.
`ThreadManagementServiceTest.startThreadFromMessageBuildsRoute` proves message-based thread route construction.
`ThreadManagementServiceTest.listArchivedThreadsSupportsBeforeCursor` proves archived thread pagination.
`AdvancedMessageServiceTest.sendRichMessageIncludesAllowedMentionsAndEmbeds` proves rich message payload construction.
`AdvancedMessageServiceTest.bulkDeleteRejectsTooManyIds` proves bulk-delete limit validation.
`AdvancedMessageServiceTest.pinMessageUsesCurrentEndpoint` proves non-deprecated pin route use.
`PollServiceTest.createPollMessageBuildsPollPayload` proves poll message payload construction.
`PollServiceTest.endPollUsesExpireEndpoint` proves end-poll route construction.
`WebhookServiceExtendedTest.editWebhookMessageUsesWebhookTokenRoute` proves webhook message edit route construction.

**Verify with:** `mvn test -Dtest=AdvancedChannelServiceTest,AdvancedMessageServiceTest,ThreadManagementServiceTest,PollServiceTest,WebhookServiceExtendedTest` exits with `BUILD SUCCESS`.
`mvn -DskipTests package` exits with `BUILD SUCCESS`.

- [x] implemented, reviewed, complete

Task 4 ledger: implementation commit `7645767`.
Task 4 review: reviewer Euler found strict-validation gaps in bulk channel position parsing for `position` and `lock_permissions`.
Task 4 fixes: the accepted finding was amended into `7645767`, and reviewer Godel approved the re-review with no blocking findings.
Task 4 verification: `C:\tmp\apache-maven-3.9.16\bin\mvn.cmd test '-Dtest=AdvancedChannelServiceTest,AdvancedMessageServiceTest,ThreadManagementServiceTest,PollServiceTest,WebhookServiceExtendedTest'` exited with `BUILD SUCCESS` and ran 12 tests.
Task 4 verification: `C:\tmp\apache-maven-3.9.16\bin\mvn.cmd -DskipTests package` exited with `BUILD SUCCESS`.
Task 4 verification: `git diff --check` exited clean.

### Task 5: Stickers, Soundboard, Stage Instances, Templates, and Scheduled Event Completion

**Agent:** implementer

**Files:** create `src/main/java/dev/saseq/services/StickerService.java`, create `src/main/java/dev/saseq/services/SoundboardService.java`, create `src/main/java/dev/saseq/services/StageInstanceService.java`, create `src/main/java/dev/saseq/services/GuildTemplateService.java`, modify `src/main/java/dev/saseq/services/ScheduledEventService.java`, modify `src/main/java/dev/saseq/configs/DiscordMcpConfig.java`, create `src/test/java/dev/saseq/services/StickerServiceTest.java`, create `src/test/java/dev/saseq/services/SoundboardServiceTest.java`, create `src/test/java/dev/saseq/services/StageInstanceServiceTest.java`, create `src/test/java/dev/saseq/services/GuildTemplateServiceTest.java`, create `src/test/java/dev/saseq/services/ScheduledEventServiceExtendedTest.java`.

**Interfaces:** Consumes `DiscordApiResponse request(String method, String path, Map<String, String> query, Object body, String auditLogReason)`, `DiscordApiResponse multipart(String method, String path, Map<String, String> query, Map<String, String> fields, Map<String, byte[]> files, String auditLogReason)`, `String resolveGuildId(String guildId)`, and `String formatDiscordError(Throwable error)`.
Produces MCP tools `get_sticker`, `list_sticker_packs`, `get_sticker_pack`, `list_guild_stickers`, `get_guild_sticker`, `create_guild_sticker`, `edit_guild_sticker`, `delete_guild_sticker`, `send_soundboard_sound`, `list_default_soundboard_sounds`, `list_guild_soundboard_sounds`, `get_guild_soundboard_sound`, `create_guild_soundboard_sound`, `edit_guild_soundboard_sound`, `delete_guild_soundboard_sound`, `create_stage_instance`, `get_stage_instance`, `edit_stage_instance`, `delete_stage_instance`, `get_guild_template`, `list_guild_templates`, `create_guild_template`, `sync_guild_template`, `edit_guild_template`, `delete_guild_template`, and `get_guild_scheduled_event`.

**Acceptance criteria:**

1. Sticker tools support public sticker reads, sticker pack reads, and guild sticker CRUD.
2. Sticker creation validates name, tags, description, and file payload requirements before sending the request.
3. Soundboard tools support default sound reads, guild sound CRUD, and sound sending when Discord permits the bot context.
4. Soundboard creation validates name, volume range, emoji fields, and file payload requirements before sending the request.
5. Stage instance tools support create, get, edit, and delete with audit-log reasons.
6. Guild template tools support get by code, list for guild, create, sync, edit, and delete.
7. Scheduled event tools add get-single-event support and preserve existing scheduled event behavior.
8. Scheduled event improvements validate status transitions before mutation when the current status is known.
9. Configuration docs mention `GUILD_EXPRESSIONS` when expression cache or event behavior is needed.

**Tests to cover:** `StickerServiceTest.createGuildStickerUsesMultipartFile` proves sticker upload request shape.
`StickerServiceTest.rejectsStickerWithoutTags` proves sticker validation.
`SoundboardServiceTest.createSoundboardSoundValidatesVolumeRange` proves volume validation.
`SoundboardServiceTest.createSoundboardSoundRejectsOversizedFile` proves upload size validation.
`SoundboardServiceTest.sendSoundboardSoundBuildsVoiceChannelRoute` proves sound send route construction.
`StageInstanceServiceTest.createStageInstanceUsesPrivacyLevel` proves stage payload construction.
`GuildTemplateServiceTest.syncGuildTemplateUsesPutRoute` proves template sync route construction.
`ScheduledEventServiceExtendedTest.getGuildScheduledEventSupportsWithUserCount` proves single-event query behavior.
`ScheduledEventServiceExtendedTest.rejectsInvalidStatusTransitionWhenKnown` proves transition validation.

**Verify with:** `mvn test -Dtest=StickerServiceTest,SoundboardServiceTest,StageInstanceServiceTest,GuildTemplateServiceTest,ScheduledEventServiceExtendedTest` exits with `BUILD SUCCESS`.
`mvn -DskipTests package` exits with `BUILD SUCCESS`.

- [x] implemented, reviewed, complete

Task 5 ledger: implementation commit `91568ab`.
Task 5 review: reviewer Hegel found that scheduled-event status changes used the JDA path without audit reasons and Task 5 path IDs were not validated as snowflakes.
Task 5 fixes: the accepted findings were amended into `91568ab`, with status changes moved to REST PATCH and path ID validation added across the new services.
Task 5 review: reviewer Banach approved the re-review with no blocking findings; the low stale-code note was cleaned up and the affected scheduled-event tests were rerun.
Task 5 verification: `C:\tmp\apache-maven-3.9.16\bin\mvn.cmd test '-Dtest=StickerServiceTest,SoundboardServiceTest,StageInstanceServiceTest,GuildTemplateServiceTest,ScheduledEventServiceExtendedTest'` exited with `BUILD SUCCESS` and ran 11 tests.
Task 5 verification: `C:\tmp\apache-maven-3.9.16\bin\mvn.cmd test '-Dtest=ScheduledEventServiceExtendedTest'` exited with `BUILD SUCCESS` and ran 3 tests after stale-code cleanup.
Task 5 verification: `C:\tmp\apache-maven-3.9.16\bin\mvn.cmd -DskipTests package` exited with `BUILD SUCCESS`.
Task 5 verification: `git diff --check` exited clean.

### Task 6: Application APIs, Agent-Safe Planning Tools, Documentation, and Coverage Matrix
**Agent:** implementer

**Files:** create `src/main/java/dev/saseq/services/ApplicationService.java`, create `src/main/java/dev/saseq/services/ApplicationEmojiService.java`, create `src/main/java/dev/saseq/services/RoleConnectionMetadataService.java`, create `src/main/java/dev/saseq/services/EntitlementService.java`, create `src/main/java/dev/saseq/services/SkuService.java`, create `src/main/java/dev/saseq/services/SubscriptionService.java`, create `src/main/java/dev/saseq/services/VoiceStateService.java`, create `src/main/java/dev/saseq/services/GuildPlanningService.java`, modify `src/main/java/dev/saseq/configs/DiscordMcpConfig.java`, modify `README.md`, create `docs/discord-api-coverage.md`, create `src/test/java/dev/saseq/services/ApplicationServiceTest.java`, create `src/test/java/dev/saseq/services/ApplicationEmojiServiceTest.java`, create `src/test/java/dev/saseq/services/RoleConnectionMetadataServiceTest.java`, create `src/test/java/dev/saseq/services/EntitlementServiceTest.java`, create `src/test/java/dev/saseq/services/SkuServiceTest.java`, create `src/test/java/dev/saseq/services/SubscriptionServiceTest.java`, create `src/test/java/dev/saseq/services/VoiceStateServiceTest.java`, create `src/test/java/dev/saseq/services/GuildPlanningServiceTest.java`.

**Interfaces:** Consumes `DiscordApiResponse request(String method, String path, Map<String, String> query, Object body, String auditLogReason)`, `DiscordApiResponse multipart(String method, String path, Map<String, String> query, Map<String, String> fields, Map<String, byte[]> files, String auditLogReason)`, `String resolveGuildId(String guildId)`, `String permissionsBitfieldFromNamesOrRaw(String permissionNames, String rawBitfield)`, and tool outputs from Tasks 2 through 5.
Produces MCP tools `get_current_application`, `edit_current_application`, `list_application_emojis`, `get_application_emoji`, `create_application_emoji`, `edit_application_emoji`, `delete_application_emoji`, `get_application_role_connection_metadata`, `update_application_role_connection_metadata`, `list_entitlements`, `get_entitlement`, `consume_entitlement`, `create_test_entitlement`, `delete_test_entitlement`, `list_skus`, `list_subscriptions`, `get_subscription`, `list_voice_regions`, `get_current_user_voice_state`, `get_user_voice_state`, `modify_current_user_voice_state`, `modify_user_voice_state`, `export_guild_snapshot`, `diff_guild_snapshot`, `preview_guild_layout_plan`, `apply_guild_layout_plan`, `ensure_role`, `ensure_category`, `ensure_text_channel`, `ensure_voice_channel`, `ensure_permission_overwrite`, `ensure_community_setup`, and `ensure_onboarding_setup`.

**Acceptance criteria:**

1. Application tools support current application read and allowed current application edits.
2. Application emoji tools support application-owned emoji CRUD.
3. Role connection metadata tools support read and update with Discord's five-record maximum validated before mutation.
4. Entitlement, SKU, and subscription tools support read operations and test entitlement operations that Discord permits for the token.
5. Voice state tools support voice region listing and documented current-user or user voice-state operations.
6. Application command, incoming interaction, user OAuth, Social SDK, RPC, and full voice media transport APIs are classified but not exposed as write tools.
7. Agent-safe `ensure_` tools are idempotent and return `created`, `updated`, or `unchanged` for every target resource.
8. Agent-safe tools support `dry_run`.
9. Agent-safe tools return before and after diffs for created or updated resources.
10. `preview_guild_layout_plan` returns a mutation plan without applying it.
11. `apply_guild_layout_plan` applies only a previously validated plan shape and rejects destructive deletes.
12. `export_guild_snapshot` includes guild settings, channels, roles, overwrites, onboarding, welcome screen, AutoMod rules, integrations, templates, stickers, soundboard sounds, webhooks, and scheduled events when accessible.
13. `docs/discord-api-coverage.md` classifies all official HTTP API resource families from Discord's documentation index as `implemented`, `intentionally unsupported`, or `blocked`.
14. README lists every new tool family, required permissions, optional privileged intents, REST fallback behavior, and OAuth-only limitations.
15. No `CHANGELOG.md` or auto-generated file is modified.

**Tests to cover:** `ApplicationServiceTest.getCurrentApplicationUsesOauth2ApplicationsMe` proves current application route construction.
`ApplicationEmojiServiceTest.createApplicationEmojiUsesImageData` proves application emoji creation payload.
`RoleConnectionMetadataServiceTest.rejectsMoreThanFiveRecords` proves Discord metadata limit validation.
`EntitlementServiceTest.listEntitlementsBuildsFilters` proves entitlement query construction.
`SkuServiceTest.listSkusUsesApplicationRoute` proves SKU route construction.
`SubscriptionServiceTest.getSubscriptionUsesSkuAndSubscriptionIds` proves subscription route construction.
`VoiceStateServiceTest.modifyUserVoiceStateRequiresChannelId` proves voice-state validation.
`GuildPlanningServiceTest.ensureRoleReturnsUnchangedForExistingMatch` proves idempotent role behavior.
`GuildPlanningServiceTest.ensureRoleDryRunDoesNotMutate` proves dry-run safety.
`GuildPlanningServiceTest.previewGuildLayoutPlanDoesNotMutate` proves preview safety.
`GuildPlanningServiceTest.applyGuildLayoutPlanRejectsDeletes` proves destructive plan rejection.
`GuildPlanningServiceTest.applyGuildLayoutPlanReturnsBeforeAfterDiff` proves diff reporting.

**Verify with:** `mvn test -Dtest=ApplicationServiceTest,ApplicationEmojiServiceTest,RoleConnectionMetadataServiceTest,EntitlementServiceTest,SkuServiceTest,SubscriptionServiceTest,VoiceStateServiceTest,GuildPlanningServiceTest` exits with `BUILD SUCCESS`.
`mvn test` exits with `BUILD SUCCESS`.
`mvn -DskipTests package` exits with `BUILD SUCCESS`.
`git diff --name-only` does not include `CHANGELOG.md`.

- [x] implemented, reviewed, complete

Task 6 ledger: implementation commit `8e3dad7`.
Task 6 review: reviewer Erdos found a high-risk permission overwrite preservation bug, a required `user_id` subscription query gap, and misleading current-user voice-state disconnect behavior.
Task 6 fixes: the accepted findings were committed in `8e3dad7`; `ensure_permission_overwrite` now preserves omitted allow and deny values, `list_subscriptions` requires `userId`, and current-user voice state omits blank `channelId` instead of sending `channel_id: null`.
Task 6 review: reviewer Locke re-reviewed the staged fixes and found no remaining issues in those three areas.
Task 6 verification: `C:\tmp\apache-maven-3.9.16\bin\mvn.cmd test '-Dtest=ApplicationServiceTest,ApplicationEmojiServiceTest,RoleConnectionMetadataServiceTest,EntitlementServiceTest,SkuServiceTest,SubscriptionServiceTest,VoiceStateServiceTest,GuildPlanningServiceTest'` exited with `BUILD SUCCESS` and ran 12 tests before review fixes.
Task 6 verification: `C:\tmp\apache-maven-3.9.16\bin\mvn.cmd test '-Dtest=GuildPlanningServiceTest,SubscriptionServiceTest,VoiceStateServiceTest'` exited with `BUILD SUCCESS` and ran 10 tests after review fixes.
Task 6 verification: `C:\tmp\apache-maven-3.9.16\bin\mvn.cmd test` exited with `BUILD SUCCESS` and ran 86 tests.
Task 6 verification: `C:\tmp\apache-maven-3.9.16\bin\mvn.cmd -DskipTests package` exited with `BUILD SUCCESS`.
Task 6 verification: `git diff --cached --check` exited clean before commit.




























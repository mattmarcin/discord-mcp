package dev.saseq.configs;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.AdvancedChannelService;
import dev.saseq.services.AdvancedMessageService;
import dev.saseq.services.ApplicationEmojiService;
import dev.saseq.services.ApplicationService;
import dev.saseq.services.AuditLogService;
import dev.saseq.services.AutoModerationService;
import dev.saseq.services.CategoryService;
import dev.saseq.services.ChannelPermissionService;
import dev.saseq.services.ChannelService;
import dev.saseq.services.DiscordService;
import dev.saseq.services.EmojiService;
import dev.saseq.services.EntitlementService;
import dev.saseq.services.ForumService;
import dev.saseq.services.GuildPlanningService;
import dev.saseq.services.GuildSettingsService;
import dev.saseq.services.GuildTemplateService;
import dev.saseq.services.IntegrationService;
import dev.saseq.services.InviteService;
import dev.saseq.services.MemberAdminService;
import dev.saseq.services.MessageService;
import dev.saseq.services.ModerationService;
import dev.saseq.services.OnboardingService;
import dev.saseq.services.PollService;
import dev.saseq.services.RoleConnectionMetadataService;
import dev.saseq.services.RoleService;
import dev.saseq.services.ScheduledEventService;
import dev.saseq.services.SkuService;
import dev.saseq.services.SoundboardService;
import dev.saseq.services.StageInstanceService;
import dev.saseq.services.StickerService;
import dev.saseq.services.SubscriptionService;
import dev.saseq.services.ThreadManagementService;
import dev.saseq.services.ThreadService;
import dev.saseq.services.UserService;
import dev.saseq.services.VoiceChannelService;
import dev.saseq.services.VoiceStateService;
import dev.saseq.services.WebhookService;
import dev.saseq.services.WelcomeScreenService;
import dev.saseq.services.support.DiscordApiClient;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DiscordMcpConfig {
    @Bean
    public ToolCallbackProvider discordTools(DiscordService discordService,
                                             MessageService messageService,
                                             UserService userService,
                                             ChannelService channelService,
                                             CategoryService categoryService,
                                             WebhookService webhookService,
                                             ThreadService threadService,
                                             RoleService roleService,
                                             ModerationService moderationService,
                                             VoiceChannelService voiceChannelService,
                                             ScheduledEventService scheduledEventService,
                                             InviteService inviteService,
                                             ChannelPermissionService channelPermissionService,
                                             EmojiService emojiService,
                                             ForumService forumService,
                                             GuildSettingsService guildSettingsService,
                                             WelcomeScreenService welcomeScreenService,
                                             OnboardingService onboardingService,
                                             AuditLogService auditLogService,
                                             AutoModerationService autoModerationService,
                                             MemberAdminService memberAdminService,
                                             IntegrationService integrationService,
                                             AdvancedChannelService advancedChannelService,
                                             ThreadManagementService threadManagementService,
                                             AdvancedMessageService advancedMessageService,
                                             PollService pollService,
                                             StickerService stickerService,
                                             SoundboardService soundboardService,
                                             StageInstanceService stageInstanceService,
                                             GuildTemplateService guildTemplateService,
                                             ApplicationService applicationService,
                                             ApplicationEmojiService applicationEmojiService,
                                             RoleConnectionMetadataService roleConnectionMetadataService,
                                             EntitlementService entitlementService,
                                             SkuService skuService,
                                             SubscriptionService subscriptionService,
                                             VoiceStateService voiceStateService,
                                             GuildPlanningService guildPlanningService) {
        return MethodToolCallbackProvider.builder().toolObjects(
                discordService,
                messageService,
                userService,
                channelService,
                categoryService,
                webhookService,
                threadService,
                roleService,
                moderationService,
                voiceChannelService,
                scheduledEventService,
                inviteService,
                channelPermissionService,
                emojiService,
                forumService,
                guildSettingsService,
                welcomeScreenService,
                onboardingService,
                auditLogService,
                autoModerationService,
                memberAdminService,
                integrationService,
                advancedChannelService,
                threadManagementService,
                advancedMessageService,
                pollService,
                stickerService,
                soundboardService,
                stageInstanceService,
                guildTemplateService,
                applicationService,
                applicationEmojiService,
                roleConnectionMetadataService,
                entitlementService,
                skuService,
                subscriptionService,
                voiceStateService,
                guildPlanningService
        ).build();
    }

    @Bean
    public DiscordApiClient discordApiClient(@Value("${DISCORD_TOKEN:}") String token, ObjectMapper objectMapper) {
        return new DiscordApiClient(token, objectMapper);
    }

    @Bean
    public JDA jda(@Value("${DISCORD_TOKEN:}") String token) throws InterruptedException {
        if (token == null || token.isEmpty()) {
            System.err.println("ERROR: The environment variable DISCORD_TOKEN is not set. Please set it to run the application properly.");
            System.exit(1);
        }
        return JDABuilder.createDefault(token)
                .enableIntents(GatewayIntent.GUILD_MEMBERS, GatewayIntent.GUILD_VOICE_STATES, GatewayIntent.SCHEDULED_EVENTS)
                .build()
                .awaitReady();
    }
}
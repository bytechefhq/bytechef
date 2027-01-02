/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.ai.agent.util;

import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.automation.ai.agent.channel.AgentChannelResolver;
import com.bytechef.automation.ai.agent.channel.AiAgentChannelType;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.ApprovalDelivery;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.Binding;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.TypingDelivery;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentChannel;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.test.TestAgentChannels;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.ChannelResolver;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.ResolvedTool;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.SubAgentRef;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.SubAgentResolver;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.ToolResolver;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.discord.DiscordComponentHandler;
import com.bytechef.component.microsoft.teams.bot.MicrosoftTeamsBotComponentHandler;
import com.bytechef.component.slack.SlackComponentHandler;
import com.bytechef.component.telegram.TelegramComponentHandler;
import com.bytechef.component.whatsapp.WhatsAppComponentHandler;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermissions;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.context.ContextConfiguration;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = JacksonConfiguration.class)
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentWorkflowUtilsTest {

    private static final ChannelResolver CHANNEL_RESOLVER = TestAgentChannels.resolver();

    private static final String MCP_TOOLS_TYPE = "mcpClient/v1/mcpTools";
    private static final UUID AGENT_UUID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String STORED_SCHEDULE_PROMPT = "Summarize today's news";

    private static final List<Respondent> RESPONDENTS = List.of(
        new Respondent(Place.BYTECHEF, "ana@example.com", "Ana ${secret}"), new Respondent(Place.SLACK, "U1", null));

    private static final SubAgentResolver NO_SUB_AGENTS = referenceId -> {
        throw new AssertionError("Task 8 fixtures carry no SUB_AGENT elements");
    };

    private static final long SUB_AGENT_REFERENCE_ID = 99L;
    private static final UUID SUB_AGENT_AGENT_UUID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static final String SUB_AGENT_NAME = "Support Agent!";
    private static final String SUB_AGENT_DESCRIPTION = "Handles support questions.";
    private static final String SUB_AGENT_SLUGIFIED_TOOL_NAME = "Support_Agent";

    private static final List<String> DEFAULT_BUILT_IN_TOOL_TYPES = List.of(
        "aiAgentUtils/v1/askUserQuestionTool", "aiAgentUtils/v1/autoMemoryTool", "aiAgentUtils/v1/createAiSkill",
        "aiAgentUtils/v1/updateAiSkill", "aiAgentUtils/v1/deleteAiSkill", "aiAgentUtils/v1/appendFilesToAiSkill",
        "aiAgentUtils/v1/removeFileFromAiSkill");

    private static final SubAgentResolver FULL_ELEMENTS_SUB_AGENT_RESOLVER = referenceId -> {
        if (referenceId == SUB_AGENT_REFERENCE_ID) {
            return new SubAgentRef(SUB_AGENT_NAME, SUB_AGENT_DESCRIPTION, SUB_AGENT_AGENT_UUID);
        }

        throw new AssertionError("Unexpected referenceId " + referenceId);
    };

    @Test
    void testGenerateMatchesSnapshot() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        String definition =
            generate(agent, channels, List.of(), NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        JsonFileAssert.assertEquals("definition/agent_workflow_two_channels.json", parsed);
    }

    @Test
    void testGenerateIsDeterministic() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        String first =
            generate(agent, channels, List.of(), NO_SUB_AGENTS, null, CHANNEL_RESOLVER);
        String second =
            generate(agent, channels, List.of(), NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        assertThat(second).isEqualTo(first);
    }

    @Test
    void testTriggersAreOrderedChatFirstWorkflowCallSecondThenByPosition() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        List<Map<String, Object>> triggers = triggers(parsed);

        assertThat(triggers).extracting(trigger -> trigger.get("name"))
            .containsExactly("chat_1", "workflowCall_1", "telegram_1", "schedule_1");
    }

    @Test
    void testBranchInIsFirstTaskWithTriggerNameExpression() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        List<Map<String, Object>> tasks = tasks(parsed);

        assertThat(tasks.get(0)
            .get("name")).isEqualTo("branch_in");
        assertThat(tasks.get(0)
            .get("type")).isEqualTo("branch/v1");

        Map<String, Object> branchInParameters = parameters(tasks.get(0));

        assertThat(branchInParameters.get("expression")).isEqualTo("${__triggerName}");

        List<Map<String, Object>> cases = cases(branchInParameters);

        assertThat(cases).extracting(oneCase -> oneCase.get("key"))
            .containsExactly("chat_1", "workflowCall_1", "telegram_1", "schedule_1");
    }

    @Test
    void testAiAgentNodeIsSecondTaskWithOnlyDefaultBuiltInToolsClusterElements() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        assertThat(aiAgentNode.get("name")).isEqualTo("aiAgent_1");
        assertThat(aiAgentNode.get("type")).isEqualTo("aiAgent/v1/streamChat");

        @SuppressWarnings("unchecked")
        Map<String, Object> clusterElements = (Map<String, Object>) aiAgentNode.get("clusterElements");

        assertThat(clusterElements).containsOnlyKeys("tools");
        assertThat(tools(clusterElements)).extracting(tool -> tool.get("type"))
            .containsExactlyElementsOf(DEFAULT_BUILT_IN_TOOL_TYPES);

        Map<String, Object> aiAgentParameters = parameters(aiAgentNode);

        assertThat(aiAgentParameters.get("userPrompt")).isEqualTo("${branch_in.text}");
        assertThat(aiAgentParameters.get("attachments")).isEqualTo("${branch_in.attachments}");
    }

    @Test
    void testAiAgentNodeSystemPromptPresentWhenInstructionsNonBlank() {
        AiAgent agent = createAgent();

        agent.setInstructions("Be concise and polite.");

        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);
        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        assertThat(parameters(aiAgentNode).get("systemPrompt")).isEqualTo("Be concise and polite.");
    }

    @Test
    void testAiAgentNodeSystemPromptAbsentWhenInstructionsNull() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);
        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        assertThat(parameters(aiAgentNode)).doesNotContainKey("systemPrompt");
    }

    @Test
    void testAiAgentNodeSystemPromptAbsentWhenInstructionsBlank() {
        AiAgent agent = createAgent();

        agent.setInstructions("   ");

        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);
        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        assertThat(parameters(aiAgentNode)).doesNotContainKey("systemPrompt");
    }

    @Test
    void testBranchOutCaseKeysAreTriggerNodeNames() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        Map<String, Object> branchOut = tasks(parsed).get(2);

        assertThat(branchOut.get("name")).isEqualTo("branch_out");

        Map<String, Object> branchOutParameters = parameters(branchOut);

        assertThat(branchOutParameters.get("expression")).isEqualTo("${__triggerName}");

        List<Map<String, Object>> cases = cases(branchOutParameters);

        assertThat(cases).extracting(oneCase -> oneCase.get("key"))
            .containsExactly("chat_1", "workflowCall_1", "telegram_1", "schedule_1");
    }

    @Test
    void testBranchOutGivesEachRowOfOneChannelTypeItsOwnCase() {
        AiAgent agent = createAgent();

        AiAgentChannel firstTwilioChannel =
            createChannel(TestAgentChannels.TWILIO, 10L, 0, Map.of("number", "+15550001"));
        AiAgentChannel secondTwilioChannel =
            createChannel(TestAgentChannels.TWILIO, 11L, 1, Map.of("number", "+15550002"));

        Map<String, Object> parsed = generateAndParse(agent, List.of(firstTwilioChannel, secondTwilioChannel));

        assertThat(cases(parameters(tasks(parsed).get(2)))).extracting(oneCase -> oneCase.get("key"))
            .containsExactly("twilio_1", "twilio_2");

        assertThat(parameters(replyTasks(caseByKey(parsed, "twilio_1")).get(0)).get("From")).isEqualTo("+15550001");
        assertThat(parameters(replyTasks(caseByKey(parsed, "twilio_2")).get(0)).get("From")).isEqualTo("+15550002");
    }

    @Test
    void testSlackChannelGeneratesItsTriggerNodeBranchOutCaseAndReplyTask() {
        AiAgent agent = createAgent();

        AiAgentChannel slackChannel = createChannel(TestAgentChannels.SLACK, 20L, 0, Map.of());

        Map<String, Object> parsed = generateAndParse(agent, List.of(slackChannel));

        Map<String, Object> triggerNode = triggers(parsed).get(0);

        assertThat(triggerNode.get("name")).isEqualTo("slack_1");
        assertThat(triggerNode.get("type")).isEqualTo("slack/v1/newMessage");

        assertThat(cases(parameters(tasks(parsed).get(2)))).extracting(oneCase -> oneCase.get("key"))
            .containsExactly("slack_1");

        Map<String, Object> replyTask = replyTasks(caseByKey(parsed, "slack_1")).get(0);

        assertThat(replyTask.get("name")).isEqualTo("reply_slack_1");
        assertThat(replyTask.get("type")).isEqualTo("slack/v1/sendChannelMessage");
        assertThat(parameters(replyTask)).containsEntry("channel", "${branch_in.conversationId}");
    }

    @Test
    void testDiscordChannelAnswersAndAsksForApprovalInTheConversation() {
        AiAgentChannel discordChannel = createChannel(TestAgentChannels.DISCORD, 21L, 0, Map.of());

        Map<String, Object> parsed = generateAndParse(createAgent(), List.of(discordChannel));

        Map<String, Object> replyTask = replyTasks(caseByKey(parsed, "discord_1")).get(0);

        assertThat(replyTask.get("type")).isEqualTo("discord/v1/sendAgentReply");
        assertThat(parameters(replyTask)).containsEntry("channelId", "${branch_in.conversationId}")
            .containsEntry("text", "${aiAgent_1}");

        assertThat(approvalToolChannels(List.of(discordChannel)))
            .filteredOn(approvalChannel -> "discord/v1/discord".equals(approvalChannel.get("type")))
            .singleElement()
            .extracting(approvalChannel -> approvalChannel.get("parameters"))
            .isEqualTo(Map.of("answeredThroughTrigger", true, "channelId", "${discord_1.conversationId}"));
    }

    @Test
    void testChatReplyTaskReferencesAiAgentNodeOutputDirectly() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        Map<String, Object> chatCase = caseByKey(parsed, "chat_1");
        Map<String, Object> replyTask = replyTasks(chatCase).get(0);

        assertThat(replyTask.get("name")).isEqualTo("reply_chat_1");
        assertThat(replyTask.get("type")).isEqualTo("chat/v1/responseToRequest");
        assertThat(parameters(replyTask).get("message")).isEqualTo("${aiAgent_1}");
        assertThat(replyTask).doesNotContainKey("connections");
    }

    @Test
    void testWorkflowCallTriggerCarriesPredefinedInputSchema() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        Map<String, Object> workflowCallTrigger = triggers(parsed).get(1);

        assertThat(workflowCallTrigger.get("name")).isEqualTo("workflowCall_1");

        assertThat(parameters(workflowCallTrigger).get("inputSchema"))
            .isEqualTo(TestAgentChannels.WORKFLOW_CALL_INPUT_SCHEMA);
    }

    @Test
    void testWorkflowCallReplyTaskCarriesPredefinedOutputSchema() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        Map<String, Object> workflowCallCase = caseByKey(parsed, "workflowCall_1");
        Map<String, Object> replyTask = replyTasks(workflowCallCase).get(0);

        Map<String, Object> replyParameters = parameters(replyTask);

        assertThat(replyParameters.get("outputSchema")).isEqualTo(TestAgentChannels.WORKFLOW_CALL_OUTPUT_SCHEMA);
    }

    @Test
    void testReplyTaskWritesNestedParameterForDottedProperty() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        Map<String, Object> replyParameters = parameters(replyTasks(caseByKey(parsed, "workflowCall_1")).get(0));

        assertThat(replyParameters).doesNotContainKey("response.message");

        @SuppressWarnings("unchecked")
        Map<String, Object> response = (Map<String, Object>) replyParameters.get("response");

        assertThat(response).containsExactly(entry("message", "${aiAgent_1}"));
    }

    @Test
    void testTelegramTriggerAndReplyTaskCarryConnections() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        Map<String, Object> telegramTrigger = triggers(parsed).get(2);

        assertConnectionsBlock(telegramTrigger, "telegram");

        Map<String, Object> telegramCase = caseByKey(parsed, "telegram_1");
        Map<String, Object> replyTask = replyTasks(telegramCase).get(0);

        assertThat(replyTask.get("type")).isEqualTo("telegram/v1/sendMessage");
        assertThat(parameters(replyTask).get("chat_id")).isEqualTo("${branch_in.conversationId}");
        assertThat(parameters(replyTask).get("text")).isEqualTo("${aiAgent_1}");

        assertConnectionsBlock(replyTask, "telegram");
    }

    @Test
    void testEnvelopeUsesRequestBindingPaths() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        assertThat(envelopeOf(parsed, "telegram_1"))
            .containsEntry("text", "${telegram_1.message.text}")
            .containsEntry("conversationId", "${telegram_1.message.chat.id}")
            .containsEntry("channel", TestAgentChannels.TELEGRAM);

        assertThat(envelopeOf(parsed, "chat_1"))
            .containsEntry("text", "${chat_1.message}")
            .containsEntry("conversationId", "${chat_1.conversationId}")
            .containsEntry("channel", AiAgentChannelType.CHAT);
    }

    @Test
    void testEnvelopeAttachmentsFollowTheBoundPathOrEmptyArray() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        assertThat(envelopeOf(parsed, "chat_1")).containsEntry("attachments", "${chat_1.attachments}");
        assertThat(envelopeOf(parsed, "workflowCall_1"))
            .containsEntry("attachments", "${workflowCall_1.attachments}");
        assertThat(envelopeOf(parsed, "telegram_1")).containsEntry("attachments", List.of());
    }

    @Test
    void testEnvelopeCarriesOnlyContractFields() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        for (String nodeName : List.of("chat_1", "workflowCall_1", "telegram_1", "schedule_1")) {
            assertThat(envelopeOf(parsed, nodeName)).containsOnlyKeys(
                "text", "conversationId", "attachments", "channel");
        }
    }

    @Test
    void testReplyTaskWiresRowParameterProperty() {
        AiAgent agent = createAgent();
        AiAgentChannel twilioChannel = createChannel(
            TestAgentChannels.TWILIO, 9L, 0, Map.of("number", "+15550001111"));

        Map<String, Object> parsed = generateAndParse(agent, List.of(twilioChannel));

        Map<String, Object> replyParameters = parameters(replyTasks(caseByKey(parsed, "twilio_1")).get(0));

        assertThat(replyParameters).containsEntry("From", "+15550001111")
            .containsEntry("To", "${branch_in.conversationId}")
            .containsEntry("Body", "${aiAgent_1}");
    }

    @Test
    void testReplyTaskWiresPinnedParameters() {
        AiAgent agent = createAgent();
        AiAgentChannel twilioChannel = createChannel(
            TestAgentChannels.TWILIO, 9L, 0, Map.of("number", "+15550001111"));

        Map<String, Object> parsed = generateAndParse(agent, List.of(twilioChannel));

        assertThat(parameters(replyTasks(caseByKey(parsed, "twilio_1")).get(0))).containsEntry("useTemplate", false);
    }

    @Test
    void testReplyTaskOmitsRowParameterPropertyWhenTheRowDoesNotCarryIt() {
        AiAgent agent = createAgent();
        AiAgentChannel twilioChannel = createChannel(TestAgentChannels.TWILIO, 9L, 0, Map.of());

        Map<String, Object> parsed = generateAndParse(agent, List.of(twilioChannel));

        assertThat(parameters(replyTasks(caseByKey(parsed, "twilio_1")).get(0))).doesNotContainKey("From");
    }

    @Test
    void testPinnedTriggerParametersWinOverRowParameters() {
        AiAgent agent = createAgent();
        AiAgentChannel workflowCallChannel = createChannel(
            AiAgentChannelType.WORKFLOW_CALL, 9L, 0, Map.of("inputSchema", "{\"type\":\"string\"}"));

        Map<String, Object> parsed = generateAndParse(agent, List.of(workflowCallChannel));

        Map<String, Object> workflowCallTrigger = triggers(parsed).get(0);

        assertThat(parameters(workflowCallTrigger).get("inputSchema"))
            .isEqualTo(TestAgentChannels.WORKFLOW_CALL_INPUT_SCHEMA);
    }

    @Test
    void testTriggerParametersExcludeUiOnlyRowKeys() {
        AiAgent agent = createAgent();
        AiAgentChannel scheduleChannel = createChannel(
            AiAgentChannelType.SCHEDULE, 9L, 0,
            Map.of(
                "prompt", STORED_SCHEDULE_PROMPT, "name", "Daily digest", "expression", "0 9 * * *", "timezone",
                "UTC"));

        Map<String, Object> parsed = generateAndParse(agent, List.of(scheduleChannel));

        Map<String, Object> scheduleTrigger = triggers(parsed).get(0);

        assertThat(scheduleTrigger.get("type")).isEqualTo("schedule/v1/cron");
        assertThat(parameters(scheduleTrigger)).containsOnly(
            entry("expression", "0 9 * * *"), entry("timezone", "UTC"));
    }

    @ParameterizedTest
    @CsvSource({
        ", UTC", "'', UTC", "' ', UTC", "Europe/Zagreb, Europe/Zagreb"
    })
    void testScheduleRunsInUtcUnlessATimeZoneIsSet(String timezone, String expectedTimezone) {
        Map<String, Object> channelParameters = new HashMap<>();

        channelParameters.put("prompt", STORED_SCHEDULE_PROMPT);
        channelParameters.put("expression", "0 9 * * *");
        channelParameters.put("timezone", timezone);

        AiAgentChannel scheduleChannel = createChannel(AiAgentChannelType.SCHEDULE, 9L, 0, channelParameters);

        Map<String, Object> parsed = generateAndParse(createAgent(), List.of(scheduleChannel));

        Map<String, Object> scheduleTrigger = triggers(parsed).get(0);

        assertThat(parameters(scheduleTrigger)).containsOnly(
            entry("expression", "0 9 * * *"), entry("timezone", expectedTimezone));
    }

    @Test
    void testScheduleRunsInUtcWithoutATimeZoneParameter() {
        AiAgentChannel scheduleChannel = createChannel(
            AiAgentChannelType.SCHEDULE, 9L, 0,
            Map.of("prompt", STORED_SCHEDULE_PROMPT, "expression", "0 9 * * *"));

        Map<String, Object> parsed = generateAndParse(createAgent(), List.of(scheduleChannel));

        Map<String, Object> scheduleTrigger = triggers(parsed).get(0);

        assertThat(parameters(scheduleTrigger)).containsOnly(
            entry("expression", "0 9 * * *"), entry("timezone", "UTC"));
    }

    @Test
    void testScheduleCaseUsesStoredPromptAndHasNoReplyTask() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> parsed = generateAndParse(agent, channels);

        Map<String, Object> branchInParameters = parameters(tasks(parsed).get(0));
        Map<String, Object> scheduleCase = caseInCasesByKey(branchInParameters, "schedule_1");

        List<Map<String, Object>> scheduleTasks = replyTasks(scheduleCase);
        Map<String, Object> envelopeTask = scheduleTasks.get(0);

        assertThat(envelopeTask.get("name")).isEqualTo("envelope_schedule_1");

        @SuppressWarnings("unchecked")
        Map<String, Object> envelope = (Map<String, Object>) parameters(envelopeTask).get("value");

        assertThat(envelope.get("text")).isEqualTo(STORED_SCHEDULE_PROMPT);
        assertThat(envelope.get("channel")).isEqualTo(AiAgentChannelType.SCHEDULE);
        assertThat(envelope.get("conversationId")).isNotNull()
            .isNotEqualTo("=uuid()");

        assertThat(envelope.values()).noneSatisfy(
            value -> assertThat(String.valueOf(value)).contains("${schedule_1."));

        Map<String, Object> scheduleOutCase = caseByKey(parsed, "schedule_1");

        assertThat(replyTasks(scheduleOutCase)).isEmpty();
    }

    @Test
    void testScheduleConversationIdIsDeterministic() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        Map<String, Object> firstParsed = generateAndParse(agent, channels);
        Map<String, Object> secondParsed = generateAndParse(agent, channels);

        Object firstConversationId = scheduleConversationId(firstParsed);
        Object secondConversationId = scheduleConversationId(secondParsed);

        assertThat(firstConversationId).isEqualTo(secondConversationId);
    }

    @Test
    void testGenerateFullElementsMatchesSnapshot() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = fullElementsFixtureElements();

        String definition =
            generate(agent, channels, elements, FULL_ELEMENTS_SUB_AGENT_RESOLVER, null,
                CHANNEL_RESOLVER);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        JsonFileAssert.assertEquals("definition/agent_workflow_full_elements.json", parsed);
    }

    @Test
    void testFullElementsGenerationIsDeterministic() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = fullElementsFixtureElements();

        String first =
            generate(agent, channels, elements, FULL_ELEMENTS_SUB_AGENT_RESOLVER, null,
                CHANNEL_RESOLVER);
        String second =
            generate(agent, channels, elements, FULL_ELEMENTS_SUB_AGENT_RESOLVER, null,
                CHANNEL_RESOLVER);

        assertThat(second).isEqualTo(first);
    }

    @Test
    void testClusterElementsModelEntryMapsProviderAndModel() {
        Map<String, Object> clusterElements = generateFullElementsClusterElements();

        @SuppressWarnings("unchecked")
        Map<String, Object> model = (Map<String, Object>) clusterElements.get("model");

        assertThat(model.get("name")).isEqualTo("openAi_1");
        assertThat(model.get("type")).isEqualTo("openAi/v1/model");
        assertThat(parameters(model)).isEqualTo(Map.of("model", "gpt-5-nano"));
        assertClusterElementConnectionsBlock(model, "openAi");
    }

    @Test
    void testModelElementRoundTripsNestedParameters() {
        AiAgentElement model = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(
            Map.of(
                "provider", "openAi", "model", "gpt-5-nano", "parameters",
                Map.of("temperature", 0.2, "maxTokens", 4096)));

        @SuppressWarnings("unchecked")
        Map<String, Object> modelElement =
            (Map<String, Object>) generateClusterElements(List.of(model)).get("model");

        assertThat(parameters(modelElement))
            .isEqualTo(Map.of("temperature", 0.2, "maxTokens", 4096, "model", "gpt-5-nano"));
    }

    @Test
    void testOnlyAToolWithTheCallerNeedsOne() {
        AiAgentElement callerTool = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        callerTool.setId(1L);
        callerTool.setNodeName("slack_1");
        callerTool.setPosition(0);
        callerTool.setParameters(
            Map.of(
                "componentName", "slack", "componentVersion", 1, "actionName", "sendMessage", "parameters",
                Map.of("to", List.of("${__caller.login}"))));

        AiAgentElement tool = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        tool.setId(2L);
        tool.setNodeName("brave_1");
        tool.setPosition(1);
        tool.setParameters(
            Map.of(
                "componentName", "brave", "componentVersion", 1, "actionName", "webSearch", "parameters",
                Map.of("q", "news")));

        Map<String, Object> clusterElements = generateClusterElements(List.of(callerTool, tool));

        assertThat(toolByType(clusterElements, "slack/v1/sendMessage")).containsEntry("callerRequired", true);
        assertThat(toolByType(clusterElements, "brave/v1/webSearch")).doesNotContainKey("callerRequired");
    }

    @Test
    void testModelElementNestedParametersCannotShadowTheModelKey() {
        AiAgentElement model = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(
            Map.of("provider", "openAi", "model", "gpt-5-nano", "parameters", Map.of("model", "stale-model")));

        @SuppressWarnings("unchecked")
        Map<String, Object> modelElement =
            (Map<String, Object>) generateClusterElements(List.of(model)).get("model");

        assertThat(parameters(modelElement)).containsEntry("model", "gpt-5-nano");
    }

    @Test
    void testClusterElementsToolsAreOrderedToolThenSkillsThenSubAgentThenDefaultBuiltIns() {
        List<Map<String, Object>> tools = tools(generateFullElementsClusterElements());

        assertThat(tools).extracting(tool -> tool.get("type"))
            .containsExactlyElementsOf(
                Stream.concat(
                    Stream.of("slack/v1/sendMessage", "aiAgentUtils/v1/skillsTool", "workflow/v1/callAiAgent"),
                    DEFAULT_BUILT_IN_TOOL_TYPES.stream())
                    .toList());
        assertThat(tools).extracting(tool -> tool.get("name"))
            .containsExactly(
                "slack_1", "aiAgentUtils_1", "workflow_1", "aiAgentUtils_2", "aiAgentUtils_3", "aiAgentUtils_4",
                "aiAgentUtils_5", "aiAgentUtils_6", "aiAgentUtils_7", "aiAgentUtils_8");
    }

    @Test
    void testClusterElementsToolEntryMapsComponentActionAndParametersWithConnections() {
        Map<String, Object> toolEntry = toolByType(generateFullElementsClusterElements(), "slack/v1/sendMessage");

        assertThat(parameters(toolEntry)).isEqualTo(Map.of("channel", "#general"));
        assertClusterElementConnectionsBlock(toolEntry, "slack");
    }

    @Test
    void testClusterElementsSkillsAggregateHasExactlyOneEntryWithTwoSkillIds() {
        List<Map<String, Object>> tools = tools(generateFullElementsClusterElements());

        List<Map<String, Object>> skillsToolEntries = tools.stream()
            .filter(tool -> "aiAgentUtils/v1/skillsTool".equals(tool.get("type")))
            .toList();

        assertThat(skillsToolEntries).hasSize(1);

        Map<String, Object> skillsToolEntry = skillsToolEntries.get(0);

        assertThat(parameters(skillsToolEntry).get("skills"))
            .isEqualTo(List.of(10, 20));
    }

    @Test
    void testClusterElementsSubAgentEntryCarriesResolverProvidedNameDescriptionAndAgentUuid() {
        Map<String, Object> subAgentEntry =
            toolByType(generateFullElementsClusterElements(), "workflow/v1/callAiAgent");

        Map<String, Object> subAgentParameters = parameters(subAgentEntry);

        assertThat(subAgentParameters.get("toolName")).isEqualTo(SUB_AGENT_SLUGIFIED_TOOL_NAME);
        assertThat(subAgentParameters.get("toolDescription")).isEqualTo(SUB_AGENT_DESCRIPTION);
        assertThat(subAgentParameters.get("agentUuid")).isEqualTo(SUB_AGENT_AGENT_UUID.toString());
        assertThat(subAgentEntry).doesNotContainKey("connections");
    }

    @Test
    void testClusterElementsSubAgentEntryWiresMessageToFromAiExpression() {
        Map<String, Object> subAgentEntry =
            toolByType(generateFullElementsClusterElements(), "workflow/v1/callAiAgent");

        Map<String, Object> subAgentParameters = parameters(subAgentEntry);

        assertThat(subAgentParameters.get("message")).isEqualTo(
            "=fromAi('message', 'STRING', {'description': 'The message to send to the sub-agent.', 'required': true})");
    }

    @Test
    void testClusterElementsSubAgentEntryKeepsItsOwnConversationWithinTheParentConversation() {
        Map<String, Object> subAgentEntry =
            toolByType(generateFullElementsClusterElements(), "workflow/v1/callAiAgent");

        Map<String, Object> subAgentParameters = parameters(subAgentEntry);

        assertThat(subAgentParameters.get("conversationId"))
            .isEqualTo("${branch_in.conversationId}:" + SUB_AGENT_SLUGIFIED_TOOL_NAME);
    }

    @Test
    void testClusterElementsRagEntryNestsKnowledgeBaseVectorStore() {
        Map<String, Object> clusterElements = generateFullElementsClusterElements();

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> ragEntries = (List<Map<String, Object>>) clusterElements.get("rag");

        assertThat(ragEntries).hasSize(1);

        Map<String, Object> rag = ragEntries.getFirst();

        assertThat(rag.get("name")).isEqualTo("questionAnswerRag_1");
        assertThat(rag.get("type")).isEqualTo("questionAnswerRag/v1/rag");
        assertThat(parameters(rag)).isEqualTo(Map.of("topK", 4, "similarityThreshold", 0.5));

        @SuppressWarnings("unchecked")
        Map<String, Object> ragClusterElements = (Map<String, Object>) rag.get("clusterElements");
        @SuppressWarnings("unchecked")
        Map<String, Object> vectorStore = (Map<String, Object>) ragClusterElements.get("vectorStore");

        assertThat(vectorStore.get("name")).isEqualTo("knowledgeBase_1");
        assertThat(vectorStore.get("type")).isEqualTo("knowledgeBase/v1/vectorStore");
        assertThat(parameters(vectorStore)).isEqualTo(Map.of("knowledgeBaseId", 7));
    }

    @Test
    void testClusterElementsChatMemoryEntryUsesBranchInConversationIdExpression() {
        Map<String, Object> clusterElements = generateFullElementsClusterElements();

        @SuppressWarnings("unchecked")
        Map<String, Object> chatMemory = (Map<String, Object>) clusterElements.get("chatMemory");

        assertThat(chatMemory.get("name")).isEqualTo("chatMemory_1");
        assertThat(chatMemory.get("type")).isEqualTo("chatMemory/v2/chatMemory");
        assertThat(parameters(chatMemory)).isEqualTo(
            Map.of(
                "conversationId", "${branch_in.conversationId}", "conversationScope", AGENT_UUID.toString(),
                "compactionStrategy", "TURN_WINDOW", "maxTurns", 10));
    }

    @Test
    void testClusterElementsHaveOnlyToolsKeyWhenNoElements() {
        Map<String, Object> parsed = generateAndParse(createAgent(), twoChannelFixtureChannels());

        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        @SuppressWarnings("unchecked")
        Map<String, Object> clusterElements = (Map<String, Object>) aiAgentNode.get("clusterElements");

        assertThat(clusterElements).containsOnlyKeys("tools");
    }

    @Test
    void testClusterElementsToolAndSingletonOnSameComponentGetDistinctNames() {
        Map<String, Object> clusterElements = generateClusterElements(chatMemoryCollisionFixtureElements());

        Map<String, Object> chatMemoryToolEntry = toolByType(clusterElements, "chatMemory/v1/addMessages");

        @SuppressWarnings("unchecked")
        Map<String, Object> chatMemorySingletonEntry = (Map<String, Object>) clusterElements.get("chatMemory");

        assertThat(chatMemoryToolEntry.get("name")).isNotEqualTo(chatMemorySingletonEntry.get("name"));
        assertThat(chatMemoryToolEntry.get("name")).isEqualTo("chatMemory_1");
        assertThat(chatMemorySingletonEntry.get("name")).isEqualTo("chatMemory_2");
    }

    @Test
    void testClusterElementsToolAndSingletonOnSameComponentGenerationIsDeterministic() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = chatMemoryCollisionFixtureElements();

        String first =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);
        String second =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        assertThat(second).isEqualTo(first);
    }

    private static List<AiAgentElement> chatMemoryCollisionFixtureElements() {
        AiAgentElement tool = new AiAgentElement(1L, "TOOL");

        tool.setId(1L);
        tool.setPosition(0);
        tool.setParameters(Map.of("componentName", "chatMemory", "componentVersion", 1, "actionName", "addMessages"));

        AiAgentElement chatMemory = new AiAgentElement(1L, "CHAT_MEMORY");

        chatMemory.setId(2L);
        chatMemory.setPosition(1);

        return List.of(tool, chatMemory);
    }

    @Test
    void testGenerateHitlMatchesSnapshot() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = hitlFixtureElements();

        String definition =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        JsonFileAssert.assertEquals("definition/agent_workflow_hitl.json", parsed);
    }

    @Test
    void testHitlGenerationIsDeterministic() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = hitlFixtureElements();

        String first =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);
        String second =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        assertThat(second).isEqualTo(first);
    }

    @Test
    void testHitlGatedToolIsNestedInsideGateNotInFlatToolsList() {
        List<Map<String, Object>> tools = tools(generateHitlClusterElements());

        assertThat(tools).extracting(tool -> tool.get("type"))
            .containsExactlyElementsOf(
                Stream.concat(
                    Stream.of("jira/v1/createIssue", "aiAgentUtils/v1/approvalToolGate"),
                    DEFAULT_BUILT_IN_TOOL_TYPES.stream())
                    .toList());

        Map<String, Object> gate = toolByType(generateHitlClusterElements(), "aiAgentUtils/v1/approvalToolGate");

        @SuppressWarnings("unchecked")
        Map<String, Object> gateClusterElements = (Map<String, Object>) gate.get("clusterElements");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> gatedTools = (List<Map<String, Object>>) gateClusterElements.get("tools");

        assertThat(gatedTools).extracting(tool -> tool.get("type"))
            .containsExactly("stripe/v1/createRefund");
        assertThat(gatedTools.get(0)
            .get("name")).isEqualTo("stripe_1");
    }

    @Test
    void testHitlApprovalChannelsEntriesAndTypes() {
        Map<String, Object> gate = toolByType(generateHitlClusterElements(), "aiAgentUtils/v1/approvalToolGate");

        @SuppressWarnings("unchecked")
        Map<String, Object> gateClusterElements = (Map<String, Object>) gate.get("clusterElements");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> approvalChannels = (List<Map<String, Object>>) gateClusterElements.get(
            "approvalChannels");

        assertThat(approvalChannels).extracting(channel -> channel.get("name"))
            .containsExactly("chat_1_approvalGate", "telegram_1_approvalGate", "approvalTask_1_approvalGate");
        assertThat(approvalChannels).extracting(channel -> channel.get("type"))
            .containsExactly("chat/v1/chat", "telegram/v1/telegram", "approvalTask/v1/approvalTask");

        assertThat(approvalChannels.get(0)).doesNotContainKey("connections");
        assertClusterElementConnectionsBlock(approvalChannels.get(1), "telegram");
    }

    @Test
    void testHitlGateExpiryParameter() {
        Map<String, Object> gate = toolByType(generateHitlClusterElements(), "aiAgentUtils/v1/approvalToolGate");

        Map<String, Object> gateParameters = parameters(gate);

        assertThat(gateParameters.get("name")).isEqualTo("Requires approval");
        assertThat(gateParameters.get("approvalExpiresIn")).isEqualTo(4);
        assertThat(gateParameters.get("approvalExpiresInUnit")).isEqualTo("HOURS");
    }

    @Test
    void testHitlConnectionRefsIncludeNestedToolAndSlackChannel() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = hitlFixtureElements();

        List<AiAgentWorkflowUtils.ConnectionRef> connectionRefs =
            buildConnectionRefs(agent, channels, elements, CHANNEL_RESOLVER);

        assertThat(connectionRefs).extracting(AiAgentWorkflowUtils.ConnectionRef::workflowNodeName)
            .containsExactly("telegram_1", "reply_telegram_1", "aiAgent_1", "aiAgent_1", "aiAgent_1", "aiAgent_1");

        assertThat(connectionRefs).extracting(AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey)
            .containsExactly(
                "telegram", "telegram", "jira_1", "stripe_1", "telegram_1_approvalGate", "telegram_1_question");

        assertThat(connectionRefs).extracting(AiAgentWorkflowUtils.ConnectionRef::trigger)
            .containsExactly(true, false, false, false, false, false);
    }

    @Test
    void testGenerateApprovalToolMatchesSnapshot() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = approvalToolFixtureElements();

        String definition =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        JsonFileAssert.assertEquals("definition/agent_workflow_approval_tool.json", parsed);
    }

    @Test
    void testApprovalToolGenerationIsDeterministic() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = approvalToolFixtureElements();

        String first =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);
        String second =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        assertThat(second).isEqualTo(first);
    }

    @Test
    void testApprovalToolIsEmittedAsTopLevelToolWithItsOwnApprovalChannels() {
        Map<String, Object> clusterElements = generateClusterElements(approvalToolFixtureElements());

        Map<String, Object> approvalTool = toolByType(clusterElements, "approval/v1/requestApproval");

        assertThat(approvalTool.get("name")).isEqualTo("approval_1");
        assertThat(approvalTool.get("parameters")).isEqualTo(Map.of());
        assertThat(tools(clusterElements)).last()
            .isEqualTo(approvalTool);

        @SuppressWarnings("unchecked")
        Map<String, Object> approvalToolClusterElements = (Map<String, Object>) approvalTool.get("clusterElements");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> approvalChannels =
            (List<Map<String, Object>>) approvalToolClusterElements.get("approvalChannels");

        assertThat(approvalChannels).extracting(channel -> channel.get("name"))
            .containsExactly("chat_1_approvalTool", "telegram_1_approvalTool", "approvalTask_1_approvalTool");
        assertThat(approvalChannels).extracting(channel -> channel.get("type"))
            .containsExactly("chat/v1/chat", "telegram/v1/telegram", "approvalTask/v1/approvalTask");
        assertThat(approvalChannels).extracting(channel -> channel.get("parameters"))
            .containsExactly(
                Map.of(), Map.of("answeredThroughTrigger", true, "chat_id", "${telegram_1.message.chat.id}"), Map.of());
    }

    @Test
    void testApprovalTaskChannelIsAFallbackUnlessTheAgentHasASchedule() {
        AiAgentChannel chatChannel = createChannel(AiAgentChannelType.CHAT, 1L, 0, Map.of());
        AiAgentChannel scheduleChannel = createChannel(
            AiAgentChannelType.SCHEDULE, 2L, 1, Map.of("prompt", "Report", "expression", "0 9 * * *"));

        assertThat(approvalToolChannels(List.of(chatChannel)))
            .extracting(approvalChannel -> approvalChannel.get("type"),
                approvalChannel -> approvalChannel.get("parameters"))
            .containsExactly(
                tuple("chat/v1/chat", Map.of()), tuple("approvalTask/v1/approvalTask", Map.of("fallback", true)));
        assertThat(approvalToolChannels(List.of(chatChannel, scheduleChannel)))
            .extracting(approvalChannel -> approvalChannel.get("type"),
                approvalChannel -> approvalChannel.get("parameters"))
            .containsExactly(tuple("chat/v1/chat", Map.of()), tuple("approvalTask/v1/approvalTask", Map.of()));
    }

    @Test
    void testApprovalChannelIsAddressedLikeTheChannelReply() {
        AiAgentChannel twilioChannel = createChannel(TestAgentChannels.TWILIO, 9L, 0, Map.of("number", "+15550001111"));

        String definition = generate(
            createAgent(), List.of(twilioChannel), approvalToolFixtureElements(), NO_SUB_AGENTS, null,
            CHANNEL_RESOLVER);
        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).stream()
            .filter(task -> "aiAgent_1".equals(task.get("name")))
            .findFirst()
            .orElseThrow();

        @SuppressWarnings("unchecked")
        Map<String, Object> clusterElements = (Map<String, Object>) aiAgentNode.get("clusterElements");
        @SuppressWarnings("unchecked")
        Map<String, Object> approvalToolClusterElements = (Map<String, Object>) toolByType(
            clusterElements, "approval/v1/requestApproval").get("clusterElements");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> approvalChannels =
            (List<Map<String, Object>>) approvalToolClusterElements.get("approvalChannels");

        assertThat(approvalChannels).extracting(approvalChannel -> approvalChannel.get("parameters"))
            .containsExactly(
                Map.of("To", "${twilio_1.From}", "From", "+15550001111"), Map.of("fallback", true));
    }

    @Test
    void testMicrosoftTeamsApprovalGoesToTheConversationAndTheAddressOfTheMessage() {
        ResolvedAgentChannel teamsChannel = createThreadChannel(
            "microsoftTeamsBot", "conversationId", "serviceUrl", "serviceUrl",
            Set.of("destination", "channelLink", "userId", "conversationId", "serviceUrl"));

        assertThat(generateApprovalChannelParameters(teamsChannel)).isEqualTo(
            Map.of(
                "conversationId", "${microsoftTeamsBot_1.conversationId}", "serviceUrl",
                "${microsoftTeamsBot_1.serviceUrl}"));
    }

    @Test
    void testSlackApprovalCarriesNoThread() {
        ResolvedAgentChannel slackChannel = createThreadChannel(
            "slack", "channel", "threadId", "thread_ts", Set.of("channel", "respondentSearch"));

        assertThat(generateApprovalChannelParameters(slackChannel)).isEqualTo(
            Map.of("channel", "${slack_1.conversationId}"));
    }

    @Test
    void testApprovalCarriesNoThreadThatItsElementDoesNotDeclare() {
        ResolvedAgentChannel rocketchatChannel = createThreadChannel(
            "rocketchat", "roomId", "tmid", "tmid", Set.of("roomId"));

        assertThat(generateApprovalChannelParameters(rocketchatChannel)).isEqualTo(
            Map.of("roomId", "${rocketchat_1.conversationId}"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTypingIndicatorAndReplyFollowTheMessageAndItsThread() {
        ResolvedAgentChannel typingChannel = new ResolvedAgentChannel(
            "acme", "Acme", null, null, "acme/v1/newMessage", "acme/v1/sendMessage", true, Map.of(), Map.of(),
            Set.of("number"), Set.of("channel", "text"),
            new Binding(
                "conversationId", "message", null, "text", "channel", null, Map.of("number", "from"), Map.of(),
                "messageId", "threadId", "thread", null),
            null, new TypingDelivery("acme", 1, "typing", true, Set.of("conversationId", "threadId", "from")));

        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = List.of(createChannel("acme", 9L, 0, Map.of("number", "+15550001111")));

        String definition = generate(agent, channels, List.of(), NO_SUB_AGENTS, null, channelType -> typingChannel);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).stream()
            .filter(task -> "aiAgent_1".equals(task.get("name")))
            .findFirst()
            .orElseThrow();
        Map<String, Object> clusterElements = (Map<String, Object>) aiAgentNode.get("clusterElements");
        List<Map<String, Object>> typingIndicators = (List<Map<String, Object>>) clusterElements.get(
            "typingIndicators");

        assertThat(typingIndicators).singleElement()
            .satisfies(typingIndicator -> {
                assertThat(typingIndicator.get("name")).isEqualTo("acme_1_typingIndicator");
                assertThat(typingIndicator.get("type")).isEqualTo("acme/v1/typing");
                assertThat(typingIndicator.get("parameters")).isEqualTo(
                    Map.of(
                        "conversationId", "${acme_1.conversationId}", "threadId", "${acme_1.threadId}", "from",
                        "+15550001111"));
            });

        Map<String, Object> replyTask = replyTasks(caseByKey(parsed, "acme_1")).getFirst();

        assertThat(parameters(replyTask)).containsEntry("thread", "${acme_1.threadId}");

        assertThat(buildConnectionRefs(agent, channels, List.of(), channelType -> typingChannel))
            .extracting(AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey)
            .contains("acme_1_typingIndicator");
    }

    @Test
    void testApprovalToolConnectionRefsIncludeItsOwnChannelsNotTheGates() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = approvalToolFixtureElements();

        List<AiAgentWorkflowUtils.ConnectionRef> connectionRefs =
            buildConnectionRefs(agent, channels, elements, CHANNEL_RESOLVER);

        assertThat(connectionRefs).extracting(AiAgentWorkflowUtils.ConnectionRef::workflowNodeName)
            .containsExactly("telegram_1", "reply_telegram_1", "aiAgent_1", "aiAgent_1");
        assertThat(connectionRefs).extracting(AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey)
            .containsExactly("telegram", "telegram", "telegram_1_approvalTool", "telegram_1_question");
        assertThat(connectionRefs).extracting(AiAgentWorkflowUtils.ConnectionRef::trigger)
            .containsExactly(true, false, false, false);
    }

    @Test
    void testGateAndApprovalToolCoexistApprovalToolStaysFlatNeverNestedInGate() {
        Map<String, Object> clusterElements = generateClusterElements(gateAndApprovalToolFixtureElements());

        List<Map<String, Object>> tools = tools(clusterElements);

        assertThat(tools).extracting(tool -> tool.get("type"))
            .containsExactlyElementsOf(
                Stream.concat(
                    Stream.of("aiAgentUtils/v1/approvalToolGate"),
                    Stream.concat(DEFAULT_BUILT_IN_TOOL_TYPES.stream(), Stream.of("approval/v1/requestApproval")))
                    .toList());

        Map<String, Object> gate = toolByType(clusterElements, "aiAgentUtils/v1/approvalToolGate");

        @SuppressWarnings("unchecked")
        Map<String, Object> gateClusterElements = (Map<String, Object>) gate.get("clusterElements");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> gatedTools = (List<Map<String, Object>>) gateClusterElements.get("tools");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> gateApprovalChannels =
            (List<Map<String, Object>>) gateClusterElements.get("approvalChannels");

        assertThat(gatedTools).extracting(tool -> tool.get("type"))
            .containsExactly("stripe/v1/createRefund");
        assertThat(gateApprovalChannels).extracting(channel -> channel.get("name"))
            .containsExactly("chat_1_approvalGate", "telegram_1_approvalGate", "approvalTask_1_approvalGate");
        assertThat(gatedTools).extracting(tool -> tool.get("type"))
            .doesNotContain("approval/v1/requestApproval");

        Map<String, Object> approvalTool = toolByType(clusterElements, "approval/v1/requestApproval");

        assertThat(tools).last()
            .isEqualTo(approvalTool);

        @SuppressWarnings("unchecked")
        Map<String, Object> approvalToolClusterElements =
            (Map<String, Object>) approvalTool.get("clusterElements");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> approvalToolChannels =
            (List<Map<String, Object>>) approvalToolClusterElements.get("approvalChannels");

        assertThat(approvalToolChannels).extracting(channel -> channel.get("name"))
            .containsExactly("chat_1_approvalTool", "telegram_1_approvalTool", "approvalTask_1_approvalTool");
    }

    @Test
    void testGateAndApprovalToolCoexistGenerationIsDeterministic() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = gateAndApprovalToolFixtureElements();

        String first =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);
        String second =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        assertThat(second).isEqualTo(first);
    }

    @Test
    void testGatedToolRunsUngatedWithoutApprovalGateElement() {
        List<AiAgentElement> elements = new ArrayList<>(gateAndApprovalToolFixtureElements());

        elements.removeIf(element -> AiAgentElement.KIND_APPROVAL_GATE.equals(element.getKind()));

        List<Map<String, Object>> tools = tools(generateClusterElements(elements));

        assertThat(tools).extracting(tool -> tool.get("type"))
            .doesNotContain("aiAgentUtils/v1/approvalToolGate")
            .contains("stripe/v1/createRefund");
    }

    @Test
    void testAskFirstMcpElementIsGatedWhenToolApprovalIsOff() {
        List<Map<String, Object>> tools = tools(
            generateClusterElements(
                List.of(
                    createMcpElement(1L, createPermissions("allow", "ask"), false),
                    createRefundElement(2L))));

        assertThat(tools).extracting(tool -> tool.get("type"))
            .contains("aiAgentUtils/v1/approvalToolGate", "stripe/v1/createRefund")
            .doesNotContain(MCP_TOOLS_TYPE);

        Map<String, Object> gate = findTool(tools, "aiAgentUtils/v1/approvalToolGate");

        assertThat(parameters(gate)).containsOnlyKeys("name");
        assertThat(tools(nestedClusterElements(gate))).extracting(tool -> tool.get("type"))
            .containsExactly(MCP_TOOLS_TYPE);
    }

    @Test
    void testAskFirstMcpElementJoinsTheExistingGate() {
        List<Map<String, Object>> tools = tools(
            generateClusterElements(
                List.of(
                    createMcpElement(1L, createPermissions("allow", "ask"), false), createRefundElement(2L),
                    createApprovalGateElement(3L))));

        assertThat(tools).extracting(tool -> tool.get("type"))
            .containsOnlyOnce("aiAgentUtils/v1/approvalToolGate")
            .doesNotContain(MCP_TOOLS_TYPE, "stripe/v1/createRefund");

        Map<String, Object> gate = findTool(tools, "aiAgentUtils/v1/approvalToolGate");

        assertThat(parameters(gate)).containsEntry("approvalExpiresIn", 4);
        assertThat(tools(nestedClusterElements(gate))).extracting(tool -> tool.get("type"))
            .containsExactly(MCP_TOOLS_TYPE, "stripe/v1/createRefund");
    }

    @Test
    void testMcpElementWithoutAskFirstStaysUngated() {
        List<Map<String, Object>> tools = tools(
            generateClusterElements(
                List.of(
                    createMcpElement(1L, createPermissions("allow", "block"), false), createApprovalGateElement(3L))));

        assertThat(tools).extracting(tool -> tool.get("type"))
            .contains(MCP_TOOLS_TYPE)
            .doesNotContain("aiAgentUtils/v1/approvalToolGate");
    }

    @Test
    void testHalfWrittenPermissionsAreGated() {
        List<Map<String, Object>> tools = tools(
            generateClusterElements(
                List.of(createMcpElement(1L, Map.of("toolFilterType", "permissions"), false))));

        assertThat(tools).extracting(tool -> tool.get("type"))
            .contains("aiAgentUtils/v1/approvalToolGate")
            .doesNotContain(MCP_TOOLS_TYPE);
    }

    @Test
    void testRequiresApprovalWithPermissionsAsksForEveryAllowedTool() {
        Map<String, Object> permissions = createPermissions("allow", "block");
        AiAgentElement mcpElement = createMcpElement(1L, permissions, true);

        Map<String, Object> gate = findTool(
            tools(generateClusterElements(List.of(mcpElement))), "aiAgentUtils/v1/approvalToolGate");

        Map<String, Object> compiledMcpElement = findTool(tools(nestedClusterElements(gate)), MCP_TOOLS_TYPE);

        assertThat(parameters(compiledMcpElement)).isEqualTo(McpToolPermissions.askInsteadOfAllow(permissions));
        assertThat(mcpElement.getParameters()
            .get("parameters")).isEqualTo(permissions);
    }

    @Test
    void testGateOfAnAgentWithoutChannelsGetsChatAndApprovalTask() {
        List<AiAgentElement> mcpElements = List.of(createMcpElement(1L, createPermissions("allow", "ask"), false));

        assertThat(getGateChannels(List.of(), mcpElements))
            .extracting(
                approvalChannel -> approvalChannel.get("type"), approvalChannel -> approvalChannel.get("parameters"),
                approvalChannel -> approvalChannel.containsKey("connections"))
            .containsExactly(
                tuple("chat/v1/chat", Map.of(), false),
                tuple("approvalTask/v1/approvalTask", Map.of("fallback", true), false));
        assertThat(buildConnectionRefs(createAgent(), List.of(), mcpElements, CHANNEL_RESOLVER))
            .extracting(AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey)
            .containsExactly("mcpClient_1");
        assertThat(
            getGateChannels(List.of(), List.of(createRefundElement(2L), createApprovalGateElement(3L)))).isNull();
    }

    @Test
    void testConnectionRefsMatchTheCompiledGate() {
        AiAgentElement mcpElement = createMcpElement(1L, createPermissions("allow", "ask"), false);

        for (List<AiAgentElement> elements : List.of(
            List.of(mcpElement, createRefundElement(2L)),
            List.of(mcpElement, createRefundElement(2L), createApprovalGateElement(3L)))) {

            String definition = generate(
                createAgent(), twoChannelFixtureChannels(), elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

            List<String> connectionKeys = buildConnectionRefs(
                createAgent(), twoChannelFixtureChannels(), elements, CHANNEL_RESOLVER)
                    .stream()
                    .filter(connectionRef -> "aiAgent_1".equals(connectionRef.workflowNodeName()))
                    .map(AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey)
                    .toList();

            assertThat(connectionKeys).contains("mcpClient_1", "stripe_1", "telegram_1_approvalGate");
            assertThat(connectionKeys)
                .allSatisfy(connectionKey -> assertThat(definition).contains("\"" + connectionKey + "\""));
        }
    }

    @Test
    void testExistingAgentsCompileUnchanged() {
        for (Map<String, Object> parameters : List.<Map<String, Object>>of(
            Map.of(), Map.of("toolFilterType", "all"),
            Map.of("toolFilterType", "include", "toolsToInclude", List.of("search")),
            Map.of("toolFilterType", "exclude", "toolsToExclude", List.of("search")))) {

            List<Map<String, Object>> ungatedTools = tools(
                generateClusterElements(List.of(createMcpElement(1L, parameters, true))));

            assertThat(parameters(findTool(ungatedTools, MCP_TOOLS_TYPE))).isEqualTo(parameters);

            Map<String, Object> gate = findTool(
                tools(
                    generateClusterElements(
                        List.of(createMcpElement(1L, parameters, true), createApprovalGateElement(3L)))),
                "aiAgentUtils/v1/approvalToolGate");

            assertThat(parameters(findTool(tools(nestedClusterElements(gate)), MCP_TOOLS_TYPE))).isEqualTo(parameters);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getGateChannels(
        List<AiAgentChannel> channels, List<AiAgentElement> elements) {

        String definition = generate(createAgent(), channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).stream()
            .filter(task -> "aiAgent_1".equals(task.get("name")))
            .findFirst()
            .orElseThrow();

        Map<String, Object> gate = findTool(
            tools(nestedClusterElements(aiAgentNode)), "aiAgentUtils/v1/approvalToolGate");

        return (List<Map<String, Object>>) nestedClusterElements(gate).get("approvalChannels");
    }

    private static Map<String, Object> findTool(List<Map<String, Object>> tools, String type) {
        return tools.stream()
            .filter(tool -> type.equals(tool.get("type")))
            .findFirst()
            .orElseThrow(() -> new AssertionError("No tool with type " + type));
    }

    private static Map<String, Object> createPermissions(String readOnlyPermission, String writePermission) {
        return Map.of(
            "toolFilterType", "permissions", "readOnlyToolsPermission", readOnlyPermission, "writeToolsPermission",
            writePermission, "knownReadOnlyTools", List.of("search"));
    }

    private static AiAgentElement createMcpElement(
        long id, Map<String, Object> parameters, boolean requiresApproval) {

        AiAgentElement mcpElement = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        mcpElement.setId(id);
        mcpElement.setPosition((int) id);
        mcpElement.setParameters(
            Map.of(
                "componentName", "mcpClient", "componentVersion", 1, "actionName", "mcpTools", "parameters",
                parameters, "requiresApproval", requiresApproval));

        return mcpElement;
    }

    private static AiAgentElement createRefundElement(long id) {
        AiAgentElement refundElement = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        refundElement.setId(id);
        refundElement.setPosition((int) id);
        refundElement.setParameters(
            Map.of(
                "componentName", "stripe", "componentVersion", 1, "actionName", "createRefund", "parameters",
                Map.of("amount", 100), "requiresApproval", true));

        return refundElement;
    }

    private static AiAgentElement createApprovalGateElement(long id) {
        AiAgentElement approvalGateElement = new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_GATE);

        approvalGateElement.setId(id);
        approvalGateElement.setPosition((int) id);
        approvalGateElement.setParameters(Map.of("approvalExpiresIn", 4, "approvalExpiresInUnit", "HOURS"));

        return approvalGateElement;
    }

    @Test
    void testGenerateKeepsInstructionsSchedulePromptAndSubAgentDescriptionLiteral() {
        AiAgent agent = createAgent();

        agent.setInstructions("=Reply with ${name} unchanged.");

        AiAgentChannel scheduleChannel = createChannel(
            AiAgentChannelType.SCHEDULE, 9L, 0,
            Map.of("prompt", "Explain ${", "expression", "0 9 * * *", "timezone", "UTC"));

        AiAgentElement subAgent = new AiAgentElement(1L, AiAgentElement.KIND_SUB_AGENT);

        subAgent.setId(1L);
        subAgent.setReferenceId(SUB_AGENT_REFERENCE_ID);

        String definition = generate(
            agent, List.of(scheduleChannel), List.of(subAgent),
            referenceId -> new SubAgentRef("Helper", "Fills in ${placeholders}", SUB_AGENT_AGENT_UUID), null,
            CHANNEL_RESOLVER);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        assertThat(definition).contains("=literal:=Reply with ${name} unchanged.")
            .contains("=literal:Fills in ${placeholders}");
        assertThat(envelopeOf(parsed, "schedule_1").get("text")).isEqualTo("=literal:Explain ${");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> approvalToolChannels(List<AiAgentChannel> channels) {
        String definition = generate(
            createAgent(), channels, approvalToolFixtureElements(), NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).stream()
            .filter(task -> "aiAgent_1".equals(task.get("name")))
            .findFirst()
            .orElseThrow();

        Map<String, Object> approvalTool = toolByType(
            (Map<String, Object>) aiAgentNode.get("clusterElements"), "approval/v1/requestApproval");
        Map<String, Object> clusterElements = (Map<String, Object>) approvalTool.get("clusterElements");

        return (List<Map<String, Object>>) clusterElements.get("approvalChannels");
    }

    private static List<AiAgentElement> gateAndApprovalToolFixtureElements() {
        AiAgentElement gatedTool = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        gatedTool.setId(1L);
        gatedTool.setPosition(0);
        gatedTool.setParameters(
            Map.of(
                "componentName", "stripe", "componentVersion", 1, "actionName", "createRefund", "parameters",
                Map.of("amount", 100), "requiresApproval", true));

        AiAgentElement approvalGate = new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_GATE);

        approvalGate.setId(5L);
        approvalGate.setPosition(4);

        AiAgentElement approvalTool = new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_TOOL);

        approvalTool.setId(2L);
        approvalTool.setPosition(1);

        return List.of(gatedTool, approvalGate, approvalTool);
    }

    @Test
    void testMaximalFixtureGenerationIsDeterministic() {
        AiAgent agent = maximalFixtureAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = maximalFixtureElements();

        String first =
            generate(agent, channels, elements, FULL_ELEMENTS_SUB_AGENT_RESOLVER, null,
                CHANNEL_RESOLVER);
        String second =
            generate(agent, channels, elements, FULL_ELEMENTS_SUB_AGENT_RESOLVER, null,
                CHANNEL_RESOLVER);

        assertThat(second).isEqualTo(first);
    }

    @Test
    void testGenerateMaximalFixtureMatchesSnapshot() {
        AiAgent agent = maximalFixtureAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = maximalFixtureElements();

        String definition =
            generate(agent, channels, elements, FULL_ELEMENTS_SUB_AGENT_RESOLVER, null,
                CHANNEL_RESOLVER);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        JsonFileAssert.assertEquals("definition/agent_workflow_maximal.json", parsed);
    }

    @Test
    void testMaximalFixtureNodeNamesReflectSharedCounters() {
        Map<String, Object> clusterElements =
            generateClusterElements(
                maximalFixtureAgent(), maximalFixtureElements(), FULL_ELEMENTS_SUB_AGENT_RESOLVER);

        List<Map<String, Object>> tools = tools(clusterElements);

        assertThat(tools).extracting(tool -> tool.get("name"))
            .containsExactly(
                "slack_1", "aiAgentUtils_1", "aiAgentUtils_2", "workflow_1", "aiAgentUtils_3", "aiAgentUtils_4",
                "aiAgentUtils_5", "aiAgentUtils_6", "aiAgentUtils_7", "aiAgentUtils_8", "aiAgentUtils_9",
                "brave_webSearch", "approval_1");

        Map<String, Object> gate = toolByType(clusterElements, "aiAgentUtils/v1/approvalToolGate");

        assertThat(gate.get("name")).isEqualTo("aiAgentUtils_1");

        @SuppressWarnings("unchecked")
        Map<String, Object> gateClusterElements = (Map<String, Object>) gate.get("clusterElements");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> gateApprovalChannels =
            (List<Map<String, Object>>) gateClusterElements.get("approvalChannels");

        assertThat(gateApprovalChannels).extracting(channel -> channel.get("name"))
            .containsExactly("chat_1_approvalGate", "telegram_1_approvalGate", "approvalTask_1_approvalGate");

        Map<String, Object> approvalTool = toolByType(clusterElements, "approval/v1/requestApproval");

        @SuppressWarnings("unchecked")
        Map<String, Object> approvalToolClusterElements =
            (Map<String, Object>) approvalTool.get("clusterElements");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> approvalToolChannels =
            (List<Map<String, Object>>) approvalToolClusterElements.get("approvalChannels");

        assertThat(approvalToolChannels).extracting(channel -> channel.get("name"))
            .containsExactly("chat_1_approvalTool", "telegram_1_approvalTool", "approvalTask_1_approvalTool");

        Map<String, Object> webSearchTool = toolByType(clusterElements, "brave/v1/webSearch");

        assertThat(webSearchTool.get("name")).isEqualTo("brave_webSearch");
        assertClusterElementConnectionsBlock(webSearchTool, "brave");
    }

    private static AiAgent maximalFixtureAgent() {
        AiAgent agent = createAgent();

        agent.setSettings(
            Map.of(
                "builtInTools",
                Map.of(
                    "askUserQuestion", true, "autoMemory", true, "skills", true, "skillManagement", true,
                    "webSearch", true, "webSearchConnectionId", 99)));

        return agent;
    }

    private static List<AiAgentElement> maximalFixtureElements() {
        AiAgentElement model = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(Map.of("provider", "openAi", "model", "gpt-5-nano"));

        AiAgentElement ungatedTool = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        ungatedTool.setId(2L);
        ungatedTool.setPosition(1);
        ungatedTool.setParameters(
            Map.of(
                "componentName", "slack", "componentVersion", 1, "actionName", "sendMessage", "parameters",
                Map.of("channel", "#general")));

        AiAgentElement gatedTool = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        gatedTool.setId(3L);
        gatedTool.setPosition(2);
        gatedTool.setParameters(
            Map.of(
                "componentName", "stripe", "componentVersion", 1, "actionName", "createRefund", "parameters",
                Map.of("amount", 100), "requiresApproval", true));

        AiAgentElement approvalGateTool = new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_GATE);

        approvalGateTool.setId(4L);
        approvalGateTool.setPosition(3);
        approvalGateTool.setParameters(Map.of("approvalExpiresIn", 4, "approvalExpiresInUnit", "HOURS"));

        AiAgentElement skill1 = new AiAgentElement(1L, AiAgentElement.KIND_SKILL);

        skill1.setId(5L);
        skill1.setPosition(4);
        skill1.setReferenceId(10L);

        AiAgentElement skill2 = new AiAgentElement(1L, AiAgentElement.KIND_SKILL);

        skill2.setId(6L);
        skill2.setPosition(5);
        skill2.setReferenceId(20L);

        AiAgentElement subAgent = new AiAgentElement(1L, AiAgentElement.KIND_SUB_AGENT);

        subAgent.setId(7L);
        subAgent.setPosition(6);
        subAgent.setReferenceId(SUB_AGENT_REFERENCE_ID);

        AiAgentElement knowledgeBase = new AiAgentElement(1L, AiAgentElement.KIND_KNOWLEDGE_BASE);

        knowledgeBase.setId(8L);
        knowledgeBase.setPosition(7);
        knowledgeBase.setReferenceId(7L);
        knowledgeBase.setParameters(Map.of("topK", 4, "similarityThreshold", 0.5));

        AiAgentElement chatMemory = new AiAgentElement(1L, AiAgentElement.KIND_CHAT_MEMORY);

        chatMemory.setId(9L);
        chatMemory.setPosition(8);

        AiAgentElement approvalTool = new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_TOOL);

        approvalTool.setId(10L);
        approvalTool.setPosition(9);

        return List.of(
            model, ungatedTool, gatedTool, approvalGateTool, skill1, skill2, subAgent, knowledgeBase, chatMemory,
            approvalTool);
    }

    @Test
    void testDefaultSettingsEmitAskUserQuestionAutoMemoryAndSkillManagementButNotWebSearch() {
        List<Map<String, Object>> tools = tools(generateFullElementsClusterElements());

        assertThat(tools).extracting(tool -> tool.get("type"))
            .containsAll(DEFAULT_BUILT_IN_TOOL_TYPES)
            .doesNotContain("brave/v1/webSearch");
    }

    @Test
    void testWebSearchEnabledEmitsBraveWebSearchToolWiredToTheBraveConnection() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("builtInTools", Map.of("webSearch", true)));

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of());

        Map<String, Object> webSearchTool = toolByType(clusterElements, "brave/v1/webSearch");

        assertThat(webSearchTool.get("parameters")).isEqualTo(Map.of());
        assertClusterElementConnectionsBlock(webSearchTool, "brave");
    }

    @Test
    void testRequiredInputsOfEveryToolAreSuppliedByTheModel() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("builtInTools", Map.of("webSearch", true)));

        Map<String, List<Property>> toolProperties = Map.of(
            "slack/sendMessage",
            List.of(
                Property.toProperty(string("channel").required(true)),
                Property.toProperty(string("text").required(true))),
            "stripe/createRefund",
            List.of(
                Property.toProperty(integer("amount").required(true)),
                Property.toProperty(string("charge").required(true))),
            "brave/webSearch", List.of(Property.toProperty(string("q").required(true))));

        Map<String, Object> definition = JsonUtils.read(
            generate(
                agent, twoChannelFixtureChannels(), maximalFixtureElements(), FULL_ELEMENTS_SUB_AGENT_RESOLVER, null,
                CHANNEL_RESOLVER,
                (componentName, componentVersion, clusterElementName) -> new ResolvedTool(
                    toolProperties.get(componentName + "/" + clusterElementName), true)),
            new TypeReference<>() {});

        Map<String, Object> clusterElements = nestedClusterElements(tasks(definition).get(1));

        assertThat(toolByType(clusterElements, "slack/v1/sendMessage").get("parameters")).isEqualTo(
            Map.of("channel", "#general", "text",
                "=fromAi('text', 'STRING', {'description': 'Text', 'required': true})"));
        assertThat(toolByType(clusterElements, "brave/v1/webSearch").get("parameters")).isEqualTo(
            Map.of("q", "=fromAi('q', 'STRING', {'description': 'Q', 'required': true})"));

        Map<String, Object> gate = toolByType(clusterElements, "aiAgentUtils/v1/approvalToolGate");

        assertThat(toolByType(nestedClusterElements(gate), "stripe/v1/createRefund").get("parameters")).isEqualTo(
            Map.of("amount", 100, "charge",
                "=fromAi('charge', 'STRING', {'description': 'Charge', 'required': true})"));
    }

    @Test
    void testToolOfAComponentWithoutAConnectionDeclaresNoConnection() {
        AiAgent agent = createAgent();

        Map<String, Object> definition = JsonUtils.read(
            generate(
                agent, twoChannelFixtureChannels(), maximalFixtureElements(), FULL_ELEMENTS_SUB_AGENT_RESOLVER, null,
                CHANNEL_RESOLVER,
                (componentName, componentVersion, clusterElementName) -> new ResolvedTool(
                    List.of(), !componentName.equals("slack"))),
            new TypeReference<>() {});

        Map<String, Object> clusterElements = nestedClusterElements(tasks(definition).get(1));

        assertThat(toolByType(clusterElements, "slack/v1/sendMessage")).doesNotContainKey("connections");

        Map<String, Object> gate = toolByType(clusterElements, "aiAgentUtils/v1/approvalToolGate");

        assertClusterElementConnectionsBlock(
            toolByType(nestedClusterElements(gate), "stripe/v1/createRefund"), "stripe");
    }

    @Test
    void testWebSearchConnectionRefIsKeyedByTheBraveToolElementNode() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 55)));

        List<AiAgentWorkflowUtils.ConnectionRef> connectionRefs =
            buildConnectionRefs(agent, List.of(), List.of(), CHANNEL_RESOLVER);

        assertThat(connectionRefs).extracting(
            AiAgentWorkflowUtils.ConnectionRef::workflowNodeName,
            AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey,
            AiAgentWorkflowUtils.ConnectionRef::ownerKind)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple(
                    "aiAgent_1", "brave_webSearch",
                    AiAgentWorkflowUtils.ConnectionRefOwnerKind.AGENT_SETTINGS));
    }

    @Test
    void testExplicitBraveProviderGeneratesTheSameToolAsAnAbsentProvider() {
        AiAgent implicitAgent = createAgent();

        implicitAgent.setSettings(Map.of("builtInTools", Map.of("webSearch", true)));

        AiAgent explicitAgent = createAgent();

        explicitAgent.setSettings(
            Map.of("builtInTools", Map.of("webSearch", true, "webSearchProvider", "BRAVE")));

        assertThat(generateClusterElements(explicitAgent, List.of()))
            .isEqualTo(generateClusterElements(implicitAgent, List.of()));
    }

    @Test
    void testFirecrawlProviderEmitsFirecrawlSearchToolWiredToTheFirecrawlConnection() {
        AiAgent agent = createAgent();

        agent.setSettings(
            Map.of("builtInTools", Map.of("webSearch", true, "webSearchProvider", "FIRECRAWL")));

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of());

        Map<String, Object> webSearchTool = toolByType(clusterElements, "firecrawl/v1/search");

        assertThat(webSearchTool.get("name")).isEqualTo("firecrawl_search");
        assertThat(webSearchTool.get("parameters")).isEqualTo(Map.of());
        assertClusterElementConnectionsBlock(webSearchTool, "firecrawl");

        assertThat(tools(clusterElements)).extracting(tool -> tool.get("type"))
            .doesNotContain("brave/v1/webSearch");
    }

    @Test
    void testFirecrawlProviderConnectionRefIsKeyedByTheFirecrawlToolElementNode() {
        AiAgent agent = createAgent();

        agent.setSettings(
            Map.of(
                "builtInTools",
                Map.of("webSearch", true, "webSearchProvider", "FIRECRAWL", "webSearchConnectionId", 55)));

        List<AiAgentWorkflowUtils.ConnectionRef> connectionRefs =
            buildConnectionRefs(agent, List.of(), List.of(), CHANNEL_RESOLVER);

        assertThat(connectionRefs).extracting(
            AiAgentWorkflowUtils.ConnectionRef::workflowNodeName,
            AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey,
            AiAgentWorkflowUtils.ConnectionRef::ownerKind)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple(
                    "aiAgent_1", "firecrawl_search",
                    AiAgentWorkflowUtils.ConnectionRefOwnerKind.AGENT_SETTINGS));
    }

    @Test
    void testNativeProviderEmitsNoToolElementAndSetsTheModelWebSearchParameter() {
        AiAgentElement model = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(Map.of("provider", "anthropic", "model", "claude-sonnet-4-5"));

        AiAgent agent = createAgent();

        agent.setSettings(Map.of("builtInTools", Map.of("webSearch", true, "webSearchProvider", "NATIVE")));

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of(model));

        assertThat(tools(clusterElements)).extracting(tool -> tool.get("type"))
            .doesNotContain("brave/v1/webSearch", "firecrawl/v1/search");

        @SuppressWarnings("unchecked")
        Map<String, Object> modelElement = (Map<String, Object>) clusterElements.get("model");

        assertThat(parameters(modelElement))
            .isEqualTo(Map.of("webSearch", true, "model", "claude-sonnet-4-5"));
    }

    @Test
    void testNativeProviderAddsNoConnectionRef() {
        AiAgent agent = createAgent();

        agent.setSettings(
            Map.of(
                "builtInTools",
                Map.of("webSearch", true, "webSearchProvider", "NATIVE", "webSearchConnectionId", 55)));

        List<AiAgentWorkflowUtils.ConnectionRef> connectionRefs =
            buildConnectionRefs(agent, List.of(), List.of(), CHANNEL_RESOLVER);

        assertThat(connectionRefs).isEmpty();
    }

    @Test
    void testUnknownProviderFallsBackToBrave() {
        AiAgent agent = createAgent();

        agent.setSettings(
            Map.of("builtInTools", Map.of("webSearch", true, "webSearchProvider", "GOOGLE")));

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of());

        assertThat(toolByType(clusterElements, "brave/v1/webSearch").get("name")).isEqualTo("brave_webSearch");
    }

    @Test
    void testModelWebSearchParameterIsAbsentWhenWebSearchIsOff() {
        AiAgentElement model = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(Map.of("provider", "anthropic", "model", "claude-sonnet-4-5"));

        @SuppressWarnings("unchecked")
        Map<String, Object> modelElement =
            (Map<String, Object>) generateClusterElements(List.of(model)).get("model");

        assertThat(parameters(modelElement)).doesNotContainKey("webSearch");
    }

    @Test
    void testStreamResponseOffSwitchesTheAiAgentNodeToTheChatAction() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("streamResponse", false));

        Map<String, Object> parsed = generateAndParse(agent, twoChannelFixtureChannels());

        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        assertThat(aiAgentNode.get("type")).isEqualTo("aiAgent/v1/chat");

        assertThat(parameters(aiAgentNode)).doesNotContainKey("response");
    }

    @Test
    void testStreamResponseDefaultsToTheStreamChatActionWhenTheKeyIsAbsent() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("builtInTools", Map.of("webSearch", false)));

        Map<String, Object> parsed = generateAndParse(agent, twoChannelFixtureChannels());

        assertThat(tasks(parsed).get(1)
            .get("type")).isEqualTo("aiAgent/v1/streamChat");
    }

    @Test
    void testSkillRowsAloneEmitSkillsToolRegardlessOfSettings() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("builtInTools", Map.of("skills", false)));

        AiAgentElement skill = new AiAgentElement(1L, AiAgentElement.KIND_SKILL);

        skill.setId(1L);
        skill.setPosition(0);
        skill.setReferenceId(10L);

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of(skill));

        assertThat(tools(clusterElements)).extracting(tool -> tool.get("type"))
            .contains("aiAgentUtils/v1/skillsTool")
            .containsAll(DEFAULT_BUILT_IN_TOOL_TYPES);
    }

    @Test
    void testNoSkillRowsOmitsSkillsTool() {
        AiAgent agent = createAgent();

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of());

        assertThat(tools(clusterElements)).extracting(tool -> tool.get("type"))
            .doesNotContain("aiAgentUtils/v1/skillsTool");
    }

    @Test
    void testAllBuiltInsOffAndNoElementsYieldsEmptyClusterElements() {
        AiAgent agent = createAgent();

        agent.setSettings(
            Map.of(
                "builtInTools",
                Map.of(
                    "askUserQuestion", false, "autoMemory", false, "skillManagement", false, "webSearch", false)));

        String definition =
            generate(agent, twoChannelFixtureChannels(), List.of(), NO_SUB_AGENTS, null,
                CHANNEL_RESOLVER);
        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        assertThat(aiAgentNode.get("clusterElements")).isEqualTo(Map.of());
    }

    @Test
    void testBuiltInSettingsGenerationIsDeterministic() {
        AiAgent agent = createAgent();

        agent.setSettings(
            Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 7, "skills", false)));

        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        String first =
            generate(agent, channels, List.of(), NO_SUB_AGENTS, null, CHANNEL_RESOLVER);
        String second =
            generate(agent, channels, List.of(), NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        assertThat(second).isEqualTo(first);
    }

    private static List<AiAgentElement> approvalToolFixtureElements() {
        AiAgentElement approvalTool = new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_TOOL);

        approvalTool.setId(1L);
        approvalTool.setPosition(0);

        return List.of(approvalTool);
    }

    private static List<AiAgentElement> hitlFixtureElements() {
        AiAgentElement ungatedTool = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        ungatedTool.setId(1L);
        ungatedTool.setPosition(0);
        ungatedTool.setParameters(
            Map.of(
                "componentName", "jira", "componentVersion", 1, "actionName", "createIssue", "parameters",
                Map.of("project", "OPS")));

        AiAgentElement gatedTool = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        gatedTool.setId(2L);
        gatedTool.setPosition(1);
        gatedTool.setParameters(
            Map.of(
                "componentName", "stripe", "componentVersion", 1, "actionName", "createRefund", "parameters",
                Map.of("amount", 100), "requiresApproval", true));

        AiAgentElement approvalGateTool = new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_GATE);

        approvalGateTool.setId(3L);
        approvalGateTool.setPosition(2);
        approvalGateTool.setParameters(Map.of("approvalExpiresIn", 4, "approvalExpiresInUnit", "HOURS"));

        return List.of(ungatedTool, gatedTool, approvalGateTool);
    }

    private static Map<String, Object> generateHitlClusterElements() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = hitlFixtureElements();

        String definition =
            generate(agent, channels, elements, NO_SUB_AGENTS, null, CHANNEL_RESOLVER);
        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        @SuppressWarnings("unchecked")
        Map<String, Object> clusterElements = (Map<String, Object>) aiAgentNode.get("clusterElements");

        return clusterElements;
    }

    @Test
    void testThinkingSetsTheModelThinkingAndReasoningEffortParameters() {
        AiAgentElement model = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(Map.of("provider", "anthropic", "model", "claude-sonnet-4-5"));

        AiAgent agent = createAgent();

        agent.setSettings(Map.of("thinking", true, "reasoningEffort", "HIGH"));

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of(model));

        @SuppressWarnings("unchecked")
        Map<String, Object> modelElement = (Map<String, Object>) clusterElements.get("model");

        assertThat(parameters(modelElement))
            .isEqualTo(Map.of("thinking", true, "reasoningEffort", "high", "model", "claude-sonnet-4-5"));
    }

    @Test
    void testThinkingWithNoStoredEffortEmitsMedium() {
        AiAgentElement model = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(Map.of("provider", "anthropic", "model", "claude-sonnet-4-5"));

        AiAgent agent = createAgent();

        agent.setSettings(Map.of("thinking", true));

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of(model));

        @SuppressWarnings("unchecked")
        Map<String, Object> modelElement = (Map<String, Object>) clusterElements.get("model");

        assertThat(parameters(modelElement)).containsEntry("reasoningEffort", "medium");
    }

    @Test
    void testUnknownReasoningEffortFallsBackToMedium() {
        AiAgentElement model = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(Map.of("provider", "anthropic", "model", "claude-sonnet-4-5"));

        AiAgent agent = createAgent();

        agent.setSettings(Map.of("thinking", true, "reasoningEffort", "ludicrous"));

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of(model));

        @SuppressWarnings("unchecked")
        Map<String, Object> modelElement = (Map<String, Object>) clusterElements.get("model");

        assertThat(parameters(modelElement)).containsEntry("reasoningEffort", "medium");
    }

    @Test
    void testModelThinkingParametersAreAbsentWhenThinkingIsOff() {
        AiAgentElement model = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(Map.of("provider", "anthropic", "model", "claude-sonnet-4-5"));

        AiAgent agent = createAgent();

        agent.setSettings(Map.of("thinking", false, "reasoningEffort", "HIGH"));

        Map<String, Object> clusterElements = generateClusterElements(agent, List.of(model));

        @SuppressWarnings("unchecked")
        Map<String, Object> modelElement = (Map<String, Object>) clusterElements.get("model");

        assertThat(parameters(modelElement)).doesNotContainKeys("thinking", "reasoningEffort");
    }

    @Test
    void testMaxToolCallsIsWrittenOntoTheAiAgentNode() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("maxToolCalls", 30));

        assertThat(parameters(generateAiAgentNode(agent))).containsEntry("maxToolCalls", 30);
    }

    @Test
    void testMaxToolCallsIsClampedToTheValidRange() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("maxToolCalls", 5000));

        assertThat(parameters(generateAiAgentNode(agent))).containsEntry("maxToolCalls", 1000);

        agent.setSettings(Map.of("maxToolCalls", 0));

        assertThat(parameters(generateAiAgentNode(agent))).containsEntry("maxToolCalls", 1);
    }

    @Test
    void testMaxToolCallsIsAbsentWhenUnset() {
        assertThat(parameters(generateAiAgentNode(createAgent()))).doesNotContainKey("maxToolCalls");
    }

    @Test
    void testScheduleAsksInItsQuestionChannel() {
        AiAgentChannel scheduleChannel = scheduleChannel(4L, 1, slackQuestionChannel("C1"));

        scheduleChannel.setConnectionId(77L);

        Map<String, Object> askUserQuestionTool = askUserQuestionTool(createAgent(), List.of(scheduleChannel));

        List<Map<String, Object>> approvalChannels = approvalChannels(askUserQuestionTool);

        assertThat(approvalChannels).hasSize(1);

        Map<String, Object> approvalChannel = approvalChannels.getFirst();

        assertThat(approvalChannel.get("name")).isEqualTo("schedule_1_question");
        assertThat(approvalChannel.get("type")).isEqualTo("slack/v1/slack");
        assertThat(parameters(approvalChannel)).containsExactly(
            entry("channel", "C1"), entry("questionTriggerName", "schedule_1"));

        assertClusterElementConnectionsBlock(approvalChannel, "slack");
    }

    @Test
    void testTwoSchedulesKeepTheirOwnQuestionChannels() {
        AiAgentChannel firstScheduleChannel = scheduleChannel(4L, 1, slackQuestionChannel("C1"));

        firstScheduleChannel.setConnectionId(77L);

        AiAgentChannel secondScheduleChannel = scheduleChannel(
            5L, 2,
            Map.of(
                "componentName", "email", "componentVersion", 2, "clusterElementName", "email", "parameters",
                Map.of("to", "ops@example.com")));

        List<Map<String, Object>> approvalChannels = approvalChannels(
            askUserQuestionTool(createAgent(), List.of(firstScheduleChannel, secondScheduleChannel)));

        assertThat(approvalChannels)
            .extracting(approvalChannel -> approvalChannel.get("name"), approvalChannel -> approvalChannel.get("type"))
            .containsExactly(
                tuple("schedule_1_question", "slack/v1/slack"), tuple("schedule_2_question", "email/v2/email"));
        assertThat(parameters(approvalChannels.get(0))).containsEntry("questionTriggerName", "schedule_1");
        assertThat(parameters(approvalChannels.get(1))).containsExactly(
            entry("to", "ops@example.com"), entry("questionTriggerName", "schedule_2"));
        assertThat(approvalChannels.get(0)).containsKey("connections");
        assertThat(approvalChannels.get(1)).doesNotContainKey("connections");
    }

    @Test
    void testStoredQuestionTriggerNameLosesToTheGeneratedOne() {
        AiAgentChannel scheduleChannel = scheduleChannel(
            4L, 1,
            Map.of(
                "componentName", "slack", "componentVersion", 1, "clusterElementName", "slack", "parameters",
                Map.of("channel", "C1", "questionTriggerName", "chat_1")));

        List<Map<String, Object>> approvalChannels = approvalChannels(
            askUserQuestionTool(createAgent(), List.of(scheduleChannel)));

        assertThat(parameters(approvalChannels.getFirst())).containsOnly(
            entry("channel", "C1"), entry("questionTriggerName", "schedule_1"));
    }

    @Test
    void testAgentWithoutTheSettingIsGeneratedAsBefore() {
        Map<String, Object> askUserQuestionTool = toolByType(
            generateClusterElements(List.of()), "aiAgentUtils/v1/askUserQuestionTool");

        assertThat(approvalChannels(askUserQuestionTool)).extracting(questionChannel -> questionChannel.get("name"))
            .containsExactly("telegram_1_question");
        assertThat(parameters(askUserQuestionTool)).isEmpty();
    }

    @Test
    void testQuestionChannelIsLeftOutWhenTheToolIsOff() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("builtInTools", Map.of("askUserQuestion", false)));

        AiAgentChannel scheduleChannel = scheduleChannel(4L, 1, slackQuestionChannel("C1"));

        scheduleChannel.setConnectionId(77L);

        List<AiAgentChannel> channels = List.of(scheduleChannel);

        String definition = generate(agent, channels, List.of(), NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        assertThat(definition).doesNotContain("schedule_1_question")
            .doesNotContain("askUserQuestionTool");
        assertThat(buildConnectionRefs(agent, channels, List.of(), CHANNEL_RESOLVER))
            .extracting(AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey)
            .doesNotContain("schedule_1_question");
    }

    @Test
    void testQuestionChannelConnectionIsListed() {
        AiAgentChannel scheduleChannel = scheduleChannel(4L, 1, slackQuestionChannel("C1"));

        scheduleChannel.setConnectionId(77L);

        assertThat(buildConnectionRefs(createAgent(), List.of(scheduleChannel), List.of(), CHANNEL_RESOLVER))
            .containsExactly(
                new AiAgentWorkflowUtils.ConnectionRef(
                    4L, AiAgentWorkflowUtils.ConnectionRefOwnerKind.CHANNEL, "aiAgent_1", "schedule_1_question",
                    false));
    }

    @Test
    void testQuestionChannelIsNotUsedForApprovals() {
        AiAgentChannel plainScheduleChannel = scheduleChannel(4L, 1, null);
        AiAgentChannel scheduleChannel = scheduleChannel(4L, 1, slackQuestionChannel("C1"));

        scheduleChannel.setConnectionId(77L);

        Map<String, Object> plainApprovalTool = toolByType(
            generateClusterElements(createAgent(), List.of(plainScheduleChannel), approvalToolFixtureElements()),
            "approval/v1/requestApproval");
        Map<String, Object> approvalTool = toolByType(
            generateClusterElements(createAgent(), List.of(scheduleChannel), approvalToolFixtureElements()),
            "approval/v1/requestApproval");

        assertThat(approvalTool).isEqualTo(plainApprovalTool);
        assertThat(JsonUtils.write(approvalTool)).doesNotContain("question");
    }

    @Test
    void testQuestionChannelIsNotAScheduleTriggerParameter() {
        AiAgentChannel scheduleChannel = scheduleChannel(4L, 1, slackQuestionChannel("C1"));

        scheduleChannel.setConnectionId(77L);

        Map<String, Object> parsed = generateAndParse(createAgent(), List.of(scheduleChannel));

        Map<String, Object> scheduleTrigger = triggers(parsed).getFirst();

        assertThat(scheduleTrigger.get("name")).isEqualTo("schedule_1");
        assertThat(parameters(scheduleTrigger)).doesNotContainKey("questionChannel");
        assertThat(scheduleTrigger).doesNotContainKey("connections");
    }

    @Test
    void testSlackAgentAsksInItsConversation() {
        ChannelResolver channelResolver = createComponentChannelResolver(new SlackComponentHandler());
        List<AiAgentChannel> channels = List.of(createChannel("slack", 20L, 0, Map.of()));

        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), channels, List.of(), channelResolver);

        List<Map<String, Object>> questionChannels = approvalChannels(
            toolByType(clusterElements, "aiAgentUtils/v1/askUserQuestionTool"));

        assertThat(questionChannels).hasSize(1);

        Map<String, Object> questionChannel = questionChannels.getFirst();

        assertThat(questionChannel.get("name")).isEqualTo("slack_1_question");
        assertThat(questionChannel.get("type")).isEqualTo("slack/v1/slack");
        assertThat(parameters(questionChannel)).containsOnly(
            entry("channel", "${slack_1.conversationId}"), entry("questionTriggerName", "slack_1"),
            entry("questionConversationId", "${slack_1.conversationId}"),
            entry("questionThreadId", "${slack_1.threadId}"), entry("questionPersonId", "${slack_1.userId}"));

        assertClusterElementConnectionsBlock(questionChannel, "slack");

        assertThat(buildConnectionRefs(createAgent(), channels, List.of(), channelResolver))
            .contains(
                new AiAgentWorkflowUtils.ConnectionRef(
                    20L, AiAgentWorkflowUtils.ConnectionRefOwnerKind.CHANNEL, "aiAgent_1", "slack_1_question",
                    false));
    }

    @Test
    void testSlackAgentApprovalChannelCarriesOnlyTheConversation() {
        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), List.of(createChannel("slack", 20L, 0, Map.of())), approvalToolFixtureElements(),
            createComponentChannelResolver(new SlackComponentHandler()));

        List<Map<String, Object>> approvalChannels = approvalChannels(
            toolByType(clusterElements, "approval/v1/requestApproval"));

        assertThat(approvalChannels)
            .extracting(
                approvalChannel -> approvalChannel.get("name"), approvalChannel -> approvalChannel.get("parameters"))
            .containsExactly(
                tuple("slack_1_approvalTool", Map.of("channel", "${slack_1.conversationId}")),
                tuple("approvalTask_1_approvalTool", Map.of("fallback", true)));
    }

    @Test
    void testTelegramAgentAsksInItsChat() {
        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), List.of(createChannel("telegram", 20L, 0, Map.of())), List.of(),
            createComponentChannelResolver(new TelegramComponentHandler()));

        List<Map<String, Object>> questionChannels = approvalChannels(
            toolByType(clusterElements, "aiAgentUtils/v1/askUserQuestionTool"));

        assertThat(questionChannels).hasSize(1);

        Map<String, Object> questionChannel = questionChannels.getFirst();

        assertThat(questionChannel.get("name")).isEqualTo("telegram_1_question");
        assertThat(questionChannel.get("type")).isEqualTo("telegram/v1/telegram");
        assertThat(parameters(questionChannel)).containsOnly(
            entry("answeredThroughTrigger", true), entry("chat_id", "${telegram_1.message.chat.id}"),
            entry("questionConversationId", "${telegram_1.message.chat.id}"),
            entry("questionPersonId", "${telegram_1.message.from.id}"), entry("questionTriggerName", "telegram_1"));

        assertClusterElementConnectionsBlock(questionChannel, "telegram");
    }

    @Test
    void testDiscordAgentAsksInItsConversation() {
        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), List.of(createChannel("discord", 20L, 0, Map.of())), List.of(),
            createComponentChannelResolver(new DiscordComponentHandler()));

        List<Map<String, Object>> questionChannels = approvalChannels(
            toolByType(clusterElements, "aiAgentUtils/v1/askUserQuestionTool"));

        assertThat(questionChannels).hasSize(1);

        Map<String, Object> questionChannel = questionChannels.getFirst();

        assertThat(questionChannel.get("name")).isEqualTo("discord_1_question");
        assertThat(questionChannel.get("type")).isEqualTo("discord/v1/discord");
        assertThat(parameters(questionChannel)).containsOnly(
            entry("answeredThroughTrigger", true), entry("channelId", "${discord_1.conversationId}"),
            entry("questionConversationId", "${discord_1.conversationId}"),
            entry("questionPersonId", "${discord_1.personId}"), entry("questionTriggerName", "discord_1"));

        assertClusterElementConnectionsBlock(questionChannel, "discord");
    }

    @Test
    void testWhatsAppAgentAsksInItsChat() {
        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), List.of(createChannel("whatsapp", 20L, 0, Map.of())), List.of(),
            createComponentChannelResolver(new WhatsAppComponentHandler()));

        List<Map<String, Object>> questionChannels = approvalChannels(
            toolByType(clusterElements, "aiAgentUtils/v1/askUserQuestionTool"));

        assertThat(questionChannels).hasSize(1);

        Map<String, Object> questionChannel = questionChannels.getFirst();

        assertThat(questionChannel.get("name")).isEqualTo("whatsapp_1_question");
        assertThat(questionChannel.get("type")).isEqualTo("whatsApp/v1/whatsApp");
        assertThat(parameters(questionChannel)).containsOnly(
            entry("questionConversationId", "${whatsapp_1.conversationId}"),
            entry("questionPersonId", "${whatsapp_1.conversationId}"), entry("questionTriggerName", "whatsapp_1"),
            entry("to", "${whatsapp_1.conversationId}"));

        assertClusterElementConnectionsBlock(questionChannel, "whatsApp");
    }

    @Test
    void testTelegramAgentApprovalChannelSaysThatThePressArrivesThroughTheTrigger() {
        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), List.of(createChannel("telegram", 20L, 0, Map.of())), approvalToolFixtureElements(),
            createComponentChannelResolver(new TelegramComponentHandler()));

        List<Map<String, Object>> approvalChannels = approvalChannels(
            toolByType(clusterElements, "approval/v1/requestApproval"));

        assertThat(parameters(approvalChannels.getFirst())).containsOnly(
            entry("answeredThroughTrigger", true), entry("chat_id", "${telegram_1.message.chat.id}"));
    }

    @Test
    void testAScheduleThatAsksInTelegramExpectsNoPressThroughATrigger() {
        AiAgentChannel scheduleChannel = scheduleChannel(
            4L, 0,
            Map.of("componentName", "telegram", "clusterElementName", "telegram", "parameters",
                Map.of("chat_id", "7")));

        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), List.of(scheduleChannel), List.of(),
            createComponentChannelResolver(new TelegramComponentHandler()));

        List<Map<String, Object>> questionChannels = approvalChannels(
            toolByType(clusterElements, "aiAgentUtils/v1/askUserQuestionTool"));

        assertThat(parameters(questionChannels.getFirst())).containsOnly(
            entry("chat_id", "7"), entry("questionTriggerName", "schedule_1"));
    }

    @Test
    void testSlackAgentWithAScheduleAsksInEachOfThem() {
        AiAgentChannel slackChannel = createChannel("slack", 20L, 0, Map.of());
        AiAgentChannel secondSlackChannel = createChannel("slack", 21L, 1, Map.of());
        AiAgentChannel scheduleChannel = scheduleChannel(4L, 2, slackQuestionChannel("C1"));

        scheduleChannel.setConnectionId(77L);

        List<AiAgentChannel> channels = List.of(slackChannel, secondSlackChannel, scheduleChannel);
        ChannelResolver channelResolver = createComponentChannelResolver(new SlackComponentHandler());

        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), channels, List.of(), channelResolver);

        List<Map<String, Object>> questionChannels = approvalChannels(
            toolByType(clusterElements, "aiAgentUtils/v1/askUserQuestionTool"));

        assertThat(questionChannels)
            .extracting(
                questionChannel -> questionChannel.get("name"),
                questionChannel -> parameters(questionChannel).get("questionTriggerName"),
                questionChannel -> parameters(questionChannel).get("channel"),
                questionChannel -> parameters(questionChannel).get("questionPersonId"))
            .containsExactly(
                tuple("slack_1_question", "slack_1", "${slack_1.conversationId}", "${slack_1.userId}"),
                tuple("slack_2_question", "slack_2", "${slack_2.conversationId}", "${slack_2.userId}"),
                tuple("schedule_1_question", "schedule_1", "C1", null));

        assertThat(buildConnectionRefs(createAgent(), channels, List.of(), channelResolver))
            .filteredOn(connectionRef -> {
                String workflowConnectionKey = connectionRef.workflowConnectionKey();

                return workflowConnectionKey.endsWith("_question");
            })
            .containsExactly(
                new AiAgentWorkflowUtils.ConnectionRef(
                    20L, AiAgentWorkflowUtils.ConnectionRefOwnerKind.CHANNEL, "aiAgent_1", "slack_1_question", false),
                new AiAgentWorkflowUtils.ConnectionRef(
                    21L, AiAgentWorkflowUtils.ConnectionRefOwnerKind.CHANNEL, "aiAgent_1", "slack_2_question", false),
                new AiAgentWorkflowUtils.ConnectionRef(
                    4L, AiAgentWorkflowUtils.ConnectionRefOwnerKind.CHANNEL, "aiAgent_1", "schedule_1_question",
                    false));
    }

    @Test
    void testMicrosoftTeamsAgentAsksInItsConversation() {
        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), List.of(createChannel("microsoftTeamsBot", 20L, 0, Map.of())), List.of(),
            createComponentChannelResolver(new MicrosoftTeamsBotComponentHandler()));

        List<Map<String, Object>> questionChannels = approvalChannels(
            toolByType(clusterElements, "aiAgentUtils/v1/askUserQuestionTool"));

        assertThat(questionChannels).hasSize(1);

        Map<String, Object> questionChannel = questionChannels.getFirst();

        assertThat(questionChannel.get("type")).isEqualTo("microsoftTeamsBot/v1/microsoftTeamsBot");
        assertThat(parameters(questionChannel)).containsOnly(
            entry("conversationId", "${microsoftTeamsBot_1.conversationId}"),
            entry("questionConversationId", "${microsoftTeamsBot_1.conversationId}"),
            entry("questionPersonId", "${microsoftTeamsBot_1.fromId}"),
            entry("questionTriggerName", "microsoftTeamsBot_1"),
            entry("serviceUrl", "${microsoftTeamsBot_1.serviceUrl}"));

        assertClusterElementConnectionsBlock(questionChannel, "microsoftTeamsBot");
    }

    @Test
    void testAskingInTheConversationNeedsAPersonPathAndItsProperty() {
        ResolvedAgentChannel personlessChannel = createPersonChannel(null, Set.of("channel", "questionPersonId"));
        ResolvedAgentChannel undeclaredChannel = createPersonChannel("userId", Set.of("channel"));
        ResolvedAgentChannel threadlessChannel = createPersonChannel("userId", Set.of("channel", "questionPersonId"));

        assertNoQuestionChannel("acme", channelType -> personlessChannel);
        assertNoQuestionChannel("acme", channelType -> undeclaredChannel);

        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), List.of(createChannel("acme", 9L, 0, Map.of())), List.of(),
            channelType -> threadlessChannel);

        List<Map<String, Object>> questionChannels = approvalChannels(
            toolByType(clusterElements, "aiAgentUtils/v1/askUserQuestionTool"));

        assertThat(parameters(questionChannels.getFirst())).containsOnly(
            entry("channel", "${acme_1.conversationId}"), entry("questionTriggerName", "acme_1"),
            entry("questionConversationId", "${acme_1.conversationId}"),
            entry("questionPersonId", "${acme_1.userId}"));
    }

    @Test
    void testSlackAgentGetsNoQuestionChannelWhenTheToolIsOff() {
        AiAgent agent = createAgent();

        agent.setSettings(Map.of("builtInTools", Map.of("askUserQuestion", false)));

        ChannelResolver channelResolver = createComponentChannelResolver(new SlackComponentHandler());
        List<AiAgentChannel> channels = List.of(createChannel("slack", 20L, 0, Map.of()));

        assertThat(generate(agent, channels, List.of(), NO_SUB_AGENTS, null, channelResolver))
            .contains("slack_1")
            .doesNotContain("slack_1_question", "questionPersonId", "askUserQuestionTool");
        assertThat(buildConnectionRefs(agent, channels, List.of(), channelResolver))
            .extracting(AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey)
            .isNotEmpty()
            .doesNotContain("slack_1_question");
    }

    private static void assertNoQuestionChannel(String channelType, ChannelResolver channelResolver) {
        List<AiAgentChannel> channels = List.of(createChannel(channelType, 9L, 0, Map.of()));

        Map<String, Object> clusterElements = generateClusterElements(
            createAgent(), channels, List.of(), channelResolver);

        assertThat(toolByType(clusterElements, "aiAgentUtils/v1/askUserQuestionTool"))
            .doesNotContainKey("clusterElements");
        assertThat(buildConnectionRefs(createAgent(), channels, List.of(), channelResolver))
            .extracting(AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey)
            .doesNotContain(channelType + "_1_question");
    }

    private static ChannelResolver createComponentChannelResolver(ComponentHandler componentHandler) {
        ComponentDefinition componentDefinition = new ComponentDefinition(componentHandler.getDefinition());
        ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);

        when(componentDefinitionService.fetchAgentChannelDefinition(anyString())).thenAnswer(
            invocation -> componentDefinition.getAgentChannels()
                .stream()
                .filter(agentChannelDefinition -> invocation.getArgument(0)
                    .equals(agentChannelDefinition.getName()))
                .findFirst());
        when(componentDefinitionService.getComponentDefinition(anyString(), any())).thenReturn(componentDefinition);

        AgentChannelResolver agentChannelResolver = new AgentChannelResolver(componentDefinitionService);

        return channelType -> AiAgentChannelType.SCHEDULE.equals(channelType)
            ? CHANNEL_RESOLVER.resolve(channelType)
            : agentChannelResolver.resolve(channelType)
                .orElseThrow();
    }

    private static ResolvedAgentChannel createPersonChannel(
        @Nullable String personIdPath, Set<String> approvalPropertyNames) {

        return new ResolvedAgentChannel(
            "acme", "Acme", null, null, "acme/v1/newMessage", "acme/v1/sendMessage", true, Map.of(), Map.of(),
            Set.of(), Set.of(),
            new Binding(
                "conversationId", "text", null, "text", "channel", null, Map.of(), Map.of(), null, "threadId", null,
                personIdPath),
            new ApprovalDelivery("acme", "acme", true, approvalPropertyNames), null);
    }

    @Test
    void testRespondentsAreWrittenToTheGateAndTheApprovalTool() {
        List<Map<String, Object>> tools = tools(
            generateClusterElements(
                createAgentWithRespondents(), List.of(createChannel(AiAgentChannelType.CHAT, 1L, 0, Map.of())),
                gatedAndApprovalToolElements()));

        Object gateRespondents = parameters(findTool(tools, "aiAgentUtils/v1/approvalToolGate")).get("respondents");

        assertThat(gateRespondents).isEqualTo(
            List.of(
                Map.of("place", "BYTECHEF", "id", "ana@example.com", "name", "=literal:Ana ${secret}"),
                Map.of("place", "SLACK", "id", "U1")));
        assertThat(parameters(findTool(tools, "approval/v1/requestApproval"))).isEqualTo(
            Map.of("respondents", gateRespondents));
        assertThat(parameters(findTool(tools, "aiAgentUtils/v1/askUserQuestionTool")))
            .doesNotContainKey("respondents");
    }

    @Test
    void testApprovalTaskChannelAlwaysRunsWithRespondents() {
        List<Map<String, Object>> tools = tools(
            generateClusterElements(
                createAgentWithRespondents(), List.of(createChannel(AiAgentChannelType.CHAT, 1L, 0, Map.of())),
                gatedAndApprovalToolElements()));

        for (String type : List.of("aiAgentUtils/v1/approvalToolGate", "approval/v1/requestApproval")) {
            assertThat(approvalChannels(findTool(tools, type)))
                .extracting(
                    approvalChannel -> approvalChannel.get("type"),
                    approvalChannel -> approvalChannel.get("parameters"))
                .containsExactly(tuple("chat/v1/chat", Map.of()), tuple("approvalTask/v1/approvalTask", Map.of()));
        }
    }

    @Test
    void testTheGateReadsTheSavedRespondents() {
        Evaluator evaluator = SpelEvaluator.builder()
            .build();

        List<Map<String, Object>> tools = tools(
            generateClusterElements(
                createAgentWithRespondents(), twoChannelFixtureChannels(), gatedAndApprovalToolElements()));

        for (String type : List.of("aiAgentUtils/v1/approvalToolGate", "approval/v1/requestApproval")) {
            Map<String, Object> evaluatedParameters = evaluator.evaluate(
                parameters(findTool(tools, type)), Map.of("secret", "leaked"));

            assertThat(Respondents.fromContinueParameters(evaluatedParameters)).contains(RESPONDENTS);
        }
    }

    @Test
    void testAnUnreadableListLetsNobodyAnswer() {
        AiAgent agent = createAgentWithRespondents();

        agent.setSettings(Map.of("respondents", "anyone"));

        List<Map<String, Object>> tools = tools(
            generateClusterElements(agent, twoChannelFixtureChannels(), gatedAndApprovalToolElements()));

        for (String type : List.of("aiAgentUtils/v1/approvalToolGate", "approval/v1/requestApproval")) {
            assertThat(parameters(findTool(tools, type)).get("respondents")).isEqualTo(List.of());
        }
    }

    @Test
    void testAnMcpServerThatAsksFirstGetsTheRespondentsWithoutAnApprovalGateElement() {
        List<Map<String, Object>> tools = tools(
            generateClusterElements(
                createAgentWithRespondents(), twoChannelFixtureChannels(),
                List.of(createMcpElement(1L, createPermissions("allow", "ask"), false))));

        assertThat(parameters(findTool(tools, "aiAgentUtils/v1/approvalToolGate")))
            .containsOnlyKeys("name", "respondents");
    }

    @Test
    void testTheQuestionToolOfAScheduledAgentGetsNoRespondents() {
        AiAgentChannel scheduleChannel = scheduleChannel(4L, 1, slackQuestionChannel("C1"));

        scheduleChannel.setConnectionId(77L);

        Map<String, Object> askUserQuestionTool = askUserQuestionTool(
            createAgentWithRespondents(), List.of(scheduleChannel));

        assertThat(approvalChannels(askUserQuestionTool)).hasSize(1);
        assertThat(JsonUtils.write(askUserQuestionTool)).doesNotContain("respondents", "ana@example.com");
    }

    @Test
    void testASlackAgentWithRespondentsAsksItsQuestionsWithoutThem() {
        Map<String, Object> clusterElements = generateClusterElements(
            createAgentWithRespondents(), List.of(createChannel("slack", 20L, 0, Map.of())),
            gatedAndApprovalToolElements(), createComponentChannelResolver(new SlackComponentHandler()));

        Map<String, Object> askUserQuestionTool = toolByType(
            clusterElements, "aiAgentUtils/v1/askUserQuestionTool");

        assertThat(approvalChannels(askUserQuestionTool))
            .extracting(approvalChannel -> approvalChannel.get("name"))
            .containsExactly("slack_1_question");
        assertThat(JsonUtils.write(askUserQuestionTool)).doesNotContain("respondents", "ana@example.com");

        for (String type : List.of("aiAgentUtils/v1/approvalToolGate", "approval/v1/requestApproval")) {
            Map<String, Object> approvalTool = toolByType(clusterElements, type);

            assertThat(parameters(approvalTool)).containsKey("respondents");
            assertThat(JsonUtils.write(approvalTool)).doesNotContain("questionPersonId", "questionConversationId");
        }
    }

    @Test
    void testConnectionRefsMatchTheChannelNodesWithRespondents() {
        AiAgent agent = createAgentWithRespondents();

        String definition = generate(
            agent, twoChannelFixtureChannels(), gatedAndApprovalToolElements(), NO_SUB_AGENTS, null,
            CHANNEL_RESOLVER);

        List<String> connectionKeys = buildConnectionRefs(
            agent, twoChannelFixtureChannels(), gatedAndApprovalToolElements(), CHANNEL_RESOLVER)
                .stream()
                .filter(connectionRef -> "aiAgent_1".equals(connectionRef.workflowNodeName()))
                .map(AiAgentWorkflowUtils.ConnectionRef::workflowConnectionKey)
                .toList();

        assertThat(connectionKeys)
            .contains("stripe_1", "telegram_1_approvalGate", "telegram_1_approvalTool")
            .allSatisfy(connectionKey -> assertThat(definition).contains("\"" + connectionKey + "\""));
    }

    @Test
    void testTheInputOfTheAgentTaskHasNoRespondents() {
        Map<String, Object> parsed = JsonUtils.read(
            generate(
                createAgentWithRespondents(), twoChannelFixtureChannels(), gatedAndApprovalToolElements(),
                NO_SUB_AGENTS, null, CHANNEL_RESOLVER),
            new TypeReference<>() {});

        WorkflowTask workflowTask = new WorkflowTask(tasks(parsed).get(1));

        Map<String, ?> input = workflowTask.evaluateParameters(Map.of(), SpelEvaluator.builder()
            .build(), true);

        assertThat(input).isNotEmpty();
        assertThat(JsonUtils.write(input)).doesNotContain("respondents", "ana@example.com");
    }

    private static AiAgent createAgentWithRespondents() {
        AiAgent agent = createAgent();

        Map<String, Object> parameters = Respondents.toContinueParameters(RESPONDENTS, List.of());

        agent.setSettings(Map.of("respondents", parameters.get("respondents")));

        return agent;
    }

    private static List<AiAgentElement> gatedAndApprovalToolElements() {
        AiAgentElement approvalToolElement = new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_TOOL);

        approvalToolElement.setId(4L);
        approvalToolElement.setPosition(4);

        return List.of(createRefundElement(2L), createApprovalGateElement(3L), approvalToolElement);
    }

    private static Map<String, Object> slackQuestionChannel(String channel) {
        return Map.of(
            "componentName", "slack", "componentVersion", 1, "clusterElementName", "slack", "parameters",
            Map.of("channel", channel));
    }

    private static AiAgentChannel scheduleChannel(
        long id, int position, @Nullable Map<String, Object> questionChannel) {

        Map<String, Object> parameters = new HashMap<>(
            Map.of("prompt", STORED_SCHEDULE_PROMPT, "expression", "0 9 * * *", "timezone", "UTC"));

        if (questionChannel != null) {
            parameters.put("questionChannel", questionChannel);
        }

        AiAgentChannel scheduleChannel = new AiAgentChannel(1L, AiAgentChannelType.SCHEDULE);

        scheduleChannel.setId(id);
        scheduleChannel.setPosition(position);
        scheduleChannel.setParameters(parameters);

        return scheduleChannel;
    }

    private static Map<String, Object> askUserQuestionTool(AiAgent agent, List<AiAgentChannel> channels) {
        return toolByType(
            generateClusterElements(agent, channels, List.of()), "aiAgentUtils/v1/askUserQuestionTool");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> approvalChannels(Map<String, Object> tool) {
        return (List<Map<String, Object>>) nestedClusterElements(tool).get("approvalChannels");
    }

    private static Map<String, Object> generateClusterElements(
        AiAgent agent, List<AiAgentChannel> channels, List<AiAgentElement> elements) {

        return generateClusterElements(agent, channels, elements, CHANNEL_RESOLVER);
    }

    private static Map<String, Object> generateClusterElements(
        AiAgent agent, List<AiAgentChannel> channels, List<AiAgentElement> elements,
        ChannelResolver channelResolver) {

        String definition = generate(agent, channels, elements, NO_SUB_AGENTS, null, channelResolver);
        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        @SuppressWarnings("unchecked")
        Map<String, Object> clusterElements = (Map<String, Object>) aiAgentNode.get("clusterElements");

        return clusterElements;
    }

    private static Map<String, Object> generateAiAgentNode(AiAgent agent) {
        String definition = generate(
            agent, twoChannelFixtureChannels(), List.of(), NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        return tasks(parsed).get(1);
    }

    private static Map<String, Object> generateClusterElements(List<AiAgentElement> elements) {
        return generateClusterElements(createAgent(), elements);
    }

    private static Map<String, Object> generateClusterElements(AiAgent agent, List<AiAgentElement> elements) {
        return generateClusterElements(agent, elements, NO_SUB_AGENTS);
    }

    private static Map<String, Object> generateClusterElements(
        AiAgent agent, List<AiAgentElement> elements, SubAgentResolver subAgentResolver) {

        List<AiAgentChannel> channels = twoChannelFixtureChannels();

        String definition =
            generate(agent, channels, elements, subAgentResolver, null, CHANNEL_RESOLVER);
        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        @SuppressWarnings("unchecked")
        Map<String, Object> clusterElements = (Map<String, Object>) aiAgentNode.get("clusterElements");

        return clusterElements;
    }

    private static Map<String, Object> generateFullElementsClusterElements() {
        AiAgent agent = createAgent();
        List<AiAgentChannel> channels = twoChannelFixtureChannels();
        List<AiAgentElement> elements = fullElementsFixtureElements();

        String definition =
            generate(agent, channels, elements, FULL_ELEMENTS_SUB_AGENT_RESOLVER, null,
                CHANNEL_RESOLVER);
        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).get(1);

        @SuppressWarnings("unchecked")
        Map<String, Object> clusterElements = (Map<String, Object>) aiAgentNode.get("clusterElements");

        return clusterElements;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> tools(Map<String, Object> clusterElements) {
        return (List<Map<String, Object>>) clusterElements.get("tools");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> nestedClusterElements(Map<String, Object> node) {
        return (Map<String, Object>) node.get("clusterElements");
    }

    private static Map<String, Object> toolByType(Map<String, Object> clusterElements, String type) {
        return tools(clusterElements).stream()
            .filter(tool -> type.equals(tool.get("type")))
            .findFirst()
            .orElseThrow(() -> new AssertionError("No tool with type " + type));
    }

    private static List<AiAgentElement> fullElementsFixtureElements() {
        AiAgentElement model = new AiAgentElement(1L, "MODEL");

        model.setId(1L);
        model.setPosition(0);
        model.setParameters(Map.of("provider", "openAi", "model", "gpt-5-nano"));

        AiAgentElement tool = new AiAgentElement(1L, "TOOL");

        tool.setId(2L);
        tool.setPosition(1);
        tool.setParameters(
            Map.of(
                "componentName", "slack", "componentVersion", 1, "actionName", "sendMessage", "parameters",
                Map.of("channel", "#general")));

        AiAgentElement skill1 = new AiAgentElement(1L, "SKILL");

        skill1.setId(3L);
        skill1.setPosition(2);
        skill1.setReferenceId(10L);

        AiAgentElement skill2 = new AiAgentElement(1L, "SKILL");

        skill2.setId(4L);
        skill2.setPosition(3);
        skill2.setReferenceId(20L);

        AiAgentElement subAgent = new AiAgentElement(1L, AiAgentElement.KIND_SUB_AGENT);

        subAgent.setId(5L);
        subAgent.setPosition(4);
        subAgent.setReferenceId(SUB_AGENT_REFERENCE_ID);

        AiAgentElement knowledgeBase = new AiAgentElement(1L, "KNOWLEDGE_BASE");

        knowledgeBase.setId(6L);
        knowledgeBase.setPosition(5);
        knowledgeBase.setReferenceId(7L);
        knowledgeBase.setParameters(Map.of("topK", 4, "similarityThreshold", 0.5));

        AiAgentElement chatMemory = new AiAgentElement(1L, "CHAT_MEMORY");

        chatMemory.setId(7L);
        chatMemory.setPosition(6);

        return List.of(model, tool, skill1, skill2, subAgent, knowledgeBase, chatMemory);
    }

    private static Object scheduleConversationId(Map<String, Object> parsed) {
        Map<String, Object> branchInParameters = parameters(tasks(parsed).get(0));
        Map<String, Object> scheduleCase = caseInCasesByKey(branchInParameters, "schedule_1");

        Map<String, Object> envelopeTask = replyTasks(scheduleCase).get(0);

        @SuppressWarnings("unchecked")
        Map<String, Object> envelope = (Map<String, Object>) parameters(envelopeTask).get("value");

        return envelope.get("conversationId");
    }

    private static void assertConnectionsBlock(Map<String, Object> node, String componentName) {
        assertConnectionsBlock(node, componentName, componentName);
    }

    private static void assertClusterElementConnectionsBlock(Map<String, Object> node, String componentName) {
        assertConnectionsBlock(node, String.valueOf(node.get("name")), componentName);
    }

    private static void assertConnectionsBlock(
        Map<String, Object> node, String connectionKey, String componentName) {

        @SuppressWarnings("unchecked")
        Map<String, Object> connections = (Map<String, Object>) node.get("connections");

        assertThat(connections).containsKey(connectionKey);

        @SuppressWarnings("unchecked")
        Map<String, Object> connection = (Map<String, Object>) connections.get(connectionKey);

        assertThat(connection.get("componentName")).isEqualTo(componentName);
        assertThat(connection.get("componentVersion")).isEqualTo(1);
    }

    private static Map<String, Object> generateAndParse(AiAgent agent, List<AiAgentChannel> channels) {
        String definition =
            generate(agent, channels, List.of(), NO_SUB_AGENTS, null, CHANNEL_RESOLVER);

        return JsonUtils.read(definition, new TypeReference<>() {});
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> triggers(Map<String, Object> parsed) {
        return (List<Map<String, Object>>) parsed.get("triggers");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> tasks(Map<String, Object> parsed) {
        return (List<Map<String, Object>>) parsed.get("tasks");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parameters(Map<String, Object> node) {
        return (Map<String, Object>) node.get("parameters");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> cases(Map<String, Object> dispatcherParameters) {
        return (List<Map<String, Object>>) dispatcherParameters.get("cases");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> replyTasks(Map<String, Object> oneCase) {
        return (List<Map<String, Object>>) oneCase.get("tasks");
    }

    private static Map<String, Object> caseByKey(Map<String, Object> parsed, String triggerNodeName) {
        return caseInCasesByKey(parameters(tasks(parsed).get(2)), triggerNodeName);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> envelopeOf(Map<String, Object> parsed, String triggerNodeName) {
        Map<String, Object> branchInCase = caseInCasesByKey(parameters(tasks(parsed).get(0)), triggerNodeName);
        Map<String, Object> envelopeSetTask = replyTasks(branchInCase).get(0);

        return (Map<String, Object>) parameters(envelopeSetTask).get("value");
    }

    private static AiAgentChannel createChannel(
        String channelType, long id, int position, Map<String, Object> parameters) {

        AiAgentChannel channel = new AiAgentChannel(1L, channelType);

        channel.setId(id);
        channel.setPosition(position);
        channel.setConnectionId(200L);
        channel.setParameters(parameters);

        return channel;
    }

    private static Map<String, Object> caseInCasesByKey(Map<String, Object> dispatcherParameters, String key) {
        return cases(dispatcherParameters).stream()
            .filter(oneCase -> key.equals(oneCase.get("key")))
            .findFirst()
            .orElseThrow(() -> new AssertionError("No case with key " + key));
    }

    private static AiAgent createAgent() {
        AiAgent agent = new AiAgent();

        agent.setId(1L);
        agent.setName("news-agent");
        agent.setTitle("News Agent");
        agent.setUuid(AGENT_UUID);

        return agent;
    }

    private static List<AiAgentChannel> twoChannelFixtureChannels() {
        AiAgentChannel chatChannel = new AiAgentChannel(1L, AiAgentChannelType.CHAT);

        chatChannel.setId(1L);
        chatChannel.setPosition(0);

        AiAgentChannel workflowCallChannel = new AiAgentChannel(1L, AiAgentChannelType.WORKFLOW_CALL);

        workflowCallChannel.setId(2L);
        workflowCallChannel.setPosition(1);

        AiAgentChannel telegramChannel = new AiAgentChannel(1L, TestAgentChannels.TELEGRAM);

        telegramChannel.setId(3L);
        telegramChannel.setPosition(2);
        telegramChannel.setConnectionId(100L);

        AiAgentChannel scheduleChannel = new AiAgentChannel(1L, AiAgentChannelType.SCHEDULE);

        scheduleChannel.setId(4L);
        scheduleChannel.setPosition(3);
        scheduleChannel.setParameters(
            Map.of("prompt", STORED_SCHEDULE_PROMPT, "expression", "0 9 * * *", "timezone", "UTC"));

        return List.of(chatChannel, workflowCallChannel, telegramChannel, scheduleChannel);
    }

    private static String generate(
        AiAgent agent, List<AiAgentChannel> channels, List<AiAgentElement> elements,
        SubAgentResolver subAgentResolver, Long creatorUserId,
        ChannelResolver channelResolver) {

        return generate(
            agent, channels, elements, subAgentResolver, creatorUserId, channelResolver,
            (componentName, componentVersion, clusterElementName) -> ResolvedTool.UNRESOLVED);
    }

    private static String generate(
        AiAgent agent, List<AiAgentChannel> channels, List<AiAgentElement> elements,
        SubAgentResolver subAgentResolver, Long creatorUserId,
        ChannelResolver channelResolver, ToolResolver toolResolver) {

        assignNodeNames(channels, elements);

        return AiAgentWorkflowUtils.generate(
            agent, channels, elements, subAgentResolver, creatorUserId, channelResolver, toolResolver);
    }

    private static List<AiAgentWorkflowUtils.ConnectionRef> buildConnectionRefs(
        AiAgent agent, List<AiAgentChannel> channels, List<AiAgentElement> elements,
        ChannelResolver channelResolver) {

        assignNodeNames(channels, elements);

        return AiAgentWorkflowUtils.buildConnectionRefs(agent, channels, elements, channelResolver);
    }

    private static void assignNodeNames(List<AiAgentChannel> channels, List<AiAgentElement> elements) {
        List<String> channelNodeNames = new ArrayList<>();

        for (AiAgentChannel channel : channels) {
            channel.setNodeName(
                AiAgentNodeNameUtils.resolve(channel.getNodeName(), channel.getChannelType(), channelNodeNames));

            channelNodeNames.add(channel.getNodeName());
        }

        List<String> elementNodeNames = new ArrayList<>();

        for (AiAgentElement element : elements) {
            String prefix = AiAgentNodeNameUtils.getPrefix(element);

            if (prefix != null) {
                element.setNodeName(AiAgentNodeNameUtils.resolve(element.getNodeName(), prefix, elementNodeNames));

                elementNodeNames.add(element.getNodeName());
            }
        }
    }

    private static ResolvedAgentChannel createThreadChannel(
        String componentName, String conversationIdProperty, String threadIdPath, String threadIdProperty,
        Set<String> approvalPropertyNames) {

        return new ResolvedAgentChannel(
            componentName, componentName, null, null, componentName + "/v1/newMessage",
            componentName + "/v1/sendMessage", true, Map.of(), Map.of(), Set.of(), Set.of(),
            new Binding(
                "conversationId", "text", null, "text", conversationIdProperty, null, Map.of(), Map.of(), null,
                threadIdPath, threadIdProperty, null),
            new ApprovalDelivery(componentName, componentName, true, approvalPropertyNames), null);
    }

    @SuppressWarnings("unchecked")
    private static Object generateApprovalChannelParameters(ResolvedAgentChannel resolvedAgentChannel) {
        String definition = generate(
            createAgent(), List.of(createChannel(resolvedAgentChannel.name(), 9L, 0, Map.of())),
            approvalToolFixtureElements(), NO_SUB_AGENTS, null, channelType -> resolvedAgentChannel);

        Map<String, Object> parsed = JsonUtils.read(definition, new TypeReference<>() {});

        Map<String, Object> aiAgentNode = tasks(parsed).stream()
            .filter(task -> "aiAgent_1".equals(task.get("name")))
            .findFirst()
            .orElseThrow();
        Map<String, Object> clusterElements = (Map<String, Object>) aiAgentNode.get("clusterElements");
        Map<String, Object> approvalTool = toolByType(clusterElements, "approval/v1/requestApproval");
        Map<String, Object> approvalToolClusterElements = (Map<String, Object>) approvalTool.get("clusterElements");
        List<Map<String, Object>> approvalChannels =
            (List<Map<String, Object>>) approvalToolClusterElements.get("approvalChannels");

        Map<String, Object> approvalChannel = approvalChannels.getFirst();

        return approvalChannel.get("parameters");
    }
}

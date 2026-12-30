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

package com.bytechef.platform.discord.gateway.message;

import static com.bytechef.platform.discord.gateway.message.DiscordMessages.BOT_USER_ID;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.CHANNEL_ID;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.GUILD_ID;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.MENTION;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.NORMAL_CHANNEL;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.THREAD_CHANNEL;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.directMessage;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.guildMessage;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.reply;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.with;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.TriggerDefinition.WebhookBody.ContentType;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.component.trigger.WebhookRequest.WebhookBodyImpl;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.discord.gateway.bot.DiscordBotConnection;
import com.bytechef.platform.discord.gateway.bot.DiscordBotMessageListener;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayConnection;
import com.bytechef.platform.discord.gateway.client.DiscordRestClient;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordTypedMessage;
import com.bytechef.platform.discord.gateway.exception.DiscordRestException;
import com.bytechef.platform.discord.gateway.handler.DiscordEventHandler;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class DiscordMessageHandlerTest {

    private static final String THREAD_ID = "900";
    private static final String TOKEN = "token-1";

    private DiscordEventHandler discordEventHandler = mock(DiscordEventHandler.class);
    private final DiscordGatewayConnection discordGatewayConnection = mock(DiscordGatewayConnection.class);
    private final DiscordRestClient discordRestClient = mock(DiscordRestClient.class);
    private final AtomicLong nanoTime = new AtomicLong();
    private final Queue<Runnable> queuedTasks = new ArrayDeque<>();
    private final List<Duration> sleeps = new ArrayList<>();
    private final WebhookWorkflowExecutor webhookWorkflowExecutor = mock(WebhookWorkflowExecutor.class);
    private final WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
        PlatformType.AUTOMATION, 5, "uuid", "trigger_1");

    private DiscordMessageHandler directDiscordMessageHandler;
    private DiscordBotConnection discordBotConnection;

    @BeforeEach
    void beforeEach() {
        directDiscordMessageHandler = createDiscordMessageHandler(Runnable::run);

        when(discordGatewayConnection.getBotUserId()).thenReturn(BOT_USER_ID);
        when(discordGatewayConnection.isMessageContent()).thenReturn(true);
        when(discordRestClient.createThread(anyString(), anyString(), anyString(), anyString())).thenReturn(THREAD_ID);

        discordBotConnection = new DiscordBotConnection(
            new DiscordBot("tenant1", "bot-1", workflowExecutionId.toString(), 1, null, true),
            mock(DiscordBotMessageListener.class), () -> TOKEN, listener -> discordGatewayConnection);
    }

    @Test
    void testMentionCreatesAThreadAndStartsTheRunThere() {
        handle(guildMessage(NORMAL_CHANNEL, MENTION + " What is new?"));

        verify(discordRestClient).createThread(TOKEN, CHANNEL_ID, "900", "What is new?");

        assertThat(getStartedContents()).containsExactly(
            Map.of(
                "attachments", List.of(), "conversationId", THREAD_ID, "guildId", GUILD_ID, "message", "What is new?",
                "messageId", "900", "personId", "7", "personName", "Ana"));
    }

    @Test
    void testDirectMessageStartsTheRunInItsChannel() {
        handle(directMessage("Hi"));

        verify(discordRestClient, never()).createThread(anyString(), anyString(), anyString(), anyString());

        assertThat(getStartedContents()).containsExactly(
            Map.of(
                "attachments", List.of(), "conversationId", CHANNEL_ID, "message", "Hi", "messageId", "900",
                "personId", "7", "personName", "Ana"));
    }

    @Test
    void testRunStartsInTheTenantOfTheBot() {
        List<String> tenantIds = new ArrayList<>();

        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return false;
        });
        doAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return null;
        }).when(webhookWorkflowExecutor)
            .executeAsync(any(), any());

        handle(directMessage("Hi"));

        assertThat(tenantIds).containsExactly("tenant1", "tenant1");
    }

    @Test
    void testRequestIsMarkedAsValidated() {
        handle(directMessage("Hi"));

        WebhookRequest webhookRequest = getStartedRequests().getFirst();

        assertThat(webhookRequest.validated()).isTrue();
        assertThat(webhookRequest.method()).isEqualTo(WebhookMethod.POST);

        ArgumentCaptor<WorkflowExecutionId> workflowExecutionIdCaptor = ArgumentCaptor.forClass(
            WorkflowExecutionId.class);

        verify(webhookWorkflowExecutor).executeAsync(workflowExecutionIdCaptor.capture(), any());

        assertThat(workflowExecutionIdCaptor.getValue()).hasToString(workflowExecutionId.toString());

        WebhookBodyImpl webhookBody = webhookRequest.body();

        assertThat(webhookBody.getContentType()).isEqualTo(ContentType.JSON);
        assertThat(webhookBody.getRawContent()).contains("\"message\":\"Hi\"");
    }

    @Test
    void testRefusedThreadUsesTheChannel() {
        when(discordRestClient.createThread(anyString(), anyString(), anyString(), anyString()))
            .thenThrow(new DiscordRestException(403, 50013, null));

        handle(guildMessage(NORMAL_CHANNEL, MENTION + " Hi"));

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
        assertThat(sleeps).isEmpty();
    }

    @Test
    void testRateLimitedThreadIsCreatedAfterTheWait() {
        when(discordRestClient.createThread(anyString(), anyString(), anyString(), anyString()))
            .thenThrow(new DiscordRestException(429, 0, Duration.ofSeconds(7)))
            .thenReturn(THREAD_ID);

        handle(guildMessage(NORMAL_CHANNEL, MENTION + " Hi"));

        assertThat(getConversationIds()).containsExactly(THREAD_ID);
        assertThat(sleeps).containsExactly(Duration.ofSeconds(7));
    }

    @Test
    void testMentionInAThreadUsesThatThread() {
        handle(guildMessage(THREAD_CHANNEL, MENTION + " Hi"));

        verify(discordRestClient, never()).createThread(anyString(), anyString(), anyString(), anyString());
        verify(discordRestClient, never()).getOwnerId(anyString(), anyString());

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
    }

    @Test
    void testEveryMessageInAThreadOfTheBotIsAnswered() {
        when(discordRestClient.getOwnerId(TOKEN, CHANNEL_ID)).thenReturn(BOT_USER_ID);

        handle(guildMessage(THREAD_CHANNEL, "One"));
        handle(guildMessage(THREAD_CHANNEL, "Two"));

        verify(discordRestClient, times(1)).getOwnerId(TOKEN, CHANNEL_ID);

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID, CHANNEL_ID);
    }

    @Test
    void testThreadOfSomeoneElseIsLeftAlone() {
        when(discordRestClient.getOwnerId(TOKEN, CHANNEL_ID)).thenReturn("7");

        handle(guildMessage(THREAD_CHANNEL, "One"));
        handle(guildMessage(THREAD_CHANNEL, "Two"));

        verify(discordRestClient, times(1)).getOwnerId(TOKEN, CHANNEL_ID);
        verify(discordEventHandler, never()).onMessage(any(), any());

        assertNothingStarted();
    }

    @Test
    void testThreadThatCannotBeReadIsLeftAlone() {
        when(discordRestClient.getOwnerId(TOKEN, CHANNEL_ID)).thenThrow(new DiscordRestException(403, 50001, null));

        handle(guildMessage(THREAD_CHANNEL, "One"));

        verify(discordEventHandler, never()).onMessage(any(), any());

        assertNothingStarted();
        assertThat(sleeps).isEmpty();
    }

    @Test
    void testTwoMentionsInOneChannelStartInOrder() {
        when(discordRestClient.createThread(anyString(), anyString(), anyString(), anyString()))
            .thenAnswer(invocation -> invocation.getArgument(2));

        DiscordMessageHandler discordMessageHandler = createDiscordMessageHandler(queuedTasks::add);

        discordMessageHandler.onMessage(
            discordBotConnection, with(guildMessage(NORMAL_CHANNEL, MENTION + " One"), "id", "901"));
        discordMessageHandler.onMessage(
            discordBotConnection, with(guildMessage(NORMAL_CHANNEL, MENTION + " Two"), "id", "902"));

        assertThat(queuedTasks).hasSize(1);

        runQueuedTasks();

        assertThat(getConversationIds()).containsExactly("901", "902");
    }

    @Test
    void testOtherConversationIsNotHeldUp() {
        DiscordMessageHandler discordMessageHandler = createDiscordMessageHandler(queuedTasks::add);

        discordMessageHandler.onMessage(discordBotConnection, directMessage("One"));
        discordMessageHandler.onMessage(discordBotConnection, with(directMessage("Two"), "channel_id", "501"));

        assertThat(queuedTasks).hasSize(2);
    }

    @Test
    void testDisabledWorkflowStartsNothing() {
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        handle(guildMessage(NORMAL_CHANNEL, MENTION + " Hi"));

        verify(discordRestClient, never()).createThread(anyString(), anyString(), anyString(), anyString());

        assertNothingStarted();
    }

    @Test
    void testWorkflowThatNoLongerExistsStartsNothing() {
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenThrow(new NoSuchElementException());

        handle(directMessage("Hi"));

        assertNothingStarted();
        assertThat(sleeps).isEmpty();
    }

    @Test
    void testFailedStartIsRetriedAndCreatesOneThread() {
        doThrow(new IllegalStateException("broker")).doThrow(new IllegalStateException("broker"))
            .doNothing()
            .when(webhookWorkflowExecutor)
            .executeAsync(any(), any());

        handle(guildMessage(NORMAL_CHANNEL, MENTION + " Hi"));

        verify(discordRestClient, times(1)).createThread(anyString(), anyString(), anyString(), anyString());
        verify(webhookWorkflowExecutor, times(3)).executeAsync(any(), any());

        assertThat(sleeps).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    @Test
    void testConfigurationAppAwayForFiveMinutesStartsTheRunLater() {
        long backNanoTime = Duration.ofMinutes(5)
            .toNanos();

        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenAnswer(invocation -> {
            if (nanoTime.get() < backNanoTime) {
                throw new IllegalStateException("unavailable");
            }

            return false;
        });

        handle(directMessage("Hi"));

        assertThat(getStartedContents()).hasSize(1);
        assertThat(sleeps).startsWith(
            Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(4), Duration.ofSeconds(8),
            Duration.ofSeconds(15), Duration.ofSeconds(30), Duration.ofSeconds(30));
    }

    @Test
    void testGivesUpAfterTenMinutes() {
        when(webhookWorkflowExecutor.isWorkflowDisabled(any()))
            .thenThrow(new IllegalStateException("unavailable"));

        handle(directMessage("Hi"));

        assertNothingStarted();
        assertThat(discordBotConnection.getMessagesInWork()).isZero();
        assertThat(Duration.ofNanos(nanoTime.get())).isBetween(Duration.ofMinutes(9), Duration.ofMinutes(10));
    }

    @Test
    void testWaitingMessagesShareTheTenMinutes() {
        when(webhookWorkflowExecutor.isWorkflowDisabled(any()))
            .thenThrow(new IllegalStateException("unavailable"));

        DiscordMessageHandler discordMessageHandler = createDiscordMessageHandler(queuedTasks::add);

        for (int count = 0; count < 5; count++) {
            discordMessageHandler.onMessage(discordBotConnection, directMessage("Message " + count));
        }

        runQueuedTasks();

        assertNothingStarted();
        assertThat(discordBotConnection.getMessagesInWork()).isZero();
        assertThat(Duration.ofNanos(nanoTime.get())).isLessThan(Duration.ofMinutes(11));
    }

    @Test
    void testAnErrorDoesNotBlockTheConversation() {
        doThrow(new NoClassDefFoundError()).doNothing()
            .when(webhookWorkflowExecutor)
            .executeAsync(any(), any());

        DiscordMessageHandler discordMessageHandler = createDiscordMessageHandler(queuedTasks::add);

        discordMessageHandler.onMessage(discordBotConnection, directMessage("One"));
        discordMessageHandler.onMessage(discordBotConnection, directMessage("Two"));

        runQueuedTasks();

        verify(webhookWorkflowExecutor, times(2)).executeAsync(any(), any());

        assertThat(discordBotConnection.getMessagesInWork()).isZero();
    }

    @Test
    void testAnOutageOfDiscordStillEndsInAThread() {
        when(discordRestClient.createThread(anyString(), anyString(), anyString(), anyString()))
            .thenThrow(new DiscordRestException(502, 0, null))
            .thenThrow(new DiscordRestException(new IOException()))
            .thenReturn(THREAD_ID);

        handle(guildMessage(NORMAL_CHANNEL, MENTION + " Hi"));

        assertThat(getConversationIds()).containsExactly(THREAD_ID);
        assertThat(sleeps).hasSize(2);
    }

    @Test
    void testAThreadWithoutAnOwnerIsAskedAgain() {
        when(discordRestClient.getOwnerId(TOKEN, CHANNEL_ID)).thenReturn(null)
            .thenReturn(BOT_USER_ID);

        handle(guildMessage(THREAD_CHANNEL, "One"));

        assertNothingStarted();

        handle(guildMessage(THREAD_CHANNEL, "Two"));

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
    }

    @Test
    void testStartedRunIsNotRepeated() {
        handle(directMessage("Hi"));

        verify(webhookWorkflowExecutor, times(1)).executeAsync(any(), any());
    }

    @Test
    void testClosingLetsReceivedMessagesFinish() {
        DiscordMessageHandler discordMessageHandler = createDiscordMessageHandler(queuedTasks::add);

        discordMessageHandler.onMessage(discordBotConnection, directMessage("Received"));

        discordBotConnection.close();

        discordMessageHandler.onMessage(discordBotConnection, with(directMessage("Late"), "channel_id", "501"));

        assertThat(discordBotConnection.getMessagesInWork()).isEqualTo(1);

        runQueuedTasks();

        assertThat(getStartedContents()).extracting(content -> content.get("message"))
            .containsExactly("Received");
        assertThat(discordBotConnection.awaitMessages(Duration.ofSeconds(1))).isZero();
    }

    @Test
    void testRejectedMessageDoesNotBlockItsConversation() {
        List<Runnable> tasks = new ArrayList<>();
        AtomicLong calls = new AtomicLong();

        DiscordMessageHandler discordMessageHandler = createDiscordMessageHandler(task -> {
            if (calls.getAndIncrement() == 0) {
                throw new RejectedExecutionException();
            }

            tasks.add(task);
        });

        discordMessageHandler.onMessage(discordBotConnection, directMessage("Rejected"));

        assertThat(discordBotConnection.getMessagesInWork()).isZero();

        discordMessageHandler.onMessage(discordBotConnection, directMessage("Next"));

        assertThat(tasks).hasSize(1);
    }

    @Test
    void testAMessageTakenAsAnAnswerStartsNoRun() {
        when(discordEventHandler.onMessage(any(), any())).thenReturn(true);

        handle(guildMessage(NORMAL_CHANNEL, MENTION + " Graz"));

        verify(discordEventHandler).onMessage(
            discordBotConnection.getDiscordBot(),
            new DiscordTypedMessage(CHANNEL_ID, "900", "7", "Ana", "Graz", null, false, true));
        verify(discordRestClient, never()).createThread(anyString(), anyString(), anyString(), anyString());

        assertNothingStarted();
        assertThat(discordBotConnection.getMessagesInWork()).isZero();
    }

    @Test
    void testAMessageInAThreadOfTheBotIsNotOfferedAsAChannelMessage() {
        when(discordRestClient.getOwnerId(TOKEN, CHANNEL_ID)).thenReturn(BOT_USER_ID);
        when(discordEventHandler.onMessage(any(), any())).thenReturn(true);

        handle(guildMessage(THREAD_CHANNEL, "Graz"));

        verify(discordEventHandler).onMessage(
            discordBotConnection.getDiscordBot(),
            new DiscordTypedMessage(CHANNEL_ID, "900", "7", "Ana", "Graz", null, false, false));

        assertNothingStarted();
    }

    @Test
    void testAMentionInAThreadWithoutAChannelTypeIsOfferedAsAThreadMessage() {
        when(discordRestClient.getChannelType(TOKEN, CHANNEL_ID)).thenReturn(THREAD_CHANNEL);
        when(discordEventHandler.onMessage(any(), any())).thenReturn(true);

        handle(guildMessage(null, MENTION + " Graz"));
        handle(guildMessage(null, MENTION + " Graz"));

        verify(discordEventHandler, times(2)).onMessage(
            discordBotConnection.getDiscordBot(),
            new DiscordTypedMessage(CHANNEL_ID, "900", "7", "Ana", "Graz", null, false, false));
        verify(discordRestClient, times(1)).getChannelType(TOKEN, CHANNEL_ID);

        assertNothingStarted();
    }

    @Test
    void testAMentionInAThreadWithoutAChannelTypeStartsTheRunInThatThread() {
        when(discordRestClient.getChannelType(TOKEN, CHANNEL_ID)).thenReturn(THREAD_CHANNEL);

        handle(guildMessage(null, MENTION + " Hi"));

        verify(discordRestClient, never()).createThread(anyString(), anyString(), anyString(), anyString());

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
    }

    @Test
    void testAMentionInAChannelWithoutAChannelTypeCreatesAThread() {
        when(discordRestClient.getChannelType(TOKEN, CHANNEL_ID)).thenReturn(NORMAL_CHANNEL);

        handle(guildMessage(null, MENTION + " Hi"));

        verify(discordEventHandler).onMessage(
            discordBotConnection.getDiscordBot(),
            new DiscordTypedMessage(CHANNEL_ID, "900", "7", "Ana", "Hi", null, false, true));

        assertThat(getConversationIds()).containsExactly(THREAD_ID);
    }

    @Test
    void testAMessageWithoutAMentionOrAChannelTypeIsTakenOnlyInAThreadOfTheBot() {
        when(discordRestClient.getChannelType(TOKEN, CHANNEL_ID)).thenReturn(THREAD_CHANNEL);
        when(discordRestClient.getChannelType(TOKEN, "501")).thenReturn(NORMAL_CHANNEL);
        when(discordRestClient.getOwnerId(TOKEN, CHANNEL_ID)).thenReturn(BOT_USER_ID);

        handle(guildMessage(null, "One"));
        handle(with(guildMessage(null, "Two"), "channel_id", "501"));

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
        verify(discordEventHandler, times(1)).onMessage(any(), any());
    }

    @Test
    void testAChannelThatCannotBeReadIsHandledAsAChannel() {
        when(discordRestClient.getChannelType(TOKEN, CHANNEL_ID)).thenThrow(
            new DiscordRestException(403, 50001, null));

        handle(guildMessage(null, MENTION + " Hi"));

        assertThat(getConversationIds()).containsExactly(THREAD_ID);
        assertThat(sleeps).isEmpty();
    }

    @Test
    void testAFailedLookupOfTheChannelTypeIsRetried() {
        when(discordRestClient.getChannelType(TOKEN, CHANNEL_ID)).thenThrow(new DiscordRestException(500, 0, null))
            .thenReturn(THREAD_CHANNEL);

        handle(guildMessage(null, MENTION + " Hi"));

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
        assertThat(sleeps).hasSize(1);
    }

    @Test
    void testAMessageThatPassesOnStartsARun() {
        handle(directMessage("Hi"));

        verify(discordEventHandler).onMessage(
            discordBotConnection.getDiscordBot(),
            new DiscordTypedMessage(CHANNEL_ID, "900", "7", "Ana", "Hi", null, false, false));

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
    }

    @Test
    void testAMessageThatPassedOnIsNotOfferedAgainWhenTheRunIsTriedAgain() {
        when(discordEventHandler.onMessage(any(), any())).thenReturn(false, true);
        when(discordRestClient.createThread(anyString(), anyString(), anyString(), anyString()))
            .thenThrow(new DiscordRestException(500, 0, null))
            .thenReturn(THREAD_ID);

        handle(guildMessage(NORMAL_CHANNEL, MENTION + " Hi"));

        verify(discordEventHandler, times(1)).onMessage(any(), any());

        assertThat(getConversationIds()).containsExactly(THREAD_ID);
    }

    @Test
    void testAReplyWithoutAPingNeverStartsARun() {
        handle(reply(NORMAL_CHANNEL, "Graz", BOT_USER_ID));

        verify(discordEventHandler).onMessage(
            discordBotConnection.getDiscordBot(),
            new DiscordTypedMessage(CHANNEL_ID, "900", "7", "Ana", "Graz", "800", true, true));

        assertNothingStarted();
    }

    @Test
    void testAReplyWithoutAPingInTheThreadOfAPersonIsOnlyOffered() {
        when(discordRestClient.getOwnerId(anyString(), anyString())).thenReturn("9");

        handle(reply(THREAD_CHANNEL, "Graz", BOT_USER_ID));

        verify(discordEventHandler).onMessage(any(), any());

        assertNothingStarted();
    }

    @Test
    void testAMessageWithAFileIsNotOffered() {
        handle(with(directMessage("Hi"), "attachments", List.of(Map.of("url", "https://cdn.discordapp.com/a.png"))));

        verify(discordEventHandler, never()).onMessage(any(), any());

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
    }

    @Test
    void testAMessageToASwitchedOffWorkflowIsNotOffered() {
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        handle(directMessage("Hi"));

        verify(discordEventHandler, never()).onMessage(any(), any());

        assertNothingStarted();
    }

    @Test
    void testAFailedOfferStartsTheRun() {
        when(discordEventHandler.onMessage(any(), any())).thenThrow(new IllegalStateException());

        handle(directMessage("Hi"));

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
    }

    @Test
    void testAMessageStartsARunWithoutAnEventHandler() {
        discordEventHandler = null;

        handle(directMessage("Hi"));

        assertThat(getConversationIds()).containsExactly(CHANNEL_ID);
    }

    @Test
    void testAPressIsAnsweredAtItsCallback() {
        Map<String, Object> interaction = createInteraction();

        when(discordEventHandler.onInteraction(discordBotConnection.getDiscordBot(), interaction))
            .thenReturn(Map.of("type", 6));

        directDiscordMessageHandler.onInteraction(discordBotConnection, interaction);

        verify(discordRestClient).answerInteraction("i1", "interaction-token", Map.of("type", 6));

        assertThat(discordBotConnection.getMessagesInWork()).isZero();
        assertNothingStarted();
    }

    @Test
    void testAPressDoesNotWaitForAMessageOfTheSameConversation() {
        DiscordMessageHandler discordMessageHandler = createDiscordMessageHandler(queuedTasks::add);

        discordMessageHandler.onMessage(discordBotConnection, directMessage("Hi"));
        discordMessageHandler.onInteraction(
            discordBotConnection,
            Map.of("channel_id", CHANNEL_ID, "id", "i1", "token", "interaction-token", "type", 3));

        assertThat(queuedTasks).hasSize(2);
    }

    @Test
    void testAPressCountsAsWorkUntilItIsAnswered() {
        DiscordMessageHandler discordMessageHandler = createDiscordMessageHandler(queuedTasks::add);

        discordMessageHandler.onInteraction(discordBotConnection, createInteraction());

        assertThat(discordBotConnection.getMessagesInWork()).isOne();

        runQueuedTasks();

        assertThat(discordBotConnection.getMessagesInWork()).isZero();
    }

    @Test
    void testAPressThatNobodyHandlesIsNotAnswered() {
        when(discordEventHandler.onInteraction(any(), any())).thenReturn(null);

        directDiscordMessageHandler.onInteraction(discordBotConnection, createInteraction());

        discordEventHandler = null;

        directDiscordMessageHandler.onInteraction(discordBotConnection, createInteraction());
        directDiscordMessageHandler.onInteraction(discordBotConnection, Map.of("type", 3));

        verify(discordRestClient, never()).answerInteraction(any(), any(), any());

        assertThat(discordBotConnection.getMessagesInWork()).isZero();
    }

    @Test
    void testAFailingPressIsFinished() {
        when(discordEventHandler.onInteraction(any(), any())).thenThrow(new IllegalStateException())
            .thenReturn(Map.of("type", 6));
        doThrow(new DiscordRestException(404, 10062, null)).when(discordRestClient)
            .answerInteraction(any(), any(), any());

        directDiscordMessageHandler.onInteraction(discordBotConnection, createInteraction());
        directDiscordMessageHandler.onInteraction(discordBotConnection, createInteraction());

        verify(discordRestClient).answerInteraction("i1", "interaction-token", Map.of("type", 6));

        assertThat(discordBotConnection.getMessagesInWork()).isZero();
    }

    @Test
    void testARejectedPressIsNotCounted() {
        DiscordMessageHandler discordMessageHandler = createDiscordMessageHandler(task -> {
            throw new RejectedExecutionException();
        });

        discordMessageHandler.onInteraction(discordBotConnection, createInteraction());

        assertThat(discordBotConnection.getMessagesInWork()).isZero();
    }

    @Test
    void testAPressOnAClosedConnectionIsIgnored() {
        discordBotConnection.close();

        directDiscordMessageHandler.onInteraction(discordBotConnection, createInteraction());

        verify(discordEventHandler, never()).onInteraction(any(), any());
    }

    private static Map<String, Object> createInteraction() {
        return Map.of("id", "i1", "token", "interaction-token", "type", 3);
    }

    private void assertNothingStarted() {
        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    private DiscordMessageHandler createDiscordMessageHandler(Executor executor) {
        DiscordMessageRetry discordMessageRetry = new DiscordMessageRetry(nanoTime::get, duration -> {
            sleeps.add(duration);
            nanoTime.addAndGet(duration.toNanos());
        });

        JsonMapper jsonMapper = JsonMapper.builder()
            .build();

        return new DiscordMessageHandler(
            new DiscordConversationQueue(executor), discordMessageRetry, discordRestClient,
            () -> discordEventHandler, executor, jsonMapper, webhookWorkflowExecutor);
    }

    private List<Object> getConversationIds() {
        List<Object> conversationIds = new ArrayList<>();

        for (Map<String, Object> content : getStartedContents()) {
            conversationIds.add(content.get("conversationId"));
        }

        return conversationIds;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> getStartedContents() {
        List<Map<String, Object>> contents = new ArrayList<>();

        for (WebhookRequest webhookRequest : getStartedRequests()) {
            WebhookBodyImpl webhookBody = webhookRequest.body();

            contents.add((Map<String, Object>) webhookBody.getContent());
        }

        return contents;
    }

    private List<WebhookRequest> getStartedRequests() {
        ArgumentCaptor<WebhookRequest> webhookRequestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor, atLeastOnce()).executeAsync(
            any(), webhookRequestCaptor.capture());

        return webhookRequestCaptor.getAllValues();
    }

    private void handle(Map<String, Object> message) {
        directDiscordMessageHandler.onMessage(discordBotConnection, message);
    }

    private void runQueuedTasks() {
        while (!queuedTasks.isEmpty()) {
            Runnable task = queuedTasks.remove();

            task.run();
        }
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static com.bytechef.ee.automation.app.chat.AppChatAnswerTable.ANSWER_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.Mockito.mock;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppChatStreamBridgeTest {

    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");

    private final AppChatAnswerTable appChatAnswerTable = new AppChatAnswerTable(NOW);
    private final ApplicationProperties applicationProperties = new ApplicationProperties();

    private AppChatAnswerRegistry appChatAnswerRegistry;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        chat.setAnswerTimeLimit(Duration.ofMinutes(10));
        chat.setMaxAnswerLength(200);
        chat.setMaxOpenStreams(5);

        appChatAnswerRegistry = new AppChatAnswerRegistry(
            Runnable::run, mock(AppChatJobStopper.class), new AppConversationMessageReader(
                mock(AppConversationRequestService.class), applicationProperties, mock(ApprovalTokens.class),
                mock(JobService.class)),
            appChatAnswerTable.getAppConversationService(), applicationProperties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "approval", "called-agent", "cut-at-the-start", "failed", "plain", "question", "tool"
    })
    void testOnlyTextPasses(String name) throws IOException {
        JsonNode recordingJsonNode = readRecording(name);
        EventRecorder eventRecorder = new EventRecorder();

        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        appChatAnswerRegistry.listen(appChatAnswerTable.read(), 5L, eventRecorder);

        for (JsonNode bridgeEventJsonNode : recordingJsonNode.path("bridge")) {
            replay(sseStreamBridge, bridgeEventJsonNode);
        }

        JsonNode endReasonJsonNode = recordingJsonNode.path("endReason");

        if (!endReasonJsonNode.isNull()) {
            AppConversationService appConversationService = appChatAnswerTable.getAppConversationService();

            appConversationService.updateEndReason(
                ANSWER_ID, AppConversationEndReason.valueOf(endReasonJsonNode.asString()));
        }

        String liveText = appChatAnswerRegistry.fetchText(ANSWER_ID)
            .orElseGet(() -> readText());
        JsonNode replyJsonNode = recordingJsonNode.path("reply");

        String text = replyJsonNode.isNull()
            ? liveText : AppChatTexts.join(liveText, AppChatTexts.toReply(replyJsonNode.asString()));

        assertThat(text).isEqualTo(recordingJsonNode.path("text")
            .asString());

        appChatAnswerTable.finish(
            AppConversationMessageState.valueOf(recordingJsonNode.path("state")
                .asString()),
            text);
        appChatAnswerRegistry.end(ANSWER_ID);

        assertThat(JsonUtils.readTree(JsonUtils.write(eventRecorder.events))).isEqualTo(
            recordingJsonNode.path("stream"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "complete", "error", "suspend"
    })
    void testEndSavesAtOnce(String end) {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Hello h");

        assertThat(appChatAnswerTable.getSavedTexts()).isEmpty();

        end(sseStreamBridge, end);

        assertThat(appChatAnswerTable.getSavedTexts()).singleElement()
            .asString()
            .startsWith("Hello h");
        assertThat(appChatAnswerTable.read()
            .getState()).isEqualTo(AppConversationMessageState.RUNNING);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "complete", "error", "suspend"
    })
    void testClosedExecutorDoesNotReachTheRun(String end) {
        AppChatAnswerRegistry closedAppChatAnswerRegistry = new AppChatAnswerRegistry(
            runnable -> {
                throw new RejectedExecutionException("closed");
            }, mock(AppChatJobStopper.class), new AppConversationMessageReader(
                mock(AppConversationRequestService.class), applicationProperties, mock(ApprovalTokens.class),
                mock(JobService.class)),
            appChatAnswerTable.getAppConversationService(), applicationProperties, Clock.fixed(NOW, ZoneOffset.UTC));

        SseStreamBridge sseStreamBridge = closedAppChatAnswerRegistry.open(ANSWER_ID);

        assertThatNoException().isThrownBy(() -> sseStreamBridge.onEvent("x".repeat(300)));
        assertThatNoException().isThrownBy(() -> end(sseStreamBridge, end));
    }

    @Test
    void testBridgeAsksForNoProgress() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        assertThat(sseStreamBridge.receivesProgress()).isFalse();
    }

    private static void end(SseStreamBridge sseStreamBridge, String end) {
        switch (end) {
            case "complete" -> sseStreamBridge.onComplete();
            case "error" -> sseStreamBridge.onError(new IllegalStateException("password=1234"));
            case "suspend" -> sseStreamBridge.onSuspend();
            default -> throw new IllegalArgumentException(end);
        }
    }

    private static JsonNode readRecording(String name) throws IOException {
        try (InputStream inputStream = Objects.requireNonNull(
            AppChatStreamBridgeTest.class.getResourceAsStream("/app-chat/" + name + ".json"))) {

            return JsonUtils.read(inputStream, JsonNode.class);
        }
    }

    private String readText() {
        AppConversationMessage answer = appChatAnswerTable.read();

        return answer.getText();
    }

    private static void replay(SseStreamBridge sseStreamBridge, JsonNode bridgeEventJsonNode) {
        if (bridgeEventJsonNode.has("text")) {
            sseStreamBridge.onEvent(bridgeEventJsonNode.path("text")
                .asString());
        } else if (bridgeEventJsonNode.has("end")) {
            end(sseStreamBridge, bridgeEventJsonNode.path("end")
                .asString());
        } else {
            sseStreamBridge.onEvent(JsonUtils.readMap(JsonUtils.write(bridgeEventJsonNode.path("other"))));
        }
    }

    private static final class EventRecorder implements AppChatListener {

        private final List<Map<String, Object>> events = new ArrayList<>();

        @Override
        public void onSnapshot(AppConversationMessageDTO answer) {
            add("snapshot", Map.of("message", answer));
        }

        @Override
        public void onText(int offset, String text) {
            add("text", Map.of("offset", offset, "text", text));
        }

        @Override
        public void onWorking() {
            add("working", Map.of());
        }

        @Override
        public void onEnd(AppConversationMessageDTO answer) {
            add(
                answer.state() == AppConversationMessageState.FAILED ? "failed" : "done", Map.of("message", answer));
        }

        @Override
        public void onClose() {
            add("close", Map.of());
        }

        private void add(String event, Map<String, Object> data) {
            events.add(Map.of("data", data, "event", event));
        }
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.ai.guardrails.engine.GuardrailsMetrics;
import com.bytechef.ee.platform.ai.guardrails.engine.GuardrailsPolicy;
import com.bytechef.ee.platform.ai.guardrails.engine.WorkspaceGuardrailsImpl;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.sensitivedata.RegexPiiDetector;
import com.bytechef.platform.ai.sensitivedata.RegexSecretDetector;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class UserRequestForwardingToolCallbackTest {

    private static final String SECRET = "AKIA" + "EXAMPLE1".repeat(2);
    private static final String USER_MESSAGE = "Block messages that contain personal data.";

    private final ToolCallback delegate = mock(ToolCallback.class);
    private final UserRequestForwardingToolCallback userRequestForwardingToolCallback =
        new UserRequestForwardingToolCallback(delegate);

    @Test
    void testCallAppendsTheUserMessageToTheRequest() {
        String request =
            forwardedRequest("{\"request\":\"Workflow w-1: add a PII script\"}", userContext(USER_MESSAGE));

        assertThat(request).isEqualTo(
            "Workflow w-1: add a PII script" + UserRequestForwardingToolCallback.USER_MESSAGE_HEADER + USER_MESSAGE);
    }

    @Test
    void testCallLeavesARequestThatAlreadyQuotesTheUserMessage() {
        String toolInput = "{\"request\":\"Workflow w-1: " + USER_MESSAGE + "\"}";

        ToolContext toolContext = userContext(USER_MESSAGE);

        when(delegate.call(anyString(), any())).thenReturn("ok");

        userRequestForwardingToolCallback.call(toolInput, toolContext);

        verify(delegate).call(toolInput, toolContext);
    }

    @Test
    void testCallForwardsTheLabelInsteadOfTheSecret() {
        AiUsageContext aiUsageContext = createGuardedContext();

        AiUsageContextHolder.runWith(aiUsageContext, () -> {
            String request = forwardedRequest(
                "{\"request\":\"build it\"}", userContext("Mail ana@example.com with " + SECRET));

            assertThat(request).startsWith(
                "build it" + UserRequestForwardingToolCallback.USER_MESSAGE_HEADER +
                    "Mail ana@example.com with [REDACTED_SECRET_1_")
                .doesNotContain(SECRET);
        });
    }

    @Test
    void testCallKeepsAMessageWithASecretOutOfAnotherWorkspace() {
        AiUsageContext aiUsageContext = createGuardedContext();

        AiUsageContextHolder.runWith(
            aiUsageContext.inWorkspace(8L),
            () -> assertThat(forwardedRequest("{\"request\":\"build it\"}", userContext("Use " + SECRET)))
                .isEqualTo("build it"));
    }

    @Test
    void testCallForwardsAMessageWithoutASecretToAnotherWorkspace() {
        AiUsageContext aiUsageContext = createGuardedContext();

        AiUsageContextHolder.runWith(
            aiUsageContext.inWorkspace(8L),
            () -> assertThat(forwardedRequest("{\"request\":\"build it\"}", userContext(USER_MESSAGE)))
                .endsWith(USER_MESSAGE));
    }

    @Test
    void testCallPassesTheInputThroughWithoutAUserMessage() {
        String toolInput = "{\"request\":\"Workflow w-1: build it\"}";
        ToolContext toolContext = new ToolContext(Map.of());

        when(delegate.call(anyString(), any())).thenReturn("ok");

        userRequestForwardingToolCallback.call(toolInput, toolContext);

        verify(delegate).call(toolInput, toolContext);
    }

    @Test
    void testCallPassesMalformedInputThroughToTheDelegate() {
        ToolContext toolContext = userContext(USER_MESSAGE);

        when(delegate.call(anyString(), any())).thenReturn("error");

        userRequestForwardingToolCallback.call("not json", toolContext);

        verify(delegate).call("not json", toolContext);
    }

    private static AiUsageContext createGuardedContext() {
        WorkspaceGuardrails workspaceGuardrails = new WorkspaceGuardrailsImpl(
            new GuardrailsPolicy(Set.of(SensitiveKind.PII, SensitiveKind.SECRET), false, List.of(), List.of()),
            SensitiveDataRedactor.strict(List.of(new RegexPiiDetector(), new RegexSecretDetector())),
            new GuardrailsMetrics(mock(ObjectProvider.class)), JsonMapper.builder()
                .build(),
            Set.of("updateWorkflow"), Set.of("buildWorkflow"));

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        AiUsageContext aiUsageContext = builder.workspaceId(7L)
            .build();

        GuardrailsRun guardrailsRun = aiUsageContext.guardrailsRun();

        guardrailsRun.resolveGuardrails(() -> List.of(workspaceGuardrails));

        return aiUsageContext;
    }

    private String forwardedRequest(String toolInput, ToolContext toolContext) {
        ArgumentCaptor<String> inputCaptor = ArgumentCaptor.forClass(String.class);

        when(delegate.call(anyString(), any())).thenReturn("ok");

        userRequestForwardingToolCallback.call(toolInput, toolContext);

        verify(delegate).call(inputCaptor.capture(), any());

        return (String) JsonUtils.readMap(inputCaptor.getValue())
            .get("request");
    }

    private static ToolContext userContext(String userMessage) {
        return new ToolContext(
            Map.of(UserRequestForwardingToolCallback.TOOL_CONTEXT_LAST_USER_PROMPT_KEY, userMessage));
    }
}

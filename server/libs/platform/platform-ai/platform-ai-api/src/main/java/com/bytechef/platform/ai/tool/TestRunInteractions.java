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

package com.bytechef.platform.ai.tool;

import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_FORM;

import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.component.constant.MetadataConstants;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class TestRunInteractions {

    private static final String CHANNELS = "channels";
    private static final String QUESTIONS = "questions";
    private static final String TOOL_INPUT = "toolInput";
    private static final String TOOL_NAME = "toolName";

    private TestRunInteractions() {
    }

    public static Map<String, Object> approvalRequest(
        @Nullable String formTitle, @Nullable String formDescription, Instant expiresAt,
        List<Map<String, String>> channels, @Nullable String toolName, @Nullable String toolInput, List<?> inputs) {

        Map<String, Object> interaction = new LinkedHashMap<>();

        interaction.put(MetadataConstants.TYPE, AiAgentSseEventType.APPROVAL_REQUEST);

        if (toolName != null) {
            interaction.put(TOOL_NAME, toolName);
        }

        if (toolInput != null) {
            interaction.put(TOOL_INPUT, toolInput);
        }

        if (formTitle != null) {
            interaction.put(FORM_TITLE, formTitle);
        }

        if (formDescription != null) {
            interaction.put(FORM_DESCRIPTION, formDescription);
        }

        interaction.put(EXPIRES_AT, expiresAt.toString());
        interaction.put(INPUTS, inputs);
        interaction.put(CHANNELS, channels);

        return interaction;
    }

    public static Map<String, Object> form(
        String formTitle, String formDescription, Instant expiresAt, List<Map<String, String>> channels,
        List<?> inputs) {

        Map<String, Object> interaction = approvalRequest(
            formTitle, formDescription, expiresAt, channels, null, null, inputs);

        interaction.put(REQUEST_KIND, REQUEST_KIND_FORM);

        return interaction;
    }

    public static Map<String, Object> question(List<Map<String, Object>> questions) {
        Map<String, Object> interaction = new LinkedHashMap<>();

        interaction.put(MetadataConstants.TYPE, AiAgentSseEventType.ASK_USER_QUESTION);
        interaction.put(QUESTIONS, questions);

        return interaction;
    }
}

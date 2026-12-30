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

package com.bytechef.component.ai.llm.advisor;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ActionContext;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;

/**
 * Advisor that logs LLM request and response through ByteChef's {@link ActionContext#log} infrastructure, making
 * interactions visible in the workflow execution log viewer.
 *
 * @author Ivica Cardic
 */
public class ContextLoggerAdvisor extends SimpleLoggerAdvisor {

    private static final Logger log = LoggerFactory.getLogger(ContextLoggerAdvisor.class);

    private final ActionContext context;

    public ContextLoggerAdvisor(ActionContext context) {
        super(DEFAULT_REQUEST_TO_STRING, DEFAULT_RESPONSE_TO_STRING, 0);

        this.context = context;
    }

    @Override
    protected void logRequest(ChatClientRequest request) {
        writeLogEntry("request", () -> toRequestLogEntry(request));
    }

    @Override
    protected void logResponse(ChatClientResponse chatClientResponse) {
        ChatResponse chatResponse = chatClientResponse.chatResponse();

        if (chatResponse == null) {
            return;
        }

        writeLogEntry("response", () -> toResponseLogEntry(chatResponse));
    }

    private void writeLogEntry(String entryName, Supplier<Map<String, @Nullable Object>> logEntrySupplier) {
        try {
            String logEntry = JsonUtils.write(logEntrySupplier.get());

            context.log(contextLog -> contextLog.debug(logEntry));
        } catch (RuntimeException exception) {
            log.warn("Could not log the model {}", entryName, exception);
        }
    }

    private static Map<String, @Nullable Object> toRequestLogEntry(ChatClientRequest request) {
        Map<String, @Nullable Object> requestLogEntry = new LinkedHashMap<>();

        Prompt prompt = request.prompt();

        requestLogEntry.put("messages", prompt.getInstructions());
        requestLogEntry.put("chatOptions", toModelSettings(prompt.getOptions()));

        return requestLogEntry;
    }

    private static Map<String, @Nullable Object> toResponseLogEntry(ChatResponse chatResponse) {
        Map<String, @Nullable Object> responseLogEntry = new LinkedHashMap<>();

        responseLogEntry.put("metadata", chatResponse.getMetadata());
        responseLogEntry.put("result", chatResponse.getResult());

        return responseLogEntry;
    }

    private static @Nullable Map<String, Object> toModelSettings(@Nullable ChatOptions chatOptions) {
        if (chatOptions == null) {
            return null;
        }

        Map<String, @Nullable Object> modelSettings = new LinkedHashMap<>();

        modelSettings.put("frequencyPenalty", chatOptions.getFrequencyPenalty());
        modelSettings.put("maxCompletionTokens", getProviderSetting(chatOptions, "maxCompletionTokens"));
        modelSettings.put("maxTokens", chatOptions.getMaxTokens());
        modelSettings.put("model", chatOptions.getModel());
        modelSettings.put("presencePenalty", chatOptions.getPresencePenalty());
        modelSettings.put("reasoningEffort", getProviderSetting(chatOptions, "reasoningEffort"));
        modelSettings.put("stopSequences", chatOptions.getStopSequences());
        modelSettings.put("temperature", chatOptions.getTemperature());
        modelSettings.put("toolNames", getToolNames(chatOptions));
        modelSettings.put("topK", chatOptions.getTopK());
        modelSettings.put("topP", chatOptions.getTopP());

        Collection<@Nullable Object> values = modelSettings.values();

        values.removeIf(Objects::isNull);

        return modelSettings;
    }

    private static @Nullable Object getProviderSetting(ChatOptions chatOptions, String name) {
        BeanWrapper beanWrapper = PropertyAccessorFactory.forBeanPropertyAccess(chatOptions);

        if (!beanWrapper.isReadableProperty(name)) {
            return null;
        }

        Object value = beanWrapper.getPropertyValue(name);

        return value instanceof Enum<?> || value instanceof Number || value instanceof String ? value : null;
    }

    private static @Nullable List<String> getToolNames(ChatOptions chatOptions) {
        if (!(chatOptions instanceof ToolCallingChatOptions toolCallingChatOptions)) {
            return null;
        }

        List<ToolCallback> toolCallbacks = toolCallingChatOptions.getToolCallbacks();

        if (toolCallbacks == null || toolCallbacks.isEmpty()) {
            return null;
        }

        return toolCallbacks.stream()
            .map(ToolCallback::getToolDefinition)
            .map(ToolDefinition::name)
            .toList();
    }
}

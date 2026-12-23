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

package com.bytechef.component.ai.llm.util;

import static com.bytechef.component.ai.llm.ChatModel.ResponseFormat.JSON;
import static com.bytechef.component.ai.llm.ChatModel.ResponseFormat.TEXT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.ATTACHMENTS;
import static com.bytechef.component.ai.llm.constant.LLMConstants.FORMAT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.MESSAGES;
import static com.bytechef.component.ai.llm.constant.LLMConstants.REASONING_EFFORT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_FORMAT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_SCHEMA;
import static com.bytechef.component.ai.llm.constant.LLMConstants.SYSTEM_PROMPT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.THINKING;
import static com.bytechef.component.ai.llm.constant.LLMConstants.USER_PROMPT;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.ai.llm.ChatModel;
import com.bytechef.component.ai.llm.ChatModel.Format;
import com.bytechef.component.ai.llm.ChatModel.ResponseFormat;
import com.bytechef.component.ai.llm.ChatModel.Role;
import com.bytechef.component.ai.llm.converter.JsonSchemaStructuredOutputConverter;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.definition.BaseOutputDefinition.OutputResponse;
import com.bytechef.definition.BaseProperty;
import com.bytechef.platform.ai.util.TokenUsageHolder;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient.CallResponseSpec;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.content.Media;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.client.RestClient;

/**
 * @author Monika Kušter
 * @author Marko Kriskovic
 */
public class ModelUtils {

    /** Metadata-key prefix used by guardrail advisors when stamping telemetry on a {@link ChatResponse}. */
    public static final String GUARDRAIL_METADATA_PREFIX = "guardrail.";

    private ModelUtils() {
    }

    public static @Nullable Object getChatResponse(
        CallResponseSpec callResponseSpec, Parameters parameters, Context context) {

        return getChatResponse(callResponseSpec, parameters, true, context);
    }

    public static @Nullable Object getChatResponse(
        CallResponseSpec callResponseSpec, Parameters parameters, boolean responseFormatRequired, Context context) {

        return getChatActionResult(callResponseSpec, parameters, responseFormatRequired, context).response();
    }

    /**
     * Same as {@link #getChatResponse(CallResponseSpec, Parameters, boolean, Context)} but also surfaces every
     * {@code guardrail.*} metadata key stamped on the underlying {@link ChatResponse}.
     */
    public static ChatActionResult getChatActionResult(
        CallResponseSpec callResponseSpec, Parameters parameters, boolean responseFormatRequired, Context context) {

        Object response = null;
        Map<String, Object> guardrailMetadata = Map.of();

        try {
            ChatResponse chatResponse = callResponseSpec.chatResponse();

            if (chatResponse != null) {
                captureTokenUsage(chatResponse);

                guardrailMetadata = extractGuardrailMetadata(chatResponse);

                Generation result = chatResponse.getResult();

                if (result != null) {
                    AssistantMessage output = result.getOutput();

                    response = toChatResponse(output.getText(), parameters, responseFormatRequired, context);
                }
            }
        } catch (org.springframework.ai.retry.NonTransientAiException e) {
            String message = e.getMessage();

            if (message == null) {
                throw new ProviderException(e.toString());
            }

            int openBrace = message.indexOf("{");
            int closeBrace = message.lastIndexOf("}");

            if (openBrace >= 0 && closeBrace > openBrace) {
                String providerMessage = extractProviderErrorMessage(
                    message.substring(openBrace, closeBrace + 1), context);

                if (providerMessage != null) {
                    throw new ProviderException(providerMessage);
                }
            }

            throw new ProviderException(message);
        }

        return new ChatActionResult(response, guardrailMetadata);
    }

    private static @Nullable String extractProviderErrorMessage(String errorBody, Context context) {
        try {
            Object errorJson = context.json(json -> json.read(errorBody, new TypeReference<>() {}));

            if (errorJson instanceof Map<?, ?> errorMap) {
                if (errorMap.get("error") instanceof Map<?, ?> nestedErrorMap &&
                    nestedErrorMap.get("message") instanceof String nestedMessage) {

                    return nestedMessage;
                }

                if (errorMap.get("message") instanceof String topLevelMessage) {
                    return topLevelMessage;
                }
            }

            return null;
        } catch (RuntimeException runtimeException) {
            return null;
        }
    }

    public static @Nullable Object toChatResponse(
        @Nullable String text, Parameters parameters, boolean responseFormatRequired, Context context) {

        ResponseFormat responseFormat = TEXT;

        if (responseFormatRequired) {
            responseFormat = parameters.getRequiredFromPath(RESPONSE + "." + RESPONSE_FORMAT, ResponseFormat.class);
        }

        if (text == null || responseFormat == TEXT) {
            return text;
        }

        JsonSchemaStructuredOutputConverter converter = new JsonSchemaStructuredOutputConverter(
            parameters.getFromPath(RESPONSE + "." + RESPONSE_SCHEMA, String.class), context);

        return converter.convert(text);
    }

    /**
     * Extracts every {@code guardrail.*} key from a {@link ChatResponse}'s metadata into an immutable map preserving
     * insertion order.
     */
    public static Map<String, Object> extractGuardrailMetadata(@Nullable ChatResponse chatResponse) {
        if (chatResponse == null) {
            return Map.of();
        }

        ChatResponseMetadata metadata = chatResponse.getMetadata();

        if (metadata.isEmpty()) {
            return Map.of();
        }

        Set<String> keys = metadata.keySet();

        Map<String, Object> extracted = new LinkedHashMap<>();

        for (String key : keys) {
            if (key.startsWith(GUARDRAIL_METADATA_PREFIX)) {
                extracted.put(key, metadata.get(key));
            }
        }

        if (extracted.isEmpty()) {
            return Map.of();
        }

        return Map.copyOf(extracted);
    }

    @SuppressWarnings("unchecked")
    public static <R> List<Option<R>> getEnumOptions(Map<String, R> map) {
        return map.entrySet()
            .stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> (Option<R>) option(entry.getKey(), entry.getValue()))
            .toList();
    }

    public static List<Message> getMessages(Parameters inputParameters, ActionContext actionContext) {
        return getMessages(inputParameters, actionContext, true, true);
    }

    public static List<Message> getMessages(
        Parameters inputParameters, ActionContext actionContext, boolean messageFormatRequired) {

        return getMessages(inputParameters, actionContext, messageFormatRequired, false);
    }

    private static List<Message> getMessages(
        Parameters inputParameters, ActionContext actionContext, boolean messageFormatRequired,
        boolean describeUnsupportedAttachments) {

        List<ChatModel.Message> chatModelMessages = new ArrayList<>();

        if (messageFormatRequired) {
            // code that calls the action often leaves the format out
            Format defaultFormat = inputParameters.containsKey(MESSAGES) ? Format.ADVANCED : Format.SIMPLE;

            String format = Objects.requireNonNullElse(inputParameters.getString(FORMAT), defaultFormat.name());

            if (format.equals(Format.SIMPLE.name())) {
                String userPrompt = inputParameters.getRequiredString(USER_PROMPT);

                ChatModel.Message userMessage = new ChatModel.Message(
                    userPrompt, inputParameters.getList(ATTACHMENTS, FileEntry.class), Role.USER);

                chatModelMessages.add(userMessage);

                String systemPrompt = inputParameters.getString(SYSTEM_PROMPT);

                if (systemPrompt != null && !systemPrompt.isEmpty()) {
                    ChatModel.Message systeMMessage = new ChatModel.Message(systemPrompt, null, Role.SYSTEM);

                    chatModelMessages.add(systeMMessage);
                }
            } else {
                chatModelMessages = inputParameters.getList(MESSAGES, new TypeReference<>() {});
            }
        } else {
            chatModelMessages = inputParameters.getList(MESSAGES, new TypeReference<>() {});
        }

        return new ArrayList<>(
            chatModelMessages.stream()
                .map(
                    chatModelMessage -> createMessage(chatModelMessage, actionContext, describeUnsupportedAttachments))
                .toList());
    }

    /**
     * Creates the message of a user. The content of text files is added to the text, and images are its media.
     */
    public static UserMessage createUserMessage(
        String text, @Nullable List<FileEntry> attachments, ActionContext actionContext) {

        return (UserMessage) createMessage(new ChatModel.Message(text, attachments, Role.USER), actionContext, true);
    }

    public static @Nullable String getReasoningEffort(Parameters inputParameters) {
        if (inputParameters.getBoolean(THINKING, false)) {
            return inputParameters.getString(REASONING_EFFORT, "medium");
        }

        return null;
    }

    public static RestClient.Builder getRestClientBuilder() {
        HttpClientSettings requestFactorySettings = new HttpClientSettings(
            null, null, Duration.of(1, ChronoUnit.MINUTES), Duration.of(5, ChronoUnit.MINUTES), SslBundle.of(null));

        ClientHttpRequestFactory requestFactory = ClientHttpRequestFactoryBuilder.jdk()
            .build(requestFactorySettings);

        return RestClient.builder()
            .requestFactory(requestFactory)
            .requestInterceptor((request, body, execution) -> {
                HttpMethod httpMethod = request.getMethod();
                String methodName = httpMethod.name();
                HttpHeaders httpHeaders = request.getHeaders();

                if (methodName.equalsIgnoreCase("POST") && httpHeaders.getContentLength() == -1) {
                    httpHeaders.setContentLength(body.length);
                }

                return execution.execute(request, body);
            });
    }

    public static OutputResponse output(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        BaseProperty.BaseValueProperty<?> outputSchemaProperty = string();

        if (inputParameters.getFromPath(RESPONSE + "." + RESPONSE_FORMAT, ResponseFormat.class, TEXT) == JSON) {
            if (!inputParameters.containsPath(RESPONSE + "." + RESPONSE_SCHEMA)) {
                return null;
            }

            String responseSchema = inputParameters.getRequiredFromPath(RESPONSE + "." + RESPONSE_SCHEMA, String.class);

            outputSchemaProperty = actionContext.outputSchema(
                outputSchema -> outputSchema.getOutputSchema(responseSchema));
        }

        return OutputResponse.of(outputSchemaProperty);
    }

    private static Message createMessage(
        ChatModel.Message message, ActionContext actionContext, boolean describeUnsupportedAttachments) {

        String messageContent = processText(message.content());

        return switch (message.role()) {
            case ASSISTANT -> new AssistantMessage(messageContent);
            case SYSTEM -> new SystemMessage(messageContent);
//            case TOOL -> new ToolResponseMessage(new ArrayList<>());
            case USER -> {
                List<FileEntry> attachments = message.attachments();
                StringBuilder content = new StringBuilder(messageContent);

                if (attachments == null || attachments.isEmpty()) {
                    yield new UserMessage(messageContent);
                } else {
                    List<Media> media = new ArrayList<>();

                    for (FileEntry attachment : attachments) {
                        String mimeType = attachment.getMimeType();

                        if (mimeType.startsWith("text/")) {
                            content.append("\n");
                            content.append((String) actionContext.file(file -> file.readToString(attachment)));
                        } else if (mimeType.startsWith("image/")) {
                            byte[] attachmentBytes = actionContext.file(file -> file.readAllBytes(attachment));

                            media.add(
                                new Media(
                                    MimeTypeUtils.parseMimeType(mimeType), new ByteArrayResource(attachmentBytes)));
                        } else if (describeUnsupportedAttachments) {
                            content.append("\n");
                            content.append(
                                "[The user attached the file '%s' (%s), which you cannot open.]".formatted(
                                    processText(attachment.getName()), mimeType));
                        } else {
                            throw new IllegalArgumentException("Unsupported attachment type: " + mimeType);
                        }
                    }

                    yield UserMessage.builder()
                        .text(content.toString())
                        .media(media)
                        .build();
                }
            }
        };
    }

    private static void captureTokenUsage(ChatResponse chatResponse) {
        ChatResponseMetadata metadata = chatResponse.getMetadata();

        if (metadata == null) {
            return;
        }

        Usage usage = metadata.getUsage();

        if (usage == null) {
            return;
        }

        TokenUsageHolder.capture(usage.getPromptTokens(), usage.getCompletionTokens());
    }

    private static String processText(String messageContent) {
        // Remove braces to avoid issues with prompt template
        return messageContent.replace("{", " ")
            .replace("}", " ");
    }

    /**
     * Result of a chat-action invocation. Carries the assistant payload and any guardrail telemetry stamped on the
     * underlying {@link ChatResponse}.
     */
    public record ChatActionResult(@Nullable Object response, Map<String, Object> guardrailMetadata) {

        public ChatActionResult {
            guardrailMetadata = guardrailMetadata == null ? Map.of() : Map.copyOf(guardrailMetadata);
        }

        public boolean hasGuardrailMetadata() {
            return !guardrailMetadata.isEmpty();
        }
    }
}

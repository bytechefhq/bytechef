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

package com.bytechef.component.ai.llm;

import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_FORMAT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_SCHEMA;

import com.bytechef.component.ai.llm.advisor.CodeFenceStrippingAdvisor;
import com.bytechef.component.ai.llm.advisor.ContextLoggerAdvisor;
import com.bytechef.component.ai.llm.advisor.JsonSchemaValidationAdvisor;
import com.bytechef.component.ai.llm.converter.JsonSchemaStructuredOutputConverter;
import com.bytechef.component.ai.llm.util.ModelUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.ai.advisor.TextGenerationFirstAdvisor;
import com.bytechef.platform.ai.usage.AiUsageRecordingChatModel;
import com.fasterxml.jackson.annotation.JsonCreator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Flow.Publisher;
import org.jspecify.annotations.Nullable;
import org.reactivestreams.FlowAdapters;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClient.StreamResponseSpec;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.Generation;
import reactor.core.publisher.Flux;

/**
 * @author Marko Kriskovic
 * @author Monika Kušter
 */
@FunctionalInterface
public interface ChatModel {

    enum ResponseFormat {
        TEXT, JSON
    }

    enum Role {
        ASSISTANT, SYSTEM, /* TOOL, */ USER;

        /**
         * Code writes the roles in lower case, as the APIs of the models do.
         */
        @JsonCreator
        public static Role of(String name) {
            return valueOf(name.toUpperCase(Locale.ROOT));
        }
    }

    enum Format {
        SIMPLE, ADVANCED
    }

    org.springframework.ai.chat.model.ChatModel createChatModel(
        Parameters inputParameters, Parameters connectionParameters, boolean responseFormatRequired);

    @Nullable
    default Object getResponse(Parameters inputParameters, Parameters connectionParameters, ActionContext context) {
        return getResponse(inputParameters, connectionParameters, context, true, true);
    }

    @Nullable
    default Object getResponse(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context,
        boolean messageFormatRequired, boolean responseFormatRequired) {

        org.springframework.ai.chat.model.ChatModel chatModel = AiUsageRecordingChatModel.ofCurrentContext(
            createChatModel(inputParameters, connectionParameters, responseFormatRequired), null);

        List<org.springframework.ai.chat.messages.Message> messages = ModelUtils.getMessages(
            inputParameters, context, messageFormatRequired);

        ChatClient.ChatClientRequestSpec chatClientRequestSpec = createPrompt(
            chatModel, inputParameters, responseFormatRequired, true, context);

        ChatClient.CallResponseSpec callResponseSpec = chatClientRequestSpec
            .messages(messages)
            .advisors(new ContextLoggerAdvisor(context), new TextGenerationFirstAdvisor())
            .call();

        return ModelUtils.getChatResponse(callResponseSpec, inputParameters, responseFormatRequired, context);
    }

    default Publisher<?> stream(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        org.springframework.ai.chat.model.ChatModel chatModel = AiUsageRecordingChatModel.ofCurrentContext(
            createChatModel(inputParameters, connectionParameters, true), null);

        List<org.springframework.ai.chat.messages.Message> messages = ModelUtils.getMessages(
            inputParameters, context, true);

        ChatClient.ChatClientRequestSpec chatClientRequestSpec = createPrompt(
            chatModel, inputParameters, true, false, context);

        StreamResponseSpec streamResponseSpec = chatClientRequestSpec
            .messages(messages)
            .advisors(new ContextLoggerAdvisor(context))
            .stream();

        try {
            Flux<String> contentFlux = streamResponseSpec.content();

            return FlowAdapters.toFlowPublisher(contentFlux);
        } catch (Throwable ignoredContent) {
            Flux<?> contentFlux = streamResponseSpec.chatResponse()
                .map(chatResponse -> {
                    Object payload = chatResponse;

                    Generation result = chatResponse.getResult();

                    if (result == null) {
                        return payload;
                    }

                    AssistantMessage output = result.getOutput();

                    String text = output.getText();

                    if (text != null) {
                        payload = text;
                    }

                    return payload;
                });

            return FlowAdapters.toFlowPublisher(contentFlux);
        }
    }

    private ChatClient.ChatClientRequestSpec createPrompt(
        org.springframework.ai.chat.model.ChatModel chatModel, Parameters inputParameters,
        boolean responseFormatRequired, boolean validateStructuredOutput, ActionContext context) {

        ChatClient chatClient = ChatClient.create(chatModel);
        ResponseFormat responseFormat = ResponseFormat.TEXT;

        if (responseFormatRequired) {
            responseFormat = inputParameters.getRequiredFromPath(
                RESPONSE + "." + RESPONSE_FORMAT, ResponseFormat.class);
        }

        if (responseFormat.equals(ResponseFormat.TEXT)) {
            return chatClient.prompt();
        } else {
            JsonSchemaStructuredOutputConverter converter = new JsonSchemaStructuredOutputConverter(
                inputParameters.getFromPath(RESPONSE + "." + RESPONSE_SCHEMA, String.class), context);

            ChatClient.ChatClientRequestSpec chatClientRequestSpec = chatClient.prompt(converter.getFormat());

            if (validateStructuredOutput) {
                chatClientRequestSpec = chatClientRequestSpec.advisors(
                    new JsonSchemaValidationAdvisor(converter.getJsonSchema()),
                    new CodeFenceStrippingAdvisor());
            }

            return chatClientRequestSpec;
        }
    }

    @SuppressFBWarnings("EI")
    record Message(String content, @Nullable List<FileEntry> attachments, Role role) {
    }
}

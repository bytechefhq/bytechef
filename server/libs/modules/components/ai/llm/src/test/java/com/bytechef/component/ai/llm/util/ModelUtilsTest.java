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

import static com.bytechef.component.ai.llm.constant.LLMConstants.REASONING_EFFORT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_FORMAT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_SCHEMA;
import static com.bytechef.component.ai.llm.constant.LLMConstants.THINKING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.llm.ChatModel.ResponseFormat;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClient.CallResponseSpec;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.retry.NonTransientAiException;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ModelUtilsTest {

    private final CallResponseSpec callResponseSpec = mock(CallResponseSpec.class);
    private final Context context = mock(Context.class);
    private final Parameters parameters = mock(Parameters.class);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void beforeEach() {
        Context.Json json = mock(Context.Json.class);

        when(json.read(anyString(), any(TypeReference.class)))
            .thenAnswer(invocation -> JsonUtils.read(invocation.getArgument(0, String.class)));

        when(context.json(any())).thenAnswer(invocation -> {
            Context.ContextFunction<Context.Json, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(json);
        });
    }

    @Test
    void testGetChatResponseExtractsOpenAiStyleErrorMessage() {
        when(callResponseSpec.chatResponse()).thenThrow(
            new NonTransientAiException("HTTP 429 - {\"error\": {\"message\": \"Rate limit reached\"}}"));

        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> ModelUtils.getChatResponse(callResponseSpec, parameters, false, context));

        assertEquals("Rate limit reached", providerException.getMessage());
    }

    @Test
    void testGetChatResponseExtractsMistralStyleErrorMessage() {
        when(callResponseSpec.chatResponse()).thenThrow(
            new NonTransientAiException(
                "HTTP 429 - {\"object\": \"error\", \"message\": \"Requests rate limit exceeded\", \"type\": " +
                    "\"too_many_requests\"}"));

        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> ModelUtils.getChatResponse(callResponseSpec, parameters, false, context));

        assertEquals("Requests rate limit exceeded", providerException.getMessage());
    }

    @Test
    void testGetChatResponseFallsBackToRawMessageOnUnrecognizedErrorShape() {
        String message = "HTTP 422 - {\"detail\": [{\"msg\": \"Field required\"}]}";

        when(callResponseSpec.chatResponse()).thenThrow(new NonTransientAiException(message));

        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> ModelUtils.getChatResponse(callResponseSpec, parameters, false, context));

        assertEquals(message, providerException.getMessage());
    }

    @Test
    void testGetChatResponseFallsBackToRawMessageOnUnparseableBody() {
        String message = "Something failed around {this is not json} entirely";

        when(callResponseSpec.chatResponse()).thenThrow(new NonTransientAiException(message));

        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> ModelUtils.getChatResponse(callResponseSpec, parameters, false, context));

        assertEquals(message, providerException.getMessage());
    }

    @Test
    void testGetReasoningEffortReturnsNullWhenThinkingIsOff() {
        Parameters inputParameters = mock(Parameters.class);

        when(inputParameters.getBoolean(THINKING, false)).thenReturn(false);
        when(inputParameters.getString(REASONING_EFFORT, "medium")).thenReturn("high");

        assertNull(ModelUtils.getReasoningEffort(inputParameters));
    }

    @Test
    void testGetReasoningEffortReturnsTheEffortWhenThinkingIsOn() {
        Parameters inputParameters = mock(Parameters.class);

        when(inputParameters.getBoolean(THINKING, false)).thenReturn(true);
        when(inputParameters.getString(REASONING_EFFORT, "medium")).thenReturn("high");

        assertEquals("high", ModelUtils.getReasoningEffort(inputParameters));
    }

    @Test
    void testGetChatResponseReturnsTheTextForATextResponse() {
        when(parameters.getRequiredFromPath(RESPONSE + "." + RESPONSE_FORMAT, ResponseFormat.class))
            .thenReturn(ResponseFormat.TEXT);

        assertEquals("answer", ModelUtils.toChatResponse("answer", parameters, true, context));
    }

    @Test
    void testGetChatResponseReturnsNullWithoutText() {
        assertNull(ModelUtils.toChatResponse(null, parameters, false, context));
    }

    @Test
    void testGetChatResponseParsesAStructuredResponse() {
        when(parameters.getRequiredFromPath(RESPONSE + "." + RESPONSE_FORMAT, ResponseFormat.class))
            .thenReturn(ResponseFormat.JSON);
        when(parameters.getFromPath(RESPONSE + "." + RESPONSE_SCHEMA, String.class))
            .thenReturn("{\"type\":\"object\",\"properties\":{\"color\":{\"type\":\"string\"}}}");

        assertEquals(
            Map.of("color", "blue"),
            ModelUtils.toChatResponse("{\"color\":\"blue\"}", parameters, true, context));
    }

    @Test
    void testGetMessagesDescribesAnAttachmentTheAgentCannotOpen() {
        FileEntry fileEntry = mock(FileEntry.class);
        Parameters inputParameters = mock(Parameters.class);

        when(fileEntry.getMimeType()).thenReturn("application/pdf");
        when(fileEntry.getName()).thenReturn("invoice.pdf");
        when(inputParameters.getString("format")).thenReturn("SIMPLE");
        when(inputParameters.getRequiredString("userPrompt")).thenReturn("Is this right?");
        when(inputParameters.getList("attachments", FileEntry.class)).thenReturn(List.of(fileEntry));

        List<Message> messages = ModelUtils.getMessages(inputParameters, mock(ActionContext.class));

        Message message = messages.getLast();

        assertEquals(
            "Is this right?\n[The user attached the file 'invoice.pdf' (application/pdf), which you cannot open.]",
            message.getText());

        assertThrows(
            IllegalArgumentException.class,
            () -> ModelUtils.getMessages(inputParameters, mock(ActionContext.class), true));
    }

    @Test
    void testGetMessagesWithoutAFormat() {
        List<Message> promptMessages = ModelUtils.getMessages(
            ParametersFactory.create(Map.of("userPrompt", "Hello")), mock(ActionContext.class));

        assertEquals(List.of(new UserMessage("Hello")), promptMessages);

        List<Message> messages = ModelUtils.getMessages(
            ParametersFactory.create(
                Map.of(
                    "messages",
                    List.of(
                        Map.of("role", "system", "content", "Be kind"), Map.of("role", "USER", "content", "Hello")))),
            mock(ActionContext.class));

        assertEquals(List.of(new SystemMessage("Be kind"), new UserMessage("Hello")), messages);
    }
}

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

package com.bytechef.component.discord.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Configuration;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class DiscordNewAgentMessageTriggerTest {

    private static final Parameters EMPTY_PARAMETERS = MockParametersFactory.create(Map.of());

    private final Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);
    private final FileEntry fileEntry = mock(FileEntry.class);
    private final Http http = mock(Http.class);
    private final Http.Response response = mock(Http.Response.class);
    private final TriggerContext triggerContext = mock(TriggerContext.class);

    @BeforeEach
    void beforeEach() {
        when(triggerContext.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(http.get(anyString())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getStatusCode()).thenReturn(200);
        when(response.getBody(FileEntry.class)).thenReturn(fileEntry);
    }

    @Test
    void testWebhookEnableAcceptsAGoodToken() {
        mockApplication(3);

        assertEquals(new WebhookEnableOutput(Map.of(), null), webhookEnable());

        verify(http).get("/applications/@me");
    }

    @Test
    void testWebhookEnableAcceptsARecommendationOfTwoShards() {
        mockApplication(2_499);

        assertEquals(new WebhookEnableOutput(Map.of(), null), webhookEnable());
    }

    @Test
    void testWebhookEnableFailsForABotInTooManyServers() {
        mockApplication(2_500);

        ProviderException providerException = assertThrows(ProviderException.class, this::webhookEnable);

        assertEquals(
            "This Discord bot is in too many servers for ByteChef: Discord asks it to split its connection, and " +
                "ByteChef does not support that.",
            providerException.getMessage());
    }

    @Test
    void testWebhookEnableFailsForABadToken() {
        when(executor.execute()).thenThrow(new ProviderException(401, "401: Unauthorized"));

        ProviderException providerException = assertThrows(ProviderException.class, this::webhookEnable);

        assertEquals("Discord does not accept the bot token of this connection.", providerException.getMessage());
    }

    @Test
    void testWebhookEnableKeepsAnotherFailure() {
        ProviderException unavailableException = new ProviderException(503, "unavailable");

        when(executor.execute()).thenThrow(unavailableException);

        assertSame(unavailableException, assertThrows(ProviderException.class, this::webhookEnable));
    }

    @Test
    void testWebhookValidateAlwaysRejects() {
        assertEquals(
            WebhookValidateResponse.unauthorized(),
            DiscordNewAgentMessageTrigger.webhookValidate(EMPTY_PARAMETERS, null, null, null, null, triggerContext));
    }

    @Test
    void testWebhookRequestDownloadsAttachments() {
        Map<String, Object> request = webhookRequest(
            "Look",
            List.of(
                createAttachment("https://cdn.discordapp.com/attachments/1/2/a.png?ex=1", "a.png", 10),
                createAttachment("https://media.discordapp.net/attachments/1/2/b.png", "b.png", 10),
                createAttachment("https://example.com/c.png", "c.png", 10),
                createAttachment("https://cdn.discordapp.com/attachments/1/2/d.png", "d.png", 26L * 1024 * 1024)));

        assertEquals("Look", request.get("message"));
        assertEquals(List.of(fileEntry, fileEntry), request.get("attachments"));

        verify(http).get("https://cdn.discordapp.com/attachments/1/2/a.png?ex=1");
        verify(http).get("https://media.discordapp.net/attachments/1/2/b.png");
        verify(http, never()).get("https://example.com/c.png");
        verify(http, never()).get("https://cdn.discordapp.com/attachments/1/2/d.png");

        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor = ArgumentCaptor.forClass(
            ConfigurationBuilder.class);

        verify(executor, times(2)).configuration(configurationBuilderArgumentCaptor.capture());

        for (ConfigurationBuilder configurationBuilder : configurationBuilderArgumentCaptor.getAllValues()) {
            Configuration configuration = configurationBuilder.build();

            assertTrue(configuration.isDisableAuthorization());
        }
    }

    @Test
    void testWebhookRequestUsesAPlaceholderForAFileWithoutText() {
        Map<String, Object> request = webhookRequest(
            "", List.of(createAttachment("https://cdn.discordapp.com/attachments/1/2/a.png", "a.png", 10)));

        assertEquals("[file: a.png]", request.get("message"));
    }

    @Test
    void testWebhookRequestReturnsNoAttachmentsForPlainText() {
        assertEquals(
            Map.of(
                "conversationId", "c1", "message", "Hello", "messageId", "m1", "personId", "p1", "personName", "Ana",
                "attachments", List.of()),
            webhookRequest("Hello", List.of()));

        verify(http, never()).get(anyString());
    }

    private static Map<String, Object> createAttachment(String url, String filename, long size) {
        return Map.of("url", url, "filename", filename, "content_type", "image/png", "size", size);
    }

    private void mockApplication(int guildCount) {
        when(response.getBody(any(TypeReference.class))).thenReturn(
            Map.of("id", "1", "approximate_guild_count", guildCount));
    }

    private WebhookEnableOutput webhookEnable() {
        return DiscordNewAgentMessageTrigger.webhookEnable(
            EMPTY_PARAMETERS, EMPTY_PARAMETERS, "https://bytechef.test/webhooks/1", "1", triggerContext);
    }

    private Map<String, Object> webhookRequest(String message, List<Map<String, Object>> attachments) {
        Map<String, Object> content = new HashMap<>();

        content.put("conversationId", "c1");
        content.put("message", message);
        content.put("messageId", "m1");
        content.put("personId", "p1");
        content.put("personName", "Ana");
        content.put("attachments", attachments);

        WebhookBody webhookBody = mock(WebhookBody.class);

        when(webhookBody.getContent(any(TypeReference.class))).thenReturn(content);

        return DiscordNewAgentMessageTrigger.webhookRequest(
            EMPTY_PARAMETERS, EMPTY_PARAMETERS, null, null, webhookBody, null, EMPTY_PARAMETERS, triggerContext);
    }
}

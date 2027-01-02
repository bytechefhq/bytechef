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

package com.bytechef.platform.webhook.executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.bytechef.component.definition.TriggerDefinition.WebhookBody.ContentType;
import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.component.trigger.WebhookRequest.WebhookBodyImpl;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class WebhookDeliveryIdResolverTest {

    private static final Supplier<Map<String, ?>> NO_PARAMETERS = () -> fail("Parameters must not be read");

    @ParameterizedTest(name = "{0}")
    @MethodSource("services")
    void testResolveFindsTheDocumentedId(
        String service, WebhookDeliveryId webhookDeliveryId, WebhookRequest webhookRequest, String expectedId) {

        assertThat(WebhookDeliveryIdResolver.resolve(webhookDeliveryId, webhookRequest, NO_PARAMETERS))
            .contains(expectedId);
    }

    @Test
    void testResolveComparesHeaderNamesWithoutRegardToCase() {
        WebhookRequest webhookRequest = requestWithHeaders(Map.of("x-shopify-webhook-id", List.of("abc")));

        assertThat(
            WebhookDeliveryIdResolver.resolve(
                WebhookDeliveryId.header("X-Shopify-Webhook-Id"), webhookRequest, NO_PARAMETERS))
                    .contains("abc");
    }

    @Test
    void testResolveTakesTheFirstValueOfAHeader() {
        WebhookRequest webhookRequest = requestWithHeaders(Map.of("webhook-id", List.of("first", "second")));

        assertThat(
            WebhookDeliveryIdResolver.resolve(WebhookDeliveryId.header("webhook-id"), webhookRequest, NO_PARAMETERS))
                .contains("first");
    }

    @Test
    void testResolveTrimsTheId() {
        assertThat(resolveBodyId(Map.of("id", " abc "))).contains("abc");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\u0000abc\u0000", "\nabc\r\n", "\tabc\t"
    })
    void testResolveTrimsControlCharactersAroundTheId(String id) {
        assertThat(resolveBodyId(Map.of("id", id))).contains("abc");
        assertThat(resolveHeaderId(id)).contains("abc");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a\u0000bc", "a\nbc", "a\tbc", "abc\u007f", "\u0085abc"
    })
    void testResolveFindsNoIdInAValueWithAControlCharacter(String id) {
        assertThat(resolveBodyId(Map.of("id", id))).isEmpty();
        assertThat(resolveHeaderId(id)).isEmpty();
    }

    @Test
    void testResolveAcceptsAnIdOf255Characters() {
        String id = "a".repeat(255);

        assertThat(resolveBodyId(Map.of("id", id))).contains(id);
    }

    @Test
    void testResolveRejectsAnIdOf256Characters() {
        assertThat(resolveBodyId(Map.of("id", "a".repeat(256)))).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("wholeNumbers")
    void testResolveWritesWholeNumbersAsPlainDigits(Number number, String expectedId) {
        assertThat(resolveBodyId(Map.of("id", number))).contains(expectedId);
    }

    @ParameterizedTest
    @MethodSource("unusableValues")
    void testResolveFindsNoIdInAnUnusableValue(Object value) {
        assertThat(resolveBodyId(Map.of("id", value))).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("bodiesWithoutProperties")
    void testResolveFindsNoIdInABodyWithoutProperties(@Nullable Object content) {
        WebhookBodyImpl body =
            content == null ? null : new WebhookBodyImpl(content, ContentType.RAW, "text/plain", null);

        assertThat(
            WebhookDeliveryIdResolver.resolve(
                WebhookDeliveryId.bodyProperty("id"), request(Map.of(), body), NO_PARAMETERS))
                    .isEmpty();
    }

    @Test
    void testResolveFindsNoIdWhenTheHeaderIsMissing() {
        WebhookRequest webhookRequest = requestWithHeaders(Map.of("other", List.of("abc")));

        assertThat(
            WebhookDeliveryIdResolver.resolve(WebhookDeliveryId.header("webhook-id"), webhookRequest, NO_PARAMETERS))
                .isEmpty();
    }

    @Test
    void testResolveFindsNoIdWhenTheHeaderHasNoValue() {
        WebhookRequest webhookRequest = requestWithHeaders(Map.of("webhook-id", List.of()));

        assertThat(
            WebhookDeliveryIdResolver.resolve(WebhookDeliveryId.header("webhook-id"), webhookRequest, NO_PARAMETERS))
                .isEmpty();
    }

    @Test
    void testResolveReadsTheHeaderNamedByATriggerParameter() {
        WebhookRequest webhookRequest = requestWithHeaders(Map.of("Webhook-Id", List.of("abc")));

        assertThat(
            WebhookDeliveryIdResolver.resolve(
                WebhookDeliveryId.headerNamedBy("deliveryIdHeader"), webhookRequest,
                () -> Map.of("deliveryIdHeader", " webhook-id ")))
                    .contains("abc");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void testResolveFindsNoIdWhenTheHeaderIsNotNamed(@Nullable String headerName) {
        WebhookRequest webhookRequest = requestWithHeaders(Map.of("webhook-id", List.of("abc")));
        Map<String, ?> parameters = headerName == null ? Map.of() : Map.of("deliveryIdHeader", headerName);

        assertThat(
            WebhookDeliveryIdResolver.resolve(
                WebhookDeliveryId.headerNamedBy("deliveryIdHeader"), webhookRequest, () -> parameters))
                    .isEmpty();
    }

    private static Stream<Arguments> bodiesWithoutProperties() {
        return Stream.of(arguments((Object) null), arguments(List.of(Map.of("id", "abc"))), arguments("id=abc"));
    }

    private static WebhookRequest request(Map<String, List<String>> headers, @Nullable WebhookBodyImpl body) {
        return new WebhookRequest(headers, Map.of(), body, WebhookMethod.POST);
    }

    private static WebhookRequest requestWithBody(Map<String, ?> content) {
        return request(Map.of(), new WebhookBodyImpl(content, ContentType.JSON, "application/json", null));
    }

    private static WebhookRequest requestWithHeaders(Map<String, List<String>> headers) {
        return request(headers, null);
    }

    private static Optional<String> resolveBodyId(Map<String, ?> content) {
        return WebhookDeliveryIdResolver.resolve(
            WebhookDeliveryId.bodyProperty("id"), requestWithBody(content), NO_PARAMETERS);
    }

    private static Optional<String> resolveHeaderId(String id) {
        return WebhookDeliveryIdResolver.resolve(
            WebhookDeliveryId.header("webhook-id"), requestWithHeaders(Map.of("webhook-id", List.of(id))),
            NO_PARAMETERS);
    }

    private static Stream<Arguments> services() {
        return Stream.of(
            arguments(
                "GitLab", WebhookDeliveryId.header("webhook-id"),
                requestWithHeaders(Map.of("webhook-id", List.of("f5e5f430-f57b-4e6e-9fac-d9128cd7232f"))),
                "f5e5f430-f57b-4e6e-9fac-d9128cd7232f"),
            arguments(
                "Shopify", WebhookDeliveryId.header("X-Shopify-Webhook-Id"),
                requestWithHeaders(Map.of("X-Shopify-Webhook-Id", List.of("b54557e4-bdd9-4b37-8a5f-bf7d70bcd043"))),
                "b54557e4-bdd9-4b37-8a5f-bf7d70bcd043"),
            arguments(
                "Jira", WebhookDeliveryId.header("X-Atlassian-Webhook-Identifier"),
                requestWithHeaders(Map.of("X-Atlassian-Webhook-Identifier", List.of("8d6b4c2a-1f0e"))),
                "8d6b4c2a-1f0e"),
            arguments(
                "Stripe", WebhookDeliveryId.bodyProperty("id"),
                requestWithBody(Map.of("id", "evt_1NG8Du2eZvKYlo2CUI79vXWy", "object", "event")),
                "evt_1NG8Du2eZvKYlo2CUI79vXWy"),
            arguments(
                "Telegram", WebhookDeliveryId.bodyProperty("update_id"),
                requestWithBody(Map.of("update_id", 123456789)), "123456789"),
            arguments(
                "Slack", WebhookDeliveryId.bodyProperty("event_id"),
                requestWithBody(Map.of("event_id", "Ev08MFMKH6", "type", "event_callback")), "Ev08MFMKH6"));
    }

    private static Stream<Arguments> unusableValues() {
        return Stream.of(
            arguments(""), arguments("  "), arguments(true), arguments(Map.of("id", "abc")),
            arguments(List.of("abc")), arguments(1.5), arguments(1.23456789E8), arguments(new BigDecimal("12")));
    }

    private static Stream<Arguments> wholeNumbers() {
        return Stream.of(
            arguments(123456789, "123456789"), arguments(9007199254740993L, "9007199254740993"),
            arguments(new BigInteger("92233720368547758070"), "92233720368547758070"));
    }
}

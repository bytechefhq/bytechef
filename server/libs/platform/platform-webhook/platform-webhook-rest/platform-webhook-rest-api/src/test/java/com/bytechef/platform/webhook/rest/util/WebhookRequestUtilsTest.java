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

package com.bytechef.platform.webhook.rest.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartHttpServletRequest;
import org.springframework.mock.web.MockPart;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WebhookRequestUtilsTest {

    private final TempFileStorage tempFileStorage = mock(TempFileStorage.class);

    @Test
    void testJsonBodyIsParsed() throws Exception {
        WebhookRequest webhookRequest = getWebhookRequest("application/json", "{\"orderId\": 1001}");

        assertThat(webhookRequest.body()
            .getContent()).isEqualTo(Map.of("orderId", 1001));
    }

    @Test
    void testEmptyJsonBodyIsTreatedAsNoBody() throws Exception {
        WebhookRequest webhookRequest = getWebhookRequest("application/json", "");

        assertThat(webhookRequest.body()).isNull();
    }

    @Test
    void testBlankJsonBodyIsTreatedAsNoBody() throws Exception {
        WebhookRequest webhookRequest = getWebhookRequest("application/json; charset=utf-8", "  \n ");

        assertThat(webhookRequest.body()).isNull();
    }

    @Test
    void testMalformedJsonBodyIsRejectedAsInvalidArgument() {
        assertThatThrownBy(() -> getWebhookRequest("application/json", "{\"orderId\": "))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageStartingWith("Invalid JSON request body");
    }

    @Test
    void testEmptyXmlBodyIsTreatedAsNoBody() throws Exception {
        WebhookRequest webhookRequest = getWebhookRequest("application/xml", "");

        assertThat(webhookRequest.body()).isNull();
    }

    @Test
    void testMalformedXmlBodyIsRejectedAsInvalidArgument() {
        assertThatThrownBy(() -> getWebhookRequest("application/xml", "<order><id>1001</order>"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageStartingWith("Invalid XML request body");
    }

    @Test
    void testMultipartTextPartUpToOneMegabyteIsRead() throws Exception {
        String text = "a".repeat(1024 * 1024);

        WebhookRequest webhookRequest = getMultipartWebhookRequest(new MockPart("note", text.getBytes()));

        assertThat(webhookRequest.body()
            .getContent()).isEqualTo(Map.of("note", text));
    }

    @Test
    void testMultipartTextPartOverOneMegabyteIsRejectedAsTooLarge() {
        MockPart mockPart = new MockPart("note", new byte[1024 * 1024 + 1]);

        assertThatThrownBy(() -> getMultipartWebhookRequest(mockPart))
            .isInstanceOf(MaxUploadSizeExceededException.class);
    }

    @Test
    void testFormUrlEncodedQueryParametersAreDecoded() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = getFormHttpServletRequest(
            "note=a%20b&user%20id=1&full+name=Ana+B");

        mockHttpServletRequest.addParameter("note", "a b");
        mockHttpServletRequest.addParameter("user id", "1");
        mockHttpServletRequest.addParameter("full name", "Ana B");
        mockHttpServletRequest.addParameter("city", "Novi Sad");

        WebhookRequest webhookRequest = WebhookRequestUtils.getWebhookRequest(mockHttpServletRequest, tempFileStorage);

        assertThat(webhookRequest.parameters()).isEqualTo(
            Map.of("note", List.of("a b"), "user id", List.of("1"), "full name", List.of("Ana B")));
        assertThat(webhookRequest.body()
            .getContent()).isEqualTo(Map.of("city", "Novi Sad"));
    }

    @Test
    void testFormUrlEncodedFieldAlsoInQueryStaysInBody() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = getFormHttpServletRequest("source=query");

        mockHttpServletRequest.addParameter("source", "query", "body");

        WebhookRequest webhookRequest = WebhookRequestUtils.getWebhookRequest(mockHttpServletRequest, tempFileStorage);

        assertThat(webhookRequest.parameters()).isEqualTo(Map.of("source", List.of("query")));
        assertThat(webhookRequest.body()
            .getContent()).isEqualTo(Map.of("source", "body"));
    }

    @Test
    void testFormUrlEncodedRepeatedAndEmptyQueryParametersAreKept() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = getFormHttpServletRequest("tag=a&tag=b&empty=&flag");

        mockHttpServletRequest.addParameter("tag", "a", "b", "c", "d");
        mockHttpServletRequest.addParameter("empty", "");
        mockHttpServletRequest.addParameter("flag", "");

        WebhookRequest webhookRequest = WebhookRequestUtils.getWebhookRequest(mockHttpServletRequest, tempFileStorage);

        assertThat(webhookRequest.parameters()).isEqualTo(
            Map.of("tag", List.of("a", "b"), "empty", List.of(""), "flag", List.of("")));
        assertThat(webhookRequest.body()
            .getContent()).isEqualTo(Map.of("tag", List.of("c", "d")));
    }

    @Test
    void testFormUrlEncodedWithoutQueryHasNoParameters() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = getFormHttpServletRequest(null);

        mockHttpServletRequest.addParameter("city", "Novi Sad");

        WebhookRequest webhookRequest = WebhookRequestUtils.getWebhookRequest(mockHttpServletRequest, tempFileStorage);

        assertThat(webhookRequest.parameters()).isEmpty();
        assertThat(webhookRequest.body()
            .getContent()).isEqualTo(Map.of("city", "Novi Sad"));
    }

    /**
     * The caller adds the parameters as the servlet container does: decoded, query string values first.
     */
    private static MockHttpServletRequest getFormHttpServletRequest(@Nullable String queryString) {
        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("POST", "/webhooks/id");

        mockHttpServletRequest.setContentType("application/x-www-form-urlencoded");
        mockHttpServletRequest.setQueryString(queryString);

        return mockHttpServletRequest;
    }

    private WebhookRequest getMultipartWebhookRequest(MockPart mockPart) throws Exception {
        MockMultipartHttpServletRequest mockMultipartHttpServletRequest = new MockMultipartHttpServletRequest();

        mockMultipartHttpServletRequest.setContentType("multipart/form-data; boundary=test");
        mockMultipartHttpServletRequest.addPart(mockPart);

        return WebhookRequestUtils.getWebhookRequest(mockMultipartHttpServletRequest, tempFileStorage);
    }

    private WebhookRequest getWebhookRequest(String contentType, String content) throws Exception {
        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("POST", "/webhooks/id");

        mockHttpServletRequest.setContentType(contentType);
        mockHttpServletRequest.setContent(content.getBytes(StandardCharsets.UTF_8));

        return WebhookRequestUtils.getWebhookRequest(mockHttpServletRequest, tempFileStorage);
    }
}

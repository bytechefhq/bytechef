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

package com.bytechef.messaging.commons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Configuration;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import com.bytechef.messaging.commons.AttachmentUtils.Attachment;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockContextSetupExtension.class)
class AttachmentUtilsTest {

    private static final String URL = "https://media.example.com/1";

    private final FileEntry fileEntry = mock(FileEntry.class);

    @Test
    void testDownloadUsesTheConnectionAuthorization(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ContextFunction<Http, Executor>> httpFunctionArgumentCaptor,
        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor) {

        when(mockedHttp.get(URL)).thenReturn(mockedExecutor);
        when(mockedResponse.getStatusCode()).thenReturn(200);
        when(mockedResponse.getBody(FileEntry.class)).thenReturn(fileEntry);

        assertEquals(Optional.of(fileEntry), download(URL, mockedContext));

        Configuration configuration = getConfiguration(configurationBuilderArgumentCaptor.getValue());

        assertEquals(Http.ResponseType.BINARY, configuration.getResponseType());
        assertEquals("photo.jpg", configuration.getFilename());
        assertFalse(configuration.isDisableAuthorization());
        assertFalse(configuration.isFollowRedirect());
    }

    @Test
    void testRedirectIsFollowedWithoutTheAuthorization(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ContextFunction<Http, Executor>> httpFunctionArgumentCaptor,
        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor) {

        when(mockedHttp.get(anyString())).thenReturn(mockedExecutor);
        when(mockedResponse.getStatusCode()).thenReturn(307, 200);
        when(mockedResponse.getFirstHeader("location")).thenReturn("https://cdn.example.net/signed");
        when(mockedResponse.getBody(FileEntry.class)).thenReturn(fileEntry);

        assertEquals(Optional.of(fileEntry), download(URL, mockedContext));

        verify(mockedHttp).get("https://cdn.example.net/signed");

        List<ConfigurationBuilder> configurationBuilders = configurationBuilderArgumentCaptor.getAllValues();

        assertFalse(getConfiguration(configurationBuilders.getFirst()).isDisableAuthorization());
        assertTrue(getConfiguration(configurationBuilders.getLast()).isDisableAuthorization());
    }

    @Test
    void testCredentialsAreNotSentToOtherHosts(TriggerContext mockedContext, Http mockedHttp) {
        for (String url : List.of(
            "https://evil.example.org/1", "http://media.example.com/1", "file:///etc/passwd", "not a url")) {

            assertEquals(Optional.empty(), download(url, mockedContext));
        }

        verify(mockedHttp, never()).get(anyString());
    }

    @Test
    void testAFailedDownloadDoesNotFailTheMessage(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        when(mockedHttp.get(URL)).thenReturn(mockedExecutor);
        when(mockedResponse.getStatusCode()).thenReturn(404);

        assertEquals(Optional.empty(), download(URL, mockedContext));

        when(mockedExecutor.execute()).thenThrow(new ProviderException(401, "401: expired"));

        assertEquals(Optional.empty(), download(URL, mockedContext));
    }

    @Test
    void testALoginPageIsNotPassedOnAsTheFile(
        TriggerContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        when(mockedHttp.get(URL)).thenReturn(mockedExecutor);
        when(mockedResponse.getStatusCode()).thenReturn(200);
        when(mockedResponse.getFirstHeader("content-type")).thenReturn("text/html; charset=utf-8");
        when(mockedResponse.getBody(FileEntry.class)).thenReturn(fileEntry);

        assertEquals(Optional.empty(), download(URL, mockedContext));
    }

    @Test
    void testPlaceholder() {
        assertEquals("[image]", AttachmentUtils.getPlaceholder("image", null));
        assertEquals("[document: a.pdf]", AttachmentUtils.getPlaceholder("document", "a.pdf"));
    }

    @Test
    void testFilename() {
        assertEquals("a_b.pdf", AttachmentUtils.getFilename("a/b.pdf", "document", null));
        assertEquals("image.jpg", AttachmentUtils.getFilename(null, "image", "image/jpeg"));
        assertEquals("voice.ogg", AttachmentUtils.getFilename("voice", "voice", "audio/ogg; codecs=opus"));
        assertNull(AttachmentUtils.getFilename("report", "document", "application/x-unknown"));
    }

    @Test
    void testTooLarge() {
        assertTrue(AttachmentUtils.isTooLarge(26 * 1024 * 1024));
        assertFalse(AttachmentUtils.isTooLarge(1024));
        assertFalse(AttachmentUtils.isTooLarge(null));
    }

    private static Optional<FileEntry> download(String url, TriggerContext triggerContext) {
        return AttachmentUtils.download(
            new Attachment(url, "photo.jpg", "image/jpeg"), "media.example.com"::equals, true, triggerContext);
    }

    private static Configuration getConfiguration(ConfigurationBuilder configurationBuilder) {
        return configurationBuilder.build();
    }
}

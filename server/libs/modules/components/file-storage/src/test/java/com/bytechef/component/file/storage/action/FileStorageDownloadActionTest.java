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

package com.bytechef.component.file.storage.action;

import static com.bytechef.component.file.storage.constant.FileStorageConstants.FILENAME;
import static com.bytechef.component.file.storage.constant.FileStorageConstants.URL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Event;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Configuration;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.Context.Http.ResponseType;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockContextSetupExtension.class)
public class FileStorageDownloadActionTest {

    private static final String FILE_URL = "https://example.com/report.pdf";

    private final Parameters mockedParameters = MockParametersFactory.create(
        Map.of(FILENAME, "report.pdf", URL, FILE_URL));

    @Test
    void testPerformStoresTheResponseUnderTheGivenFilename(
        ActionContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor) {

        FileEntry mockedFileEntry = mock(FileEntry.class);

        when(mockedHttp.get(FILE_URL)).thenReturn(mockedExecutor);
        when(mockedExecutor.header("Accept-Encoding", "identity")).thenReturn(mockedExecutor);
        when(mockedResponse.getStatusCode()).thenReturn(200);
        when(mockedResponse.getBody(FileEntry.class)).thenReturn(mockedFileEntry);

        FileEntry fileEntry = FileStorageDownloadAction.perform(mockedParameters, mockedParameters, mockedContext);

        assertSame(mockedFileEntry, fileEntry);

        ConfigurationBuilder configurationBuilder = configurationBuilderArgumentCaptor.getValue();

        Configuration configuration = configurationBuilder.build();

        assertEquals("report.pdf", configuration.getFilename());
        assertEquals(ResponseType.BINARY, configuration.getResponseType());
        assertTrue(configuration.isFollowRedirect());
        assertFalse(configuration.isFollowAllRedirects());

        IntConsumer progressListener = configuration.getProgressListener();

        assertNotNull(progressListener);

        progressListener.accept(40);

        ArgumentCaptor<Consumer<Event>> eventConsumerArgumentCaptor = ArgumentCaptor.captor();

        verify(mockedContext).event(eventConsumerArgumentCaptor.capture());

        Event mockedEvent = mock(Event.class);
        Consumer<Event> eventConsumer = eventConsumerArgumentCaptor.getValue();

        eventConsumer.accept(mockedEvent);

        verify(mockedEvent).publishActionProgressEvent(40);
    }

    @Test
    void testPerformFailsWhenTheServerReturnsAnErrorStatus(
        ActionContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        when(mockedHttp.get(FILE_URL)).thenReturn(mockedExecutor);
        when(mockedExecutor.header("Accept-Encoding", "identity")).thenReturn(mockedExecutor);
        when(mockedResponse.getStatusCode()).thenReturn(404);

        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> FileStorageDownloadAction.perform(mockedParameters, mockedParameters, mockedContext));

        assertEquals("Server returned responseCode=404", exception.getMessage());
    }
}

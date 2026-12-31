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

package com.bytechef.platform.component.context;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.exception.HttpResponseTooLargeException;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.http.HttpHeaders;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.context.ApplicationContext;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class HttpClientExecutorBinaryResponseTest {

    private static final FileEntry STORED_FILE_ENTRY = new FileEntry("download.bin", "file://stored");

    private ActionContext context;
    private HttpClientExecutor httpClientExecutor;
    private TempFileStorage tempFileStorage;

    @BeforeEach
    void beforeEach() {
        ApplicationContext applicationContext = Mockito.mock(ApplicationContext.class);

        context = Mockito.mock(ActionContext.class);
        tempFileStorage = Mockito.mock(TempFileStorage.class);

        ApplicationProperties.Component.Http httpProperties = new ApplicationProperties.Component.Http();

        httpProperties.setAllowedPrivateHosts(List.of("127.0.0.0/8", "::1/128"));

        httpClientExecutor = new HttpClientExecutor(applicationContext, httpProperties, tempFileStorage);
    }

    @Test
    @DisplayName("Should stop reading a body that an upstream drips forever when the calling thread is interrupted")
    @Timeout(30)
    void testInterruptStopsReadingADrippingBinaryBody() throws Exception {
        HttpServer httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        CountDownLatch dripStarted = new CountDownLatch(1);
        CountDownLatch dripEnded = new CountDownLatch(1);

        httpServer.createContext("/drip", exchange -> {
            exchange.sendResponseHeaders(200, 0);

            try (OutputStream outputStream = exchange.getResponseBody()) {
                while (true) {
                    outputStream.write('x');
                    outputStream.flush();

                    dripStarted.countDown();

                    Thread.sleep(50);
                }
            } catch (IOException | InterruptedException exception) {
                dripEnded.countDown();
            }
        });

        httpServer.start();

        Mockito.when(tempFileStorage.storeFileContent(Mockito.anyString(), Mockito.any(InputStream.class)))
            .thenAnswer(invocation -> {
                Path spoolPath = Files.createTempFile("drip-spool", ".tmp");

                try {
                    Files.copy(
                        invocation.<InputStream>getArgument(1), spoolPath, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(spoolPath);
                }

                return null;
            });

        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<Object> completed = new AtomicReference<>();

        String url = "http://127.0.0.1:" + httpServer.getAddress()
            .getPort() + "/drip";

        Thread readerThread = new Thread(() -> {
            try {
                completed.set(
                    httpClientExecutor.execute(
                        url, new HashMap<>(), new HashMap<>(), null,
                        Http.Configuration.newConfiguration()
                            .responseType(Http.ResponseType.BINARY)
                            .build(),
                        Http.RequestMethod.GET, "componentName", 1, "componentOperationName", null,
                        Mockito.mock(ActionContext.class), new ConnectionValueMasker(null)));
            } catch (Exception exception) {
                failure.set(exception);
            }
        });

        try {
            readerThread.start();

            assertTrue(dripStarted.await(5, TimeUnit.SECONDS), "the upstream started dripping");

            readerThread.join(1_000);

            assertTrue(readerThread.isAlive(), "a dripping body keeps the read going: no timeout covers it");

            readerThread.interrupt();
            readerThread.join(5_000);

            assertFalse(readerThread.isAlive(), "the read stopped on interrupt");
            assertNull(completed.get());
            assertNotNull(failure.get());

            Throwable cause = failure.get();

            while (cause.getCause() != null && !(cause instanceof InterruptedException)) {
                cause = cause.getCause();
            }

            assertInstanceOf(InterruptedException.class, cause);
            assertTrue(dripEnded.await(5, TimeUnit.SECONDS), "the upstream connection was closed");
        } finally {
            readerThread.interrupt();

            httpServer.stop(0);
        }
    }

    @Test
    @DisplayName("Should store a binary body exactly at the limit")
    void testBinaryBodyAtTheLimitIsStored() {
        Http.Configuration configuration = Http.responseType(Http.ResponseType.BINARY)
            .filename("download.bin")
            .maxResponseBytes(4)
            .build();

        ByteArrayOutputStream storedBytes = stubStoreCopyingTheStream();

        HttpResponse<Object> httpResponse = binaryHttpResponse(new ByteArrayInputStream(new byte[] {
            1, 2, 3, 4
        }));

        Http.Response response = httpClientExecutor.handleResponse(
            httpResponse, configuration, context, new ConnectionValueMasker(null));

        FileEntryImpl resultFileEntry = response.getBody(FileEntryImpl.class);

        assertEquals("file://stored", resultFileEntry.getUrl());
        assertEquals(4, storedBytes.size());

        Mockito.verify(tempFileStorage, Mockito.never())
            .deleteFile(Mockito.any());
    }

    @Test
    @DisplayName("Should stop reading past the limit, close the upstream, delete the spool and throw")
    void testBinaryBodyOverTheLimitIsAbortedAndTheUpstreamClosed() {
        Http.Configuration configuration = Http.responseType(Http.ResponseType.BINARY)
            .filename("download.bin")
            .maxResponseBytes(4)
            .build();

        ByteArrayOutputStream storedBytes = stubStoreCopyingTheStream();

        CloseTrackingInputStream upstream = new CloseTrackingInputStream(new byte[] {
            1, 2, 3, 4, 5, 6, 7, 8
        });

        HttpResponse<Object> httpResponse = binaryHttpResponse(upstream);

        HttpResponseTooLargeException exception = assertThrows(
            HttpResponseTooLargeException.class,
            () -> httpClientExecutor.handleResponse(
                httpResponse, configuration, context, new ConnectionValueMasker(null)));

        assertEquals(4, exception.getMaxResponseBytes());
        assertTrue(upstream.isClosed());
        assertTrue(storedBytes.size() <= 4);

        Mockito.verify(tempFileStorage)
            .deleteFile(STORED_FILE_ENTRY);
    }

    @Test
    @DisplayName("Should still throw the size error when deleting the oversized spool fails")
    void testDeleteFailureOfAnOversizedSpoolStillThrowsTooLarge() {
        Http.Configuration configuration = Http.responseType(Http.ResponseType.BINARY)
            .filename("download.bin")
            .maxResponseBytes(4)
            .build();

        stubStoreCopyingTheStream();

        IllegalStateException deleteFailure = new IllegalStateException("storage down");

        Mockito.doThrow(deleteFailure)
            .when(tempFileStorage)
            .deleteFile(STORED_FILE_ENTRY);

        HttpResponse<Object> httpResponse = binaryHttpResponse(new ByteArrayInputStream(new byte[16]));

        HttpResponseTooLargeException exception = assertThrows(
            HttpResponseTooLargeException.class,
            () -> httpClientExecutor.handleResponse(
                httpResponse, configuration, context, new ConnectionValueMasker(null)));

        assertEquals(List.of(deleteFailure), List.of(exception.getSuppressed()));
    }

    @Test
    @DisplayName("Should not limit a binary body when no maximum is set")
    void testBinaryBodyWithoutALimitIsStoredWhole() {
        Http.Configuration configuration = Http.responseType(Http.ResponseType.BINARY)
            .filename("download.bin")
            .build();

        ByteArrayOutputStream storedBytes = stubStoreCopyingTheStream();

        HttpResponse<Object> httpResponse = binaryHttpResponse(new ByteArrayInputStream(new byte[65536]));

        httpClientExecutor.handleResponse(
            httpResponse, configuration, context, new ConnectionValueMasker(null));

        assertEquals(65536, storedBytes.size());
    }

    private ByteArrayOutputStream stubStoreCopyingTheStream() {
        ByteArrayOutputStream storedBytes = new ByteArrayOutputStream();

        Mockito.when(tempFileStorage.storeFileContent(Mockito.anyString(), Mockito.any(InputStream.class)))
            .thenAnswer(invocation -> {
                InputStream inputStream = invocation.getArgument(1);

                inputStream.transferTo(storedBytes);

                return STORED_FILE_ENTRY;
            });

        return storedBytes;
    }

    private static HttpResponse<Object> binaryHttpResponse(InputStream inputStream) {
        HttpHeaders httpHeaders = HttpHeaders.of(
            Map.of("content-type", List.of("application/octet-stream")), (name, value) -> true);

        HttpResponse<Object> httpResponse = Mockito.mock();

        Mockito.when(httpResponse.body())
            .thenReturn(inputStream);
        Mockito.when(httpResponse.headers())
            .thenReturn(httpHeaders);
        Mockito.when(httpResponse.statusCode())
            .thenReturn(200);

        return httpResponse;
    }

    private static final class CloseTrackingInputStream extends ByteArrayInputStream {

        private boolean closed;

        private CloseTrackingInputStream(byte[] bytes) {
            super(bytes);
        }

        @Override
        public void close() throws IOException {
            closed = true;

            super.close();
        }

        private boolean isClosed() {
            return closed;
        }
    }
}

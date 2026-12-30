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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.component.definition.Context.Http;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.Mockito;
import org.springframework.context.ApplicationContext;

/**
 * @author Ivica Cardic
 */
class HttpClientExecutorInterruptTest {

    private static final String HELD_BODY_PATH = "/held-body";
    private static final String HELD_PATH = "/held";
    private static final String NEXT_PATH = "/next";

    private ContextImpl contextImpl;
    private final CountDownLatch held = new CountDownLatch(1);
    private HttpServer httpServer;
    private final CountDownLatch released = new CountDownLatch(1);
    private final List<String> requestedPaths = new CopyOnWriteArrayList<>();
    private TempFileStorage tempFileStorage;

    @BeforeEach
    void setUp() throws IOException {
        tempFileStorage = Mockito.mock(TempFileStorage.class);

        ApplicationProperties.Component.Http httpProperties = new ApplicationProperties.Component.Http();

        httpProperties.setAllowedPrivateHosts(List.of("127.0.0.0/8", "::1/128"));

        contextImpl = new ContextImpl(
            "testComponent", 1, "testAction", null, false,
            new HttpClientExecutor(Mockito.mock(ApplicationContext.class), httpProperties, tempFileStorage),
            tempFileStorage);

        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.setExecutor(runnable -> Thread.ofVirtual()
            .start(runnable));
        httpServer.createContext("/", this::handle);

        httpServer.start();
    }

    @AfterEach
    void tearDown() {
        released.countDown();

        httpServer.stop(0);
    }

    @Test
    @Timeout(30)
    void testAnInterruptedRequestKeepsTheInterrupt() throws Exception {
        AtomicReference<RuntimeException> exceptionReference = new AtomicReference<>();

        boolean interrupted = interruptWhileWaiting(held, () -> {
            try {
                get(HELD_PATH, Http.ResponseType.TEXT);
            } catch (RuntimeException exception) {
                exceptionReference.set(exception);
            }

            get(NEXT_PATH, Http.ResponseType.TEXT);
        });

        RuntimeException exception = exceptionReference.get();

        assertEquals("Unable to execute HTTP request", exception.getMessage());
        assertInstanceOf(InterruptedException.class, exception.getCause());
        assertEquals(List.of(HELD_PATH), requestedPaths);
        assertTrue(interrupted);
    }

    @Test
    @Timeout(30)
    void testAnInterruptedBodyReadKeepsTheInterrupt() throws Exception {
        CountDownLatch bodyReadStarted = new CountDownLatch(1);
        AtomicReference<IOException> ioExceptionReference = new AtomicReference<>();

        Mockito.when(tempFileStorage.storeFileContent(Mockito.anyString(), Mockito.any(InputStream.class)))
            .thenAnswer(invocation -> {
                InputStream inputStream = invocation.getArgument(1);

                assertEquals("part", new String(inputStream.readNBytes(4), StandardCharsets.UTF_8));

                bodyReadStarted.countDown();

                try {
                    inputStream.readAllBytes();
                } catch (IOException ioException) {
                    ioExceptionReference.set(ioException);

                    throw new IllegalStateException(ioException.getMessage());
                }

                return null;
            });

        boolean interrupted = interruptWhileWaiting(
            bodyReadStarted, () -> get(HELD_BODY_PATH, Http.ResponseType.BINARY));

        IOException ioException = ioExceptionReference.get();

        assertInstanceOf(InterruptedException.class, ioException.getCause());
        assertTrue(interrupted);
    }

    @Test
    @Timeout(30)
    void testARequestIsNotSentOnAnInterruptedThread() {
        Thread thread = Thread.currentThread();

        for (int requestCount = 0; requestCount < 50; requestCount++) {
            thread.interrupt();

            try {
                RuntimeException exception = assertThrows(
                    RuntimeException.class, () -> get(NEXT_PATH, Http.ResponseType.TEXT));

                assertInstanceOf(InterruptedException.class, exception.getCause());
            } finally {
                assertTrue(Thread.interrupted());
            }
        }

        get("/last", Http.ResponseType.TEXT);

        assertEquals(List.of("/last"), requestedPaths);
    }

    private void get(String path, Http.ResponseType responseType) {
        InetSocketAddress address = httpServer.getAddress();

        contextImpl.http(http -> http.get("http://127.0.0.1:" + address.getPort() + path))
            .configuration(Http.responseType(responseType))
            .execute();
    }

    private void handle(HttpExchange httpExchange) throws IOException {
        URI uri = httpExchange.getRequestURI();

        String path = uri.getPath();

        requestedPaths.add(path);

        try (httpExchange) {
            if (HELD_PATH.equals(path)) {
                hold();
            }

            httpExchange.sendResponseHeaders(200, 0);

            OutputStream outputStream = httpExchange.getResponseBody();

            outputStream.write("part".getBytes(StandardCharsets.UTF_8));
            outputStream.flush();

            if (HELD_BODY_PATH.equals(path)) {
                hold();
            }
        }
    }

    private void hold() {
        held.countDown();

        try {
            released.await();
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }

    private static boolean interruptWhileWaiting(CountDownLatch reached, Runnable runnable)
        throws InterruptedException {

        AtomicBoolean interrupted = new AtomicBoolean();

        Thread thread = Thread.ofVirtual()
            .start(() -> {
                try {
                    runnable.run();
                } catch (RuntimeException exception) {
                    assertNotNull(exception);
                } finally {
                    Thread currentThread = Thread.currentThread();

                    interrupted.set(currentThread.isInterrupted());
                }
            });

        reached.await();

        while (thread.getState() != Thread.State.WAITING) {
            assertTrue(thread.isAlive(), "The thread ended before it was interrupted");

            Thread.onSpinWait();
        }

        thread.interrupt();
        thread.join();

        return interrupted.get();
    }
}

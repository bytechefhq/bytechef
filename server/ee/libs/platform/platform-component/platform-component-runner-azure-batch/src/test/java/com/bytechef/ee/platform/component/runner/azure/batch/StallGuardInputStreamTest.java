/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * @author Ivica Cardic
 * @version ee
 */
@Timeout(value = 1, unit = TimeUnit.MINUTES)
class StallGuardInputStreamTest {

    @Test
    void testAnAnswerThatArrivesIsReadWhole() throws Exception {
        try (InputStream inputStream = new StallGuardInputStream(
            new ByteArrayInputStream("archive".getBytes()), Duration.ofMinutes(1))) {

            assertThat(inputStream.read()).isEqualTo('a');
            assertThat(inputStream.readAllBytes()).isEqualTo("rchive".getBytes());
        }
    }

    @Test
    void testAnAnswerThatStopsIsAnErrorAndNotAShortFile() throws Exception {
        CountDownLatch countDownLatch = new CountDownLatch(1);
        HttpServer httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/", httpExchange -> {
            httpExchange.sendResponseHeaders(200, 100);

            httpExchange.getResponseBody()
                .write("part".getBytes());
            httpExchange.getResponseBody()
                .flush();

            try {
                assertThat(countDownLatch.await(30, TimeUnit.SECONDS)).isTrue();
            } catch (InterruptedException exception) {
                Thread.currentThread()
                    .interrupt();
            }

            httpExchange.close();
        });

        httpServer.start();

        URI uri = URI.create("http://127.0.0.1:" + httpServer.getAddress()
            .getPort());

        try (HttpClient httpClient = HttpClient.newHttpClient();
            InputStream inputStream = new StallGuardInputStream(
                httpClient.send(
                    HttpRequest.newBuilder(uri)
                        .build(),
                    HttpResponse.BodyHandlers.ofInputStream())
                    .body(),
                Duration.ofMillis(300))) {

            assertThatThrownBy(inputStream::readAllBytes).isInstanceOf(SocketTimeoutException.class);
        } finally {
            countDownLatch.countDown();
            httpServer.stop(0);
        }
    }
}

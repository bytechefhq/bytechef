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

package com.bytechef.cli.command.embedded;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/**
 * A minimal in-process HTTP stub that records the method, path and query of the request it received and replies with a
 * fixed status and body, so command tests can assert on the outgoing request without a live server.
 *
 * @author Ivica Cardic
 */
final class StubApi implements AutoCloseable {

    private final HttpServer server;

    private volatile String lastMethod;
    private volatile String lastPath;
    private volatile String lastQuery;
    private volatile String lastAuthorization;
    private volatile String lastEnvironment;
    private volatile String lastBody;

    private StubApi(HttpServer server) {
        this.server = server;
    }

    static StubApi start(int status, String jsonBody) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        StubApi stub = new StubApi(server);

        server.createContext("/", exchange -> {
            URI requestUri = exchange.getRequestURI();
            Headers requestHeaders = exchange.getRequestHeaders();

            try (InputStream requestBody = exchange.getRequestBody()) {
                stub.lastBody = new String(requestBody.readAllBytes(), StandardCharsets.UTF_8);
            }

            stub.lastMethod = exchange.getRequestMethod();
            stub.lastPath = requestUri.getPath();
            stub.lastQuery = requestUri.getRawQuery();
            stub.lastAuthorization = requestHeaders.getFirst("Authorization");
            stub.lastEnvironment = requestHeaders.getFirst("X-Environment");

            byte[] body = jsonBody.getBytes(StandardCharsets.UTF_8);
            Headers responseHeaders = exchange.getResponseHeaders();

            responseHeaders.add("Content-Type", "application/json");

            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);

            try (OutputStream responseBody = exchange.getResponseBody()) {
                responseBody.write(body);
            }
        });

        server.start();

        return stub;
    }

    String host() {
        InetSocketAddress address = server.getAddress();

        return "http://127.0.0.1:" + address.getPort();
    }

    String lastMethod() {
        return lastMethod;
    }

    String lastPath() {
        return lastPath;
    }

    String lastQuery() {
        return lastQuery;
    }

    String lastUri() {
        String path = lastPath;
        String query = lastQuery;

        return query == null ? path : path + "?" + query;
    }

    String lastAuthorization() {
        return lastAuthorization;
    }

    String lastEnvironment() {
        return lastEnvironment;
    }

    String lastBody() {
        return lastBody;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}

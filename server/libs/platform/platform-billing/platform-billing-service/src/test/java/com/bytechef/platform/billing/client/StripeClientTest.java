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

package com.bytechef.platform.billing.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.billing.config.BillingProperties;
import com.bytechef.platform.billing.exception.PaymentClientException;
import com.stripe.Stripe;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Runs against a local server that stands in for the Stripe API.
 *
 * @author Ivica Cardic
 */
class StripeClientTest {

    private final List<String> requests = new CopyOnWriteArrayList<>();

    private HttpServer httpServer;
    private volatile String schedule = "null";
    private volatile String status = "active";
    private StripeClient stripeClient;

    @BeforeEach
    void beforeEach() throws IOException {
        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/", this::handle);
        httpServer.start();

        InetSocketAddress address = httpServer.getAddress();

        Stripe.overrideApiBase("http://localhost:" + address.getPort());

        stripeClient = new StripeClientImpl(
            new BillingProperties(
                new BillingProperties.Stripe(
                    "sk_test_abc", null, null, null, null, null, null, null, null, null, null)));
    }

    @AfterEach
    void afterEach() {
        Stripe.overrideApiBase(Stripe.LIVE_API_BASE);

        httpServer.stop(0);
    }

    @Test
    void testCancelImmediatelyReleasesTheScheduleAndCancels() {
        schedule = "\"sub_sched_1\"";

        stripeClient.cancelImmediately("sub_1");

        assertThat(requests).containsExactly(
            "GET /v1/subscriptions/sub_1", "GET /v1/subscription_schedules/sub_sched_1",
            "POST /v1/subscription_schedules/sub_sched_1/release",
            "DELETE /v1/subscriptions/sub_1?invoice_now=false&prorate=false");
    }

    @Test
    void testCancelImmediatelyDoesNothingWhenStripeAlreadyEndedTheSubscription() {
        status = "canceled";

        stripeClient.cancelImmediately("sub_1");

        assertThat(requests).containsExactly("GET /v1/subscriptions/sub_1");
    }

    @Test
    void testCancelImmediatelyFailsForAnUnknownSubscription() {
        status = null;

        assertThatThrownBy(() -> stripeClient.cancelImmediately("sub_1"))
            .isInstanceOf(PaymentClientException.class);
    }

    private void handle(HttpExchange httpExchange) throws IOException {
        URI uri = httpExchange.getRequestURI();

        requests.add(httpExchange.getRequestMethod() + " " + uri);

        String path = uri.getPath();
        String body;
        int statusCode = 200;

        if (status == null) {
            body = "{\"error\": {\"type\": \"invalid_request_error\", \"code\": \"resource_missing\"}}";
            statusCode = 404;
        } else if (path.contains("subscription_schedules")) {
            body = "{\"id\": \"sub_sched_1\", \"object\": \"subscription_schedule\", \"status\": \"active\"}";
        } else {
            body = "{\"id\": \"sub_1\", \"object\": \"subscription\", \"status\": \"" + status
                + "\", \"schedule\": " + schedule + "}";
        }

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        httpExchange.sendResponseHeaders(statusCode, bytes.length);

        try (OutputStream outputStream = httpExchange.getResponseBody()) {
            outputStream.write(bytes);
        }
    }
}

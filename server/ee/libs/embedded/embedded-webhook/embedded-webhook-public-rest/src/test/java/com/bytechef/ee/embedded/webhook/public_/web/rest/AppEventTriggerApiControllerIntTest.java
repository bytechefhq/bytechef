/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.webhook.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.ee.embedded.configuration.exception.AppEventErrorType;
import com.bytechef.ee.embedded.webhook.facade.AppEventTriggerFacade;
import com.bytechef.ee.embedded.webhook.public_.web.rest.config.EmbeddedWebhookPublicRestSharedMocks;
import com.bytechef.ee.embedded.webhook.public_.web.rest.config.EmbeddedWebhookPublicRestTestConfiguration;
import com.bytechef.ee.embedded.webhook.public_.web.rest.config.WithMockConnectedUser;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.client.MockMvcWebTestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = EmbeddedWebhookPublicRestTestConfiguration.class)
@Import(GlobalResponseEntityExceptionHandler.class)
@TestPropertySource(properties = {
    "bytechef.edition=ee", "spring.mvc.problemdetails.enabled=true"
})
@WebMvcTest(AppEventTriggerApiController.class)
@EmbeddedWebhookPublicRestSharedMocks
@WithMockConnectedUser(externalUserId = "user-1")
class AppEventTriggerApiControllerIntTest {

    private static final String BODY = "{\"orderId\": 17}";
    private static final String EXTERNAL_USER_PATH = "/v1/user-1/app-events/order.placed";
    private static final String FRONTEND_PATH = "/v1/app-events/order.placed";
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    private static final String KEY = "order-17-placed";

    @Autowired
    private AppEventTriggerFacade appEventTriggerFacade;

    @Autowired
    private MockMvc mockMvc;

    private WebTestClient webTestClient;

    @BeforeEach
    void beforeEach() {
        webTestClient = MockMvcWebTestClient
            .bindTo(mockMvc)
            .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        EXTERNAL_USER_PATH, FRONTEND_PATH
    })
    void testEventIsFiredForTheUser(String path) {
        fire(path, KEY, BODY).expectStatus()
            .isNoContent()
            .expectBody()
            .isEmpty();

        verify(appEventTriggerFacade).fireAppEvent(
            "user-1", Environment.PRODUCTION, "order.placed", KEY, Map.of("orderId", 17));
    }

    @Test
    void testEnvironmentHeaderSelectsTheEnvironment() {
        webTestClient.post()
            .uri(FRONTEND_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .header(IDEMPOTENCY_KEY, KEY)
            .header("X-Environment", "staging")
            .bodyValue(BODY)
            .exchange()
            .expectStatus()
            .isNoContent();

        verify(appEventTriggerFacade).fireAppEvent(
            "user-1", Environment.STAGING, "order.placed", KEY, Map.of("orderId", 17));
    }

    @Test
    void testPayloadReachesTheFacadeAsPlainValues() {
        fire(FRONTEND_PATH, KEY, "{\"amount\": 1.10, \"items\": [1, \"two\"], \"note\": null}").expectStatus()
            .isNoContent();

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);

        verify(appEventTriggerFacade).fireAppEvent(any(), any(), any(), any(), payloadCaptor.capture());

        assertThat(payloadCaptor.getValue()).isInstanceOfSatisfying(Map.class, payload -> {
            assertThat(payload.get("amount")).isEqualTo(1.1d);
            assertThat(payload.get("items")).isEqualTo(List.of(1, "two"));
            assertThat(payload.containsKey("note")).isTrue();
        });
    }

    static Stream<Arguments> bodies() {
        return Stream.of(
            arguments("null", null), arguments("[1, \"two\"]", List.of(1, "two")), arguments("17", 17),
            arguments("\"text\"", "text"));
    }

    @ParameterizedTest
    @MethodSource("bodies")
    void testAnyJsonValueIsAPayload(String body, @Nullable Object expectedPayload) {
        fire(FRONTEND_PATH, KEY, body).expectStatus()
            .isNoContent();

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);

        verify(appEventTriggerFacade).fireAppEvent(any(), any(), any(), any(), payloadCaptor.capture());

        assertThat(payloadCaptor.getValue()).isEqualTo(expectedPayload);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/v1/user-1/app-events/Order%20placed", "/v1/app-events/Order%20placed"
    })
    void testEncodedEventNameIsDecoded(String path) {
        fire(path, KEY, BODY).expectStatus()
            .isNoContent();

        verify(appEventTriggerFacade).fireAppEvent(
            "user-1", Environment.PRODUCTION, "Order placed", KEY, Map.of("orderId", 17));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        EXTERNAL_USER_PATH, FRONTEND_PATH
    })
    void testEmptyBodyIsAccepted(String path) {
        webTestClient.post()
            .uri(path)
            .header(IDEMPOTENCY_KEY, KEY)
            .exchange()
            .expectStatus()
            .isNoContent();

        verify(appEventTriggerFacade).fireAppEvent("user-1", Environment.PRODUCTION, "order.placed", KEY, null);
    }

    @Test
    void testEmptyJsonBodyIsAccepted() {
        webTestClient.post()
            .uri(FRONTEND_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .header(IDEMPOTENCY_KEY, KEY)
            .exchange()
            .expectStatus()
            .isNoContent();

        verify(appEventTriggerFacade).fireAppEvent("user-1", Environment.PRODUCTION, "order.placed", KEY, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/v1/app-events", "/v1/user-1/app-events"
    })
    void testRoutesWithoutAnEventNameFireNothing(String path) {
        fire(path, KEY, BODY).expectStatus()
            .value(status -> assertThat(status).isIn(404, 405));

        verifyNoInteractions(appEventTriggerFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        EXTERNAL_USER_PATH, FRONTEND_PATH
    })
    void testMissingKeyIsRefused(String path) {
        webTestClient.post()
            .uri(path)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(BODY)
            .exchange()
            .expectStatus()
            .isBadRequest();

        verifyNoInteractions(appEventTriggerFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "   "
    })
    void testBlankKeyIsRefused(String idempotencyKey) {
        assertKeyIsRefused(FRONTEND_PATH, idempotencyKey);
        assertKeyIsRefused(EXTERNAL_USER_PATH, idempotencyKey);
    }

    @Test
    void testKeyIsLimitedTo255Characters() {
        assertKeyIsRefused(FRONTEND_PATH, "k".repeat(256));

        fire(FRONTEND_PATH, "k".repeat(255), BODY).expectStatus()
            .isNoContent();
    }

    @Test
    void testBrokenJsonIsRefused() {
        fire(FRONTEND_PATH, KEY, "{broken").expectStatus()
            .isBadRequest();

        verifyNoInteractions(appEventTriggerFacade);
    }

    @Test
    void testOtherContentTypeIsRefused() {
        webTestClient.post()
            .uri(FRONTEND_PATH)
            .contentType(MediaType.TEXT_PLAIN)
            .header(IDEMPOTENCY_KEY, KEY)
            .bodyValue("text")
            .exchange()
            .expectStatus()
            .isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);

        verifyNoInteractions(appEventTriggerFacade);
    }

    @Test
    void testAnotherExternalUserIdIsRefused() {
        fire("/v1/user-2/app-events/order.placed", KEY, BODY).expectStatus()
            .isForbidden();

        verifyNoInteractions(appEventTriggerFacade);
    }

    @Test
    void testUnknownEventIsNotFound() {
        when(appEventTriggerFacade.fireAppEvent(any(), any(), any(), any(), any()))
            .thenThrow(new NotFoundException("The app event does not exist", AppEventErrorType.EVENT_NOT_FOUND));

        fire(FRONTEND_PATH, KEY, BODY).expectStatus()
            .isNotFound()
            .expectBody()
            .jsonPath("$.errorKey")
            .isEqualTo(AppEventErrorType.EVENT_NOT_FOUND.getErrorKey());
    }

    @Test
    void testAnotherPayloadForTheSameKeyIsAConflict() {
        when(appEventTriggerFacade.fireAppEvent(any(), any(), any(), any(), any()))
            .thenThrow(new ConflictException("Different payload", AppEventErrorType.PAYLOAD_CONFLICT));

        fire(FRONTEND_PATH, KEY, BODY).expectStatus()
            .isEqualTo(HttpStatus.CONFLICT)
            .expectBody()
            .jsonPath("$.errorKey")
            .isEqualTo(AppEventErrorType.PAYLOAD_CONFLICT.getErrorKey());
    }

    @Test
    void testFailedWorkflowsAreReported() {
        when(appEventTriggerFacade.fireAppEvent(any(), any(), any(), any(), any()))
            .thenReturn(List.of("uuid-1", "uuid-2"));

        fire(FRONTEND_PATH, KEY, BODY).expectStatus()
            .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR)
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
            .expectBody()
            .jsonPath("$.status")
            .isEqualTo(500)
            .jsonPath("$.title")
            .isEqualTo("App event dispatch failed")
            .jsonPath("$.detail")
            .isEqualTo("The app event could not be dispatched to workflows: uuid-1, uuid-2")
            .jsonPath("$.failedWorkflows")
            .isEqualTo(List.of("uuid-1", "uuid-2"));
    }

    @Test
    void testFailedDispatchIsAServerError() {
        when(appEventTriggerFacade.fireAppEvent(any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("details", new IllegalArgumentException("cause")));

        fire(FRONTEND_PATH, KEY, BODY).expectStatus()
            .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR)
            .expectBody()
            .jsonPath("$.detail")
            .isEqualTo("The app event could not be dispatched. Repeat the request with the same idempotency key.");
    }

    @Test
    void testFailedDispatchIsLoggedOnceWithItsCause() {
        Logger log = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        log.addAppender(listAppender);

        when(appEventTriggerFacade.fireAppEvent(any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("details", new IllegalArgumentException("cause")));

        try {
            fire(FRONTEND_PATH, KEY, BODY);
        } finally {
            log.detachAppender(listAppender);
        }

        List<ILoggingEvent> errors = listAppender.list.stream()
            .filter(loggingEvent -> loggingEvent.getLevel() == Level.ERROR)
            .toList();

        assertThat(errors).hasSize(1);

        IThrowableProxy throwableProxy = errors.getFirst()
            .getThrowableProxy();

        assertThat(throwableProxy.getMessage()).isEqualTo("details");
        assertThat(throwableProxy.getCause()
            .getMessage()).isEqualTo("cause");
    }

    @Test
    void testPreflightRequestIsAllowedOnlyOnTheFrontendRoute() {
        preflight(FRONTEND_PATH).expectStatus()
            .isOk()
            .expectHeader()
            .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*")
            .expectHeader()
            .value(
                HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                allowedHeaders -> assertThat(allowedHeaders.split(", ")).containsExactlyInAnyOrder(
                    IDEMPOTENCY_KEY, "Authorization", "Content-Type"));

        preflight(EXTERNAL_USER_PATH).expectHeader()
            .doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)
            .expectHeader()
            .doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS);
    }

    private void assertKeyIsRefused(String path, String idempotencyKey) {
        fire(path, idempotencyKey, BODY).expectStatus()
            .isBadRequest()
            .expectBody()
            .jsonPath("$.detail")
            .isEqualTo("The Idempotency-Key header must not be blank and must have at most 255 characters");

        verifyNoInteractions(appEventTriggerFacade);
    }

    private WebTestClient.ResponseSpec fire(String path, String idempotencyKey, String body) {
        return webTestClient.post()
            .uri(URI.create(path))
            .contentType(MediaType.APPLICATION_JSON)
            .header(IDEMPOTENCY_KEY, idempotencyKey)
            .bodyValue(body)
            .exchange();
    }

    private WebTestClient.ResponseSpec preflight(String path) {
        return webTestClient.options()
            .uri(path)
            .header(HttpHeaders.ORIGIN, "https://app.example.com")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Idempotency-Key, Authorization, Content-Type")
            .exchange();
    }
}

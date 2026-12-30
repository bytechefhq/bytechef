/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.bytechef.ee.embedded.configuration.exception.AppEventErrorType;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.security.service.JwtTokenService;
import com.bytechef.ee.embedded.security.service.SigningKeyService;
import com.bytechef.ee.embedded.webhook.facade.AppEventTriggerFacade;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.tenant.domain.TenantKey;
import com.bytechef.test.config.testcontainers.RedisContainerConfiguration;
import io.jsonwebtoken.Jwts;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * @version ee
 */
@AutoConfigureMockMvc
@Import({
    RedisContainerConfiguration.class
})
@SpringBootTest(classes = WebhookApplication.class)
class WebhookEmbeddedAuthenticationIntTest {

    private static final String API_KEY = TenantKey.of("public")
        .toString();
    private static final String FRONTEND_PATH = "/api/embedded/v1/app-events/order.placed";
    private static final KeyPair KEY_PAIR = generateKeyPair();
    private static final String PATH = "/api/embedded/v1/external-user-1/app-events/order.placed";

    @MockitoBean
    private ApiKeyService apiKeyService;

    @MockitoBean
    private AppEventTriggerFacade appEventTriggerFacade;

    @MockitoBean
    private ConnectedUserService connectedUserService;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SigningKeyService signingKeyService;

    @BeforeEach
    void beforeEach() {
        when(connectedUserService.fetchConnectedUser("external-user-1", Environment.PRODUCTION.ordinal()))
            .thenReturn(
                Optional.of(new ConnectedUser(Map.of(), "external@example.com", true, "external-user-1", 9L, "", 0)));
        when(signingKeyService.getPublicKey(API_KEY, Environment.PRODUCTION.ordinal()))
            .thenReturn(KEY_PAIR.getPublic());
    }

    @Test
    void testRequestWithoutCredentialsIsRejected() throws Exception {
        assertThat(status(request())).isEqualTo(401);
    }

    @Test
    void testValidApiKeyIsAccepted() throws Exception {
        ApiKey apiKey = new ApiKey();

        apiKey.setId(1L);
        apiKey.setType(PlatformType.EMBEDDED);

        when(apiKeyService.fetchApiKey(API_KEY, Environment.PRODUCTION.ordinal())).thenReturn(Optional.of(apiKey));

        assertThat(status(authorized(API_KEY))).isNotIn(401, 403);
    }

    @Test
    void testInvalidApiKeyIsRejected() throws Exception {
        when(apiKeyService.fetchApiKey(API_KEY, Environment.PRODUCTION.ordinal())).thenReturn(Optional.empty());

        assertThat(status(authorized(API_KEY))).isEqualTo(401);
    }

    @Test
    void testConnectedUserTokenIsAccepted() throws Exception {
        assertThat(status(authorized(token("external-user-1", KEY_PAIR)))).isNotIn(401, 403);
    }

    @Test
    void testTokenWithWrongSignatureIsRejected() throws Exception {
        assertThat(status(authorized(token("external-user-1", generateKeyPair())))).isEqualTo(401);

        verify(connectedUserService, never()).fetchConnectedUser(anyString(), anyLong());
    }

    @Test
    void testTokenForAnotherUserIsRejected() throws Exception {
        assertThat(status(authorized(token("external-user-2", KEY_PAIR)))).isEqualTo(401);
    }

    @Test
    void testEmbeddedPagesAreDenied() throws Exception {
        assertThat(status(get("/workflow-builder.html"))).isEqualTo(403);
    }

    @Test
    void testApiKeyIsRejectedOnTheRouteWithoutAnExternalUserId() throws Exception {
        ApiKey apiKey = new ApiKey();

        apiKey.setId(1L);
        apiKey.setType(PlatformType.EMBEDDED);

        when(apiKeyService.fetchApiKey(API_KEY, Environment.PRODUCTION.ordinal())).thenReturn(Optional.of(apiKey));

        assertThat(status(authorized(FRONTEND_PATH, API_KEY, "key-1"))).isEqualTo(401);

        verifyNoInteractions(appEventTriggerFacade);
    }

    @Test
    void testEventOfAConnectedUserIsFiredOnBothRoutes() throws Exception {
        String token = token("external-user-1", KEY_PAIR);

        assertThat(status(authorized(PATH, token, "key-1"))).isEqualTo(204);
        assertThat(status(authorized(FRONTEND_PATH, token, "key-1"))).isEqualTo(204);

        verify(appEventTriggerFacade, times(2)).fireAppEvent(
            "external-user-1", Environment.PRODUCTION, "order.placed", "key-1", Map.of());
    }

    @ParameterizedTest
    @MethodSource("refusedIdempotencyKeys")
    void testIdempotencyKeyIsRefused(String idempotencyKey) throws Exception {
        MockHttpServletResponse response = perform(
            authorized(FRONTEND_PATH, token("external-user-1", KEY_PAIR), idempotencyKey));

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString())
            .contains("The Idempotency-Key header must not be blank and must have at most 255 characters");

        verifyNoInteractions(appEventTriggerFacade);
    }

    static Stream<String> refusedIdempotencyKeys() {
        return Stream.of("", "   ", "k".repeat(256));
    }

    @Test
    void testMissingIdempotencyKeyIsRefused() throws Exception {
        MockHttpServletResponse response = perform(
            withToken(post(FRONTEND_PATH)).contentType(MediaType.APPLICATION_JSON)
                .content("{}"));

        assertThat(response.getStatus()).isEqualTo(400);

        verifyNoInteractions(appEventTriggerFacade);
    }

    @Test
    void testBrokenJsonIsRefused() throws Exception {
        MockHttpServletResponse response = perform(
            withToken(post(FRONTEND_PATH)).contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", "key-1")
                .content("{broken"));

        assertThat(response.getStatus()).isEqualTo(400);

        verifyNoInteractions(appEventTriggerFacade);
    }

    @Test
    void testOtherContentTypeIsRefused() throws Exception {
        MockHttpServletResponse response = perform(
            withToken(post(FRONTEND_PATH)).contentType(MediaType.TEXT_PLAIN)
                .header("Idempotency-Key", "key-1")
                .content("text"));

        assertThat(response.getStatus()).isEqualTo(415);

        verifyNoInteractions(appEventTriggerFacade);
    }

    @Test
    void testUnknownEventIsNotFound() throws Exception {
        when(appEventTriggerFacade.fireAppEvent(any(), any(), any(), any(), any()))
            .thenThrow(new NotFoundException("The app event does not exist", AppEventErrorType.EVENT_NOT_FOUND));

        MockHttpServletResponse response = fireFrontendAppEvent();

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getContentAsString()).contains("The app event does not exist");
    }

    @Test
    void testAnotherPayloadForTheSameKeyIsAConflict() throws Exception {
        when(appEventTriggerFacade.fireAppEvent(any(), any(), any(), any(), any()))
            .thenThrow(new ConflictException("Different payload", AppEventErrorType.PAYLOAD_CONFLICT));

        MockHttpServletResponse response = fireFrontendAppEvent();

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(response.getContentAsString()).contains("Different payload");
    }

    @Test
    void testFailedWorkflowsAreReported() throws Exception {
        when(appEventTriggerFacade.fireAppEvent(any(), any(), any(), any(), any())).thenReturn(List.of("uuid-1"));

        MockHttpServletResponse response = fireFrontendAppEvent();

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString()).contains("failedWorkflows", "uuid-1");
    }

    @Test
    void testFailedDispatchAnswersWithAFixedText() throws Exception {
        when(appEventTriggerFacade.fireAppEvent(any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("details", new IllegalArgumentException("cause")));

        MockHttpServletResponse response = fireFrontendAppEvent();

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString())
            .contains("The app event could not be dispatched. Repeat the request with the same idempotency key.")
            .doesNotContain("details", "cause");
    }

    @Test
    void testPreflightRequestIsAllowedOnlyOnTheRouteWithoutAnExternalUserId() throws Exception {
        MockHttpServletResponse response = preflight(FRONTEND_PATH);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isEqualTo("*");
        assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS))
            .contains("Idempotency-Key", "Authorization", "Content-Type");

        response = preflight(PATH);

        assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();
    }

    private static MockHttpServletRequestBuilder authorized(String bearerToken) {
        return authorized(PATH, bearerToken, "key-1");
    }

    private static MockHttpServletRequestBuilder authorized(
        String path, String bearerToken, String idempotencyKey) {

        return request(path, idempotencyKey).header("Authorization", "Bearer " + bearerToken)
            .header("X-ENVIRONMENT", Environment.PRODUCTION.name());
    }

    private static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

            keyPairGenerator.initialize(2048);

            return keyPairGenerator.generateKeyPair();
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException(noSuchAlgorithmException);
        }
    }

    private MockHttpServletResponse fireFrontendAppEvent() throws Exception {
        return perform(authorized(FRONTEND_PATH, token("external-user-1", KEY_PAIR), "key-1"));
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder requestBuilder) throws Exception {
        return mockMvc.perform(requestBuilder)
            .andReturn()
            .getResponse();
    }

    private MockHttpServletResponse preflight(String path) throws Exception {
        return mockMvc.perform(
            options(path).header(HttpHeaders.ORIGIN, "https://app.example.com")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Idempotency-Key, Authorization, Content-Type"))
            .andReturn()
            .getResponse();
    }

    private static MockHttpServletRequestBuilder request() {
        return request(PATH, "key-1");
    }

    private static MockHttpServletRequestBuilder request(String path, String idempotencyKey) {
        return post(path).contentType(MediaType.APPLICATION_JSON)
            .header("Idempotency-Key", idempotencyKey)
            .content("{}");
    }

    private int status(MockHttpServletRequestBuilder requestBuilder) throws Exception {
        try {
            return mockMvc.perform(requestBuilder)
                .andReturn()
                .getResponse()
                .getStatus();
        } catch (Exception exception) {
            return 500;
        }
    }

    private static String token(String externalUserId, KeyPair keyPair) {
        return Jwts.builder()
            .header()
            .keyId(API_KEY)
            .and()
            .subject(externalUserId)
            .claim(JwtTokenService.ENVIRONMENT_ID_CLAIM, Environment.PRODUCTION.ordinal())
            .signWith(keyPair.getPrivate(), Jwts.SIG.RS256)
            .compact();
    }

    private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder requestBuilder) {
        return requestBuilder.header("Authorization", "Bearer " + token("external-user-1", KEY_PAIR))
            .header("X-ENVIRONMENT", Environment.PRODUCTION.name());
    }
}

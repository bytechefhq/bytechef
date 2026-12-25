/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.ai.mcp.server.config.EmbeddedMcpDiscoveryConfiguration;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.configurer.EmbeddedMcpServerSecurityConfigurer;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.service.SigningKeyService;
import com.bytechef.ee.embedded.security.service.TrustedLoginService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.tenant.domain.TenantKey;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = EmbeddedMcpTrustedLoginIntTest.TrustedLoginTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebAppConfiguration
class EmbeddedMcpTrustedLoginIntTest {

    private static final long DEVELOPMENT_ID = Environment.DEVELOPMENT.ordinal();
    private static final String PUBLIC_URL = "https://bytechef.example.test";
    private static final String SECRET_KEY = String.valueOf(TenantKey.of());

    private static final String PATH = "/api/embedded/" + SECRET_KEY + "/mcp";
    private static final String METADATA_PATH = "/.well-known/oauth-protected-resource" + PATH;
    private static final String CHALLENGE =
        "resource_metadata=\"" + PUBLIC_URL + METADATA_PATH + "\", scope=\"mcp:embedded\"";

    private static ECKey ecKey;

    @Autowired
    private ConnectedUserService connectedUserService;

    @Autowired
    private McpServerService mcpServerService;

    @Autowired
    private TrustedLoginService trustedLoginService;

    @Autowired
    private WebApplicationContext webApplicationContext;

    private String issuerUri;
    private McpServer mcpServer;
    private MockMvc mockMvc;
    private TestAuthorizationServer testAuthorizationServer;

    @BeforeAll
    static void beforeAll() throws Exception {
        ecKey = new ECKeyGenerator(Curve.P_256).keyID("ec")
            .generate();
    }

    @BeforeEach
    void beforeEach() {
        reset(connectedUserService, mcpServerService, trustedLoginService);

        testAuthorizationServer = new TestAuthorizationServer();

        issuerUri = testAuthorizationServer.getBaseUrl();

        testAuthorizationServer.publishKeys(ecKey.toPublicJWK());
        testAuthorizationServer.publishMetadata("/.well-known/oauth-authorization-server", issuerUri);

        mcpServer = mock(McpServer.class);

        when(mcpServer.getEnvironment()).thenReturn(Environment.DEVELOPMENT);
        when(mcpServer.getType()).thenReturn(PlatformType.EMBEDDED);
        when(mcpServer.isAuthenticationRequired()).thenReturn(true);
        when(mcpServer.isEnabled()).thenReturn(true);
        when(mcpServerService.fetchMcpServer(SECRET_KEY)).thenReturn(Optional.of(mcpServer));

        ConnectedUser connectedUser = mock(ConnectedUser.class);

        when(connectedUser.getExternalId()).thenReturn("company-1");
        when(connectedUser.isEnabled()).thenReturn(true);
        when(connectedUserService.fetchConnectedUser("company-1", DEVELOPMENT_ID))
            .thenReturn(Optional.of(connectedUser));

        TrustedLogin trustedLogin = new TrustedLogin();

        trustedLogin.setEnvironment(Environment.DEVELOPMENT);
        trustedLogin.setExternalUserIdClaim("company_id");
        trustedLogin.setIssuerUri(issuerUri);

        when(trustedLoginService.fetchTrustedLogin(issuerUri, DEVELOPMENT_ID)).thenReturn(Optional.of(trustedLogin));
        when(trustedLoginService.getTrustedLogins(DEVELOPMENT_ID)).thenReturn(List.of(trustedLogin));

        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    @AfterEach
    void afterEach() {
        testAuthorizationServer.close();
    }

    @Test
    void testTokenOfATrustedLoginActsAsTheConnectedUserInTheServerEnvironment() throws Exception {
        post(claims()).andExpect(MockMvcResultMatchers.status()
            .isOk())
            .andExpect(MockMvcResultMatchers.content()
                .string("company-1"));
    }

    @Test
    void testRequestWithoutATokenIsToldWhereToSignIn() throws Exception {
        mockMvc.perform(request())
            .andExpect(MockMvcResultMatchers.status()
                .isUnauthorized())
            .andExpect(MockMvcResultMatchers.header()
                .string("WWW-Authenticate", "Bearer " + CHALLENGE));
    }

    @Test
    void testInvalidTokenIsToldToSignInAgain() throws Exception {
        Instant now = Instant.now();

        post(claims().expirationTime(Date.from(now.minus(Duration.ofMinutes(5)))))
            .andExpect(MockMvcResultMatchers.status()
                .isUnauthorized())
            .andExpect(MockMvcResultMatchers.header()
                .string("WWW-Authenticate", "Bearer error=\"invalid_token\", " + CHALLENGE));
    }

    @Test
    void testTokenWithoutTheScopeIsToldWhichScopeItNeeds() throws Exception {
        post(claims().claim("scope", "openid"))
            .andExpect(MockMvcResultMatchers.status()
                .isForbidden())
            .andExpect(MockMvcResultMatchers.header()
                .string("WWW-Authenticate", "Bearer error=\"insufficient_scope\", " + CHALLENGE));

        verify(connectedUserService, never()).createConnectedUser(anyString(), anyLong());
    }

    @Test
    void testUnreachableLoginAnswersServiceUnavailable() throws Exception {
        testAuthorizationServer.close();

        post(claims()).andExpect(MockMvcResultMatchers.status()
            .isServiceUnavailable())
            .andExpect(MockMvcResultMatchers.header()
                .doesNotExist("WWW-Authenticate"));
    }

    @Test
    void testServerWithoutATrustedLoginAnswersAsBefore() throws Exception {
        when(trustedLoginService.fetchTrustedLogin(issuerUri, DEVELOPMENT_ID)).thenReturn(Optional.empty());
        when(trustedLoginService.getTrustedLogins(DEVELOPMENT_ID)).thenReturn(List.of());

        mockMvc.perform(request())
            .andExpect(MockMvcResultMatchers.status()
                .isUnauthorized())
            .andExpect(MockMvcResultMatchers.header()
                .doesNotExist("WWW-Authenticate"));
        post(claims()).andExpect(MockMvcResultMatchers.status()
            .isUnauthorized());
        mockMvc.perform(MockMvcRequestBuilders.get(METADATA_PATH))
            .andExpect(MockMvcResultMatchers.status()
                .isNotFound());
    }

    @Test
    void testServerWithoutAuthenticationStaysOpenAndNamesNoLogin() throws Exception {
        when(mcpServer.isAuthenticationRequired()).thenReturn(false);

        mockMvc.perform(request())
            .andExpect(MockMvcResultMatchers.status()
                .isOk());
        mockMvc.perform(MockMvcRequestBuilders.get(METADATA_PATH))
            .andExpect(MockMvcResultMatchers.status()
                .isNotFound());
    }

    @Test
    void testMetadataNamesTheServerAndItsLogins() throws Exception {
        mockMvc.perform(
            MockMvcRequestBuilders.get(METADATA_PATH)
                .header("Host", "attacker.example.test"))
            .andExpect(MockMvcResultMatchers.status()
                .isOk())
            .andExpect(MockMvcResultMatchers.jsonPath("$.resource")
                .value(PUBLIC_URL + PATH))
            .andExpect(MockMvcResultMatchers.jsonPath("$.authorization_servers", contains(issuerUri)))
            .andExpect(MockMvcResultMatchers.jsonPath("$.scopes_supported", contains("mcp:embedded")))
            .andExpect(MockMvcResultMatchers.jsonPath("$.bearer_methods_supported", contains("header")));
    }

    @Test
    void testMetadataOfAnUnknownServerIsNotFound() throws Exception {
        for (String secretKey : List.of(String.valueOf(TenantKey.of()), "not-a-key")) {
            mockMvc.perform(
                MockMvcRequestBuilders.get("/.well-known/oauth-protected-resource/api/embedded/" + secretKey + "/mcp"))
                .andExpect(MockMvcResultMatchers.status()
                    .isNotFound());
        }

        assertThat(testAuthorizationServer.getRequestedPaths()).isEmpty();
    }

    private JWTClaimsSet.Builder claims() {
        Instant now = Instant.now();

        return new JWTClaimsSet.Builder()
            .audience(PUBLIC_URL + PATH)
            .claim("company_id", "company-1")
            .claim("scope", "mcp:embedded")
            .expirationTime(Date.from(now.plus(Duration.ofMinutes(5))))
            .issuer(issuerUri)
            .subject("person-1");
    }

    private ResultActions post(JWTClaimsSet.Builder claimsBuilder) throws Exception {
        String token = TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claimsBuilder.build());

        return mockMvc.perform(request().header("Authorization", "Bearer " + token));
    }

    private static MockHttpServletRequestBuilder request() {
        return MockMvcRequestBuilders.post(PATH)
            .servletPath(PATH);
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import(EmbeddedMcpDiscoveryConfiguration.class)
    static class TrustedLoginTestConfiguration {

        @Bean
        ConnectedUserService connectedUserService() {
            return mock(ConnectedUserService.class);
        }

        @Bean
        EmbeddedMcpProtectedResource embeddedMcpProtectedResource(
            McpServerService mcpServerService, TrustedLoginService trustedLoginService) {

            return new EmbeddedMcpProtectedResource(mcpServerService, PUBLIC_URL, trustedLoginService);
        }

        @Bean
        McpServerService mcpServerService() {
            return mock(McpServerService.class);
        }

        @Bean
        RouterFunction<ServerResponse> mcpRouterFunction() {
            return RouterFunctions.route()
                .POST("/api/embedded/{secretKey}/mcp", request -> ServerResponse.ok()
                    .body(
                        request.principal()
                            .orElseThrow()
                            .getName()))
                .build();
        }

        @Bean
        @Order(100)
        SecurityFilterChain securityFilterChain(
            HttpSecurity http, ConnectedUserService connectedUserService,
            EmbeddedMcpProtectedResource embeddedMcpProtectedResource, McpServerService mcpServerService,
            TrustedLoginService trustedLoginService) throws Exception {

            return http
                .authorizeHttpRequests(authorize -> authorize.requestMatchers("/api/embedded/**")
                    .authenticated()
                    .anyRequest()
                    .denyAll())
                .with(
                    new EmbeddedMcpServerSecurityConfigurer(
                        connectedUserService, embeddedMcpProtectedResource, () -> List.of(Environment.values()),
                        mcpServerService, mock(SigningKeyService.class),
                        new TrustedLoginAuthenticator(
                            mcpServerService, PUBLIC_URL, new TrustedLoginJwtDecoder(Set.of("localhost")),
                            trustedLoginService)),
                    Customizer.withDefaults())
                .build();
        }

        @Bean
        TrustedLoginService trustedLoginService() {
            return mock(TrustedLoginService.class);
        }
    }
}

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

package com.bytechef.ai.mcp.server.security.web.oauth2.config;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.config.Customizer.withDefaults;

import com.bytechef.ai.mcp.server.security.web.TestMcpApiKeyWorkspaceResolver;
import com.bytechef.ai.mcp.server.security.web.authentication.ManagementMcpEndpoint;
import com.bytechef.ai.mcp.server.security.web.authentication.ManagementMcpServerSecretVerifier;
import com.bytechef.ai.mcp.server.security.web.configurer.ManagementMcpServerSecurityConfigurer;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Oauth2;
import com.bytechef.config.ApplicationProperties.Oauth2.ResourceServer;
import com.bytechef.config.ApplicationProperties.Oauth2.ResourceServer.Issuer;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.config.McpDiscoverySecurityConfigurerContributor;
import com.bytechef.platform.security.web.config.McpJwtSecurityConfigurerContributor;
import com.bytechef.platform.security.web.config.McpOAuth2ResourceServerSecurityConfigurerContributor;
import com.bytechef.platform.security.web.mcp.McpAuthenticationRequiredResolver;
import com.bytechef.platform.security.web.mcp.McpEndpoint;
import com.bytechef.platform.security.web.mcp.McpServerSecretVerifier;
import com.bytechef.platform.security.web.mcp.SelfIssuedJwtDecoder;
import com.bytechef.platform.security.web.mcp.SelfIssuedTokenRevocationChecker;
import com.bytechef.platform.security.web.mcp.oauth2.McpJwtDecoderFactory;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import io.modelcontextprotocol.server.McpAsyncServer;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.spec.McpSchema;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * @author Ivica Cardic
 */
@ComponentScan(basePackages = "com.bytechef.platform.security")
@EnableAutoConfiguration
@EnableWebSecurity
@Import(LiquibaseConfiguration.class)
@Configuration
public class ManagementMcpOAuth2ResourceServerIntTestConfiguration {

    public static final String ISSUER_URI = "https://as.bytechef.test";
    public static final String TENANT_CLAIM = "tenant_id";

    private static final String CANONICAL_MCP_ENDPOINT = "/api/management/mcp";
    private static final String MCP_ENDPOINT = "/api/management/{secretKey}/mcp";

    @Bean
    AuthorityService authorityService() {
        return mock(AuthorityService.class);
    }

    @Bean
    ManagementMcpOAuth2ResourceServerIntTestState managementMcpOAuth2ResourceServerIntTestState() {
        return new ManagementMcpOAuth2ResourceServerIntTestState();
    }

    @Bean
    PropertyService propertyService(ManagementMcpOAuth2ResourceServerIntTestState intTestState) {
        PropertyService propertyService = mock(PropertyService.class);

        when(propertyService.fetchProperty("mcp.server", Property.Scope.PLATFORM, null))
            .thenAnswer(invocation -> intTestState.getMcpServerProperty());

        return propertyService;
    }

    @Bean
    UserService userService(ManagementMcpOAuth2ResourceServerIntTestState intTestState) {
        UserService userService = mock(UserService.class);

        when(userService.fetchUserByLogin("admin@localhost.com"))
            .thenAnswer(invocation -> intTestState.getAdminUser());

        when(userService.isUserActivated(anyString())).thenReturn(true);

        return userService;
    }

    @Bean
    KeyPair mcpTestSigningKeyPair() {
        return generateRsaKeyPair();
    }

    @Bean
    ApplicationProperties applicationProperties() {
        Issuer embeddedIssuer = new Issuer();

        embeddedIssuer.setUri(ISSUER_URI);
        embeddedIssuer.setTenantClaim(TENANT_CLAIM);
        embeddedIssuer.setSelf(true);

        ApplicationProperties applicationProperties = new ApplicationProperties();

        Oauth2 oauth2 = applicationProperties.getOauth2();

        ResourceServer resourceServer = oauth2.getResourceServer();

        resourceServer.setIssuers(List.of(embeddedIssuer));

        return applicationProperties;
    }

    @Bean
    McpJwtDecoderFactory mcpJwtDecoderFactory(KeyPair mcpTestSigningKeyPair) {
        RSAPublicKey publicKey = (RSAPublicKey) mcpTestSigningKeyPair.getPublic();

        return issuer -> {
            if (!ISSUER_URI.equals(issuer)) {
                return null;
            }

            NimbusJwtDecoder nimbusJwtDecoder = NimbusJwtDecoder.withPublicKey(publicKey)
                .build();

            nimbusJwtDecoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));

            return nimbusJwtDecoder;
        };
    }

    @Bean
    McpOAuth2ResourceServerSecurityConfigurerContributor mcpOAuth2ResourceServerSecurityConfigurerContributor(
        ObjectProvider<McpEndpoint> mcpEndpointProvider,
        ObjectProvider<McpJwtDecoderFactory> mcpJwtDecoderFactoryProvider,
        ObjectProvider<SelfIssuedJwtDecoder> selfIssuedJwtDecoderProvider,
        ApplicationProperties applicationProperties) {

        return new McpOAuth2ResourceServerSecurityConfigurerContributor(
            mcpEndpointProvider, mcpJwtDecoderFactoryProvider, selfIssuedJwtDecoderProvider, applicationProperties);
    }

    @Bean
    McpJwtSecurityConfigurerContributor mcpJwtSecurityConfigurerContributor(
        ApplicationProperties applicationProperties, UserService userService,
        AuthorityService authorityService, ObjectProvider<McpEndpoint> mcpEndpointProvider,
        ObjectProvider<McpServerSecretVerifier> mcpServerSecretVerifierProvider,
        ObjectProvider<SelfIssuedTokenRevocationChecker> selfIssuedTokenRevocationCheckerProvider) {

        return new McpJwtSecurityConfigurerContributor(
            userService, authorityService, mcpEndpointProvider, mcpServerSecretVerifierProvider,
            selfIssuedTokenRevocationCheckerProvider, applicationProperties);
    }

    @Bean
    SelfIssuedTokenRevocationChecker selfIssuedTokenRevocationChecker() {
        return (tokenValue, tenantId) -> false;
    }

    @Bean
    McpEndpoint managementMcpEndpoint() {
        return new ManagementMcpEndpoint();
    }

    @Bean
    McpServerSecretVerifier managementMcpServerSecretVerifier(PropertyService propertyService) {
        return new ManagementMcpServerSecretVerifier(propertyService);
    }

    @Bean
    McpDiscoverySecurityConfigurerContributor mcpDiscoverySecurityConfigurerContributor(
        ApplicationProperties applicationProperties,
        ObjectProvider<McpAuthenticationRequiredResolver> mcpAuthenticationRequiredResolverProvider,
        ObjectProvider<McpEndpoint> mcpEndpointProvider) {

        return new McpDiscoverySecurityConfigurerContributor(
            mcpAuthenticationRequiredResolverProvider, mcpEndpointProvider, applicationProperties);
    }

    @Bean
    WebMvcStreamableServerTransportProvider webMvcStreamableHttpServerTransportProvider() {
        return WebMvcStreamableServerTransportProvider.builder()
            .mcpEndpoint(MCP_ENDPOINT)
            .build();
    }

    @Bean
    WebMvcStreamableServerTransportProvider canonicalWebMvcStreamableHttpServerTransportProvider() {
        return WebMvcStreamableServerTransportProvider.builder()
            .mcpEndpoint(CANONICAL_MCP_ENDPOINT)
            .build();
    }

    @Bean
    RouterFunction<ServerResponse> mcpRouterFunction() {
        return webMvcStreamableHttpServerTransportProvider().getRouterFunction();
    }

    @Bean
    RouterFunction<ServerResponse> canonicalMcpRouterFunction() {
        return canonicalWebMvcStreamableHttpServerTransportProvider().getRouterFunction();
    }

    @Bean
    McpAsyncServer mcpAsyncServer() {
        return createMcpAsyncServer(webMvcStreamableHttpServerTransportProvider());
    }

    @Bean
    McpAsyncServer canonicalMcpAsyncServer() {
        return createMcpAsyncServer(canonicalWebMvcStreamableHttpServerTransportProvider());
    }

    @Bean
    EnvironmentService environmentService() {
        return () -> List.of(Environment.values());
    }

    @Bean
    SecurityFilterChain securityFilterChain(
        HttpSecurity http, ApiKeyService apiKeyService, AuthorityService authorityService,
        EnvironmentService environmentService, PropertyService propertyService, UserService userService,
        McpOAuth2ResourceServerSecurityConfigurerContributor resourceServerContributor,
        McpJwtSecurityConfigurerContributor jwtContributor,
        McpDiscoverySecurityConfigurerContributor discoveryContributor) throws Exception {

        return http
            .authorizeHttpRequests(authorize -> authorize.anyRequest()
                .permitAll())
            .with(
                new ManagementMcpServerSecurityConfigurer(
                    apiKeyService, authorityService, environmentService, propertyService, userService,
                    new TestMcpApiKeyWorkspaceResolver(
                        mock(PermissionService.class), mock(WorkspaceApiKeyService.class))),
                withDefaults())
            .with(resourceServerContributor.getSecurityConfigurerAdapter(), withDefaults())
            .with(jwtContributor.getSecurityConfigurerAdapter(), withDefaults())
            .with(discoveryContributor.getSecurityConfigurerAdapter(), withDefaults())
            .build();
    }

    private static McpAsyncServer createMcpAsyncServer(WebMvcStreamableServerTransportProvider transportProvider) {
        return McpServer.async(transportProvider)
            .serverInfo("mcp-server", "1.0.0")
            .capabilities(
                McpSchema.ServerCapabilities.builder()
                    .tools(true)
                    .build())
            .build();
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

            keyPairGenerator.initialize(2048);

            return keyPairGenerator.generateKeyPair();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class ManagementMcpOAuth2ResourceServerIntTestJdbcConfiguration
        extends AbstractIntTestJdbcConfiguration {
    }
}

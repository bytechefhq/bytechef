/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.config;

import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.EmbeddedMcpProtectedResource;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Publishes where the users of an embedded MCP server sign in. The filter chain comes before the one shared by all MCP
 * servers, which would name the installation's own authorization server for every address.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@Profile("!liquibase")
public class EmbeddedMcpDiscoveryConfiguration {

    private static final String METADATA_PATH = "/.well-known/oauth-protected-resource/api/embedded";

    @Bean
    RouterFunction<ServerResponse> embeddedMcpProtectedResourceMetadataRouterFunction(
        EmbeddedMcpProtectedResource embeddedMcpProtectedResource) {

        return RouterFunctions.route()
            .GET(
                METADATA_PATH + "/{secretKey}/mcp",
                serverRequest -> embeddedMcpProtectedResource.fetchMetadata(serverRequest.pathVariable("secretKey"))
                    .map(metadata -> ServerResponse.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(metadata))
                    .orElseGet(() -> ServerResponse.notFound()
                        .build()))
            .build();
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE + 19)
    SecurityFilterChain embeddedMcpProtectedResourceMetadataFilterChain(HttpSecurity http) throws Exception {
        return http
            .securityMatcher(METADATA_PATH + "/**")
            .authorizeHttpRequests(authorize -> authorize.anyRequest()
                .permitAll())
            .csrf(AbstractHttpConfigurer::disable)
            .build();
    }
}

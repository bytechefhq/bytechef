/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.web.rest;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiClient;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiClientFacadeImpl;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiClientService;
import com.bytechef.platform.configuration.web.rest.mapper.EnvironmentMapper;
import com.bytechef.web.rest.mapper.DateTimeMapper;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

/**
 * Sends real HTTP requests to every {@link ApiClientApiController} endpoint with Spring Security's method interceptor
 * enforcing the real {@code @PreAuthorize} guards of the controller and {@link ApiClientFacadeImpl} through the
 * production {@link AutomationMethodSecurityConfiguration}. API clients belong to the tenant, not to a workspace, so
 * each endpoint must decide on {@link PermissionService#isTenantAdmin()} alone; an allowed request proves it entered
 * the endpoint by reaching the {@link ApiClientService} stub that throws.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = ApiClientApiControllerIntTest.Config.class)
@WebMvcTest(
    controllers = ApiClientApiController.class,
    properties = {
        "bytechef.coordinator.enabled=true", "bytechef.edition=ee"
    })
class ApiClientApiControllerIntTest {

    private static final String API_CLIENT_JSON = """
        {"name": "client", "secretKey": "secret"}
        """;
    private static final String BODY_REACHED = "body reached";

    @MockitoBean
    private ApiClientService apiClientService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PermissionService permissionService;

    static Stream<Arguments> ownerEndpoints() {
        return Stream.of(
            Arguments.of("deleteApiClient", delete("/api-platform/internal/api-client/1")),
            Arguments.of("getApiClient", get("/api-platform/internal/api-client/1")),
            Arguments.of(
                "updateApiClient",
                put("/api-platform/internal/api-client/1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(API_CLIENT_JSON)))
            .flatMap(arguments -> Stream.of(
                Arguments.of(arguments.get()[0], arguments.get()[1], false),
                Arguments.of(arguments.get()[0], arguments.get()[1], true)));
    }

    @BeforeEach
    void beforeEach() {
        reset(permissionService);

        IllegalStateException bodyReachedException = new IllegalStateException(BODY_REACHED);

        when(apiClientService.create(any(ApiClient.class))).thenThrow(bodyReachedException);
        when(apiClientService.getApiClient(anyLong())).thenThrow(bodyReachedException);
        when(apiClientService.getApiClients()).thenThrow(bodyReachedException);
        when(apiClientService.update(any(ApiClient.class))).thenThrow(bodyReachedException);

        doThrow(bodyReachedException).when(apiClientService)
            .delete(anyLong());

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken("alice", "credentials", List.of()));

        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCreateApiClientIsOpenToEveryUser() {
        assertThatThrownBy(
            () -> mockMvc.perform(
                post("/api-platform/internal/api-clients")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(API_CLIENT_JSON)))
                        .rootCause()
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessage(BODY_REACHED);

        verifyNoInteractions(permissionService);
    }

    @Test
    void testGetApiClientsReturnsOnlyTheClientsOfTheCaller() throws Exception {
        doReturn(List.of(createApiClient(1L), createApiClient(2L))).when(apiClientService)
            .getApiClients();
        when(permissionService.isResourceOwner("ApiClient", 1L)).thenReturn(true);

        mockMvc.perform(get("/api-platform/internal/api-clients"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(1));
    }

    @ParameterizedTest(name = "{0} owner={2}")
    @MethodSource("ownerEndpoints")
    void testApiClientEndpointRequiresTheOwner(String endpointName, RequestBuilder request, boolean owner) {
        when(permissionService.isResourceOwner("ApiClient", 1L)).thenReturn(owner);

        if (owner) {
            assertThatThrownBy(() -> mockMvc.perform(request))
                .as("%s must allow the owner", endpointName)
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BODY_REACHED);
        } else {
            assertThatThrownBy(() -> mockMvc.perform(request))
                .as("%s must deny a caller who does not own the client", endpointName)
                .rootCause()
                .isInstanceOf(AccessDeniedException.class);

            verifyNoInteractions(apiClientService);
        }

        verify(permissionService).isResourceOwner("ApiClient", 1L);
        verifyNoMoreInteractions(permissionService);
    }

    private static ApiClient createApiClient(long id) {
        ApiClient apiClient = new ApiClient();

        apiClient.setEnvironment(0);
        apiClient.setId(id);
        apiClient.setName("client");
        apiClient.setSecretKey(String.valueOf(UUID.randomUUID()));

        return apiClient;
    }

    @Configuration
    @ComponentScan(basePackages = {
        "com.bytechef.ee.automation.apiplatform.configuration.web.rest.adapter",
        "com.bytechef.ee.automation.apiplatform.configuration.web.rest.mapper"
    })
    @EnableMethodSecurity
    @ImportAutoConfiguration({
        AopAutoConfiguration.class, AutomationMethodSecurityConfiguration.class
    })
    @Import({
        ApiClientApiController.class, ApiClientFacadeImpl.class, DateTimeMapper.class, EnvironmentMapper.class
    })
    static class Config {

        @Bean("permissionService")
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }
    }
}

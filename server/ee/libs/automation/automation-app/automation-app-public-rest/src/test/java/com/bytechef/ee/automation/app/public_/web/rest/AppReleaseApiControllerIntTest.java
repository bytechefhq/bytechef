/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.facade.AppInstanceFacade;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Answers;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = {
        JacksonConfiguration.class, AppReleaseApiController.class, EnvironmentModelConverter.class
    })
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(AppReleaseApiController.class)
@WithMockUser
class AppReleaseApiControllerIntTest {

    private static final Instant CREATED_DATE = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant FINISHED_DATE = Instant.parse("2026-01-01T00:05:00Z");

    private static final long APP_ID = 1L;
    private static final long APP_INSTANCE_ID = 30L;
    private static final long APP_VERSION_ID = 40L;
    private static final long APP_DEPLOYMENT_ID = 50L;

    private static final String RELEASE_BODY =
        "{\"gitCommitSha\":\"abc123\",\"url\":\"https://crm.example.com\"}";

    @MockitoBean
    private AppDeploymentFacade appDeploymentFacade;

    @MockitoBean
    private AppInstanceFacade appInstanceFacade;

    @MockitoBean(answers = Answers.CALLS_REAL_METHODS)
    private EnvironmentService environmentService;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void beforeEach() {
        when(appDeploymentFacade.getDeployments(APP_INSTANCE_ID, 50)).thenReturn(List.of(appDeploymentDto()));
        when(appDeploymentFacade.recordDeployment(anyLong(), any(), any()))
            .thenReturn(appDeploymentDto());
        when(appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID)).thenReturn(appDeploymentDto());
        when(appDeploymentFacade.getDeployment(APP_INSTANCE_ID, APP_DEPLOYMENT_ID)).thenReturn(appDeploymentDto());
        when(appDeploymentFacade.retry(APP_INSTANCE_ID)).thenReturn(appDeploymentDto());
    }

    @Test
    void testRetryAppInstanceReleaseStartsTheReleaseAgain() throws Exception {
        mockMvc.perform(post("/v1/app-instances/30/releases/retry").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(APP_DEPLOYMENT_ID))
            .andExpect(jsonPath("$.gitCommitSha").value("abc123"));

        verify(appDeploymentFacade).retry(APP_INSTANCE_ID);
    }

    @ParameterizedTest(name = "X-Environment {0}")
    @ValueSource(strings = {
        "STAGING", "PRODUCTION"
    })
    void testCancelIsAllowedInProduction(String requestEnvironment) throws Exception {
        mockMvc
            .perform(
                post("/v1/app-instances/30/releases/50/cancel").header("X-Environment", requestEnvironment))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(APP_DEPLOYMENT_ID));

        verify(appDeploymentFacade).cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);
    }

    @Test
    void testGetAppInstanceReleaseReturnsTheRelease() throws Exception {
        mockMvc.perform(get("/v1/app-instances/30/releases/50").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(APP_DEPLOYMENT_ID))
            .andExpect(jsonPath("$.status").value("READY"))
            .andExpect(jsonPath("$.metadata").doesNotExist());
    }

    @Test
    void testRecordReleaseErrorsKeepTheirStatus() throws Exception {
        Map<AppErrorType, Integer> statuses = Map.of(
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED, 400, AppErrorType.APP_VERSION_NOT_FOUND, 404,
            AppErrorType.APP_NEEDS_NOT_CONFIRMED, 409);

        for (Map.Entry<AppErrorType, Integer> entry : statuses.entrySet()) {
            AppErrorType appErrorType = entry.getKey();

            doThrow(new ConfigurationException("Refused", appErrorType)).when(appDeploymentFacade)
                .recordDeployment(anyLong(), any(), any());

            mockMvc
                .perform(
                    post("/v1/app-instances/30/releases").header("X-Environment", "PRODUCTION")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RELEASE_BODY))
                .andExpect(status().is(entry.getValue()))
                .andExpect(jsonPath("$.code").value(AppErrorType.nameOf(appErrorType.getErrorKey())));
        }
    }

    @Test
    void testCancelOrGetOfAReleaseOfAnotherInstanceIs404() throws Exception {
        ConfigurationException notFound = new ConfigurationException(
            "App deployment 50 not found", AppErrorType.APP_DEPLOYMENT_NOT_FOUND);

        when(appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID)).thenThrow(notFound);
        when(appDeploymentFacade.getDeployment(APP_INSTANCE_ID, APP_DEPLOYMENT_ID)).thenThrow(notFound);

        mockMvc.perform(post("/v1/app-instances/30/releases/50/cancel").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("APP_DEPLOYMENT_NOT_FOUND"));
        mockMvc.perform(get("/v1/app-instances/30/releases/50").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("APP_DEPLOYMENT_NOT_FOUND"));
    }

    @Test
    void testCancelOfATerminalReleaseIs409AndAProviderRefusalIs502() throws Exception {
        when(appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID))
            .thenThrow(new ConfigurationException("Terminal", AppErrorType.APP_DEPLOYMENT_TERMINAL))
            .thenThrow(new ConfigurationException("Refused", AppErrorType.APP_DEPLOYMENT_PROVIDER_FAILED));

        mockMvc.perform(post("/v1/app-instances/30/releases/50/cancel").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("APP_DEPLOYMENT_TERMINAL"));
        mockMvc.perform(post("/v1/app-instances/30/releases/50/cancel").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isBadGateway())
            .andExpect(jsonPath("$.code").value("APP_DEPLOYMENT_PROVIDER_FAILED"));
    }

    @Test
    void testGetAppInstanceReleasesCarriesTheProjectVersionAndNoMetadata() throws Exception {
        mockMvc.perform(get("/v1/app-instances/30/releases").header("X-Environment", "DEVELOPMENT"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(APP_DEPLOYMENT_ID))
            .andExpect(jsonPath("$[0].appInstanceId").value(APP_INSTANCE_ID))
            .andExpect(jsonPath("$[0].appVersion.id").value(APP_VERSION_ID))
            .andExpect(jsonPath("$[0].appVersion.projectVersion").value(3))
            .andExpect(jsonPath("$[0].provider").value("EXTERNAL"))
            .andExpect(jsonPath("$[0].status").value("READY"))
            .andExpect(jsonPath("$[0].url").value("https://crm.example.com"))
            .andExpect(jsonPath("$[0].current").value(true))
            .andExpect(jsonPath("$[0].gitCommitSha").value("abc123"))
            .andExpect(jsonPath("$[0].createdBy").value("alice"))
            .andExpect(jsonPath("$[0].createdDate").exists())
            .andExpect(jsonPath("$[0].finishedDate").exists())
            .andExpect(jsonPath("$[0].metadata").doesNotExist());
    }

    @Test
    void testRecordAppInstanceReleasePassesTheBodyAndReturnsCreated() throws Exception {
        mockMvc
            .perform(
                post("/v1/app-instances/30/releases").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(RELEASE_BODY))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(APP_DEPLOYMENT_ID))
            .andExpect(jsonPath("$.appVersion.projectVersion").value(3))
            .andExpect(jsonPath("$.current").value(true));

        verify(appDeploymentFacade).recordDeployment(APP_INSTANCE_ID, "abc123", "https://crm.example.com");
    }

    @Test
    void testRecordAppInstanceReleaseWithoutACommitIs400() throws Exception {
        mockMvc
            .perform(
                post("/v1/app-instances/30/releases").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"url\":\"https://crm.example.com\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verifyNoInteractions(appDeploymentFacade, appInstanceFacade);
    }

    @Test
    void testRecordAppInstanceReleaseWithAUrlThatIsNotHttpIs400() throws Exception {
        when(appDeploymentFacade.recordDeployment(anyLong(), any(), any())).thenThrow(
            new ConfigurationException(
                "The deployment url must be an http or https URL", AppErrorType.APP_DEPLOYMENT_URL_INVALID));

        mockMvc
            .perform(
                post("/v1/app-instances/30/releases").header("X-Environment", "PRODUCTION")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"gitCommitSha\":\"abc123\",\"url\":\"javascript:alert(1)\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("APP_DEPLOYMENT_URL_INVALID"));
    }

    @ParameterizedTest(name = "X-Environment {0}")
    @ValueSource(strings = {
        "STAGING", "PRODUCTION"
    })
    void testRecordReleaseIsAllowedInProduction(String requestEnvironment) throws Exception {
        mockMvc
            .perform(
                post("/v1/app-instances/30/releases").header("X-Environment", requestEnvironment)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(RELEASE_BODY))
            .andExpect(status().isCreated());

        verify(appInstanceFacade).requireAppInstanceInEnvironment(
            APP_INSTANCE_ID, Environment.valueOf(requestEnvironment));
        verify(appDeploymentFacade).recordDeployment(APP_INSTANCE_ID, "abc123", "https://crm.example.com");
    }

    @Test
    void testRecordWithoutAnEnvironmentHeaderIsScopedToProduction() throws Exception {
        mockMvc
            .perform(
                post("/v1/app-instances/30/releases").contentType(MediaType.APPLICATION_JSON)
                    .content(RELEASE_BODY))
            .andExpect(status().isCreated());

        verify(appInstanceFacade).requireAppInstanceInEnvironment(APP_INSTANCE_ID, Environment.PRODUCTION);
    }

    @ParameterizedTest(name = "{0} with X-Environment {1}")
    @MethodSource("routesInEveryEnvironment")
    void testEveryRouteIsAllowedInEveryEnvironment(Route route, String requestEnvironment) throws Exception {
        mockMvc.perform(route.request(requestEnvironment))
            .andExpect(status().is2xxSuccessful());

        route.facadeCall()
            .accept(verify(appDeploymentFacade));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("releaseRoutes")
    void testReleaseRouteOfAnInstanceOfAnotherEnvironmentIs404(Route route) throws Exception {
        doThrow(new ConfigurationException("App instance 30 not found", AppErrorType.APP_INSTANCE_NOT_FOUND))
            .when(appInstanceFacade)
            .requireAppInstanceInEnvironment(APP_INSTANCE_ID, Environment.STAGING);

        mockMvc.perform(route.request("STAGING"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("APP_INSTANCE_NOT_FOUND"));

        verifyNoInteractions(appDeploymentFacade);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("releaseRoutes")
    void testReleaseRouteOfAnotherEnvironmentIs404NotForbiddenWhenTheGuardedFacadeWouldDeny(Route route)
        throws Exception {

        when(appDeploymentFacade.getDeployments(APP_INSTANCE_ID, 50)).thenThrow(new AccessDeniedException("Denied"));
        when(appDeploymentFacade.recordDeployment(anyLong(), any(), any()))
            .thenThrow(new AccessDeniedException("Denied"));
        doThrow(new ConfigurationException("App instance 30 not found", AppErrorType.APP_INSTANCE_NOT_FOUND))
            .when(appInstanceFacade)
            .requireAppInstanceInEnvironment(APP_INSTANCE_ID, Environment.PRODUCTION);

        mockMvc.perform(route.request("PRODUCTION"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("APP_INSTANCE_NOT_FOUND"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("releaseRoutes")
    void testReleaseRouteChecksTheEnvironmentBeforeTheGuardedFacadeCall(Route route) throws Exception {
        mockMvc.perform(route.request("PRODUCTION"))
            .andExpect(status().is2xxSuccessful());

        InOrder inOrder = inOrder(appInstanceFacade, appDeploymentFacade);

        inOrder.verify(appInstanceFacade)
            .requireAppInstanceInEnvironment(APP_INSTANCE_ID, Environment.PRODUCTION);

        route.facadeCall()
            .accept(inOrder.verify(appDeploymentFacade));

        verifyNoMoreInteractions(appInstanceFacade, appDeploymentFacade);
    }

    @Test
    void testListsWithoutALimitAskTheFacadeForTheDefaultFifty() throws Exception {
        mockMvc.perform(get("/v1/app-instances/30/releases").header("X-Environment", "DEVELOPMENT"))
            .andExpect(status().isOk());

        verify(appDeploymentFacade).getDeployments(APP_INSTANCE_ID, AppDeploymentFacade.DEFAULT_LIST_LIMIT);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        1, 7, 200
    })
    void testListsPassTheGivenLimitToTheFacade(int limit) throws Exception {
        when(appDeploymentFacade.getDeployments(APP_INSTANCE_ID, limit)).thenReturn(List.of(appDeploymentDto()));

        mockMvc
            .perform(
                get("/v1/app-instances/30/releases").header("X-Environment", "DEVELOPMENT")
                    .param("limit", String.valueOf(limit)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(APP_DEPLOYMENT_ID));

        verify(appDeploymentFacade).getDeployments(APP_INSTANCE_ID, limit);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        -1, 0, 201
    })
    void testListsWithALimitTheFacadeRefusesAre400(int limit) throws Exception {
        ConfigurationException invalidLimit = new ConfigurationException(
            "The limit must be from 1 to 200", AppErrorType.APP_LIST_LIMIT_INVALID);

        when(appDeploymentFacade.getDeployments(APP_INSTANCE_ID, limit)).thenThrow(invalidLimit);

        mockMvc
            .perform(
                get("/v1/app-instances/30/releases").header("X-Environment", "DEVELOPMENT")
                    .param("limit", String.valueOf(limit)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("APP_LIST_LIMIT_INVALID"));
    }

    @Test
    void testListWithALimitThatIsNotANumberIs400() throws Exception {
        mockMvc
            .perform(
                get("/v1/app-instances/30/releases").header("X-Environment", "DEVELOPMENT")
                    .param("limit", "many"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(appDeploymentFacade);
    }

    @Test
    void testUnknownEnvironmentHeaderIs400() throws Exception {
        mockMvc
            .perform(
                post("/v1/app-instances/30/releases").header("X-Environment", "MOON")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(RELEASE_BODY))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(appDeploymentFacade, appInstanceFacade);
    }

    private static Stream<Route> releaseRoutes() {
        return Stream.of(
            new Route(
                "getAppInstanceReleases",
                environment -> get("/v1/app-instances/30/releases").header("X-Environment", environment),
                facade -> facade.getDeployments(APP_INSTANCE_ID, 50)),
            new Route(
                "recordAppInstanceRelease",
                environment -> post("/v1/app-instances/30/releases").header("X-Environment", environment)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(RELEASE_BODY),
                facade -> facade.recordDeployment(APP_INSTANCE_ID, "abc123", "https://crm.example.com")),
            new Route(
                "getAppInstanceRelease",
                environment -> get("/v1/app-instances/30/releases/50").header("X-Environment", environment),
                facade -> facade.getDeployment(APP_INSTANCE_ID, APP_DEPLOYMENT_ID)),
            new Route(
                "cancelAppInstanceRelease",
                environment -> post("/v1/app-instances/30/releases/50/cancel").header("X-Environment", environment),
                facade -> facade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID)),
            new Route(
                "retryAppInstanceRelease",
                environment -> post("/v1/app-instances/30/releases/retry").header("X-Environment", environment),
                facade -> facade.retry(APP_INSTANCE_ID)));
    }

    private static Stream<Arguments> routesInEveryEnvironment() {
        return releaseRoutes()
            .flatMap(route -> Stream.of("DEVELOPMENT", "STAGING", "PRODUCTION")
                .map(environment -> Arguments.of(route, environment)));
    }

    private static AppVersionDTO appVersionDto() {
        return new AppVersionDTO(
            APP_VERSION_ID, APP_ID, 3, "main", "abc123", new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of()), "alice",
            CREATED_DATE);
    }

    private static AppDeploymentDTO appDeploymentDto() {
        return new AppDeploymentDTO(
            APP_DEPLOYMENT_ID, APP_INSTANCE_ID, appVersionDto(), AppDeploymentProviderType.EXTERNAL, null,
            "https://crm.example.com", AppDeploymentStatus.READY, null, Map.of("internal", "value"), true, "alice",
            CREATED_DATE, FINISHED_DATE, "abc123");
    }

    private record Route(
        String name, Function<String, MockHttpServletRequestBuilder> requestFactory,
        Consumer<AppDeploymentFacade> facadeCall) {

        MockHttpServletRequestBuilder request(String environment) {
            return requestFactory.apply(environment);
        }

        @Override
        public String toString() {
            return name;
        }
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.execution.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.security.service.JwtTokenService;
import com.bytechef.ee.embedded.security.service.SigningKeyService;
import com.bytechef.ee.embedded.security.web.authentication.EmbeddedApiKeyAuthenticationToken;
import com.bytechef.ee.embedded.security.web.configurer.EmbeddedApiKeySecurityConfigurer;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO.Source;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException.Reason;
import com.bytechef.ee.embedded.workflow.execution.facade.EmbeddedWorkflowExecutionFacade;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.tenant.domain.TenantKey;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import io.jsonwebtoken.Jwts;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.test.context.TestSecurityContextHolder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = WorkflowExecutionApiControllerIntTest.WorkflowExecutionApiControllerIntTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(WorkflowExecutionApiController.class)
class WorkflowExecutionApiControllerIntTest {

    private static final long API_KEY_ID = 42L;
    private static final String EXTERNAL_USER_ID = "external-user-1";
    private static final String OTHER_EXTERNAL_USER_ID = "external-user-2";
    private static final long WORKFLOW_EXECUTION_ID = 7L;

    @MockitoBean
    private EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void beforeEach() {
        TestSecurityContextHolder.setAuthentication(createApiKeyAuthentication());
    }

    @Test
    void testGetWorkflowExecutionsPageOfAnotherConnectedUserIsForbidden() throws Exception {
        mockMvc
            .perform(
                get("/v1/{externalUserId}/workflow-executions", OTHER_EXTERNAL_USER_ID))
            .andExpect(status().isForbidden());

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @Test
    void testGetWorkflowExecutionOfAnotherConnectedUserIsForbidden() throws Exception {
        mockMvc
            .perform(
                get("/v1/{externalUserId}/workflow-executions/{id}", OTHER_EXTERNAL_USER_ID, WORKFLOW_EXECUTION_ID))
            .andExpect(status().isForbidden());

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @Test
    void testGetWorkflowExecutionOwnedByAnotherConnectedUserIsForbidden() throws Exception {
        when(
            embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecution(
                EXTERNAL_USER_ID, Environment.STAGING.ordinal(), WORKFLOW_EXECUTION_ID))
                    .thenThrow(new AccessDeniedException("it belongs to another connected user"));

        mockMvc
            .perform(
                get("/v1/{externalUserId}/workflow-executions/{id}", EXTERNAL_USER_ID, WORKFLOW_EXECUTION_ID))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.detail").value("Access denied"))
            .andExpect(content().string(not(containsString("another connected user"))));
    }

    @Test
    void testGetWorkflowExecutionWithoutAnApiKeyOrJwtIsForbidden() throws Exception {
        TestSecurityContextHolder.setAuthentication(
            new TestingAuthenticationToken(new User(EXTERNAL_USER_ID, "", List.of()), "", List.of()));

        mockMvc
            .perform(get("/v1/{externalUserId}/workflow-executions/{id}", EXTERNAL_USER_ID, WORKFLOW_EXECUTION_ID))
            .andExpect(status().isForbidden());

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @Test
    void testGetWorkflowExecutionReturnsAnAutomationRun() throws Exception {
        EmbeddedWorkflowExecutionDTO workflowExecutionDTO = createAutomationWorkflowExecutionDTO();

        when(
            embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecution(
                EXTERNAL_USER_ID, Environment.STAGING.ordinal(), WORKFLOW_EXECUTION_ID))
                    .thenReturn(workflowExecutionDTO);

        TestSecurityContextHolder.setAuthentication(createJwtAuthentication());

        mockMvc
            .perform(
                get("/v1/{externalUserId}/workflow-executions/{id}", EXTERNAL_USER_ID, WORKFLOW_EXECUTION_ID))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(WORKFLOW_EXECUTION_ID))
            .andExpect(jsonPath("$.source").value("AUTOMATION"))
            .andExpect(jsonPath("$.integration").doesNotExist())
            .andExpect(jsonPath("$.status").value("FAILED"))
            .andExpect(jsonPath("$.workflow.label").value("My Workflow"))
            .andExpect(jsonPath("$.taskExecutions.length()").value(1))
            .andExpect(jsonPath("$.taskExecutions[0].status").value("FAILED"));
    }

    @Test
    void testGetWorkflowExecutionsPageWithoutSourceReturnsIntegrationRuns() throws Exception {
        mockWorkflowExecutionsPage();

        mockMvc
            .perform(
                get("/v1/{externalUserId}/workflow-executions", EXTERNAL_USER_ID))
            .andExpect(status().isOk());

        verify(embeddedWorkflowExecutionFacade).getConnectedUserWorkflowExecutions(
            EXTERNAL_USER_ID, Environment.STAGING.ordinal(), Source.INTEGRATION, null, null, null, null, 0);
    }

    @Test
    void testGetWorkflowExecutionsPagePassesTheSourceOn() throws Exception {
        mockWorkflowExecutionsPage();

        mockMvc
            .perform(
                get("/v1/{externalUserId}/workflow-executions", EXTERNAL_USER_ID)
                    .param("source", "AUTOMATION"))
            .andExpect(status().isOk());

        verify(embeddedWorkflowExecutionFacade).getConnectedUserWorkflowExecutions(
            EXTERNAL_USER_ID, Environment.STAGING.ordinal(), Source.AUTOMATION, null, null, null, null, 0);
    }

    @Test
    void testGetWorkflowExecutionsPageUsesTheEnvironmentTheApiKeyAuthenticatedFor() throws Exception {
        mockWorkflowExecutionsPage();

        mockMvc
            .perform(
                get("/v1/{externalUserId}/workflow-executions", EXTERNAL_USER_ID)
                    .header("X-Environment", "production"))
            .andExpect(status().isOk());

        verify(embeddedWorkflowExecutionFacade).getConnectedUserWorkflowExecutions(
            EXTERNAL_USER_ID, Environment.STAGING.ordinal(), Source.INTEGRATION, null, null, null, null, 0);
    }

    @Test
    void testRestartWorkflowExecutionIsAccepted() throws Exception {
        performRestart(EXTERNAL_USER_ID, createApiKeyAuthentication())
            .andExpect(status().isAccepted())
            .andExpect(content().string(""));

        verify(embeddedWorkflowExecutionFacade).restartConnectedUserWorkflowExecution(
            EXTERNAL_USER_ID, Environment.STAGING.ordinal(), WORKFLOW_EXECUTION_ID, API_KEY_ID);
    }

    @Test
    void testRestartWorkflowExecutionWithJwtIsForbidden() throws Exception {
        performRestart(EXTERNAL_USER_ID, createJwtAuthentication())
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @Test
    void testRestartWorkflowExecutionWithJwtAndApiKeyIdIsForbidden() throws Exception {
        performRestart(EXTERNAL_USER_ID, createAuthentication(false, API_KEY_ID))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @Test
    void testRestartWorkflowExecutionWithoutApiKeyIdIsForbidden() throws Exception {
        performRestart(EXTERNAL_USER_ID, createAuthentication(true, null))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @Test
    void testRestartWorkflowExecutionOfAnotherConnectedUserIsForbidden() throws Exception {
        performRestart(OTHER_EXTERNAL_USER_ID, createApiKeyAuthentication())
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @Test
    void testRestartWorkflowExecutionRefusedByTheFacadeIsAnsweredTheSameForEveryCause() throws Exception {
        List<String> responseBodies = new ArrayList<>();

        for (String message : List.of("it does not exist", "it belongs to another connected user")) {
            mockRestartFailure(new AccessDeniedException(message));

            MvcResult mvcResult = performRestart(EXTERNAL_USER_ID, createApiKeyAuthentication())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Access denied"))
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"))
                .andExpect(content().string(not(containsString(message))))
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            responseBodies.add(response.getContentAsString());
        }

        assertThat(responseBodies.getFirst()).isEqualTo(responseBodies.getLast());
    }

    @ParameterizedTest
    @EnumSource(value = Reason.class, mode = EnumSource.Mode.EXCLUDE, names = "PAYMENT_REQUIRED")
    void testRestartWorkflowExecutionThatCannotRunAgainIsAConflict(Reason reason) throws Exception {
        mockRestartFailure(new WorkflowExecutionRestartException(WORKFLOW_EXECUTION_ID, reason));

        performRestart(EXTERNAL_USER_ID, createApiKeyAuthentication())
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.detail").isNotEmpty())
            .andExpect(jsonPath("$.reason").value(reason.name()));
    }

    @Test
    void testRestartWorkflowExecutionRefusedByBillingRequiresPayment() throws Exception {
        mockRestartFailure(
            new WorkflowExecutionRestartException(
                WORKFLOW_EXECUTION_ID, Reason.PAYMENT_REQUIRED, new IllegalStateException("internal cause")));

        performRestart(EXTERNAL_USER_ID, createApiKeyAuthentication())
            .andExpect(status().isPaymentRequired())
            .andExpect(jsonPath("$.status").value(402))
            .andExpect(jsonPath("$.detail").isNotEmpty())
            .andExpect(jsonPath("$.reason").doesNotExist())
            .andExpect(content().string(not(containsString("internal cause"))))
            .andExpect(content().string(not(containsString("Exception"))));
    }

    @Test
    void testRestartWorkflowExecutionChangedByOtherWritesIsAConflictWithoutReason() throws Exception {
        mockRestartFailure(new OptimisticLockingFailureException("Failed to update the job"));

        performRestart(EXTERNAL_USER_ID, createApiKeyAuthentication())
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.reason").doesNotExist())
            .andExpect(content().string(not(containsString("Failed to update the job"))));
    }

    private void mockRestartFailure(RuntimeException exception) {
        doThrow(exception)
            .when(embeddedWorkflowExecutionFacade)
            .restartConnectedUserWorkflowExecution(
                EXTERNAL_USER_ID, Environment.STAGING.ordinal(), WORKFLOW_EXECUTION_ID, API_KEY_ID);
    }

    private void mockWorkflowExecutionsPage() {
        when(
            embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                anyString(), anyLong(), any(), any(), any(), any(), any(), anyInt()))
                    .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
    }

    private ResultActions performRestart(String externalUserId, Authentication authentication) throws Exception {
        TestSecurityContextHolder.setAuthentication(authentication);

        return mockMvc.perform(
            post("/v1/{externalUserId}/workflow-executions/{id}/restart", externalUserId, WORKFLOW_EXECUTION_ID)
                .header("X-Environment", "staging"));
    }

    private static Authentication createApiKeyAuthentication() {
        return createAuthentication(true, API_KEY_ID);
    }

    private static Authentication createAuthentication(boolean apiKeyAuthenticated, @Nullable Long apiKeyId) {
        return new EmbeddedApiKeyAuthenticationToken(
            Environment.STAGING.ordinal(), 5L, new User(EXTERNAL_USER_ID, "", List.of()), apiKeyAuthenticated,
            apiKeyId);
    }

    private static EmbeddedWorkflowExecutionDTO createAutomationWorkflowExecutionDTO() {
        TaskExecutionDTO taskExecutionDTO = new TaskExecutionDTO(
            null, null, null, null, 0, null, 2000L, null, null, null, null, 0, null, null, 0, 0, 0, null, 0, 0, null,
            TaskExecution.Status.FAILED, 0, "HTTP Request", "httpClient/v1/get", null, List.of(), List.of(), null,
            null, List.of(), List.of(), null);

        JobDTO jobDTO = new JobDTO(
            null, null, 0, null, null, WORKFLOW_EXECUTION_ID, Map.of(), null, null, null, Map.of(), Map.of(), null, 0,
            null, Job.Status.FAILED, List.of(taskExecutionDTO), 0, List.of(), "workflow1");

        Workflow workflow = mock(Workflow.class);

        when(workflow.getLabel()).thenReturn("My Workflow");

        return EmbeddedWorkflowExecutionDTO.of(
            new com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO(
                WORKFLOW_EXECUTION_ID, null, null, null, jobDTO, workflow, null));
    }

    private static Authentication createJwtAuthentication() {
        return createAuthentication(false, null);
    }

    @Configuration
    @Import({
        GlobalResponseEntityExceptionHandler.class, JacksonConfiguration.class, WorkflowExecutionApiController.class
    })
    static class WorkflowExecutionApiControllerIntTestConfiguration {
    }

    /**
     * Sends real credentials through the embedded security filter chain, which the other tests in this class replace
     * with a ready authentication.
     */
    @ContextConfiguration(classes = Security.SecurityFilterChainTestConfiguration.class)
    @ExtendWith(SpringExtension.class)
    @TestPropertySource(properties = "openapi.openAPIDefinition.base-path.embedded=/api/embedded")
    @WebAppConfiguration
    static class Security {

        private static final String API_SECRET_KEY = String.valueOf(TenantKey.of("public"));
        private static final long CONNECTED_USER_ID = 5L;
        private static final String JWT_KEY_ID = String.valueOf(TenantKey.of("public"));

        @Autowired
        private ApiKeyService apiKeyService;

        @Autowired
        private ConnectedUserService connectedUserService;

        @Autowired
        private EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade;

        @Autowired
        private SigningKeyService signingKeyService;

        @Autowired
        private WebApplicationContext webApplicationContext;

        private MockMvc mockMvc;

        @BeforeEach
        void beforeEach() {
            reset(apiKeyService, connectedUserService, embeddedWorkflowExecutionFacade, signingKeyService);

            mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        }

        @Test
        void testRestartWithApiKeyIsAcceptedWithoutCsrfToken() throws Exception {
            mockApiKey();
            mockConnectedUser();

            mockMvc.perform(createRestartRequest().header("Authorization", "Bearer " + API_SECRET_KEY))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));

            verify(embeddedWorkflowExecutionFacade).restartConnectedUserWorkflowExecution(
                EXTERNAL_USER_ID, Environment.STAGING.ordinal(), WORKFLOW_EXECUTION_ID, API_KEY_ID);
        }

        @Test
        void testRestartWithJwtIsForbidden() throws Exception {
            KeyPair keyPair = generateKeyPair();

            when(signingKeyService.getPublicKey(JWT_KEY_ID, Environment.STAGING.ordinal()))
                .thenReturn(keyPair.getPublic());

            mockConnectedUser();

            mockMvc.perform(createRestartRequest().header("Authorization", "Bearer " + createJwt(keyPair)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

            verify(connectedUserService).fetchConnectedUser(EXTERNAL_USER_ID, Environment.STAGING.ordinal());
            verifyNoInteractions(embeddedWorkflowExecutionFacade);
        }

        @Test
        void testRestartWithoutCredentialIsUnauthorized() throws Exception {
            mockMvc.perform(createRestartRequest())
                .andExpect(status().isUnauthorized());

            verifyNoInteractions(connectedUserService, embeddedWorkflowExecutionFacade);
        }

        @Test
        void testRestartWithUnknownApiKeyIsUnauthorized() throws Exception {
            mockMvc.perform(createRestartRequest().header("Authorization", "Bearer " + API_SECRET_KEY))
                .andExpect(status().isUnauthorized());

            verifyNoInteractions(embeddedWorkflowExecutionFacade);
        }

        private void mockApiKey() {
            ApiKey apiKey = new ApiKey();

            apiKey.setId(API_KEY_ID);
            apiKey.setType(PlatformType.EMBEDDED);

            when(apiKeyService.fetchApiKey(API_SECRET_KEY, Environment.STAGING.ordinal()))
                .thenReturn(Optional.of(apiKey));
        }

        private void mockConnectedUser() {
            ConnectedUser connectedUser = new ConnectedUser();

            connectedUser.setEnabled(true);
            connectedUser.setEnvironment(Environment.STAGING);
            connectedUser.setExternalId(EXTERNAL_USER_ID);

            ReflectionTestUtils.setField(connectedUser, "id", CONNECTED_USER_ID);

            when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, Environment.STAGING.ordinal()))
                .thenReturn(Optional.of(connectedUser));
        }

        private static String createJwt(KeyPair keyPair) {
            return Jwts.builder()
                .header()
                .keyId(JWT_KEY_ID)
                .and()
                .subject(EXTERNAL_USER_ID)
                .signWith(keyPair.getPrivate())
                .compact();
        }

        private static MockHttpServletRequestBuilder createRestartRequest() {
            return post(
                "/api/embedded/v1/{externalUserId}/workflow-executions/{id}/restart", EXTERNAL_USER_ID,
                WORKFLOW_EXECUTION_ID)
                    .header("X-Environment", "STAGING");
        }

        private static KeyPair generateKeyPair() throws NoSuchAlgorithmException {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

            keyPairGenerator.initialize(2048);

            return keyPairGenerator.generateKeyPair();
        }

        @Configuration
        @EnableWebMvc
        @EnableWebSecurity
        @Import(GlobalResponseEntityExceptionHandler.class)
        static class SecurityFilterChainTestConfiguration {

            @Bean
            ApiKeyService apiKeyService() {
                return mock(ApiKeyService.class);
            }

            @Bean
            ConnectedUserService connectedUserService() {
                return mock(ConnectedUserService.class);
            }

            @Bean
            EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade() {
                return mock(EmbeddedWorkflowExecutionFacade.class);
            }

            @Bean
            EnvironmentService environmentService() {
                return () -> List.of(Environment.values());
            }

            @Bean
            SecurityFilterChain securityFilterChain(
                HttpSecurity http, ApiKeyService apiKeyService, ConnectedUserService connectedUserService,
                EnvironmentService environmentService, SigningKeyService signingKeyService) throws Exception {

                return http
                    .authorizeHttpRequests(authorize -> authorize.anyRequest()
                        .authenticated())
                    // The same entry point as in SecurityConfiguration of the apps.
                    .exceptionHandling(exceptionHandling -> exceptionHandling
                        .defaultAuthenticationEntryPointFor(
                            new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                            PathPatternRequestMatcher.pathPattern("/api/**")))
                    .with(
                        new EmbeddedApiKeySecurityConfigurer(
                            apiKeyService, connectedUserService, environmentService, mock(JwtTokenService.class),
                            signingKeyService),
                        Customizer.withDefaults())
                    .build();
            }

            @Bean
            SigningKeyService signingKeyService() {
                return mock(SigningKeyService.class);
            }

            @Bean
            WorkflowExecutionApiController workflowExecutionApiController(
                EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade) {

                return new WorkflowExecutionApiController(embeddedWorkflowExecutionFacade);
            }
        }
    }
}

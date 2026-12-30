/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppChatDTO;
import com.bytechef.ee.automation.app.dto.AppConversationDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppConversationFacade;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.security.AppUserAuthenticator;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.web.rest.config.ByteChefAppConversationTestConfiguration;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.domain.TenantKey;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = ByteChefAppConversationTestConfiguration.class)
@TestPropertySource(
    properties = {
        "bytechef.app.bytechef-hosting.calls-per-minute=600",
        "bytechef.app.bytechef-hosting.max-request-bytes=1048576", "bytechef.edition=ee",
        "bytechef.security.content-security-policy=default-src 'self'", "bytechef.security.remember-me.key=test",
        "openapi.openAPIDefinition.base-path.automation=/api/automation"
    })
@WebMvcTest(ByteChefAppConversationApiController.class)
class ByteChefAppConversationApiControllerIntTest {

    private static final long APP_INSTANCE_ID = 11L;
    private static final String CLIENT_MESSAGE_ID = "b3f0c1d2-0000-4000-8000-000000000002";
    private static final String CONVERSATION_ID = "b3f0c1d2-0000-4000-8000-000000000001";
    private static final String CSRF_TOKEN = "7b0c0f6e-2f0e-4a53-9d7c-1f6f6c9f3c55";
    private static final int MAX_BODY_BYTES = 65536;
    private static final String MESSAGE_BODY = "{\"clientMessageId\":\"%s\",\"text\":\"Hello\"}".formatted(
        CLIENT_MESSAGE_ID);
    private static final String ROOT_PATH = "/api/automation/internal/bytechef-app-instances/{id}";

    private static final String CHAT_PATH = ROOT_PATH + "/agents/support/chat";
    private static final String CONVERSATION_PATH = ROOT_PATH + "/conversations/" + CONVERSATION_ID;
    private static final String MESSAGES_PATH =
        ROOT_PATH + "/agents/support/conversations/" + CONVERSATION_ID + "/messages";
    private static final String STOP_PATH = CONVERSATION_PATH + "/stop";

    private final String appKey = String.valueOf(TenantKey.of());

    @MockitoBean
    private ApiKeyService apiKeyService;

    @MockitoBean
    private AppConversationFacade appConversationFacade;

    @MockitoBean
    private AppInstanceService appInstanceService;

    @MockitoBean
    private AppProjectAccess appProjectAccess;

    @MockitoBean
    private AppService appService;

    @Autowired
    private ApplicationProperties applicationProperties;

    @MockitoBean
    private AppUserAuthenticator appUserAuthenticator;

    @MockitoBean
    private AuthenticationFailureHandler authenticationFailureHandler;

    @MockitoBean
    private AuthenticationSuccessHandler authenticationSuccessHandler;

    @MockitoBean
    private AuthorityService authorityService;

    @MockitoBean(name = "corsConfigurationSource")
    private CorsConfigurationSource corsConfigurationSource;

    @MockitoBean
    private EnvironmentService environmentService;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private PermissionService permissionService;

    @MockitoBean
    private RememberMeServices rememberMeServices;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private WorkspaceApiKeyService workspaceApiKeyService;

    @BeforeEach
    void beforeEach() {
        AppInstance appInstance = appInstance(AppHostingTarget.BYTECHEF, Environment.PRODUCTION);
        App app = new App();

        app.setId(1L);
        app.setStatus(AppStatus.ACTIVE);

        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenReturn(true);
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.of(appInstance));
        when(appInstanceService.fetchAppInstanceBySecretKey(appKey)).thenReturn(Optional.of(appInstance));
        when(appService.fetchApp(1L)).thenReturn(Optional.of(app));
        when(userService.fetchCurrentUser()).thenAnswer(
            invocation -> Optional.of(user(SecurityUtils.getCurrentUserLogin())));
        when(appConversationFacade.getChat("support")).thenReturn(
            new AppChatDTO("Support", true, null, 8000));
        when(appConversationFacade.getConversation(CONVERSATION_ID)).thenReturn(
            new AppConversationDTO(CONVERSATION_ID, List.of()));
        when(appConversationFacade.sendMessage("support", CONVERSATION_ID, CLIENT_MESSAGE_ID, "Hello")).thenReturn(
            runningAnswer());
    }

    @Test
    void testChatOfAConfirmedAgent() throws Exception {
        AtomicReference<AppPrincipal> appPrincipalReference = new AtomicReference<>();

        when(appConversationFacade.getChat("support")).thenAnswer(invocation -> {
            appPrincipalReference.set(AppPrincipal.getCurrent());

            return new AppChatDTO(
                "Support", true,
                new AppConversationDTO(
                    CONVERSATION_ID,
                    List.of(
                        new AppConversationMessageDTO(
                            "m1", AppConversationMessageRole.USER, AppConversationMessageState.COMPLETED, null,
                            "Hello"),
                        new AppConversationMessageDTO(
                            "m2", AppConversationMessageRole.ASSISTANT, AppConversationMessageState.STOPPED,
                            AppConversationEndReason.APPROVAL, ""))),
                8000);
        });

        mockMvc.perform(get(CHAT_PATH, APP_INSTANCE_ID).session(session()))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(
                content().json(
                    "{\"agentLabel\":\"Support\",\"remembers\":true,\"maxMessageLength\":8000," +
                        "\"conversation\":{\"id\":\"" + CONVERSATION_ID + "\",\"messages\":[" +
                        "{\"id\":\"m1\",\"role\":\"USER\",\"state\":\"COMPLETED\",\"endReason\":null," +
                        "\"text\":\"Hello\"}," +
                        "{\"id\":\"m2\",\"role\":\"ASSISTANT\",\"state\":\"STOPPED\"," +
                        "\"endReason\":\"APPROVAL\",\"text\":\"\"}]}}",
                    JsonCompareMode.STRICT));

        assertThat(appPrincipalReference).hasValue(
            new AppPrincipal("public", 1L, APP_INSTANCE_ID, 7L, Environment.PRODUCTION, new AppUser(5L, "viewer")));
    }

    static Stream<Arguments> chatErrors() {
        return Stream.of(
            Arguments.of(AppErrorType.APP_AGENT_NOT_FOUND, 404, "APP_AGENT_NOT_FOUND"),
            Arguments.of(AppErrorType.APP_AGENT_UNAVAILABLE, 409, "APP_AGENT_UNAVAILABLE"),
            Arguments.of(AppErrorType.APP_DISABLED, 409, "APP_DISABLED"));
    }

    @ParameterizedTest
    @MethodSource("chatErrors")
    void testUnknownAndUnavailableAgentAndDisabledAppAnswerTheirStatus(
        AppErrorType appErrorType, int expectedStatus, String errorCode) throws Exception {

        when(appConversationFacade.getChat("support")).thenThrow(
            new ConfigurationException("Told to the viewer", appErrorType));

        assertProblem(get(CHAT_PATH, APP_INSTANCE_ID), expectedStatus, errorCode);
    }

    static Stream<Arguments> messageErrors() {
        return Stream.of(
            Arguments.of(AppErrorType.APP_AGENT_UNAVAILABLE, 409, "APP_AGENT_UNAVAILABLE"),
            Arguments.of(AppErrorType.APP_CHAT_ANSWER_RUNNING, 409, "APP_CHAT_ANSWER_RUNNING"),
            Arguments.of(AppErrorType.APP_CHAT_DAILY_LIMIT_REACHED, 429, "APP_CHAT_DAILY_LIMIT_REACHED"),
            Arguments.of(AppErrorType.APP_CHAT_MESSAGE_INVALID, 400, "APP_CHAT_MESSAGE_INVALID"),
            Arguments.of(AppErrorType.APP_CONVERSATION_NOT_FOUND, 404, "APP_CONVERSATION_NOT_FOUND"));
    }

    @ParameterizedTest
    @MethodSource("messageErrors")
    void testRefusedMessageAnswersItsStatus(
        AppErrorType appErrorType, int expectedStatus, String errorCode) throws Exception {

        when(appConversationFacade.sendMessage(anyString(), anyString(), anyString(), anyString())).thenThrow(
            new ConfigurationException("Told to the viewer", appErrorType));

        assertProblem(messageRequest(MESSAGE_BODY), expectedStatus, errorCode);
    }

    @Test
    void testTooManyMessagesTellWhenToTryAgain() throws Exception {
        when(appConversationFacade.sendMessage(anyString(), anyString(), anyString(), anyString())).thenThrow(
            new AppCallLimitExceededException(42));

        mockMvc.perform(messageRequest(MESSAGE_BODY).session(session()))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "42"));
    }

    @Test
    void testFirstMessageCreatesTheConversation() throws Exception {
        mockMvc.perform(messageRequest(MESSAGE_BODY).session(session()))
            .andExpect(status().isAccepted())
            .andExpect(
                content().json(
                    "{\"id\":\"m2\",\"role\":\"ASSISTANT\",\"state\":\"RUNNING\",\"endReason\":null,\"text\":\"\"}",
                    JsonCompareMode.STRICT));

        verify(appConversationFacade).sendMessage("support", CONVERSATION_ID, CLIENT_MESSAGE_ID, "Hello");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not json", "[]", "{\"clientMessageId\":\"a\"}", "{\"text\":\"a\"}",
        "{\"clientMessageId\":\"a\",\"text\":1}", "{\"clientMessageId\":\"a\",\"text\":\"a\",\"jobId\":1}",
        "{\"clientMessageId\":\"a\",\"text\":\" \"}"
    })
    void testMalformedMessageIs400(String body) throws Exception {
        assertProblem(messageRequest(body), 400, "APP_CALL_INVALID");

        verifyNoInteractions(appConversationFacade);
    }

    @Test
    void testBodyOverTheLimitIs413() throws Exception {
        String body = "{\"clientMessageId\":\"a\",\"text\":\"%s\"}";

        String longBody = body.formatted("a".repeat(MAX_BODY_BYTES - body.length() + 2));

        assertThat(longBody).hasSize(MAX_BODY_BYTES);

        mockMvc.perform(messageRequest(longBody).session(session()))
            .andExpect(status().isAccepted());

        assertProblem(messageRequest(longBody + " "), 413, "APP_CALL_TOO_LARGE");

        verify(appConversationFacade, times(1)).sendMessage(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void testStop() throws Exception {
        AtomicReference<AppPrincipal> appPrincipalReference = new AtomicReference<>();

        doAnswer(invocation -> {
            appPrincipalReference.set(AppPrincipal.getCurrent());

            return null;
        }).when(appConversationFacade)
            .stopAnswer(CONVERSATION_ID);

        mockMvc.perform(withCsrf(post(STOP_PATH, APP_INSTANCE_ID)).session(session()))
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));

        assertThat(appPrincipalReference.get()).isNotNull();
    }

    @Test
    void testSendingNeedsTheCsrfToken() throws Exception {
        mockMvc.perform(
            post(MESSAGES_PATH, APP_INSTANCE_ID)
                .session(session())
                .contentType(MediaType.APPLICATION_JSON)
                .content(MESSAGE_BODY))
            .andExpect(status().isForbidden());
        mockMvc.perform(post(STOP_PATH, APP_INSTANCE_ID).session(session()))
            .andExpect(status().isForbidden());

        verifyNoInteractions(permissionService, appConversationFacade);
    }

    @Test
    void testRoutesNeedASession() throws Exception {
        for (Supplier<MockHttpServletRequestBuilder> route : routes()) {
            mockMvc.perform(route.get())
                .andExpect(status().isUnauthorized());
        }

        verifyNoInteractions(permissionService, appConversationFacade);
    }

    @Test
    void testPersonWithoutAccessIsRefused() throws Exception {
        for (Supplier<MockHttpServletRequestBuilder> route : routes()) {
            when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenReturn(false);

            String body = getForbiddenBody(route.get());

            when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenReturn(true);
            when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(Optional.empty());

            assertThat(getForbiddenBody(route.get())).isEqualTo(body);

            when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(
                Optional.of(appInstance(AppHostingTarget.VERCEL, Environment.PRODUCTION)));

            assertThat(getForbiddenBody(route.get())).isEqualTo(body);
        }

        verifyNoInteractions(appConversationFacade);
    }

    @Test
    void testPreviewNeedsTheRightToManageTheApp() throws Exception {
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID)).thenReturn(
            Optional.of(appInstance(AppHostingTarget.BYTECHEF, Environment.DEVELOPMENT)));

        for (Supplier<MockHttpServletRequestBuilder> route : routes()) {
            getForbiddenBody(route.get());
        }

        verifyNoInteractions(appConversationFacade);

        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_MANAGE")).thenReturn(true);

        for (Supplier<MockHttpServletRequestBuilder> route : routes()) {
            mockMvc.perform(route.get()
                .session(session()))
                .andExpect(status().is2xxSuccessful());
        }
    }

    @Test
    void testReadsCountAsCallsOfTheAppAndMessagesDoNot() throws Exception {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        int callsPerMinute = bytechefHosting.getCallsPerMinute();

        bytechefHosting.setCallsPerMinute(1);

        try {
            mockMvc.perform(get(CHAT_PATH, APP_INSTANCE_ID).session(session()));

            assertProblem(get(CHAT_PATH, APP_INSTANCE_ID), 429, "APP_CALL_LIMIT_EXCEEDED");
            assertProblem(get(CONVERSATION_PATH, APP_INSTANCE_ID), 429, "APP_CALL_LIMIT_EXCEEDED");

            mockMvc.perform(messageRequest(MESSAGE_BODY).session(session()))
                .andExpect(status().isAccepted());
            mockMvc.perform(withCsrf(post(STOP_PATH, APP_INSTANCE_ID)).session(session()))
                .andExpect(status().isNoContent());
        } finally {
            bytechefHosting.setCallsPerMinute(callsPerMinute);
        }
    }

    @Test
    void testAnswersAreNotStoredByTheBrowser() throws Exception {
        for (Supplier<MockHttpServletRequestBuilder> route : routes()) {
            mockMvc.perform(route.get()
                .session(session()))
                .andExpect(status().is2xxSuccessful())
                .andExpect(header().string("Cache-Control", "no-store"));
        }
    }

    @Test
    void testAppKeyCannotUseTheRoutes() throws Exception {
        for (Supplier<MockHttpServletRequestBuilder> route : routes()) {
            mockMvc.perform(route.get()
                .header("Authorization", "Bearer " + appKey))
                .andExpect(status().isUnauthorized());
            mockMvc.perform(route.get()
                .header("X-App-Key", appKey))
                .andExpect(status().isUnauthorized());
        }

        verifyNoInteractions(permissionService, appConversationFacade);
    }

    @Test
    void testFailureTellsNothingInternal() throws Exception {
        when(appConversationFacade.getConversation(CONVERSATION_ID)).thenThrow(new IllegalStateException("secret"));

        MvcResult mvcResult = mockMvc.perform(get(CONVERSATION_PATH, APP_INSTANCE_ID).session(session()))
            .andExpect(status().isInternalServerError())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        assertThat(response.getContentAsString()).doesNotContain("secret", "Exception", "com.bytechef");
    }

    private static AppInstance appInstance(AppHostingTarget hostingTarget, Environment environment) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(1L);
        appInstance.setEnabled(true);
        appInstance.setEnvironment(environment);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setId(APP_INSTANCE_ID);
        appInstance.setInVersion(true);
        appInstance.setProjectDeploymentEnabled(true);
        appInstance.setProjectDeploymentId(1L);
        appInstance.setWorkspaceId(7L);

        return appInstance;
    }

    private void assertProblem(
        MockHttpServletRequestBuilder requestBuilder, int expectedStatus, String errorCode) throws Exception {

        mockMvc.perform(requestBuilder.session(session()))
            .andExpect(status().is(expectedStatus))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value(errorCode));
    }

    private String getForbiddenBody(MockHttpServletRequestBuilder requestBuilder) throws Exception {
        MvcResult mvcResult = mockMvc.perform(requestBuilder.session(session()))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"))
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        return response.getContentAsString();
    }

    private static MockHttpServletRequestBuilder messageRequest(String body) {
        return withCsrf(
            post(MESSAGES_PATH, APP_INSTANCE_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static List<Supplier<MockHttpServletRequestBuilder>> routes() {
        return List.of(
            () -> get(CHAT_PATH, APP_INSTANCE_ID), () -> get(CONVERSATION_PATH, APP_INSTANCE_ID),
            () -> messageRequest(MESSAGE_BODY), () -> withCsrf(post(STOP_PATH, APP_INSTANCE_ID)));
    }

    private static AppConversationMessageDTO runningAnswer() {
        return new AppConversationMessageDTO(
            "m2", AppConversationMessageRole.ASSISTANT, AppConversationMessageState.RUNNING, null, "");
    }

    private static MockHttpSession session() {
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_USER"));
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                new org.springframework.security.core.userdetails.User("viewer", "", authorities), null, authorities));

        MockHttpSession session = new MockHttpSession();

        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);

        return session;
    }

    private static User user(String login) {
        User user = new User();

        user.setActivated(true);
        user.setId(5L);
        user.setLogin(login);

        return user;
    }

    private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder requestBuilder) {
        return requestBuilder
            .cookie(new Cookie("XSRF-TOKEN", CSRF_TOKEN))
            .header("X-XSRF-TOKEN", CSRF_TOKEN);
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppChatFileContentDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileDTO;
import com.bytechef.ee.automation.app.dto.AppFileUploadDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppChatFileFacade;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.AppTableExecutionFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowExecutionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.security.AppUserAuthenticator;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.table.AppFilePurpose;
import com.bytechef.ee.automation.app.web.rest.config.ByteChefAppFileTestConfiguration;
import com.bytechef.ee.automation.app.web.rest.config.ResponseStreamFilter;
import com.bytechef.ee.automation.app.web.rest.config.TestClock;
import com.bytechef.exception.AbstractErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.exception.DataTableFileNotSentException;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.Principal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = ByteChefAppFileTestConfiguration.class)
@TestPropertySource(
    properties = {
        "bytechef.app.bytechef-hosting.calls-per-minute=600",
        "bytechef.app.bytechef-hosting.max-request-bytes=1024", "bytechef.edition=ee",
        "bytechef.security.content-security-policy=default-src 'self'", "bytechef.security.remember-me.key=test",
        "openapi.openAPIDefinition.base-path.automation=/api/automation"
    })
@WebMvcTest(ByteChefAppFileApiController.class)
class ByteChefAppFileApiControllerIntTest {

    private static final long APP_INSTANCE_ID = 11L;
    private static final String CALLS_PATH = "/api/automation/internal/bytechef-app-instances/{id}/calls";
    private static final byte[] CONTENT = {
        0, 1, -1
    };
    private static final String CSRF_TOKEN = "7b0c0f6e-2f0e-4a53-9d7c-1f6f6c9f3c55";
    private static final String FILES_PATH = "/api/automation/internal/bytechef-app-instances/{id}/files";
    private static final String LIST_BODY = "{\"method\":\"list\",\"key\":\"requests\"}";
    private static final String READ_BODY =
        "{\"key\":\"requests\",\"rowId\":7,\"column\":\"photo\",\"purpose\":\"SHOW\"}";
    private static final String UPLOADS_PATH = "/api/automation/internal/bytechef-app-instances/{id}/uploads";
    private static final String CHAT_FILE_PATH = "/api/automation/internal/bytechef-app-instances/{id}/chat-files/f1";
    private static final String CHAT_UPLOADS_PATH =
        "/api/automation/internal/bytechef-app-instances/{id}/agents/support/chat-files";
    private static final AppPrincipal VIEWER_PRINCIPAL = new AppPrincipal(
        "public", 1L, APP_INSTANCE_ID, 7L, Environment.PRODUCTION, new AppUser(5L, "viewer"));

    @MockitoBean
    private AppChatFileFacade appChatFileFacade;

    @MockitoBean
    private ApiKeyService apiKeyService;

    @MockitoBean
    private AppFacade appFacade;

    @MockitoBean
    private AppInstanceService appInstanceService;

    @MockitoBean
    private AppProjectAccess appProjectAccess;

    @Autowired
    private ApplicationProperties applicationProperties;

    @MockitoBean
    private AppService appService;

    @MockitoBean
    private AppTableExecutionFacade appTableExecutionFacade;

    @MockitoBean
    private AppUserAuthenticator appUserAuthenticator;

    @MockitoBean
    private AppWorkflowExecutionFacade appWorkflowExecutionFacade;

    @MockitoBean
    private AuthenticationFailureHandler authenticationFailureHandler;

    @MockitoBean
    private AuthenticationSuccessHandler authenticationSuccessHandler;

    @MockitoBean
    private AuthorityService authorityService;

    @MockitoBean
    private ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade;

    @MockitoBean
    private ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade;

    @MockitoBean
    private ByteChefAppPublishFacade byteChefAppPublishFacade;

    @MockitoBean
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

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

    @Autowired
    private TestClock testClock;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private WorkspaceApiKeyService workspaceApiKeyService;

    @BeforeEach
    void beforeEach() {
        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenReturn(true);
        when(appInstanceService.fetchAppInstance(APP_INSTANCE_ID))
            .thenReturn(Optional.of(appInstance(APP_INSTANCE_ID, AppHostingTarget.BYTECHEF)));
        when(userService.isUserActivated(anyString())).thenReturn(true);
        when(userService.fetchCurrentUser()).thenAnswer(
            invocation -> Optional.of(user(SecurityUtils.getCurrentUserLogin())));
        when(appTableExecutionFacade.list(anyString(), isNull(), any())).thenReturn(new AppTablePageDTO(List.of(), 0));
        when(appTableExecutionFacade.uploadFile(anyString(), isNull(), anyString(), anyString(), any(), any()))
            .thenReturn(new AppFileUploadDTO("upload-1", "cat.png", 3, "image/png", true));

        stubFile("cat.png", CONTENT);
    }

    @Test
    void testChatFileIsUploadedAsTheApp() throws Exception {
        AtomicReference<AppPrincipal> appPrincipalReference = new AtomicReference<>();

        when(appChatFileFacade.uploadFile(eq("support"), eq("\u017daba 1.png"), eq(OptionalLong.of(3)), any()))
            .thenAnswer(invocation -> {
                appPrincipalReference.set(AppPrincipal.getCurrent());

                return new AppChatFileDTO("f1", "\u017daba 1.png", 3, AppConversationFileType.PNG);
            });

        mockMvc.perform(
            withCsrf(
                post(CHAT_UPLOADS_PATH, APP_INSTANCE_ID)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header("X-ByteChef-File-Name", "%C5%BDaba%201.png")
                    .content(CONTENT)
                    .session(session("viewer"))))
            .andExpect(status().isCreated())
            .andExpect(header().stringValues("Cache-Control", "no-store"))
            .andExpect(
                content().json(
                    "{\"id\":\"f1\",\"name\":\"\u017daba 1.png\",\"size\":3,\"type\":\"PNG\"}",
                    JsonCompareMode.STRICT));

        assertThat(appPrincipalReference).hasValue(VIEWER_PRINCIPAL);
    }

    @Test
    void testChatFileIsRefusedInAnotherContentType() throws Exception {
        mockMvc.perform(
            withCsrf(
                post(CHAT_UPLOADS_PATH, APP_INSTANCE_ID)
                    .contentType(MediaType.TEXT_PLAIN)
                    .header("X-ByteChef-File-Name", "a.txt")
                    .content(CONTENT)
                    .session(session("viewer"))))
            .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(appChatFileFacade);
    }

    @Test
    void testChatFileIsADownload() throws Exception {
        when(appChatFileFacade.getFile("f1")).thenReturn(
            new AppChatFileContentDTO("\u017daba \"1\".csv", AppConversationFileType.CSV, CONTENT));

        mockMvc.perform(get(CHAT_FILE_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isOk())
            .andExpect(content().bytes(CONTENT))
            .andExpect(header().stringValues("Content-Type", "text/csv"))
            .andExpect(header().stringValues("Cache-Control", "no-store"))
            .andExpect(header().stringValues("X-Content-Type-Options", "nosniff"))
            .andExpect(header().stringValues("Content-Security-Policy", "sandbox"))
            .andExpect(header().string("Content-Disposition", startsWith("attachment; ")));
    }

    @Test
    void testChatFileIsRemoved() throws Exception {
        mockMvc.perform(withCsrf(delete(CHAT_FILE_PATH, APP_INSTANCE_ID).session(session("viewer"))))
            .andExpect(status().isNoContent());

        verify(appChatFileFacade).deleteFile("f1");
    }

    @Test
    void testUnknownChatFileIsNotFound() throws Exception {
        when(appChatFileFacade.getFile("f1")).thenThrow(
            new ConfigurationException("File not found", AppErrorType.APP_FILE_NOT_FOUND));

        mockMvc.perform(get(CHAT_FILE_PATH, APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isNotFound());
    }

    @Test
    void testUploadRunsAsTheAppAndAnswersWithTheUpload() throws Exception {
        AtomicReference<AppPrincipal> appPrincipalReference = new AtomicReference<>();
        AtomicReference<byte[]> contentReference = new AtomicReference<>();

        when(appTableExecutionFacade.uploadFile(anyString(), isNull(), anyString(), anyString(), any(), any()))
            .thenAnswer(invocation -> {
                InputStream inputStream = invocation.getArgument(5);

                appPrincipalReference.set(AppPrincipal.getCurrent());
                contentReference.set(inputStream.readAllBytes());

                return new AppFileUploadDTO("upload-1", "cat.png", 3, "image/png", true);
            });

        MockHttpSession session = session("viewer");

        mockMvc.perform(uploadRequest(APP_INSTANCE_ID).session(session))
            .andExpect(status().isCreated())
            .andExpect(header().stringValues("Cache-Control", "no-store"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(
                content().json(
                    "{\"uploadId\":\"upload-1\",\"name\":\"cat.png\",\"size\":3,\"type\":\"image/png\"," +
                        "\"isPicture\":true}",
                    JsonCompareMode.STRICT));

        assertThat(appPrincipalReference).hasValue(VIEWER_PRINCIPAL);
        assertThat(contentReference.get()).isEqualTo(CONTENT);

        verify(appTableExecutionFacade).uploadFile(
            eq("requests"), isNull(), eq("photo"),
            eq("\u017daba 1.png"), eq(OptionalLong.of(3)),
            any());

        assertSessionIsTheUsers(session);
    }

    @Test
    void testUploadWithoutALengthTellsNone() throws Exception {
        MockHttpServletRequestBuilder requestBuilder = withCsrf(
            post(UPLOADS_PATH + "?key=requests&column=photo", APP_INSTANCE_ID)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("X-ByteChef-File-Name", "cat.png")
                .session(session("viewer")));

        mockMvc.perform(requestBuilder)
            .andExpect(status().isCreated());

        verify(appTableExecutionFacade).uploadFile(
            anyString(), isNull(), anyString(), anyString(), eq(OptionalLong.empty()),
            any());
    }

    @ParameterizedTest
    @EnumSource
    void testReadRunsAsTheAppAndAnswersWithTheFile(AppFilePurpose appFilePurpose) throws Exception {
        AtomicReference<AppPrincipal> appPrincipalReference = new AtomicReference<>();

        when(appTableExecutionFacade.getFile("requests", null, 7L, "photo", appFilePurpose))
            .thenAnswer(invocation -> {
                appPrincipalReference.set(AppPrincipal.getCurrent());

                return createFile("cat.png", CONTENT);
            });

        MockHttpSession session = session("viewer");

        mockMvc.perform(
            readRequest(APP_INSTANCE_ID, READ_BODY.replace("SHOW", appFilePurpose.name())).session(session))
            .andExpect(status().isOk())
            .andExpect(content().bytes(CONTENT))
            .andExpect(header().stringValues("Content-Type", "image/png"))
            .andExpect(header().longValue("Content-Length", 3))
            .andExpect(header().stringValues("Cache-Control", "no-store"))
            .andExpect(header().stringValues("X-Content-Type-Options", "nosniff"))
            .andExpect(header().stringValues("Content-Security-Policy", "default-src 'none'; sandbox"))
            .andExpect(header().stringValues("Cross-Origin-Resource-Policy", "same-origin"));

        assertThat(appPrincipalReference).hasValue(VIEWER_PRINCIPAL);

        assertSessionIsTheUsers(session);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a\"b\r\nX: y.html", "\u017daba.png"
    })
    void testReadKeepsEveryNameInOneValidHeader(String name) throws Exception {
        stubFile(name, CONTENT);

        MvcResult mvcResult = read(READ_BODY)
            .andExpect(status().isOk())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        List<String> values = response.getHeaders(HttpHeaders.CONTENT_DISPOSITION);

        assertThat(values).hasSize(1);
        assertThat(values.getFirst())
            .startsWith("attachment;")
            .matches("[\\x20-\\x7e]+");
        assertThat(response.getHeaderNames()).doesNotContain("X");

        ContentDisposition contentDisposition = ContentDisposition.parse(values.getFirst());

        assertThat(contentDisposition.getFilename()).isEqualTo(name);
    }

    @ParameterizedTest
    @EnumSource
    void testRequiresAppUseBeforeAnythingElse(Route route) throws Exception {
        when(permissionService.hasResourceScope(APP_INSTANCE_ID, "AppInstance", "APP_USE")).thenReturn(false);

        String callBody = getForbiddenBody(callRequest(APP_INSTANCE_ID));

        assertThat(getForbiddenBody(route.createRequest(APP_INSTANCE_ID)))
            .isEqualTo(route.withPathOfTheRoute(callBody));

        mockMvc.perform(
            withCsrf(post(UPLOADS_PATH, APP_INSTANCE_ID))
                .contentType(MediaType.TEXT_PLAIN)
                .session(session("viewer")))
            .andExpect(status().isForbidden());

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @EnumSource
    void testUnknownInstanceAndOneHostedElsewhereAnswerLikeAMissingScope(Route route) throws Exception {
        String missingScopeBody = getForbiddenBody(route.createRequest(12L));

        when(permissionService.hasResourceScope(anyLong(), anyString(), anyString())).thenReturn(true);
        when(appInstanceService.fetchAppInstance(12L)).thenReturn(Optional.empty());

        assertThat(getForbiddenBody(route.createRequest(12L))).isEqualTo(missingScopeBody);

        when(appInstanceService.fetchAppInstance(12L))
            .thenReturn(Optional.of(appInstance(12L, AppHostingTarget.VERCEL)));

        assertThat(getForbiddenBody(route.createRequest(12L))).isEqualTo(missingScopeBody);

        for (String appInstanceId : List.of("99999999999999999999", "abc")) {
            assertThat(getForbiddenBody(route.createRequest(appInstanceId)))
                .isEqualTo(missingScopeBody.replace("/12/", "/" + appInstanceId + "/"));
        }

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @EnumSource
    void testDevelopmentInstanceNeedsAppManage(Route route) throws Exception {
        String missingScopeBody = getForbiddenBody(route.createRequest(12L));

        AppInstance developmentAppInstance = appInstance(12L, AppHostingTarget.BYTECHEF);

        developmentAppInstance.setEnvironment(Environment.DEVELOPMENT);

        when(permissionService.hasResourceScope(12L, "AppInstance", "APP_USE")).thenReturn(true);
        when(appInstanceService.fetchAppInstance(12L)).thenReturn(Optional.of(developmentAppInstance));

        assertThat(getForbiddenBody(route.createRequest(12L))).isEqualTo(missingScopeBody);

        verifyNoInteractions(appTableExecutionFacade);

        when(permissionService.hasResourceScope(12L, "AppInstance", "APP_MANAGE")).thenReturn(true);

        mockMvc.perform(
            route.createRequest(12L)
                .session(session("viewer")))
            .andExpect(status().is2xxSuccessful());
    }

    @ParameterizedTest
    @EnumSource
    void testPreviewNeedsAppManageAndItsProject(Route route) throws Exception {
        String missingScopeBody = getForbiddenBody(route.createRequest(12L));

        AppInstance preview = appInstance(12L, AppHostingTarget.BYTECHEF);

        preview.setEnvironment(Environment.DEVELOPMENT);
        preview.setProjectDeploymentId(null);

        when(permissionService.hasResourceScope(12L, "AppInstance", "APP_USE")).thenReturn(true);
        when(appInstanceService.fetchAppInstance(12L)).thenReturn(Optional.of(preview));
        when(appProjectAccess.isAppInstanceAccessible(preview)).thenReturn(true);

        assertThat(getForbiddenBody(route.createRequest(12L))).isEqualTo(missingScopeBody);

        when(permissionService.hasResourceScope(12L, "AppInstance", "APP_MANAGE")).thenReturn(true);
        when(appProjectAccess.isAppInstanceAccessible(preview)).thenReturn(false);

        assertThat(getForbiddenBody(route.createRequest(12L))).isEqualTo(missingScopeBody);

        verifyNoInteractions(appTableExecutionFacade);

        when(appProjectAccess.isAppInstanceAccessible(preview)).thenReturn(true);

        mockMvc.perform(
            route.createRequest(12L)
                .session(session("viewer")))
            .andExpect(status().is2xxSuccessful());
    }

    @ParameterizedTest
    @EnumSource
    void testRequiresASessionAndACsrfToken(Route route) throws Exception {
        mockMvc.perform(route.createRequest(APP_INSTANCE_ID))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(
            route.createRequestWithoutCsrf(APP_INSTANCE_ID)
                .session(session("viewer")))
            .andExpect(status().isForbidden());

        verifyNoInteractions(permissionService, appTableExecutionFacade);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "application/json", "application/x-www-form-urlencoded", "multipart/form-data; boundary=x", "image/png",
        "nothing"
    })
    void testUploadOfAnotherContentTypeIs415(@Nullable String contentType) throws Exception {
        MockHttpServletRequestBuilder requestBuilder = withCsrf(
            post(UPLOADS_PATH + "?key=requests&column=photo", APP_INSTANCE_ID)
                .content(CONTENT)
                .header("X-ByteChef-File-Name", "cat.png")
                .session(session("viewer")));

        if (contentType != null) {
            requestBuilder.header("Content-Type", contentType);
        }

        mockMvc.perform(requestBuilder)
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(header().stringValues("Cache-Control", "no-store"))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("The content type of the body is not supported"))
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_INVALID"))
            .andExpect(jsonPath("$.errorKey").value(AppErrorType.APP_CALL_INVALID.getErrorKey()));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "?key=requests&key=orders"
    })
    void testUploadWithAFormBodyIs415WhateverItsParametersAre(String query) throws Exception {
        MockHttpServletRequestBuilder requestBuilder = withCsrf(
            post(UPLOADS_PATH + query, APP_INSTANCE_ID)
                .content("key=requests&column=photo")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .session(session("viewer")));

        mockMvc.perform(requestBuilder)
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_INVALID"));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @Test
    void testReadOfAnotherContentTypeIs415() throws Exception {
        MockHttpServletRequestBuilder requestBuilder = withCsrf(
            post(FILES_PATH, APP_INSTANCE_ID)
                .content(READ_BODY)
                .contentType(MediaType.TEXT_PLAIN)
                .session(session("viewer")));

        mockMvc.perform(requestBuilder)
            .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", "a%2", "%BD", "my photo.png"
    })
    void testUploadWithoutAValidNameIs400(@Nullable String name) throws Exception {
        MockHttpServletRequestBuilder requestBuilder = withCsrf(
            post(UPLOADS_PATH + "?key=requests&column=photo", APP_INSTANCE_ID)
                .content(CONTENT)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .session(session("viewer")));

        if (name != null) {
            requestBuilder.header("X-ByteChef-File-Name", name);
        }

        mockMvc.perform(requestBuilder)
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("The name of the file is missing or not valid"))
            .andExpect(jsonPath("$.errorCode").value("APP_FILE_NAME_INVALID"));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "?key=requests", "?column=photo", "?key=&column=photo", "?key=requests&column=photo&column=title"
    })
    void testUploadWithoutKeyAndColumnIs400(String query) throws Exception {
        MockHttpServletRequestBuilder requestBuilder = withCsrf(
            post(UPLOADS_PATH + query, APP_INSTANCE_ID)
                .content(CONTENT)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("X-ByteChef-File-Name", "cat.png")
                .session(session("viewer")));

        mockMvc.perform(requestBuilder)
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_INVALID"));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not json", "[]", "{}", "{\"key\":\"requests\",\"rowId\":7,\"column\":\"photo\"}",
        "{\"key\":\"requests\",\"rowId\":7,\"column\":\"photo\",\"purpose\":null}",
        "{\"key\":\"requests\",\"rowId\":7,\"column\":\"photo\",\"purpose\":\"show\"}",
        "{\"key\":\"requests\",\"rowId\":7,\"column\":\"photo\",\"purpose\":\"PRINT\"}",
        "{\"key\":\"requests\",\"rowId\":7,\"column\":\"photo\",\"purpose\":\"SHOW\",\"rows\":\"ALL\"}",
        "{\"rowId\":7,\"column\":\"photo\",\"purpose\":\"SHOW\"}",
        "{\"key\":\"requests\",\"column\":\"photo\",\"purpose\":\"SHOW\"}",
        "{\"key\":\"requests\",\"rowId\":\"a\",\"column\":\"photo\",\"purpose\":\"SHOW\"}",
        "{\"key\":\"requests\",\"rowId\":7,\"purpose\":\"SHOW\"}"
    })
    void testMalformedReadIs400(String body) throws Exception {
        read(body)
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_INVALID"));

        verifyNoInteractions(appTableExecutionFacade);
    }

    @Test
    void testReadBodyLimit() throws Exception {
        String longestBody = READ_BODY + " ".repeat(1024 - READ_BODY.length());

        read(longestBody)
            .andExpect(status().isOk());
        read(longestBody + " ")
            .andExpect(status().isContentTooLarge())
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_TOO_LARGE"));
    }

    @ParameterizedTest
    @MethodSource("appErrors")
    void testAppErrorsAnswerLikeACall(Route route, ConfigurationException exception, int expectedStatus)
        throws Exception {

        stubFailure(exception);

        mockMvc.perform(
            route.createRequest(APP_INSTANCE_ID)
                .session(session("viewer")))
            .andExpect(status().is(expectedStatus))
            .andExpect(jsonPath("$.errorCode").value(AppErrorType.nameOf(exception.getErrorKey())))
            .andExpect(jsonPath("$.errorKey").value(exception.getErrorKey()));

        assertAnswersLikeACall(route);
    }

    @ParameterizedTest
    @MethodSource("unexpectedExceptions")
    void testUnexpectedExceptionIs500WithAGeneralMessage(Route route, RuntimeException exception) throws Exception {
        stubFailure(exception);

        mockMvc.perform(
            route.createRequest(APP_INSTANCE_ID)
                .session(session("viewer")))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.detail").value("The call failed"));

        assertAnswersLikeACall(route);
    }

    @Test
    void testUploadOverTheLimitIs429() throws Exception {
        stubFailure(new AppCallLimitExceededException("Too many files are being uploaded", 17));

        mockMvc.perform(uploadRequest(APP_INSTANCE_ID).session(session("viewer")))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().stringValues("Retry-After", "17"))
            .andExpect(jsonPath("$.detail").value("Too many files are being uploaded"))
            .andExpect(jsonPath("$.errorCode").value("APP_CALL_LIMIT_EXCEEDED"));
    }

    @Test
    void testFileRoutesCountNoCall() throws Exception {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        int callsPerMinute = bytechefHosting.getCallsPerMinute();
        long appInstanceId = 21L;

        when(permissionService.hasResourceScope(appInstanceId, "AppInstance", "APP_USE")).thenReturn(true);
        when(appInstanceService.fetchAppInstance(appInstanceId))
            .thenReturn(Optional.of(appInstance(appInstanceId, AppHostingTarget.BYTECHEF)));

        bytechefHosting.setCallsPerMinute(1);

        try {
            for (int index = 0; index < 3; index++) {
                for (Route route : Route.values()) {
                    mockMvc.perform(
                        route.createRequest(appInstanceId)
                            .session(session("viewer")))
                        .andExpect(status().is2xxSuccessful());
                }
            }

            mockMvc.perform(callRequest(appInstanceId).session(session("viewer")))
                .andExpect(status().isOk());
            mockMvc.perform(callRequest(appInstanceId).session(session("viewer")))
                .andExpect(status().isTooManyRequests());

            for (Route route : Route.values()) {
                mockMvc.perform(
                    route.createRequest(appInstanceId)
                        .session(session("viewer")))
                    .andExpect(status().is2xxSuccessful());
            }
        } finally {
            bytechefHosting.setCallsPerMinute(callsPerMinute);
        }
    }

    @Test
    @Timeout(60)
    void testReadKeepsItsPlaceUntilTheBytesAreWritten() throws Exception {
        CountDownLatch writingLatch = new CountDownLatch(4);
        CountDownLatch finishLatch = new CountDownLatch(1);
        List<Future<ResultActions>> futures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(4)) {
            try {
                for (int index = 0; index < 4; index++) {
                    futures.add(
                        executorService.submit(
                            () -> readInto(new BlockingOutputStream(writingLatch, finishLatch))));
                }

                writingLatch.await();

                read(READ_BODY)
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().stringValues("Retry-After", "2"))
                    .andExpect(header().stringValues("Cache-Control", "no-store"))
                    .andExpect(header().doesNotExist("Content-Disposition"))
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value("Too many files are being opened. Try again in a moment."))
                    .andExpect(jsonPath("$.errorCode").value("APP_CALL_LIMIT_EXCEEDED"));

                verify(appTableExecutionFacade, times(4)).getFile("requests", null, 7L, "photo", AppFilePurpose.SHOW);

                mockMvc.perform(readRequest(APP_INSTANCE_ID, READ_BODY).session(session("colleague")))
                    .andExpect(status().isOk());
            } finally {
                finishLatch.countDown();
            }

            for (Future<ResultActions> future : futures) {
                ResultActions resultActions = future.get();

                resultActions.andExpect(status().isOk());
            }
        }

        read(READ_BODY)
            .andExpect(status().isOk());
    }

    @Test
    void testPlaceIsFreeAfterTheReaderHungUp() throws Exception {
        for (int index = 0; index < 11; index++) {
            RecordingOutputStream outputStream = new RecordingOutputStream(() -> {
                throw new IOException("Broken pipe");
            });

            readInto(outputStream)
                .andExpect(status().isOk());

            assertThat(outputStream.toByteArray()).isEqualTo(CONTENT);
        }

        read(READ_BODY)
            .andExpect(status().isOk());
    }

    @Test
    void testSlowReaderLosesItsPlaceAfterTwoMinutes() throws Exception {
        byte[] content = new byte[40_000];

        Arrays.fill(content, (byte) 7);

        stubFile("cat.png", content);

        for (int index = 0; index < 11; index++) {
            try (RecordingOutputStream outputStream = new RecordingOutputStream(
                () -> testClock.advance(Duration.ofSeconds(61)))) {

                assertThatExceptionOfType(DataTableFileNotSentException.class)
                    .isThrownBy(() -> readInto(outputStream));

                assertThat(outputStream.toByteArray()).isEqualTo(Arrays.copyOf(content, 16_384));
            }
        }

        read(READ_BODY)
            .andExpect(status().isOk())
            .andExpect(content().bytes(content));
    }

    static Stream<Arguments> appErrors() {
        return Stream.of(
            Arguments.of(Route.UPLOADS, createException(AppErrorType.APP_DISABLED), 409),
            Arguments.of(Route.UPLOADS, createException(AppErrorType.APP_FILE_TOO_LARGE), 413),
            Arguments.of(Route.UPLOADS, createException(AppErrorType.APP_FILE_EMPTY), 400),
            Arguments.of(Route.UPLOADS, createException(AppErrorType.APP_FILE_NOT_RECEIVED), 400),
            Arguments.of(Route.UPLOADS, createException(AppErrorType.APP_FILE_SPACE_EXCEEDED), 507),
            Arguments.of(Route.UPLOADS, createException(AppErrorType.APP_FILE_NOT_STORED), 500),
            Arguments.of(Route.UPLOADS, createException(AppErrorType.APP_DATA_TABLE_NOT_FOUND), 404),
            Arguments.of(Route.FILES, createException(AppErrorType.APP_DISABLED), 409),
            Arguments.of(Route.FILES, createException(AppErrorType.APP_FILE_NOT_FOUND), 404),
            Arguments.of(Route.FILES, createException(AppErrorType.APP_FILE_NOT_READ), 500));
    }

    static Stream<Arguments> unexpectedExceptions() {
        List<RuntimeException> exceptions = List.of(
            new IllegalArgumentException("secret"),
            new ConfigurationException("secret", new AbstractErrorType(String.class, 120) {}));

        return Stream.of(Route.values())
            .flatMap(route -> exceptions.stream()
                .map(exception -> Arguments.of(route, exception)));
    }

    private static AppInstance appInstance(long id, AppHostingTarget hostingTarget) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(1L);
        appInstance.setEnvironment(Environment.PRODUCTION);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setId(id);
        appInstance.setEnabled(true);
        appInstance.setInVersion(true);
        appInstance.setProjectDeploymentEnabled(true);
        appInstance.setProjectDeploymentId(1L);
        appInstance.setWorkspaceId(7L);

        return appInstance;
    }

    private void assertAnswersLikeACall(Route route) throws Exception {
        MockHttpServletResponse callResponse = getResponse(callRequest(APP_INSTANCE_ID));
        MockHttpServletResponse response = getResponse(route.createRequest(APP_INSTANCE_ID));

        assertThat(response.getStatus()).isEqualTo(callResponse.getStatus());
        assertThat(response.getContentAsString())
            .isEqualTo(route.withPathOfTheRoute(callResponse.getContentAsString()));
        assertThat(response.getHeaders("Cache-Control")).containsExactly("no-store");
        assertThat(response.getContentType()).isEqualTo(callResponse.getContentType());
    }

    private static void assertSessionIsTheUsers(MockHttpSession session) {
        SecurityContext securityContext = (SecurityContext) session.getAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);

        assertThat(securityContext).isNotNull()
            .extracting(SecurityContext::getAuthentication)
            .extracting(Principal::getName)
            .isEqualTo("viewer");
    }

    private static MockHttpServletRequestBuilder callRequest(Object appInstanceId) {
        return withCsrf(
            post(CALLS_PATH, appInstanceId)
                .content(LIST_BODY)
                .contentType(MediaType.APPLICATION_JSON));
    }

    private static ConfigurationException createException(AppErrorType appErrorType) {
        return new ConfigurationException("The reason", appErrorType);
    }

    private static DataTableFileContent createFile(String name, byte[] content) {
        return new DataTableFileContent(new DataTableFileInfo(3, name, "image/png", content.length, true), content);
    }

    private String getForbiddenBody(MockHttpServletRequestBuilder requestBuilder) throws Exception {
        MockHttpServletResponse response = getResponse(requestBuilder);

        assertThat(response.getStatus()).isEqualTo(403);

        return response.getContentAsString();
    }

    private MockHttpServletResponse getResponse(MockHttpServletRequestBuilder requestBuilder) throws Exception {
        MvcResult mvcResult = mockMvc.perform(requestBuilder.session(session("viewer")))
            .andReturn();

        return mvcResult.getResponse();
    }

    private ResultActions read(String body) throws Exception {
        return mockMvc.perform(readRequest(APP_INSTANCE_ID, body).session(session("viewer")));
    }

    private ResultActions readInto(OutputStream outputStream) throws Exception {
        return mockMvc.perform(
            readRequest(APP_INSTANCE_ID, READ_BODY)
                .requestAttr(ResponseStreamFilter.OUTPUT_STREAM_ATTRIBUTE, outputStream)
                .session(session("viewer")));
    }

    private static MockHttpServletRequestBuilder readRequest(Object appInstanceId, String body) {
        return withCsrf(
            post(FILES_PATH, appInstanceId)
                .content(body)
                .contentType(MediaType.APPLICATION_JSON));
    }

    private void stubFailure(RuntimeException exception) {
        when(appTableExecutionFacade.getFile(anyString(), isNull(), anyLong(), anyString(), any()))
            .thenThrow(exception);
        when(appTableExecutionFacade.list(anyString(), isNull(), any())).thenThrow(exception);
        when(appTableExecutionFacade.uploadFile(anyString(), isNull(), anyString(), anyString(), any(), any()))
            .thenThrow(exception);
    }

    private void stubFile(String name, byte[] content) {
        when(appTableExecutionFacade.getFile("requests", null, 7L, "photo", AppFilePurpose.SHOW))
            .thenReturn(createFile(name, content));
    }

    private static MockHttpServletRequestBuilder uploadRequest(Object appInstanceId) {
        return withCsrf(uploadRequestWithoutCsrf(appInstanceId));
    }

    private static MockHttpServletRequestBuilder uploadRequestWithoutCsrf(Object appInstanceId) {
        return post(UPLOADS_PATH + "?key=requests&column=photo", appInstanceId)
            .content(CONTENT)
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header("X-ByteChef-File-Name", "%C5%BDaba%201.png");
    }

    private static MockHttpSession session(String login) {
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_USER"));
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                new org.springframework.security.core.userdetails.User(login, "", authorities), null, authorities));

        MockHttpSession session = new MockHttpSession();

        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);

        return session;
    }

    private static User user(String login) {
        User user = new User();

        user.setActivated(true);
        user.setId("viewer".equals(login) ? 5L : 6L);
        user.setLogin(login);

        return user;
    }

    private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder requestBuilder) {
        return requestBuilder
            .cookie(new Cookie("XSRF-TOKEN", CSRF_TOKEN))
            .header("X-XSRF-TOKEN", CSRF_TOKEN);
    }

    private static final class BlockingOutputStream extends ByteArrayOutputStream {

        private final CountDownLatch finishLatch;
        private final CountDownLatch writingLatch;

        private BlockingOutputStream(CountDownLatch writingLatch, CountDownLatch finishLatch) {
            this.finishLatch = finishLatch;
            this.writingLatch = writingLatch;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            writingLatch.countDown();

            try {
                finishLatch.await();
            } catch (InterruptedException interruptedException) {
                throw new IllegalStateException(interruptedException);
            }

            super.write(bytes, offset, length);
        }
    }

    private static final class RecordingOutputStream extends OutputStream {

        private final ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        private final WriteListener writeListener;

        private RecordingOutputStream(WriteListener writeListener) {
            this.writeListener = writeListener;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            byteArrayOutputStream.write(bytes, offset, length);

            writeListener.onWrite();
        }

        @Override
        public void write(int value) throws IOException {
            byteArrayOutputStream.write(value);

            writeListener.onWrite();
        }

        private byte[] toByteArray() {
            return byteArrayOutputStream.toByteArray();
        }
    }

    private interface WriteListener {

        void onWrite() throws IOException;
    }

    enum Route {

        FILES, UPLOADS;

        private MockHttpServletRequestBuilder createRequest(Object appInstanceId) {
            return withCsrf(createRequestWithoutCsrf(appInstanceId));
        }

        private MockHttpServletRequestBuilder createRequestWithoutCsrf(Object appInstanceId) {
            if (this == UPLOADS) {
                return uploadRequestWithoutCsrf(appInstanceId);
            }

            return post(FILES_PATH, appInstanceId)
                .content(READ_BODY)
                .contentType(MediaType.APPLICATION_JSON);
        }

        private String withPathOfTheRoute(String callBody) {
            return callBody.replace("/calls", this == UPLOADS ? "/uploads" : "/files");
        }
    }
}

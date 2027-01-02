/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.public_.web.rest.AppApiController;
import com.bytechef.ee.automation.app.public_.web.rest.AppDraftApiController;
import com.bytechef.ee.automation.app.public_.web.rest.AppInstanceApiController;
import com.bytechef.ee.automation.app.public_.web.rest.AppNeedApiController;
import com.bytechef.ee.automation.app.public_.web.rest.AppPreviewApiController;
import com.bytechef.ee.automation.app.public_.web.rest.AppReleaseApiController;
import com.bytechef.ee.automation.app.public_.web.rest.EnvironmentModelConverter;
import com.bytechef.ee.automation.configuration.facade.EnvironmentProjectDeploymentFacade;
import com.bytechef.ee.automation.configuration.facade.EnvironmentProjectDeploymentFacadeImpl;
import com.bytechef.ee.automation.configuration.public_.web.rest.ProjectDeploymentApiController;
import com.bytechef.ee.automation.configuration.public_.web.rest.ProjectWorkflowPublicApiController;
import com.bytechef.ee.automation.security.web.authentication.AutomationApiKeyAuthenticationToken;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.format.support.FormattingConversionService;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * @version ee
 */
@Import(EnvironmentProjectDeploymentFacadeImpl.class)
class AppManagementApiIntTest extends AbstractAppDeploymentIntTest {

    private static final long API_KEY_ID = 5L;

    @Autowired
    private AppDeploymentFacade appDeploymentFacade;

    @Autowired
    private AppPublishReviewFacade appPublishReviewFacade;

    @Autowired
    private EnvironmentProjectDeploymentFacade environmentProjectDeploymentFacade;

    @Autowired
    private RecordingAppDeploymentProvider recordingAppDeploymentProvider;

    private MockMvc mockMvc;
    private Authentication userAuthentication;

    @BeforeEach
    void beforeEachManagementApiTest() {
        when(permissionService.isTenantAdmin()).thenReturn(true);
        when(permissionService.hasWorkspaceScopeForProject(anyLong(), anyString(), any())).thenReturn(true);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        userAuthentication = securityContext.getAuthentication();

        EnvironmentService environmentService = Mockito.mock(EnvironmentService.class, Mockito.CALLS_REAL_METHODS);
        FormattingConversionService formattingConversionService = new FormattingConversionService();

        formattingConversionService.addConverter(new EnvironmentModelConverter());

        WorkspaceApiKeyService workspaceApiKeyService = Mockito.mock(WorkspaceApiKeyService.class);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(API_KEY_ID)).thenReturn(Optional.of(workspaceId));

        mockMvc = MockMvcBuilders
            .standaloneSetup(
                new AppApiController(appFacade, appPublishReviewFacade, environmentService),
                new AppDraftApiController(appDraftFacade, environmentService),
                new AppInstanceApiController(appFacade, appInstanceFacade, environmentService),
                new AppNeedApiController(appConfirmedNeedsFacade, appInstanceFacade, environmentService),
                new AppPreviewApiController(appPreviewFacade, environmentService),
                new AppReleaseApiController(appDeploymentFacade, appInstanceFacade, environmentService),
                new ProjectDeploymentApiController(environmentProjectDeploymentFacade, workspaceApiKeyService),
                new ProjectWorkflowPublicApiController(environmentService, projectFacade, projectWorkflowFacade))
            .setConversionService(formattingConversionService)
            .build();

        recordingAppDeploymentProvider.reset();
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);
    }

    @Test
    void testAnAppGoesFromItsProjectToAReleaseAndBackThroughTheApi() throws Exception {
        String app = send(
            post("/v1/apps").queryParam("projectId", String.valueOf(projectId)),
            Environment.DEVELOPMENT, "{\"name\":\"Chat\",\"kind\":\"STANDALONE\"}");
        long appId = JsonUtils.read(app, "$.id", Long.class);

        String draft = send(
            put("/v1/apps/" + appId + "/draft/needs"), Environment.DEVELOPMENT,
            """
                {"needs":{"connections":{"chat":{"componentName":"slack","connectionVersion":1,\
                "actionNames":["sendMessage"]}}},"accept":true}""");

        assertThat(JsonUtils.read(draft, "$.needsAccepted", Boolean.class)).isTrue();

        setCommit(appId, FIRST_COMMIT);

        String review = send(get("/v1/projects/" + projectId + "/app-publish-review"), Environment.DEVELOPMENT, null);

        assertThat(JsonUtils.read(review, "$[0].appId", Long.class)).isEqualTo(appId);

        int firstVersion = publishThroughTheApi();

        long projectDeploymentId = deployThroughTheApi(firstVersion);

        String deploymentApps = send(
            get("/v1/project-deployments/" + projectDeploymentId + "/apps"), Environment.PRODUCTION, null);
        long appInstanceId = JsonUtils.read(deploymentApps, "$[0].id", Long.class);

        assertThat(JsonUtils.read(deploymentApps, "$[0].appId", Long.class)).isEqualTo(appId);

        send(patch("/v1/app-instances/" + appInstanceId), Environment.PRODUCTION, "{\"hostingTarget\":\"VERCEL\"}");
        send(
            put("/v1/app-instances/" + appInstanceId + "/deployment-settings"), Environment.PRODUCTION,
            "{\"connectionId\":" + createDeploymentConnection() + ",\"settings\":{}}");

        String missingNeeds = send(
            get("/v1/app-instances/" + appInstanceId + "/missing-needs").queryParam("projectVersion", "1"),
            Environment.PRODUCTION, null);

        assertThat(JsonUtils.read(missingNeeds, "$[*].key", List.class)).containsExactly(CHAT);

        String confirmedNeeds = send(
            post("/v1/app-instances/" + appInstanceId + "/confirmed-needs"), Environment.PRODUCTION,
            "{\"projectVersion\":1,\"choices\":{\"connections\":{\"chat\":" + createConnection(Environment.PRODUCTION)
                + "}}}");

        assertThat(JsonUtils.read(confirmedNeeds, "$.needs[*].key", List.class)).containsExactly(CHAT);

        send(put("/v1/app-instances/" + appInstanceId + "/enabled"), Environment.PRODUCTION, "{\"enabled\":true}");

        awaitCurrentRelease(appInstanceId, FIRST_COMMIT);

        setCommit(appId, SECOND_COMMIT);

        int secondVersion = publishThroughTheApi();

        changeVersionThroughTheApi(projectDeploymentId, secondVersion);

        awaitCurrentRelease(appInstanceId, SECOND_COMMIT);

        changeVersionThroughTheApi(projectDeploymentId, firstVersion);

        awaitCurrentRelease(appInstanceId, FIRST_COMMIT);

        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(
            FIRST_COMMIT, SECOND_COMMIT, FIRST_COMMIT);
    }

    @Test
    void testANewAppHasOnlyItsPreviewWithItsOwnKeyAndNoUrl() throws Exception {
        String app = send(
            post("/v1/apps").queryParam("projectId", String.valueOf(projectId)),
            Environment.DEVELOPMENT, "{\"name\":\"Chat\",\"kind\":\"STANDALONE\"}");
        long appId = JsonUtils.read(app, "$.id", Long.class);
        String previewPath = "/v1/apps/" + appId + "/preview";

        long connectionId = createConnection(Environment.DEVELOPMENT);
        String choices = "{\"choices\":{\"connections\":{\"chat\":" + connectionId + "}}}";

        setNeeds(appId, false);

        MvcResult refusedChoices = mockMvc
            .perform(
                put(previewPath + "/choices").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(choices))
            .andReturn();

        assertThat(refusedChoices.getResponse()
            .getContentAsString()).contains("APP_NEEDS_INVALID");

        setNeeds(appId, true);

        String storedApp = send(get("/v1/apps/" + appId), Environment.DEVELOPMENT, null);

        assertThat(JsonUtils.read(storedApp, "$.instances", List.class)).isEmpty();

        String preview = send(get(previewPath), Environment.DEVELOPMENT, null);
        long previewId = JsonUtils.read(preview, "$.appInstance.id", Long.class);

        assertThat(JsonUtils.read(preview, "$.missingNeeds", List.class)).hasSize(1);
        assertThat(JsonUtils.read(preview, "$.appInstance", Map.class)
            .get("url")).isNull();

        String filledPreview = send(put(previewPath + "/choices"), Environment.DEVELOPMENT, choices);

        assertThat(JsonUtils.read(filledPreview, "$.missingNeeds", List.class)).isEmpty();

        String previewInstance = send(get("/v1/app-instances/" + previewId), Environment.DEVELOPMENT, null);

        assertThat(JsonUtils.read(previewInstance, "$", Map.class)
            .get("projectDeploymentId")).isNull();

        String previewBindings = send(
            get("/v1/app-instances/" + previewId + "/connections"), Environment.DEVELOPMENT, null);

        assertThat(JsonUtils.read(previewBindings, "$", List.class)).hasSize(1);

        String unchangedPreview = send(
            put(previewPath + "/choices"), Environment.DEVELOPMENT, "{\"choices\":{}}");

        assertThat(JsonUtils.read(unchangedPreview, "$.missingNeeds", List.class)).isEmpty();

        String firstKey = rotatePreviewKey(previewPath, previewId);
        String secondKey = rotatePreviewKey(previewPath, previewId);

        assertThat(firstKey).isNotBlank();
        assertThat(secondKey).isNotBlank();
        assertThat(firstKey.equals(secondKey)).isFalse();

        MvcResult refusedUpdate = mockMvc
            .perform(
                patch("/v1/app-instances/" + previewId).header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"url\":\"http://localhost:3000\"}"))
            .andReturn();

        assertThat(refusedUpdate.getResponse()
            .getContentAsString()).contains("APP_PREVIEW_NOT_SUPPORTED");
    }

    @Test
    void testTheApiKeyOfTheCliConfirmsOnlyATableItsUserMaySee() throws Exception {
        long appId = publishStandaloneTableNeeds(itemsNeeds().tables());
        long appInstanceId = getAppInstance(appId, deployThroughTheApi(1)).getId();
        List<Authentication> checkedAuthentications = new ArrayList<>();

        stubDataTable(71L, workspaceId, ColumnType.STRING);

        when(dataTableService.fetchDataTableInfo(eq(72L), anyLong())).thenReturn(Optional.empty());
        when(permissionService.hasResourceScope(eq(71L), eq("DataTable"), eq("DATA_TABLE_VIEW")))
            .thenAnswer(invocation -> {
                SecurityContext securityContext = SecurityContextHolder.getContext();

                checkedAuthentications.add(securityContext.getAuthentication());

                return checkedAuthentications.size() > 1;
            });

        String hiddenTableAnswer = confirmItemsWithTheApiKey(appInstanceId, 71L, 404);
        String missingTableAnswer = confirmItemsWithTheApiKey(appInstanceId, 72L, 404);

        assertThat(hiddenTableAnswer).contains("APP_DATA_TABLE_NOT_FOUND")
            .isEqualTo(missingTableAnswer.replace("72", "71"));

        String confirmedNeeds = confirmItemsWithTheApiKey(appInstanceId, 71L, 200);

        assertThat(JsonUtils.read(confirmedNeeds, "$.needs[*].key", List.class)).containsExactly(ITEMS);
        assertThat(checkedAuthentications).hasSize(2)
            .allSatisfy(
                authentication -> assertThat(authentication).isInstanceOf(AutomationApiKeyAuthenticationToken.class));
    }

    @AfterEach
    void afterEachManagementApiTest() {
        authenticate(userAuthentication);
    }

    private static void authenticate(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }

    private void changeVersionThroughTheApi(long projectDeploymentId, int projectVersion) throws Exception {
        sendWithTheApiKey(
            put("/v1/project-deployments/" + projectDeploymentId + "/version"),
            "{\"projectVersion\":" + projectVersion + "}");
    }

    private long deployThroughTheApi(int projectVersion) throws Exception {
        String projectDeployment = sendWithTheApiKey(
            post("/v1/project-deployments"),
            "{\"workspaceId\":" + workspaceId + ",\"projectId\":" + projectId + ",\"projectVersion\":"
                + projectVersion + "}");

        return JsonUtils.read(projectDeployment, "$.id", Long.class);
    }

    private int publishThroughTheApi() throws Exception {
        String publishedProject = send(
            post("/v1/projects/" + projectId + "/publish"), Environment.DEVELOPMENT, "{}");

        return JsonUtils.read(publishedProject, "$.projectVersion", Integer.class);
    }

    private String rotatePreviewKey(String previewPath, long previewId) throws Exception {
        String rotatedKey = send(post(previewPath + "/secret-key"), Environment.DEVELOPMENT, null);

        assertThat(JsonUtils.read(rotatedKey, "$.appInstance.id", Long.class)).isEqualTo(previewId);

        return JsonUtils.read(rotatedKey, "$.secretKey", String.class);
    }

    private static void authenticateWithTheApiKey() {
        User user = new User("admin@localhost.com", "", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN)));

        authenticate(
            new AutomationApiKeyAuthenticationToken(Environment.PRODUCTION.ordinal(), user, API_KEY_ID, null));
    }

    private String confirmItemsWithTheApiKey(long appInstanceId, long dataTableId, int expectedStatus)
        throws Exception {

        authenticateWithTheApiKey();

        try {
            MvcResult mvcResult = mockMvc
                .perform(
                    post("/v1/app-instances/" + appInstanceId + "/confirmed-needs")
                        .header("X-Environment", "PRODUCTION")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            "{\"projectVersion\":1,\"choices\":{\"tables\":{\"items\":" + dataTableId + "}}}"))
                .andReturn();

            MockHttpServletResponse response = mvcResult.getResponse();

            assertThat(response.getStatus()).isEqualTo(expectedStatus);

            return response.getContentAsString();
        } finally {
            authenticate(userAuthentication);
        }
    }

    private String sendWithTheApiKey(MockHttpServletRequestBuilder requestBuilder, String body) throws Exception {
        authenticateWithTheApiKey();

        try {
            return send(requestBuilder, Environment.PRODUCTION, body);
        } finally {
            authenticate(userAuthentication);
        }
    }

    private void awaitCurrentRelease(long appInstanceId, String gitCommitSha) {
        Awaitility.await()
            .atMost(Duration.ofSeconds(10))
            .pollInSameThread()
            .until(
                () -> send(get("/v1/app-instances/" + appInstanceId + "/releases"), Environment.PRODUCTION, null),
                releases -> isCurrent(releases, gitCommitSha));
    }

    private long createDeploymentConnection() {
        Connection connection = connectionService.create(
            null, RecordingAppDeploymentProvider.COMPONENT_NAME, 1, Environment.PRODUCTION.ordinal(),
            "vercel-" + UUID.randomUUID(), Map.of(), PlatformType.AUTOMATION);

        workspaceConnectionService.create(connection.getId(), workspaceId);

        return Objects.requireNonNull(connection.getId());
    }

    private static boolean isCurrent(String releases, String gitCommitSha) {
        List<String> currentReadyCommits = JsonUtils.read(
            releases, "$[?(@.current == true && @.status == '" + AppDeploymentStatus.READY.name() + "')].gitCommitSha",
            List.class);

        return currentReadyCommits.contains(gitCommitSha);
    }

    private String send(MockHttpServletRequestBuilder requestBuilder, Environment environment, String body)
        throws Exception {

        requestBuilder.header("X-Environment", environment.name());

        if (body != null) {
            requestBuilder.contentType(MediaType.APPLICATION_JSON);
            requestBuilder.content(body);
        }

        MvcResult mvcResult = mockMvc.perform(requestBuilder)
            .andReturn();

        assertThat(mvcResult.getResponse()
            .getStatus()).as(mvcResult.getResponse()
                .getContentAsString())
                .isBetween(200, 299);

        return mvcResult.getResponse()
            .getContentAsString();
    }

    private void setNeeds(long appId, boolean accept) throws Exception {
        send(
            put("/v1/apps/" + appId + "/draft/needs"), Environment.DEVELOPMENT,
            """
                {"needs":{"connections":{"chat":{"componentName":"slack","connectionVersion":1,\
                "actionNames":["sendMessage"]}}},"accept":%s}""".formatted(accept));
    }

    private void setCommit(long appId, String gitCommitSha) throws Exception {
        send(
            put("/v1/apps/" + appId + "/draft/commit"), Environment.DEVELOPMENT,
            "{\"gitRef\":\"main\",\"gitCommitSha\":\"" + gitCommitSha + "\"}");
    }
}

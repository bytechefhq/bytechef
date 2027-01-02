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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.mcp.server.configuration.facade.ManagementMcpServerFacade;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceApiKeyFacade;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.tenant.domain.TenantKey;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;

/**
 * @author Ivica Cardic
 */
@TestPropertySource(properties = "bytechef.ai.mcp.server.enabled=true")
class AppMcpServerIntTest extends AbstractAppSignInIntTest {

    private static final String APPS_PATH = "/api/management/mcp/apps";
    private static final String APPS_SCOPE = "mcp:apps";
    private static final String CODE_VERIFIER = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ01";
    private static final String MANAGEMENT_PATH = "/api/management/mcp";
    private static final String MANAGEMENT_SCOPE = "mcp:management";
    private static final String PUBLIC_URL = "http://localhost";
    private static final String REDIRECT_URI = "https://claude.example.com/callback";
    private static final String SOURCE = "export default function App() { return <p>Hello</p>; }";
    private static final List<String> TOOL_NAMES = List.of(
        "getAppViewState", "openApp", "readAppView", "reportAppView", "selectInAppView");

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @Autowired
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

    @Autowired
    private ManagementMcpServerFacade managementMcpServerFacade;

    @Autowired
    private WorkspaceApiKeyFacade workspaceApiKeyFacade;

    @Autowired
    private WorkspaceService workspaceService;

    private User admin;
    private ByteChefAppBuilderStateDTO app;
    private String secretAppsPath;
    private String secretManagementPath;

    @BeforeEach
    void beforeEach() {
        admin = createUser("apps-admin", AuthorityConstants.USER, WorkspaceRole.ADMIN);

        authenticateAsTenantAdmin(admin.getLogin());

        app = byteChefAppBuilderFacade.createApp(
            Workspace.DEFAULT_WORKSPACE_ID,
            new ByteChefAppPlanDTO(
                "View " + UUID.randomUUID(), null, null, List.of("A greeting"), List.of(), List.of()));

        URI managementMcpServerUri = URI.create(managementMcpServerFacade.getManagementMcpServerUrl());

        secretManagementPath = managementMcpServerUri.getPath();
        secretAppsPath = secretManagementPath + "/apps";

        SecurityContextHolder.clearContext();
    }

    @Test
    void testAnOAuthConnectionShowsTheAppFromSignInToReport() throws Exception {
        String accessToken = requestAccessToken(admin, APPS_SCOPE, APPS_PATH);
        String sourceSha256;

        try (McpSyncClient mcpSyncClient = createMcpSyncClient(APPS_PATH, accessToken)) {
            mcpSyncClient.initialize();

            assertThat(getToolNames(mcpSyncClient)).containsExactlyElementsOf(TOOL_NAMES);

            McpSchema.CallToolResult openResult = call(mcpSyncClient, "openApp", Map.of());

            assertThat(openResult.structuredContent()).isInstanceOf(Map.class);
            assertThat(getText(openResult))
                .contains(app.name(), "/app-viewer.html?instance=" + app.previewInstanceId() + "&mode=preview");

            assertThat(read(mcpSyncClient)).containsEntry("status", "NO_SOURCE");

            sourceSha256 = saveSource();

            assertThat(read(mcpSyncClient))
                .containsEntry("status", "READY")
                .containsEntry("source", SOURCE)
                .containsEntry("sourceSha256", sourceSha256);

            Map<String, ?> viewState = JsonUtils.readMap(getText(call(mcpSyncClient, "getAppViewState", Map.of())));

            assertThat(viewState.get("sourceSha256")).isEqualTo(sourceSha256);

            McpSchema.CallToolResult reportResult = call(
                mcpSyncClient, "reportAppView",
                Map.of(
                    "report",
                    Map.of(
                        "sourceSha256", sourceSha256, "state", "ENDED", "errors",
                        List.of(Map.of("place", "RENDER", "detail", "broken")))));

            assertThat(reportResult.isError()).as(getText(reportResult))
                .isNotEqualTo(true);
            assertThat(read(mcpSyncClient)).containsEntry("lastReportState", "ENDED");

            McpSchema.CallToolResult selectionResult = call(
                mcpSyncClient, "selectInAppView",
                Map.of(
                    "selection",
                    Map.of("sourceSha256", sourceSha256, "line", 1, "names", List.of("p"), "parents", List.of())));

            assertThat(selectionResult.isError()).as(getText(selectionResult))
                .isNotEqualTo(true);
        }

        String managementToken = requestAccessToken(admin, MANAGEMENT_SCOPE, MANAGEMENT_PATH);

        try (McpSyncClient mcpSyncClient = createMcpSyncClient(MANAGEMENT_PATH, managementToken)) {
            mcpSyncClient.initialize();

            assertThat(getToolNames(mcpSyncClient))
                .contains("listApps", "getAppPreviewErrors")
                .doesNotContainAnyElementsOf(TOOL_NAMES);

            Map<String, Object> workspace = Map.of(
                "environment", "DEVELOPMENT", "workspaceId", Workspace.DEFAULT_WORKSPACE_ID);

            McpSchema.CallToolResult errorsResult = call(
                mcpSyncClient, "getAppPreviewErrors",
                Map.of(
                    "environment", "DEVELOPMENT", "sourceSha256", sourceSha256, "workspaceId",
                    Workspace.DEFAULT_WORKSPACE_ID));

            assertThat(getText(errorsResult)).contains("The view in Claude, with sample data,");
            assertThat(getText(call(mcpSyncClient, "getAppSelection", workspace))).contains("\"p\"");
        }
    }

    @Test
    void testATokenOpensOnlyTheEndpointOfItsScope() throws Exception {
        String bothScopes = MANAGEMENT_SCOPE + " " + APPS_SCOPE;

        for (String appsPath : List.of(APPS_PATH, secretAppsPath)) {
            assertThat(initialize(appsPath, requestAccessToken(admin, APPS_SCOPE, appsPath))).isEqualTo(200);
            assertThat(initialize(appsPath, requestAccessToken(admin, bothScopes, appsPath))).isEqualTo(200);
            assertThat(initialize(appsPath, requestAccessToken(admin, MANAGEMENT_SCOPE, appsPath))).isEqualTo(403);
        }

        for (String managementPath : List.of(MANAGEMENT_PATH, secretManagementPath)) {
            assertThat(initialize(managementPath, requestAccessToken(admin, MANAGEMENT_SCOPE, managementPath)))
                .isEqualTo(200);
            assertThat(initialize(managementPath, requestAccessToken(admin, bothScopes, managementPath)))
                .isEqualTo(200);
            assertThat(initialize(managementPath, requestAccessToken(admin, APPS_SCOPE, managementPath)))
                .isEqualTo(403);
        }
    }

    @Test
    void testATokenWithBothScopesIsBoundToTheEndpointItWasGrantedFor() throws Exception {
        String bothScopes = MANAGEMENT_SCOPE + " " + APPS_SCOPE;

        String appsToken = requestAccessToken(admin, bothScopes, APPS_PATH);
        String managementToken = requestAccessToken(admin, bothScopes, MANAGEMENT_PATH);

        assertThat(initialize(MANAGEMENT_PATH, appsToken)).isEqualTo(401);
        assertThat(initialize(APPS_PATH, managementToken)).isEqualTo(401);
    }

    @Test
    void testTheMetadataOfEachPathNamesItsOwnScope() throws Exception {
        for (String path : List.of(APPS_PATH, secretAppsPath)) {
            assertThat(getMetadata(path))
                .contains("\"resource\":\"" + PUBLIC_URL + path + "\"")
                .contains("\"scopes_supported\":[\"mcp:apps\"]");
        }

        assertThat(getMetadata(MANAGEMENT_PATH)).contains("\"scopes_supported\":[\"mcp:management\"]");
        assertThat(initialize(APPS_PATH, null)).isEqualTo(401);
    }

    @Test
    void testAnApiKeyOpensBothPathsButNotWithAWrongSecret() throws Exception {
        String apiKey = createWorkspaceApiKey(Workspace.DEFAULT_WORKSPACE_ID, Environment.DEVELOPMENT);

        saveSource();

        for (String path : List.of(APPS_PATH, secretAppsPath)) {
            try (McpSyncClient mcpSyncClient = createMcpSyncClient(path, apiKey)) {
                mcpSyncClient.initialize();

                assertThat(getToolNames(mcpSyncClient)).containsExactlyElementsOf(TOOL_NAMES);
                assertThat(read(mcpSyncClient)).containsEntry("status", "READY");
            }
        }

        String wrongSecret = String.valueOf(TenantKey.of("public"));

        assertThat(initialize("/api/management/" + wrongSecret + "/mcp/apps", apiKey)).isEqualTo(401);
        assertThat(initialize("/api/management/wrong/mcp/apps", apiKey)).isEqualTo(401);
    }

    @Test
    void testAKeyOfStagingIsRefused() {
        String apiKey = createWorkspaceApiKey(Workspace.DEFAULT_WORKSPACE_ID, Environment.STAGING);

        assertThat(getRefusal(APPS_PATH, apiKey)).contains("DEVELOPMENT only");
    }

    @Test
    void testAKeyBoundToAnotherWorkspaceIsRefused() {
        authenticateAsTenantAdmin(admin.getLogin());

        Workspace workspace = workspaceService.create(new Workspace("Other " + UUID.randomUUID()));

        long workspaceId = Objects.requireNonNull(workspace.getId());

        String apiKey = createWorkspaceApiKey(workspaceId, Environment.DEVELOPMENT);

        assertThat(getRefusal(APPS_PATH, apiKey)).contains("not found")
            .doesNotContain(app.name());
    }

    @Test
    void testAKeyOfEmbeddedGetsNoTools() {
        ApiKey apiKey = new ApiKey();

        apiKey.setEnvironment(Environment.DEVELOPMENT);
        apiKey.setName("Embedded");
        apiKey.setSecretKey(String.valueOf(TenantKey.of()));
        apiKey.setType(PlatformType.EMBEDDED);
        apiKey.setUserId(Objects.requireNonNull(admin.getId()));

        ApiKey createdApiKey = apiKeyService.create(apiKey);

        try (McpSyncClient mcpSyncClient = createMcpSyncClient(APPS_PATH, createdApiKey.getSecretKey())) {
            mcpSyncClient.initialize();

            assertThat(getToolNames(mcpSyncClient)).isEmpty();
        }
    }

    @Test
    void testAPersonWithoutTheRightToManageAppsIsRefused() throws Exception {
        User editor = createUser("apps-editor", AuthorityConstants.USER, WorkspaceRole.EDITOR);

        String accessToken = requestAccessToken(editor, APPS_SCOPE, APPS_PATH);

        assertThat(getRefusal(APPS_PATH, accessToken)).contains("not permitted")
            .doesNotContain(app.name());
    }

    @Test
    void testASwitchedOffAreaClosesTheTools() throws Exception {
        String accessToken = requestAccessToken(admin, APPS_SCOPE, APPS_PATH);

        setAppsAreaEnabled(false);

        try (McpSyncClient mcpSyncClient = createMcpSyncClient(APPS_PATH, accessToken)) {
            mcpSyncClient.initialize();

            assertThat(getToolNames(mcpSyncClient)).isEmpty();
        } finally {
            setAppsAreaEnabled(true);
        }
    }

    private McpSchema.CallToolResult call(
        McpSyncClient mcpSyncClient, String toolName, Map<String, Object> additionalArguments) {

        Map<String, Object> arguments = new LinkedHashMap<>(additionalArguments);

        arguments.put("appId", app.appId());

        return mcpSyncClient.callTool(
            McpSchema.CallToolRequest.builder(toolName)
                .arguments(arguments)
                .build());
    }

    private McpSyncClient createMcpSyncClient(String path, String bearerToken) {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport.builder(baseUrl())
            .endpoint(path)
            .httpRequestCustomizer(
                (httpRequestBuilder, method, uri, body, transportContext) -> httpRequestBuilder.header(
                    "Authorization", "Bearer " + bearerToken))
            .build();

        return McpClient.sync(transport)
            .requestTimeout(Duration.ofSeconds(30))
            .build();
    }

    private String createWorkspaceApiKey(long workspaceId, Environment environment) {
        ApiKey apiKey = new ApiKey();

        apiKey.setEnvironment(environment);
        apiKey.setName("Apps " + environment);

        authenticateAsTenantAdmin(admin.getLogin());

        try {
            return workspaceApiKeyFacade.create(workspaceId, apiKey);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private String getMetadata(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl() + "/.well-known/oauth-protected-resource" + path))
            .GET()
            .build();

        try (HttpClient httpClient = createHttpClient()) {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(200);

            return response.body();
        }
    }

    private static String getText(McpSchema.CallToolResult callToolResult) {
        List<McpSchema.Content> contents = callToolResult.content();

        assertThat(contents).hasSize(1);

        McpSchema.TextContent textContent = (McpSchema.TextContent) contents.getFirst();

        return textContent.text();
    }

    private static List<String> getToolNames(McpSyncClient mcpSyncClient) {
        McpSchema.ListToolsResult listToolsResult = mcpSyncClient.listTools();

        return listToolsResult.tools()
            .stream()
            .map(McpSchema.Tool::name)
            .sorted()
            .toList();
    }

    private int initialize(String path, @Nullable String bearerToken) throws Exception {
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl() + path))
            .header("Accept", "application/json, text/event-stream")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("""
                {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05",\
                "capabilities":{},"clientInfo":{"name":"test-client","version":"1.0.0"}}}"""));

        if (bearerToken != null) {
            requestBuilder.header("Authorization", "Bearer " + bearerToken);
        }

        try (HttpClient httpClient = createHttpClient()) {
            HttpResponse<String> response = httpClient.send(
                requestBuilder.build(), HttpResponse.BodyHandlers.ofString());

            return response.statusCode();
        }
    }

    private String getRefusal(String path, String bearerToken) {
        try (McpSyncClient mcpSyncClient = createMcpSyncClient(path, bearerToken)) {
            mcpSyncClient.initialize();

            McpSchema.CallToolResult callToolResult = call(mcpSyncClient, "openApp", Map.of());

            assertThat(Objects.equals(callToolResult.isError(), true)).as(getText(callToolResult))
                .isTrue();

            return getText(callToolResult);
        }
    }

    private Map<String, Object> read(McpSyncClient mcpSyncClient) {
        McpSchema.CallToolResult callToolResult = call(mcpSyncClient, "readAppView", Map.of());

        assertThat(callToolResult.structuredContent()).isNull();

        return JsonUtils.readMap(getText(callToolResult), Object.class);
    }

    private String registerClient(HttpClient httpClient, String scope) throws Exception {
        Map<String, Object> registration = Map.of(
            "client_name", "Claude", "grant_types", List.of("authorization_code"), "redirect_uris",
            List.of(REDIRECT_URI), "response_types", List.of("code"), "scope", scope, "token_endpoint_auth_method",
            "none");

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl() + "/oauth2/register"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.write(registration)))
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).as(response.body())
            .isEqualTo(201);

        Map<String, ?> client = JsonUtils.readMap(response.body());

        return String.valueOf(client.get("client_id"));
    }

    private String requestAccessToken(User user, String scope, String path) throws Exception {
        try (HttpClient httpClient = createHttpClient()) {
            String clientId = registerClient(httpClient, scope);
            String cookies = login(httpClient, user);

            String consentLocation = sendForLocation(
                httpClient, cookies, "GET",
                toForm(
                    Map.of(
                        "client_id", clientId, "code_challenge", createCodeChallenge(), "code_challenge_method",
                        "S256", "redirect_uri", REDIRECT_URI, "resource", PUBLIC_URL + path, "response_type", "code",
                        "scope", scope, "state", CLIENT_STATE)));

            assertThat(consentLocation).contains("/oauth2/consent?");

            String location = sendForLocation(
                httpClient, cookies, "POST",
                toConsentForm(
                    Map.of(
                        "client_id", clientId, "state",
                        Objects.requireNonNull(extractQueryParameter(consentLocation, "state"))),
                    scope));

            assertThat(location).startsWith(REDIRECT_URI);

            HttpRequest tokenRequest = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl() + "/oauth2/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        toForm(
                            Map.of(
                                "client_id", clientId, "code",
                                Objects.requireNonNull(extractQueryParameter(location, "code")), "code_verifier",
                                CODE_VERIFIER, "grant_type", "authorization_code", "redirect_uri", REDIRECT_URI,
                                "resource", PUBLIC_URL + path))))
                .build();

            HttpResponse<String> tokenResponse = httpClient.send(tokenRequest, HttpResponse.BodyHandlers.ofString());

            assertThat(tokenResponse.statusCode()).isEqualTo(200);

            Map<String, ?> token = JsonUtils.readMap(tokenResponse.body());

            return String.valueOf(token.get("access_token"));
        }
    }

    private String saveSource() {
        authenticateAsTenantAdmin(admin.getLogin());

        try {
            return byteChefAppSourceFacade.saveSource(app.appId(), SOURCE, null);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private String sendForLocation(HttpClient httpClient, String cookies, String method, String form)
        throws Exception {

        boolean get = method.equals("GET");

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl() + "/oauth2/authorize" + (get ? "?" + form : "")))
            .header("Accept", "text/html")
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Cookie", cookies)
            .method(
                method,
                get ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(form))
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).as(response.body())
            .isEqualTo(302);

        return response.headers()
            .firstValue("Location")
            .orElseThrow();
    }

    private void setAppsAreaEnabled(boolean enabled) {
        authenticateAsTenantAdmin(admin.getLogin());

        try {
            managementMcpServerFacade.updateManagementMcpToolAreaEnabled(ManagementMcpToolArea.BYTECHEF_APPS, enabled);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static String createCodeChallenge() throws Exception {
        MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

        byte[] digest = messageDigest.digest(CODE_VERIFIER.getBytes(StandardCharsets.US_ASCII));

        return EncodingUtils.urlEncodeBase64ToString(digest);
    }

    private static void appendParameter(StringBuilder stringBuilder, String name, String value) {
        stringBuilder.append(stringBuilder.isEmpty() ? "" : "&")
            .append(name)
            .append("=")
            .append(URLEncoder.encode(value, StandardCharsets.UTF_8));
    }

    private static String toConsentForm(Map<String, String> parameters, String scopes) {
        StringBuilder stringBuilder = new StringBuilder(toForm(parameters));

        for (String scope : scopes.split(" ")) {
            appendParameter(stringBuilder, "scope", scope);
        }

        return stringBuilder.toString();
    }

    private static String toForm(Map<String, String> parameters) {
        StringBuilder stringBuilder = new StringBuilder();

        for (Map.Entry<String, String> entry : parameters.entrySet()) {
            appendParameter(stringBuilder, entry.getKey(), entry.getValue());
        }

        return stringBuilder.toString();
    }
}

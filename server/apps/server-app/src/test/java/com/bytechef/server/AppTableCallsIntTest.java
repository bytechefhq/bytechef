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

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.awaitility.Awaitility;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
class AppTableCallsIntTest extends AbstractAppSignInIntTest {

    private static final long ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
    private static final String KEY = "requests";
    private static final String OWN_ROWS_PATH = "/api/app/v1/tables/requests/rows";

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private User owner;

    @BeforeEach
    void beforeEach() {
        owner = createUser("owner", AuthorityConstants.ADMIN, WorkspaceRole.ADMIN);
    }

    @Test
    void testEachPersonSeesAndChangesOnlyTheirOwnRows() throws Exception {
        User ana = createUser("ana", AuthorityConstants.USER, WorkspaceRole.VIEWER);
        User ivo = createUser("ivo", AuthorityConstants.USER, WorkspaceRole.VIEWER);

        TableApp tableApp = insertTableApp();

        try (HttpClient httpClient = createHttpClient()) {
            TableCaller anaCaller = signIn(httpClient, ana, tableApp);
            TableCaller ivoCaller = signIn(httpClient, ivo, tableApp);

            String anaRowId = insertRow(anaCaller, "Laptop");
            String ivoRowId = insertRow(ivoCaller, "Phone");

            assertThat(getStoredRows(tableApp)).containsExactlyInAnyOrder(
                Map.entry("Laptop", String.valueOf(ana.getId())), Map.entry("Phone", String.valueOf(ivo.getId())));
            assertThat(listTitles(anaCaller)).containsExactly("Laptop");
            assertThat(listTitles(ivoCaller)).containsExactly("Phone");

            assertRefused(updateRow(ivoCaller, anaRowId, "Desk"), 404, "APP_DATA_TABLE_ROW_NOT_FOUND");
            assertRefused(deleteRow(ivoCaller, anaRowId), 404, "APP_DATA_TABLE_ROW_NOT_FOUND");
            assertRefused(
                send(ivoCaller, "POST", OWN_ROWS_PATH + "/query?rows=ALL", "{}"), 400,
                "APP_DATA_TABLE_REQUEST_INVALID");

            assertThat(listTitles(anaCaller)).containsExactly("Laptop");

            assertStatus(updateRow(anaCaller, anaRowId, "Desk"), 200);

            assertThat(listTitles(anaCaller)).containsExactly("Desk");

            assertStatus(deleteRow(ivoCaller, ivoRowId), 204);

            assertThat(getStoredRows(tableApp)).containsExactly(Map.entry("Desk", String.valueOf(ana.getId())));
        }
    }

    @Test
    void testVisitorWithoutSignInAndAnUnknownKeyReachNoRows() throws Exception {
        TableApp tableApp = insertTableApp();

        try (HttpClient httpClient = createHttpClient()) {
            TableCaller visitor = new TableCaller(httpClient, tableApp.secretKey(), null);
            TableCaller stranger = new TableCaller(httpClient, tableApp.secretKey() + "x", null);

            for (HttpResponse<String> response : sendEveryCall(visitor)) {
                assertRefused(response, 401, "APP_USER_REQUIRED");
            }

            AppInstance appInstance = tableApp.appInstance();

            appInstanceService.updateUserAuth(
                Objects.requireNonNull(appInstance.getId()), AppUserAuthMode.OPTIONAL,
                appInstance.getRegisteredClientId());

            for (HttpResponse<String> response : sendEveryCall(visitor)) {
                assertRefused(response, 401, "The data table 'requests' needs a signed-in person.");
            }

            for (HttpResponse<String> response : sendEveryCall(stranger)) {
                assertStatus(response, 401);

                assertThat(response.body()).doesNotContain("APP_USER_REQUIRED");
            }

            assertThat(getStoredRows(tableApp)).isEmpty();
        }
    }

    @Test
    void testTheKeyDecidesWhichInstanceIsCalled() throws Exception {
        User ana = createUser("ana", AuthorityConstants.USER, WorkspaceRole.VIEWER);

        TableApp firstTableApp = insertTableApp();
        TableApp secondTableApp = insertTableApp();

        try (HttpClient httpClient = createHttpClient()) {
            TableCaller firstCaller = signIn(httpClient, ana, firstTableApp);
            TableCaller secondCaller = signIn(httpClient, ana, secondTableApp);

            insertRow(firstCaller, "Laptop");
            insertRow(secondCaller, "Phone");

            assertThat(listTitles(firstCaller)).containsExactly("Laptop");
            assertThat(listTitles(secondCaller)).containsExactly("Phone");
            assertThat(getStoredRows(firstTableApp)).containsExactly(
                Map.entry("Laptop", String.valueOf(ana.getId())));
            assertThat(getStoredRows(secondTableApp)).containsExactly(
                Map.entry("Phone", String.valueOf(ana.getId())));

            TableCaller foreignCaller = new TableCaller(
                httpClient, secondTableApp.secretKey(), firstCaller.userToken());

            for (HttpResponse<String> response : sendEveryCall(foreignCaller)) {
                assertRefused(response, 401, "APP_USER_TOKEN_INVALID");
            }

            assertThat(getStoredRows(secondTableApp)).hasSize(1);
        }
    }

    @Test
    void testExpiredTokenIsRefused() throws Exception {
        User ana = createUser("ana", AuthorityConstants.USER, WorkspaceRole.VIEWER);

        TableApp tableApp = insertTableApp();

        shortenAccessTokens(tableApp, 20);

        try (HttpClient httpClient = createHttpClient()) {
            TableCaller anaCaller = signIn(httpClient, ana, tableApp);

            Instant expiresAt = getExpiresAt(anaCaller);

            insertRow(anaCaller, "Laptop");

            assertThat(Instant.now()).isBefore(expiresAt);

            Awaitility.await()
                .atMost(Duration.ofSeconds(40))
                .until(() -> Instant.now()
                    .isAfter(expiresAt));

            for (HttpResponse<String> response : sendEveryCall(anaCaller)) {
                assertRefused(response, 401, "APP_USER_TOKEN_INVALID");
            }

            assertThat(getStoredRows(tableApp)).hasSize(1);
        }
    }

    private static void assertRefused(HttpResponse<String> response, int statusCode, String errorCode) {
        assertStatus(response, statusCode);

        assertThat(response.body()).contains(errorCode);
    }

    private static void assertStatus(HttpResponse<String> response, int statusCode) {
        assertThat(response.statusCode())
            .as(response.body())
            .isEqualTo(statusCode);
    }

    private HttpResponse<String> deleteRow(TableCaller caller, String rowId) throws Exception {
        return send(caller, "DELETE", OWN_ROWS_PATH + "/" + rowId + "?rows=OWN", null);
    }

    private Instant getExpiresAt(TableCaller caller) {
        String[] tokenParts = Objects.requireNonNull(caller.userToken())
            .split("\\.");

        JsonNode claimsJsonNode = objectMapper.readTree(EncodingUtils.urlDecodeBase64FromString(tokenParts[1]));

        return Instant.ofEpochSecond(claimsJsonNode.path("exp")
            .asLong());
    }

    private List<Map.Entry<String, String>> getStoredRows(TableApp tableApp) {
        List<DataTableRow> dataTableRows = dataTableRowService.listRows(tableApp.dataTableId(), 10, 0, ENVIRONMENT_ID);

        return dataTableRows.stream()
            .map(DataTableRow::values)
            .map(values -> Map.entry(String.valueOf(values.get("title")), String.valueOf(values.get("requester"))))
            .toList();
    }

    private String insertRow(TableCaller caller, String title) throws Exception {
        HttpResponse<String> response = sendInsert(caller, title);

        assertStatus(response, 201);

        JsonNode rowJsonNode = objectMapper.readTree(response.body());

        return rowJsonNode.path("id")
            .asString();
    }

    private TableApp insertTableApp() {
        long dataTableId = dataTableService.createTable(
            Workspace.DEFAULT_WORKSPACE_ID, "requests_" + System.nanoTime(), null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING)),
            ENVIRONMENT_ID);

        TableNeed tableNeed = new TableNeed(
            KEY, Map.of("requester", ColumnType.STRING, "title", ColumnType.STRING),
            Set.of(AppDataTableOperation.values()), "requester",
            List.of("title"), Map.of());

        CreatedAppInstance createdAppInstance = insertAppInstanceWithUrl(
            owner, ResourceVisibility.WORKSPACE, new AppNeeds(Map.of(), Map.of(KEY, tableNeed), Map.of(), Map.of()),
            Map.of(KEY, dataTableId));

        return new TableApp(createdAppInstance.appInstance(), createdAppInstance.secretKey(), dataTableId);
    }

    private List<String> listTitles(TableCaller caller) throws Exception {
        HttpResponse<String> response = sendQuery(caller);

        assertStatus(response, 200);

        JsonNode pageJsonNode = objectMapper.readTree(response.body());

        List<String> titles = new ArrayList<>();

        for (JsonNode rowJsonNode : pageJsonNode.path("rows")) {
            titles.add(
                rowJsonNode.path("title")
                    .asString());
        }

        assertThat(pageJsonNode.path("total")
            .asInt()).isEqualTo(titles.size());

        return titles;
    }

    private HttpResponse<String> send(TableCaller caller, String method, String path, @Nullable String body)
        throws Exception {

        HttpRequest.BodyPublisher bodyPublisher = body == null
            ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl() + path))
            .header("Authorization", "Bearer " + caller.secretKey())
            .header("Content-Type", "application/json")
            .method(method, bodyPublisher);

        if (caller.userToken() != null) {
            requestBuilder.header(USER_TOKEN_HEADER, caller.userToken());
        }

        return caller.httpClient()
            .send(requestBuilder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private List<HttpResponse<String>> sendEveryCall(TableCaller caller) throws Exception {
        return List.of(
            sendQuery(caller), sendInsert(caller, "Desk"), updateRow(caller, "1", "Desk"), deleteRow(caller, "1"));
    }

    private HttpResponse<String> sendInsert(TableCaller caller, String title) throws Exception {
        return send(caller, "POST", OWN_ROWS_PATH + "?rows=OWN", "{\"values\":{\"title\":\"" + title + "\"}}");
    }

    private HttpResponse<String> sendQuery(TableCaller caller) throws Exception {
        return send(caller, "POST", OWN_ROWS_PATH + "/query?rows=OWN", "{}");
    }

    private void shortenAccessTokens(TableApp tableApp, int seconds) {
        String clientId = "app-" + tableApp.appInstance()
            .getUuid();

        String tokenSettings = jdbcTemplate.queryForObject(
            "SELECT token_settings FROM oauth2_registered_client WHERE client_id = ?", String.class, clientId);

        String shortTokenSettings = Objects.requireNonNull(tokenSettings)
            .replaceFirst(
                "(\"settings.token.access-token-time-to-live\":\\[\"java.time.Duration\",\")[^\"]+",
                "$1" + Duration.ofSeconds(seconds));

        assertThat(shortTokenSettings).isNotEqualTo(tokenSettings);

        jdbcTemplate.update(
            "UPDATE oauth2_registered_client SET token_settings = ? WHERE client_id = ?", shortTokenSettings, clientId);
    }

    private TableCaller signIn(HttpClient httpClient, User user, TableApp tableApp) throws Exception {
        String location = authorize(httpClient, login(httpClient, user), tableApp.appInstance());

        String accessToken = exchangeCode(
            httpClient, tableApp.appInstance(), Objects.requireNonNull(extractQueryParameter(location, "code")));

        return new TableCaller(httpClient, tableApp.secretKey(), accessToken);
    }

    private HttpResponse<String> updateRow(TableCaller caller, String rowId, String title) throws Exception {
        return send(
            caller, "PATCH", OWN_ROWS_PATH + "/" + rowId + "?rows=OWN", "{\"values\":{\"title\":\"" + title + "\"}}");
    }

    private record TableApp(AppInstance appInstance, String secretKey, long dataTableId) {
    }

    private record TableCaller(HttpClient httpClient, String secretKey, @Nullable String userToken) {
    }
}

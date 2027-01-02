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

package com.bytechef.cli.command.automation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.core.error.CliException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class AppTableStatusCommandTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String APP_PATH = "/api/automation/v1/apps/42";

    private static final String INSTANCES_PATH = "/api/automation/v1/app-instances/";

    private static final String DATA_TABLES_PATH = "/api/automation/v1/workspaces/1/data-tables";

    private static final String FORBIDDEN = "{\"code\":\"ACCESS_DENIED\",\"message\":\"Access Denied\"}";

    private static final String ORDERS_NEED =
        "{\"tableName\":\"orders\",\"columns\":{\"title\":\"STRING\"},\"operations\":[\"DELETE\",\"READ\",\"UPDATE\"]}";

    private static final String REQUESTS_NEED =
        "{\"tableName\":\"requests\",\"operations\":[\"READ\"],\"ownerColumn\":\"owner\"}";

    private static final String SIGN_IN_WARNING = "This table needs sign-in, which is switched off for this app.";

    @TempDir
    Path tempDir;

    private final Map<String, RoutedStubApi.Response> routes = new HashMap<>();
    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();

    @BeforeEach
    void beforeEach() {
        route(APP_PATH, "{\"id\":42,\"name\":\"my-app\",\"workspaceId\":1,\"instances\":[]}");
        route(DATA_TABLES_PATH, "[{\"id\":11,\"name\":\"orders\"},{\"id\":13,\"name\":\"customer_requests\"}]");
    }

    @Test
    void testStatusShowsTheTablesOfADeployedApp() throws Exception {
        instance(7, "SELF_HOSTED", "REQUIRED", ",\"projectDeploymentId\":15,\"inVersion\":true,\"projectVersion\":4");
        route(
            INSTANCES_PATH + "7/confirmed-needs",
            confirmedNeeds(
                need("orders", 11, true, ORDERS_NEED), need("requests", 13, true, REQUESTS_NEED),
                need("requests", 13, false, ORDERS_NEED),
                "{\"kind\":\"CONNECTION\",\"key\":\"crm\",\"fillingId\":3,\"usedByLiveVersion\":true,\"need\":{}}"));
        route(INSTANCES_PATH + "7/missing-needs", "[]");

        JsonNode tables = statusTables(7);

        assertEquals(2, tables.size());
        assertEquals(
            OBJECT_MAPPER.readTree(
                """
                    {"key":"orders","tableName":"orders","dataTableId":11,"dataTableName":"orders","filled":true,\
                    "checked":true,"problem":null,"warnings":["Whoever the app lets in can see, change and delete these rows."]}"""),
            tables.get(0));
        assertEquals("customer_requests", tables.at("/1/dataTableName")
            .asText());
        assertEquals(0, tables.at("/1/warnings")
            .size());
        assertEquals("", stderr.toString(StandardCharsets.UTF_8));
    }

    @Test
    void testStatusDescribesWhatTheLiveVersionNeedsInsteadOfTheConfirmedNeed() throws Exception {
        instance(7, "SELF_HOSTED", "NONE", ",\"projectDeploymentId\":15,\"inVersion\":true,\"projectVersion\":4");
        route(
            INSTANCES_PATH + "7/confirmed-needs",
            confirmedNeeds(need("orders", 11, List.of(REQUESTS_NEED), ORDERS_NEED)));
        route(INSTANCES_PATH + "7/missing-needs", "[]");

        JsonNode tables = statusTables(7);

        assertEquals(1, tables.size());
        assertEquals(true, tables.at("/0/filled")
            .asBoolean());
        assertEquals(OBJECT_MAPPER.valueToTree(List.of(SIGN_IN_WARNING)), tables.at("/0/warnings"));
    }

    @Test
    void testStatusNamesEachSentenceOfTwoLiveVersionsOnce() throws Exception {
        String olderNeed = "{\"tableName\":\"requests\",\"operations\":[\"READ\"]}";
        String storingNeed =
            "{\"tableName\":\"requests\",\"operations\":[\"READ\"],\"serverSetValues\":{\"author\":{\"type\":\"CALLER_ID\"}}}";

        instance(7, "SELF_HOSTED", "NONE", ",\"projectDeploymentId\":15");
        route(
            INSTANCES_PATH + "7/confirmed-needs",
            confirmedNeeds(need("requests", 13, List.of(olderNeed, storingNeed, REQUESTS_NEED), olderNeed)));

        assertEquals(
            OBJECT_MAPPER.valueToTree(List.of("Whoever the app lets in can see these rows.", SIGN_IN_WARNING)),
            statusTables(7).at("/0/warnings"));
    }

    @Test
    void testStatusShowsATableNobodyConfirmed() throws Exception {
        instance(7, "SELF_HOSTED", "NONE", ",\"projectDeploymentId\":15,\"inVersion\":true,\"projectVersion\":4");
        route(INSTANCES_PATH + "7/confirmed-needs", confirmedNeeds());
        route(
            INSTANCES_PATH + "7/missing-needs",
            "[{\"kind\":\"TABLE\",\"key\":\"requests\",\"need\":" + REQUESTS_NEED + "},"
                + "{\"kind\":\"WORKFLOW\",\"key\":\"onboard\",\"need\":{}}]");

        JsonNode tables = statusTables(7);

        assertEquals(1, tables.size());
        assertEquals("requests", tables.at("/0/tableName")
            .asText());
        assertTrue(tables.at("/0/dataTableId")
            .isNull());
        assertEquals(false, tables.at("/0/filled")
            .asBoolean());
        assertEquals("No data table is connected.", tables.at("/0/problem")
            .asText());
        assertEquals(SIGN_IN_WARNING, tables.at("/0/warnings/0")
            .asText());
    }

    @Test
    void testStatusShowsATableWhoseLinkMoved() throws Exception {
        instance(7, "SELF_HOSTED", "REQUIRED", ",\"projectDeploymentId\":15,\"inVersion\":true,\"projectVersion\":4");
        route(INSTANCES_PATH + "7/confirmed-needs", confirmedNeeds(need("orders", 11, true, ORDERS_NEED)));
        route(
            INSTANCES_PATH + "7/missing-needs",
            "[{\"kind\":\"TABLE\",\"key\":\"orders\",\"linkColumn\":\"customer\",\"need\":" + ORDERS_NEED + "}]");

        JsonNode tables = statusTables(7);

        assertEquals(1, tables.size());
        assertEquals(11, tables.at("/0/dataTableId")
            .asLong());
        assertEquals(false, tables.at("/0/filled")
            .asBoolean());
        assertEquals(
            "A link column no longer links to the table it was confirmed for. If it links to a table with another name, or "
                + "to none, change the app first. Otherwise connect the table again.",
            tables.at("/0/problem")
                .asText());
    }

    @Test
    void testStatusShowsATableThatWasRemoved() throws Exception {
        instance(7, "VERCEL", "REQUIRED", ",\"projectDeploymentId\":15,\"inVersion\":false,\"projectVersion\":4");
        route(INSTANCES_PATH + "7/confirmed-needs", confirmedNeeds(need("orders", 99, true, ORDERS_NEED)));

        JsonNode tables = statusTables(7);

        assertEquals(99, tables.at("/0/dataTableId")
            .asLong());
        assertTrue(tables.at("/0/dataTableName")
            .isNull());
        assertEquals(false, tables.at("/0/filled")
            .asBoolean());
        assertEquals("Data table 99 no longer exists here.", tables.at("/0/problem")
            .asText());
    }

    @Test
    void testStatusShowsTheTablesOfThePreview() throws Exception {
        String createNeed =
            "{\"tableName\":\"feedback\",\"operations\":[\"CREATE\"],\"serverSetValues\":{\"author\":{\"type\":\"CALLER_ID\"}}}";

        instance(9, "SELF_HOSTED", "NONE", "");
        route(
            APP_PATH + "/preview",
            "{\"appInstance\":{\"id\":9,\"appId\":42,\"workspaceId\":1},\"choices\":"
                + confirmedNeeds(need("orders", 11, true, ORDERS_NEED)) + ",\"missingNeeds\":[\"table feedback\"]}");
        route(
            APP_PATH + "/draft",
            "{\"appId\":42,\"acceptedNeeds\":{\"tables\":{\"orders\":" + REQUESTS_NEED + ",\"feedback\":" + createNeed
                + "}}}");

        JsonNode tables = statusTables(null);

        assertEquals(2, tables.size());
        assertEquals("feedback", tables.at("/0/key")
            .asText());
        assertEquals("No data table is connected.", tables.at("/0/problem")
            .asText());
        assertEquals("Whoever the app lets in can add rows to this table.", tables.at("/0/warnings/0")
            .asText());
        assertEquals(SIGN_IN_WARNING, tables.at("/0/warnings/1")
            .asText());
        assertEquals("orders", tables.at("/1/key")
            .asText());
        assertEquals(true, tables.at("/1/filled")
            .asBoolean());
        assertEquals(OBJECT_MAPPER.valueToTree(new String[] {
            SIGN_IN_WARNING
        }), tables.at("/1/warnings"));
    }

    @Test
    void testStatusOfAnAppRunByByteChefWithoutFilesHasNoWarnings() throws Exception {
        instance(7, "BYTECHEF", "REQUIRED", ",\"projectDeploymentId\":15,\"inVersion\":true,\"projectVersion\":4");
        route(INSTANCES_PATH + "7/confirmed-needs", confirmedNeeds(need("orders", 11, true, ORDERS_NEED)));
        route(INSTANCES_PATH + "7/missing-needs", "[]");

        JsonNode tables = statusTables(7);

        assertEquals(true, tables.at("/0/filled")
            .asBoolean());
        assertEquals(0, tables.at("/0/warnings")
            .size());
    }

    @Test
    void testStatusOfAnAppRunByByteChefWarnsAboutFiles() throws Exception {
        String photosNeed =
            "{\"tableName\":\"orders\",\"columns\":{\"photo\":\"FILE\"},\"operations\":[\"CREATE\",\"READ\"],"
                + "\"writableColumns\":[\"photo\"]}";

        instance(7, "BYTECHEF", "REQUIRED", ",\"projectDeploymentId\":15,\"inVersion\":true,\"projectVersion\":4");
        route(INSTANCES_PATH + "7/confirmed-needs", confirmedNeeds(need("orders", 11, true, photosNeed)));
        route(INSTANCES_PATH + "7/missing-needs", "[]");

        assertEquals(
            OBJECT_MAPPER.valueToTree(
                List.of(
                    "Everyone who can see a row can also open its file.",
                    "People can add a file to 'photo'. Files are not checked for viruses.")),
            statusTables(7).at("/0/warnings"));
    }

    @Test
    void testStatusOfAnAppWithoutTablesAsksForNoDataTables() throws Exception {
        instance(7, "SELF_HOSTED", "NONE", ",\"projectDeploymentId\":15");
        route(INSTANCES_PATH + "7/confirmed-needs", confirmedNeeds());
        routes.remove("GET " + DATA_TABLES_PATH);

        assertEquals(0, statusTables(7).size());

        assertTrue(status(7, "table").contains("Data tables\n(none)"), stdout.toString(StandardCharsets.UTF_8));
    }

    @Test
    void testStatusWithoutTheRightToSeeTheNeedsPrintsANotice() throws Exception {
        instance(7, "SELF_HOSTED", "NONE", ",\"projectDeploymentId\":15");
        routes.put("GET " + INSTANCES_PATH + "7/confirmed-needs", RoutedStubApi.response(403, FORBIDDEN));

        assertTrue(statusTables(7).isNull());
        assertEquals(
            "Notice: data tables are not shown: your role may not see what fills the needs of this app (HTTP 403).\n",
            stderr.toString(StandardCharsets.UTF_8));
        assertTrue(status(7, "table").contains("Data tables\n(not shown)"), stdout.toString(StandardCharsets.UTF_8));
    }

    @Test
    void testStatusWithoutTheRightToSeeDataTablesShowsTheIds() throws Exception {
        instance(7, "SELF_HOSTED", "REQUIRED", ",\"projectDeploymentId\":15");
        route(INSTANCES_PATH + "7/confirmed-needs", confirmedNeeds(need("orders", 11, true, ORDERS_NEED)));
        routes.put("GET " + DATA_TABLES_PATH, RoutedStubApi.response(403, FORBIDDEN));

        JsonNode tables = statusTables(7);

        assertEquals(11, tables.at("/0/dataTableId")
            .asLong());
        assertTrue(tables.at("/0/dataTableName")
            .isNull());
        assertEquals(true, tables.at("/0/filled")
            .asBoolean());
        assertEquals("false", tables.at("/0/checked")
            .asText());
        assertEquals(
            "Notice: the names of the data tables, and whether they still exist, are not shown: your role may not see "
                + "the data tables of the workspace (HTTP 403).\n",
            stderr.toString(StandardCharsets.UTF_8));
    }

    @Test
    void testStatusTableSaysWhichTablesWereNotChecked() throws Exception {
        instance(7, "SELF_HOSTED", "REQUIRED", ",\"projectDeploymentId\":15,\"inVersion\":true,\"projectVersion\":4");
        route(INSTANCES_PATH + "7/confirmed-needs", confirmedNeeds(need("orders", 11, true, ORDERS_NEED)));
        route(
            INSTANCES_PATH + "7/missing-needs",
            "[{\"kind\":\"TABLE\",\"key\":\"requests\",\"need\":" + REQUESTS_NEED + "}]");
        routes.put("GET " + DATA_TABLES_PATH, RoutedStubApi.response(403, FORBIDDEN));

        String rendered = status(7, "table");

        assertTrue(rendered.matches("(?s).*orders +orders +11 +not checked.*"), rendered);
        assertTrue(rendered.matches("(?s).*requests +requests +no.*"), rendered);

        JsonNode tables = statusTables(7);

        assertEquals("false", tables.at("/0/checked")
            .asText());
        assertEquals("true", tables.at("/1/checked")
            .asText());
    }

    @Test
    void testStatusStillFailsOnAnotherError() throws Exception {
        instance(7, "SELF_HOSTED", "NONE", ",\"projectDeploymentId\":15");
        routes.put("GET " + INSTANCES_PATH + "7/confirmed-needs", RoutedStubApi.response(500, "{}"));

        CliException cliException = assertThrows(CliException.class, () -> status(7, "json"));

        assertTrue(cliException.getMessage()
            .contains("HTTP 500"), cliException.getMessage());
    }

    @Test
    void testStatusTablePutsProblemsAndWarningsUnderTheTables() throws Exception {
        instance(7, "SELF_HOSTED", "NONE", ",\"projectDeploymentId\":15");
        route(
            INSTANCES_PATH + "7/confirmed-needs",
            confirmedNeeds(need("orders", 11, true, ORDERS_NEED), need("requests", 99, true, REQUESTS_NEED)));

        String rendered = status(7, "table");

        int tablesIndex = rendered.indexOf("Data tables\n");
        int apiCollectionsIndex = rendered.indexOf("API collections\n");

        assertTrue(tablesIndex > 0 && tablesIndex < apiCollectionsIndex, rendered);

        String section = rendered.substring(tablesIndex, apiCollectionsIndex);

        assertTrue(section.matches("(?s).*TABLE KEY +NEEDS +DATA TABLE +FILLED.*"), rendered);
        assertTrue(section.matches("(?s).*orders +orders +11 orders +yes.*"), rendered);
        assertTrue(section.matches("(?s).*requests +requests +99 +no.*"), rendered);
        assertTrue(
            section.endsWith(
                """
                    Warning: table 'orders': Whoever the app lets in can see, change and delete these rows.
                    Problem: table 'requests': Data table 99 no longer exists here.
                    Warning: table 'requests': This table needs sign-in, which is switched off for this app.

                    """),
            rendered);
    }

    private static String confirmedNeeds(String... needs) {
        return "{\"needs\":[" + String.join(",", needs) + "]}";
    }

    private void instance(long id, String hostingTarget, String userAuthMode, String fields) {
        route(
            INSTANCES_PATH + id,
            "{\"id\":" + id + ",\"appId\":42,\"workspaceId\":1,\"environment\":\"DEVELOPMENT\",\"enabled\":true,"
                + "\"hostingTarget\":\"" + hostingTarget + "\",\"userAuthMode\":\"" + userAuthMode + "\"" + fields
                + "}");

        for (String resource : new String[] {
            "connections", "bindable-connections", "workflows", "agents", "api-collections"
        }) {
            route(INSTANCES_PATH + id + "/" + resource, "[]");
        }
    }

    private static String need(String key, long fillingId, boolean usedByLiveVersion, String need) {
        return need(key, fillingId, usedByLiveVersion ? List.of(need) : List.of(), need);
    }

    private static String need(String key, long fillingId, List<String> liveNeeds, String need) {
        return "{\"kind\":\"TABLE\",\"key\":\"" + key + "\",\"fillingId\":" + fillingId + ",\"usedByLiveVersion\":"
            + !liveNeeds.isEmpty() + ",\"need\":" + need + ",\"liveNeeds\":[" + String.join(",", liveNeeds) + "]}";
    }

    private void route(String path, String body) {
        routes.put("GET " + path, RoutedStubApi.response(200, body));
    }

    private String status(Integer instanceId, String output) throws IOException {
        AutomationAppCommand automationAppCommand = new AutomationAppCommand();

        automationAppCommand.setConfigPath(tempDir.resolve("no-config"));
        automationAppCommand.setEnvironmentVariables(Map.of());
        automationAppCommand.setWorkingDirectory(tempDir);
        automationAppCommand.setOutput(
            new PrintStream(stdout, true, StandardCharsets.UTF_8),
            new PrintStream(stderr, true, StandardCharsets.UTF_8));

        stdout.reset();
        stderr.reset();

        try (RoutedStubApi stub = RoutedStubApi.start(routes)) {
            automationAppCommand.status(
                42L, null, instanceId == null ? null : instanceId.longValue(), null, stub.host(), "btc_x",
                "DEVELOPMENT", 1L, output);
        }

        return stdout.toString(StandardCharsets.UTF_8);
    }

    private JsonNode statusTables(Integer instanceId) throws IOException {
        return OBJECT_MAPPER.readTree(status(instanceId, "json"))
            .get("tables");
    }
}

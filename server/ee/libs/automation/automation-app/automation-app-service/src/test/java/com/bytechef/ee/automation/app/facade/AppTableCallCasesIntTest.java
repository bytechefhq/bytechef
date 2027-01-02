/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.linkTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizer;
import com.bytechef.ee.automation.app.web.rest.ByteChefAppCallApiController;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppTableCallCasesIntTest extends AppTableIntTestSupport {

    private static final int MAX_REQUEST_BYTES = 1_048_576;
    private static final Comparator<JsonNode> VALUE_COMPARATOR = AppTableCallCasesIntTest::compareValues;

    private JsonNode casesJsonNode;
    private final Map<String, Long> dataTableIds = new LinkedHashMap<>();
    private MockMvc mockMvc;

    @BeforeEach
    void beforeEach() throws IOException {
        ClassPathResource classPathResource = new ClassPathResource("tableCallCases.json");

        try (InputStream inputStream = classPathResource.getInputStream()) {
            casesJsonNode = objectMapper.readTree(inputStream);
        }

        appInstanceId = insertAppInstance("cases-app", AppHostingTarget.BYTECHEF);

        createTables();
        confirmNeeds();

        mockMvc = createMockMvc();
    }

    @Test
    void testServerAnswersEveryCaseLikeTheSampleData() throws Exception {
        List<String> differences = new ArrayList<>();
        Set<String> differentCaseNames = new HashSet<>();

        JsonNode cases = casesJsonNode.get("cases");

        for (JsonNode caseJsonNode : cases) {
            String caseName = getText(caseJsonNode, "name");

            resetRows();

            for (JsonNode stepJsonNode : caseJsonNode.get("steps")) {
                JsonNode expectedJsonNode = getExpectedOutcome(stepJsonNode);
                JsonNode outcomeJsonNode = call(stepJsonNode.get("call"));

                if (!expectedJsonNode.equals(VALUE_COMPARATOR, outcomeJsonNode)) {
                    differentCaseNames.add(caseName);
                    differences.add(
                        "%s%n  call:     %s%n  expected: %s%n  server:   %s".formatted(
                            caseName, stepJsonNode.get("call"), expectedJsonNode, outcomeJsonNode));
                }
            }
        }

        assertThat(cases).isNotEmpty();
        assertThat(differences)
            .as("%d of %d cases differ", differentCaseNames.size(), cases.size())
            .isEmpty();
    }

    private JsonNode call(JsonNode callJsonNode) throws Exception {
        MvcResult mvcResult = mockMvc.perform(
            post("/internal/bytechef-app-instances/{id}/calls", appInstanceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(callJsonNode)))
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        JsonNode bodyJsonNode = objectMapper.readTree(response.getContentAsByteArray());

        ObjectNode outcome = objectMapper.createObjectNode();

        if (response.getStatus() == HttpStatus.OK.value()) {
            outcome.set("answer", bodyJsonNode);
        } else {
            ObjectNode refusal = outcome.putObject("refusal");

            refusal.set("code", bodyJsonNode.get("errorCode"));
            refusal.set("message", bodyJsonNode.get("detail"));
        }

        return outcome;
    }

    private static int compareValues(JsonNode firstJsonNode, JsonNode secondJsonNode) {
        if (firstJsonNode.isNumber() && secondJsonNode.isNumber()) {
            return firstJsonNode.decimalValue()
                .compareTo(secondJsonNode.decimalValue());
        }

        return firstJsonNode.equals(secondJsonNode) ? 0 : 1;
    }

    private void confirmNeeds() {
        for (JsonNode tableJsonNode : casesJsonNode.get("tables")) {
            Map<String, LinkNeed> links = new LinkedHashMap<>();
            Map<String, Long> linkedDataTableIds = new LinkedHashMap<>();

            for (Map.Entry<String, JsonNode> entry : getProperties(tableJsonNode, "links")) {
                JsonNode linkJsonNode = entry.getValue();

                String linkedTableName = getText(linkJsonNode, "tableName");

                linkedDataTableIds.put(entry.getKey(), dataTableIds.get(linkedTableName));
                links.put(
                    entry.getKey(),
                    new LinkNeed(linkedTableName, getColumns(linkJsonNode), getText(linkJsonNode, "labelColumn")));
            }

            Set<AppDataTableOperation> operations = getTexts(tableJsonNode, "operations").stream()
                .map(AppDataTableOperation::valueOf)
                .collect(Collectors.toSet());

            String ownerColumn = getOptionalText(tableJsonNode, "ownerColumn");

            assertThat(getTexts(tableJsonNode, "serverSetColumns"))
                .isSubsetOf(ownerColumn == null ? List.of() : List.of(ownerColumn));

            String tableName = getText(tableJsonNode, "tableName");

            TableNeed tableNeed = new TableNeed(
                tableName, getColumns(tableJsonNode), operations, ownerColumn,
                getTexts(tableJsonNode, "writableColumns"), Map.of(), links);

            appDataTableService.confirm(
                appInstanceId, getText(tableJsonNode, "key"), tableNeed, dataTableIds.get(tableName),
                linkedDataTableIds);
        }

        newAppTestFixture().nameConfirmedNeeds(appInstanceId);
    }

    private MockMvc createMockMvc() {
        ApplicationProperties callApplicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = callApplicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        bytechefHosting.setMaxRequestBytes(MAX_REQUEST_BYTES);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        JsonNode userJsonNode = casesJsonNode.get("user");

        JsonNode userIdJsonNode = userJsonNode.get("id");

        AppPrincipal appPrincipal = new AppPrincipal(
            TENANT_ID, appInstance.getAppId(), appInstanceId, WORKSPACE_ID, Environment.PRODUCTION,
            new AppUser(userIdJsonNode.longValue(), getText(userJsonNode, "login")));

        ByteChefAppCallAuthorizer byteChefAppCallAuthorizer = Mockito.mock(ByteChefAppCallAuthorizer.class);

        Mockito.when(byteChefAppCallAuthorizer.authorize(appInstanceId))
            .thenReturn(appPrincipal);

        return MockMvcBuilders
            .standaloneSetup(
                new ByteChefAppCallApiController(
                    Mockito.mock(AppFacade.class), callApplicationProperties,
                    Mockito.mock(AppWorkflowExecutionFacade.class), byteChefAppCallAuthorizer,
                    Mockito.mock(ByteChefAppPreviewReportFacade.class),
                    Mockito.mock(ByteChefAppPreviewSelectionFacade.class), Mockito.mock(ByteChefAppPublishFacade.class),
                    Mockito.mock(ByteChefAppSourceFacade.class), appTableExecutionFacade, objectMapper))
            .setMessageConverters(new JacksonJsonHttpMessageConverter((JsonMapper) objectMapper))
            .build();
    }

    private void createTables() {
        Map<String, Map<String, ColumnType>> tables = new LinkedHashMap<>();
        Map<String, Map<String, String>> linkedTableNames = new LinkedHashMap<>();

        for (JsonNode tableJsonNode : casesJsonNode.get("tables")) {
            String tableName = getText(tableJsonNode, "tableName");

            Map<String, ColumnType> columns = tables.computeIfAbsent(tableName, name -> new LinkedHashMap<>());

            columns.putAll(getColumns(tableJsonNode));

            Map<String, String> links = linkedTableNames.computeIfAbsent(tableName, name -> new LinkedHashMap<>());

            for (Map.Entry<String, JsonNode> entry : getProperties(tableJsonNode, "links")) {
                links.put(entry.getKey(), getText(entry.getValue(), "tableName"));
            }
        }

        while (!tables.isEmpty()) {
            String tableName = tables.keySet()
                .stream()
                .filter(name -> dataTableIds.keySet()
                    .containsAll(
                        linkedTableNames.get(name)
                            .values()))
                .findFirst()
                .orElseThrow();

            Map<String, ColumnType> columns = Objects.requireNonNull(tables.remove(tableName));
            Map<String, String> links = linkedTableNames.get(tableName);

            ColumnSpec[] columnSpecs = columns.entrySet()
                .stream()
                .map(entry -> entry.getValue() == ColumnType.LINK
                    ? linkTo(entry.getKey(), dataTableIds.get(links.get(entry.getKey())))
                    : new ColumnSpec(entry.getKey(), entry.getValue()))
                .toArray(ColumnSpec[]::new);

            dataTableIds.put(tableName, createDataTable(WORKSPACE_ID, columnSpecs));
        }
    }

    private static Map<String, ColumnType> getColumns(JsonNode jsonNode) {
        Map<String, ColumnType> columns = new LinkedHashMap<>();

        for (Map.Entry<String, JsonNode> entry : getProperties(jsonNode, "columns")) {
            JsonNode typeJsonNode = entry.getValue();

            columns.put(entry.getKey(), ColumnType.valueOf(typeJsonNode.asString()));
        }

        return columns;
    }

    private JsonNode getExpectedOutcome(JsonNode stepJsonNode) {
        ObjectNode outcome = objectMapper.createObjectNode();

        String name = stepJsonNode.has("refusal") ? "refusal" : "answer";

        outcome.set(name, Objects.requireNonNull(stepJsonNode.get(name)));

        return outcome;
    }

    private static @Nullable String getOptionalText(JsonNode jsonNode, String name) {
        return jsonNode.hasNonNull(name) ? getText(jsonNode, name) : null;
    }

    private static String getPhysicalName(long dataTableId) {
        return DataTablePhysicalNameUtils.getPhysicalName(ENVIRONMENT_ID, dataTableId);
    }

    private static Set<Map.Entry<String, JsonNode>> getProperties(JsonNode jsonNode, String name) {
        JsonNode valueJsonNode = jsonNode.get(name);

        return valueJsonNode == null ? Set.of() : valueJsonNode.properties();
    }

    private static String getText(JsonNode jsonNode, String name) {
        JsonNode textJsonNode = jsonNode.get(name);

        return textJsonNode.asString();
    }

    private static List<String> getTexts(JsonNode jsonNode, String name) {
        List<String> texts = new ArrayList<>();

        for (JsonNode textJsonNode : jsonNode.get(name)) {
            texts.add(textJsonNode.asString());
        }

        return texts;
    }

    @SuppressFBWarnings(
        value = "SQL_INJECTION_SPRING_JDBC",
        justification = "The table names are built from the ids of the tables that this test creates")
    private void resetRows() {
        String physicalNames = dataTableIds.values()
            .stream()
            .map(AppTableCallCasesIntTest::getPhysicalName)
            .collect(Collectors.joining(", "));

        jdbcTemplate.execute("TRUNCATE TABLE " + physicalNames + " RESTART IDENTITY");

        JsonNode rowsJsonNode = casesJsonNode.get("rows");

        for (Map.Entry<String, Long> entry : dataTableIds.entrySet()) {
            String physicalName = getPhysicalName(entry.getValue());

            JsonNode tableRowsJsonNode = rowsJsonNode.get(entry.getKey());

            for (JsonNode rowJsonNode : tableRowsJsonNode) {
                ObjectNode valuesObjectNode = (ObjectNode) objectMapper.valueToTree(rowJsonNode.get("values"));

                valuesObjectNode.set("id", rowJsonNode.get("id"));

                jdbcTemplate.update(
                    "INSERT INTO %1$s SELECT * FROM jsonb_populate_record(NULL::%1$s, CAST(? AS jsonb))"
                        .formatted(physicalName),
                    objectMapper.writeValueAsString(valuesObjectNode));
            }

            if (!tableRowsJsonNode.isEmpty()) {
                jdbcTemplate.queryForObject(
                    "SELECT setval(pg_get_serial_sequence('%1$s', 'id'), (SELECT MAX(id) FROM %1$s))"
                        .formatted(physicalName),
                    Long.class);
            }
        }
    }
}

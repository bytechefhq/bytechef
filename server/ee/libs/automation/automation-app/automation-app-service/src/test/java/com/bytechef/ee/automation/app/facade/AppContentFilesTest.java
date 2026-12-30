/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppContentFilesTest {

    private static final String AGENT_UUID = "2b6a1c3d-58a4-4c1f-9a4d-1f1c2d3e4f51";
    private static final String APP_FILE_PATH = "apps/Stock/app.json";
    private static final String APP_UUID = "2b6a1c3d-58a4-4c1f-9a4d-1f1c2d3e4f50";
    private static final LinkNeed CUSTOMER_LINK = new LinkNeed(
        "customers", Map.of("name", ColumnType.STRING, "city", ColumnType.STRING), "name");
    private static final String OTHER_AGENT_UUID = "2b6a1c3d-58a4-4c1f-9a4d-1f1c2d3e4f52";
    private static final UUID OTHER_PROJECT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0002");
    private static final LinkNeed PRODUCT_LINK = new LinkNeed(
        "products", Map.of("title", ColumnType.STRING), "title");
    private static final UUID PROJECT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001");

    private static final String APP_FILE_WITHOUT_LINKS = """
        {
            "exportVersion" : 1,
            "uuid" : "2b6a1c3d-58a4-4c1f-9a4d-1f1c2d3e4f50",
            "name" : "Stock",
            "description" : null,
            "kind" : "STANDALONE",
            "needs" : {
                "workflows" : { },
                "tables" : {
                    "orders" : {
                        "tableName" : "orders",
                        "columns" : {
                            "total" : "NUMBER"
                        },
                        "operations" : [
                            "READ"
                        ],
                        "ownerColumn" : null,
                        "writableColumns" : [ ],
                        "serverSetValues" : { }
                    }
                },
                "connections" : { },
                "apiCollections" : { }
            }
        }
        """;
    private static final String LINKED_APP_FILE = """
        {
          "exportVersion": 1,
          "uuid": "2b6a1c3d-58a4-4c1f-9a4d-1f1c2d3e4f50",
          "name": "Stock",
          "kind": "STANDALONE",
          "needs": {
            "tables": {
              "orders": {
                "tableName": "orders",
                "columns": {"customer": "LINK", "total": "NUMBER"},
                "operations": ["READ"],
                "links": {
                  "customer": {"tableName": "customers", "columns": {"name": "STRING"}, "labelColumn": "name"}
                }
              }
            }
          }
        }
        """;

    @Test
    void testLinksGoIntoTheContentFileAndComeBack() {
        AppNeeds needs = newNeeds(newLinks("customer", CUSTOMER_LINK, "product", PRODUCT_LINK));

        AppNeeds readNeeds = writeAndRead(needs);

        assertThat(readNeeds).isEqualTo(needs);
        assertThat(AppNeedRules.hash(readNeeds.tables()
            .get("orders"))).isEqualTo(
                AppNeedRules.hash(
                    needs.tables()
                        .get("orders")));
    }

    @Test
    void testTheOrderOfTheLinksChangesNeitherTheFileNorTheHash() {
        AppNeeds needs = newNeeds(newLinks("customer", newCustomerLink("name", "city"), "product", PRODUCT_LINK));
        AppNeeds reversedNeeds = newNeeds(
            newLinks("product", PRODUCT_LINK, "customer", newCustomerLink("city", "name")));

        assertThat(write(reversedNeeds)).isEqualTo(write(needs));
        assertThat(write(needs)).contains("\"links\"")
            .containsSubsequence("\"links\"", "\"customer\"", "\"product\"");
        assertThat(AppNeedRules.hash(writeAndRead(reversedNeeds).tables()
            .get("orders"))).isEqualTo(
                AppNeedRules.hash(
                    writeAndRead(needs).tables()
                        .get("orders")));
    }

    @Test
    void testAFileWithoutLinksIsWrittenAsBefore() {
        AppNeeds needs = new AppNeeds(
            Map.of(),
            Map.of(
                "orders",
                new TableNeed(
                    "orders", Map.of("total", ColumnType.NUMBER), Set.of(AppDataTableOperation.READ), null, List.of(),
                    Map.of())),
            Map.of(), Map.of());

        assertThat(write(needs)).isEqualTo(APP_FILE_WITHOUT_LINKS.stripTrailing());
        assertThat(writeAndRead(needs)).isEqualTo(needs);
    }

    @ParameterizedTest(name = "{2}")
    @CsvSource(
        delimiter = '|',
        textBlock = """
            "total": "NUMBER"  | "total": null    | columns.total
            "total": "NUMBER"  | "total": "money" | columns.total
            "name": "STRING"   | "name": null     | links.customer.columns.name
            "name": "STRING"   | "name": "money"  | links.customer.columns.name
            "customer": {"tableName": "customers", "columns": {"name": "STRING"}, "labelColumn": "name"} | "customer": null \
            | links.customer
            """)
    void testAValueThatCannotBeReadIsRefusedByItsColumn(String valid, String invalid, String column) {
        String appFile = LINKED_APP_FILE.replace(valid, invalid);

        assertThat(appFile).isNotEqualTo(LINKED_APP_FILE);
        assertThatThrownBy(() -> read(appFile)).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(configurationException.getErrorKey())
                .isEqualTo(AppErrorType.APP_FILE_INVALID.getErrorKey()))
            .hasMessageContaining("'orders'")
            .hasMessageContaining("'" + column + "'");
    }

    @Test
    void testALinkWithoutATableIsRefused() {
        String appFile = LINKED_APP_FILE.replace("\"tableName\": \"customers\", ", "");

        assertThatThrownBy(() -> read(appFile)).isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'links.customer.tableName'");
    }

    @Test
    void testALinkWithoutALabelColumnReachesTheCheckOfTheNeeds() {
        String appFile = LINKED_APP_FILE.replace(", \"labelColumn\": \"name\"", "");

        AppNeeds needs = read(appFile);

        assertThatThrownBy(() -> AppDataTableBindingRules.normalizeNeeds(needs.tables()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'customer' needs a label column");
    }

    @Test
    void testAFileColumnGoesIntoTheContentFileAndComesBack() {
        AppNeeds needs = new AppNeeds(
            Map.of(),
            Map.of(
                "orders",
                new TableNeed(
                    "orders", Map.of("photo", ColumnType.FILE),
                    Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null, List.of("photo"),
                    Map.of())),
            Map.of(), Map.of());

        assertThat(write(needs)).contains("\"photo\" : \"FILE\"");
        assertThat(writeAndRead(needs)).isEqualTo(needs);
    }

    @Test
    void testAFileColumnOfALinkedTableReachesTheCheckOfTheNeeds() {
        String appFile = LINKED_APP_FILE.replace(
            "{\"name\": \"STRING\"}", "{\"name\": \"STRING\", \"photo\": \"FILE\"}");

        AppNeeds needs = read(appFile);

        assertThatThrownBy(() -> AppDataTableBindingRules.normalizeNeeds(needs.tables()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "The link column 'customer' lists 'photo', which is a file column. An app cannot show files of a " +
                    "linked table");
    }

    @Test
    void testExportWithoutAgentsIsUnchanged() {
        AppNeeds needs = new AppNeeds(
            Map.of(),
            Map.of(
                "orders",
                new TableNeed(
                    "orders", Map.of("total", ColumnType.NUMBER), Set.of(AppDataTableOperation.READ), null, List.of(),
                    Map.of())),
            Map.of(), Map.of(), Map.of());

        assertThat(write(needs)).isEqualTo(APP_FILE_WITHOUT_LINKS.stripTrailing());
    }

    @Test
    void testReadOfAgents() {
        AppNeeds needs = read(
            agentAppFile(
                """
                    "helper": {"workflowUuid": "%s", "workflowLabel": "Order helper"}, \
                    "other": {"projectUuid": "%s", "workflowUuid": "%s"} \
                    """.formatted(AGENT_UUID, OTHER_PROJECT_UUID, OTHER_AGENT_UUID)));

        assertThat(needs.agents()).isEqualTo(
            Map.of(
                "helper", new AgentNeed(PROJECT_UUID, AGENT_UUID, "Order helper"),
                "other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_AGENT_UUID, null)));
    }

    @Test
    void testReadRefusesAnAgentWithoutWorkflow() {
        assertThatThrownBy(() -> read(agentAppFile("\"helper\": {\"workflowLabel\": \"Order helper\"}")))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'helper' is not complete");
    }

    @Test
    void testAgentsGoIntoTheContentFileAndComeBack() {
        AppNeeds needs = newAgentNeeds(
            Map.of(
                "helper", new AgentNeed(PROJECT_UUID, AGENT_UUID, "Order helper"),
                "other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_AGENT_UUID, "Other")));

        String appFile = write(needs);

        assertThat(appFile).contains(OTHER_PROJECT_UUID.toString())
            .doesNotContain(PROJECT_UUID.toString());
        assertThat(writeAndRead(needs)).isEqualTo(needs);
    }

    @Test
    void testAnAgentIsWrittenWithItsTitleInTheDraft() {
        AppNeeds needs = newAgentNeeds(Map.of("helper", new AgentNeed(PROJECT_UUID, AGENT_UUID, "Old title")));

        AppContent appContent = new AppContent(
            APP_UUID, "Stock", null, AppKind.STANDALONE, needs, Map.of(AGENT_UUID, "New title"), null);

        List<AppContent> appContents = AppContentFiles.read(
            AppContentFiles.write(List.of(appContent), PROJECT_UUID), PROJECT_UUID);

        AppContent readContent = appContents.getFirst();

        assertThat(readContent.workflowLabels()).isEqualTo(Map.of(AGENT_UUID, "New title"));
        assertThat(readContent.needs()).isEqualTo(
            newAgentNeeds(Map.of("helper", new AgentNeed(PROJECT_UUID, AGENT_UUID, "New title"))));
    }

    private static String agentAppFile(String agents) {
        return """
            { \
              "exportVersion": 1, \
              "uuid": "%s", \
              "name": "Stock", \
              "kind": "STANDALONE", \
              "needs": {"agents": {%s}} \
            } \
            """.formatted(APP_UUID, agents);
    }

    private static AppNeeds newAgentNeeds(Map<String, AgentNeed> agents) {
        return new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), agents);
    }

    private static LinkNeed newCustomerLink(String firstColumn, String secondColumn) {
        Map<String, ColumnType> columns = new LinkedHashMap<>();

        columns.put(firstColumn, ColumnType.STRING);
        columns.put(secondColumn, ColumnType.STRING);

        return new LinkNeed("customers", columns, "name");
    }

    private static Map<String, LinkNeed> newLinks(
        String firstColumn, LinkNeed firstLink, String secondColumn, LinkNeed secondLink) {

        Map<String, LinkNeed> links = new LinkedHashMap<>();

        links.put(firstColumn, firstLink);
        links.put(secondColumn, secondLink);

        return links;
    }

    private static AppNeeds newNeeds(Map<String, LinkNeed> links) {
        return new AppNeeds(
            Map.of(),
            Map.of(
                "orders",
                new TableNeed(
                    "orders", Map.of("customer", ColumnType.LINK, "product", ColumnType.LINK),
                    Set.of(AppDataTableOperation.READ), null, List.of(), Map.of(), links)),
            Map.of(), Map.of());
    }

    private static AppNeeds read(String appFile) {
        List<AppContent> appContents = AppContentFiles.read(
            Map.of(APP_FILE_PATH, appFile.getBytes(StandardCharsets.UTF_8)), PROJECT_UUID);

        return appContents.getFirst()
            .needs();
    }

    private static String write(AppNeeds needs) {
        AppContent appContent = new AppContent(APP_UUID, "Stock", null, AppKind.STANDALONE, needs, Map.of(), null);

        Map<String, byte[]> files = AppContentFiles.write(List.of(appContent), PROJECT_UUID);

        return new String(files.get(APP_FILE_PATH), StandardCharsets.UTF_8);
    }

    private static AppNeeds writeAndRead(AppNeeds needs) {
        return read(write(needs));
    }
}

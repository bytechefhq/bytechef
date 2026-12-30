/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLinkTarget;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.core.type.TypeReference;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppPlansTest {

    @Test
    void testParseReadsEveryFieldOfAWrittenPlan() {
        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            "Requests", "Asks for equipment", 7L, List.of("My requests"),
            List.of(
                new PlannedTable(
                    "requests", null, "requests", List.of(new PlannedColumn("item", ColumnType.STRING)), List.of(),
                    Set.of(AppDataTableOperation.READ), "requester", List.of("item"),
                    Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting")))),
            List.of(new PlannedWorkflow("approve", "Approves a request", "uuid", 9L)));

        Map<String, Object> writtenPlan = JsonUtils.read(JsonUtils.write(plan), new TypeReference<>() {});

        assertThat(ByteChefAppPlans.parse(writtenPlan)).isEqualTo(plan);
    }

    @Test
    void testParseReadsTheAgentsOfAWrittenPlan() {
        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            "Requests", null, 7L, List.of(), List.of(), List.of(),
            List.of(new PlannedAgent("helper", "uuid", null), new PlannedAgent("sales", "other-uuid", 9L)));

        Map<String, Object> writtenPlan = JsonUtils.read(JsonUtils.write(plan), new TypeReference<>() {});

        assertThat(ByteChefAppPlans.parse(writtenPlan)).isEqualTo(plan);
    }

    @Test
    void testParseReadsTheLinksOfAWrittenPlan() {
        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            "Orders", null, null, List.of(),
            List.of(
                new PlannedTable(
                    "orders", null, "orders",
                    List.of(
                        new PlannedColumn("customer", ColumnType.LINK, new PlannedLinkTarget("customers", null)),
                        new PlannedColumn("supplier", ColumnType.LINK, new PlannedLinkTarget(null, 5L))),
                    List.of(), Set.of(AppDataTableOperation.READ), null, List.of(), Map.of(),
                    Map.of(
                        "customer", new PlannedLink(null, List.of("name", "city"), "name"),
                        "supplier", new PlannedLink(5L, List.of("name"), null)))),
            List.of());

        Map<String, Object> writtenPlan = JsonUtils.read(JsonUtils.write(plan), new TypeReference<>() {});

        assertThat(ByteChefAppPlans.parse(writtenPlan)).isEqualTo(plan);
    }

    @Test
    void testLinkOfAStoredPlanWithoutItsTargetIsWrittenAndReadAsBefore() {
        String storedLink = """
            {"columns":["name","city"],"labelColumn":"name"}""";

        PlannedLink link = JsonUtils.read(storedLink, PlannedLink.class);

        assertThat(link).isEqualTo(new PlannedLink(null, List.of("name", "city"), "name"));
        assertThat(JsonUtils.write(link)).isEqualTo(storedLink);
    }

    @Test
    void testPlanWithoutLinksIsWrittenAndReadAsBefore() {
        String storedPlan = """
            {"name":"Requests","screens":[],"tables":[{"key":"requests","newTableName":"requests","newColumns":\
            [{"name":"item","type":"STRING"}],"columns":[],"operations":["READ"],"writableColumns":[],\
            "serverSetValues":{}}],"workflows":[]}""";

        ByteChefAppPlanDTO plan = JsonUtils.read(storedPlan, ByteChefAppPlanDTO.class);

        List<PlannedTable> tables = plan.tables();

        PlannedTable table = tables.getFirst();

        assertThat(table.links()).isEmpty();
        assertThat(table.newColumns()).containsExactly(new PlannedColumn("item", ColumnType.STRING));
        assertThat(JsonUtils.write(plan)).doesNotContain("links", "linkTo", "agents");
        assertThat(plan.agents()).isEmpty();
    }

    @Test
    void testParseRefusesUnknownFieldsAtEveryLevel() {
        assertRefused(Map.of("projectID", 7), "The plan has an unknown field at projectID");
        assertRefused(
            Map.of("tables", List.of(Map.of("key", "one"), Map.of("ownerColum", "requester"))),
            "The plan has an unknown field at tables[1].ownerColum");
        assertRefused(
            Map.of("tables", List.of(Map.of("newColumns", List.of(Map.of("title", "item"))))),
            "The plan has an unknown field at tables[0].newColumns[0].title");
        assertRefused(
            Map.of("tables", List.of(Map.of("serverSetValues", Map.of("status", Map.of("kind", "NOW"))))),
            "The plan has an unknown field at tables[0].serverSetValues.status.kind");
        assertRefused(
            Map.of("tables", List.of(Map.of("links", Map.of("customer", Map.of("table", "customers"))))),
            "The plan has an unknown field at tables[0].links.customer.table");
        assertRefused(
            Map.of("tables", List.of(Map.of("newColumns", List.of(Map.of("linkTo", Map.of("key", "customers")))))),
            "The plan has an unknown field at tables[0].newColumns[0].linkTo.key");
        assertRefused(
            Map.of("workflows", List.of(Map.of("uuid", "one"))),
            "The plan has an unknown field at workflows[0].uuid");
        assertRefused(
            Map.of("agents", List.of(Map.of("key", "helper"), Map.of("purpose", "Helps"))),
            "The plan has an unknown field at agents[1].purpose");
    }

    @Test
    void testParseNamesTheLocationOfAWrongValue() {
        assertRefused(
            Map.of("tables", List.of(Map.of("operations", List.of("DROP")))),
            "The plan is not valid at tables[0].operations[0]");
    }

    @Test
    void testParseSaysThatAListMustBeAnArray() {
        for (Object value : List.of("", "title", "[\"title\"]", 7, true, Map.of("title", "title"))) {
            assertRefused(
                Map.of("tables", List.of(Map.of("columns", value))),
                "The plan is not valid at tables[0].columns: it must be a JSON array");
            assertRefused(
                Map.of("tables", List.of(Map.of("operations", value))),
                "The plan is not valid at tables[0].operations: it must be a JSON array");
        }

        assertRefused(Map.of("tables", "[]"), "The plan is not valid at tables: it must be a JSON array");
        assertRefused(
            Map.of("agents", Map.of("helper", "uuid")), "The plan is not valid at agents: it must be a JSON array");
    }

    @Test
    void testParseRefusesValuesItWouldChange() {
        for (Object projectId : List.of("", "null", 40.7)) {
            assertRefused(Map.of("projectId", projectId), "The plan is not valid at projectId");
        }

        assertRefused(
            Map.of("tables", List.of(Map.of("dataTableId", ""))), "The plan is not valid at tables[0].dataTableId");
        assertRefused(
            Map.of("workflows", List.of(Map.of("projectDeploymentId", "null"))),
            "The plan is not valid at workflows[0].projectDeploymentId");

        for (Object operation : List.of(3, "3", "")) {
            assertRefused(
                Map.of("tables", List.of(Map.of("operations", List.of(operation)))),
                "The plan is not valid at tables[0].operations[0]");
        }

        assertRefused(
            Map.of("tables", List.of(Map.of("newColumns", List.of(Map.of("name", "item", "type", 1))))),
            "The plan is not valid at tables[0].newColumns[0].type");
        assertRefused(
            Map.of("tables", List.of(Map.of("serverSetValues", Map.of("status", Map.of("type", 0))))),
            "The plan is not valid at tables[0].serverSetValues.status.type");
    }

    @Test
    void testParseAcceptsNumbersAsTextAndTextsAsNumber() {
        ByteChefAppPlanDTO plan = ByteChefAppPlans.parse(Map.of("name", 7, "projectId", "40"));

        assertThat(plan.name()).isEqualTo("7");
        assertThat(plan.projectId()).isEqualTo(40L);
    }

    @Test
    void testParseRefusesMissingPlan() {
        assertRefused(null, "Give the plan");
    }

    private static void assertRefused(Map<String, Object> plan, String message) {
        assertThatThrownBy(() -> ByteChefAppPlans.parse(plan))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_PLAN_INVALID.getErrorKey()))
            .hasMessage(message);
    }
}

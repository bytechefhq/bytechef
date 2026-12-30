/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.needs;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppNeedsTest {

    private static final AppServerSetValue CALLER_ID = new AppServerSetValue(AppServerSetValueType.CALLER_ID, null);

    @Test
    void testATableDependsOnAPersonForItsOwnerColumnOrAColumnThatHoldsTheCaller() {
        AppServerSetValue constant = new AppServerSetValue(AppServerSetValueType.CONSTANT, "new");

        TableNeed stampedNeed = tableNeed(
            null, Map.of("updated_by", CALLER_ID, "created_by", CALLER_ID, "status", constant));

        assertThat(tableNeed("owner_id", Map.of()).dependsOnPerson()).isTrue();
        assertThat(stampedNeed.dependsOnPerson()).isTrue();
        assertThat(stampedNeed.callerIdColumns()).containsExactly("created_by", "updated_by");
        assertThat(tableNeed(null, Map.of("status", constant)).dependsOnPerson()).isFalse();
        assertThat(tableNeed(null, Map.of()).dependsOnPerson()).isFalse();
    }

    @Test
    void testWhatDependsOnAPersonIsNotWrittenToJson() {
        JsonMapper jsonMapper = JsonMapper.builder()
            .build();

        JsonNode jsonNode = jsonMapper.valueToTree(tableNeed("owner_id", Map.of("created_by", CALLER_ID)));

        assertThat(jsonNode.propertyNames()).containsExactlyInAnyOrder(
            "tableName", "columns", "operations", "ownerColumn", "writableColumns", "serverSetValues");
    }

    @Test
    void testJsonWithoutAgentsHasNoAgentsField() {
        AppNeeds needs = new AppNeeds(
            Map.of(), Map.of("requests", tableNeed("owner_id", Map.of())), Map.of(), Map.of(), Map.of());

        String json = JsonUtils.write(needs);

        assertThat(json).doesNotContain("agents");
        assertThat(JsonUtils.read(json, AppNeeds.class)).isEqualTo(needs);

        AppNeeds readNeeds = JsonUtils.read(
            "{\"workflows\": {}, \"tables\": {}, \"connections\": {}, \"apiCollections\": {}, \"agents\": null}",
            AppNeeds.class);

        assertThat(readNeeds).isEqualTo(AppNeeds.empty());
        assertThat(readNeeds.agents()).isEmpty();
    }

    @Test
    void testAgentsSurviveStoring() {
        AppNeeds needs = new AppNeeds(
            Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of(
                "helper", new AgentNeed(UUID.randomUUID(), String.valueOf(UUID.randomUUID()), "Order helper"),
                "support", new AgentNeed(UUID.randomUUID(), String.valueOf(UUID.randomUUID()), null)));

        assertThat(JsonUtils.read(JsonUtils.write(needs), AppNeeds.class)).isEqualTo(needs);
    }

    @Test
    void testChoicesWithoutAgents() {
        AppNeedChoices choices = new AppNeedChoices(Map.of(), Map.of(), Map.of("orders", 1L), Map.of());

        assertThat(choices.agentProjectDeploymentIds()).isEmpty();
        assertThat(new AppNeedChoices(null, null, null, null, null)).isEqualTo(AppNeedChoices.empty());
        assertThat(new AppNeedChoices(Map.of(), Map.of(), Map.of("orders", 1L), Map.of(), Map.of("orders", 2L))
            .agentProjectDeploymentIds()).isEqualTo(Map.of("orders", 2L));
    }

    private static TableNeed tableNeed(@Nullable String ownerColumn, Map<String, AppServerSetValue> serverSetValues) {
        return new TableNeed(
            "requests", Map.of("title", ColumnType.STRING), Set.of(AppDataTableOperation.READ), ownerColumn, List.of(),
            serverSetValues);
    }
}

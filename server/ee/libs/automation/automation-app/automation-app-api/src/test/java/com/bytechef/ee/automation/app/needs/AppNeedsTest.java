/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.needs;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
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

    private static TableNeed tableNeed(@Nullable String ownerColumn, Map<String, AppServerSetValue> serverSetValues) {
        return new TableNeed(
            "requests", Map.of("title", ColumnType.STRING), Set.of(AppDataTableOperation.READ), ownerColumn, List.of(),
            serverSetValues);
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppCurrentPlanTest {

    private static final String SHA_256_WITHOUT_LINKS =
        "685de6a3af5a05e39e398d87279425bd726103a19828c1cda90c353c25a947f6";

    @Test
    void testHashOfAPlanWithoutLinksStaysTheSame() {
        assertThat(newCurrentPlan(null).sha256()).isEqualTo(SHA_256_WITHOUT_LINKS);
    }

    @Test
    void testSha256OfAPlanWithoutAgentsIsUnchanged() {
        assertThat(newCurrentPlan(List.of()).sha256()).isEqualTo(SHA_256_WITHOUT_LINKS);
    }

    @Test
    void testEveryFieldOfAnAgentChangesTheHash() {
        List<String> hashes = List.of(
            newCurrentPlan(List.of()).sha256(),
            newCurrentPlan(List.of(new PlannedAgent("helper", "uuid", null))).sha256(),
            newCurrentPlan(List.of(new PlannedAgent("sales", "uuid", null))).sha256(),
            newCurrentPlan(List.of(new PlannedAgent("helper", "other-uuid", null))).sha256(),
            newCurrentPlan(List.of(new PlannedAgent("helper", "uuid", 9L))).sha256());

        assertThat(hashes).doesNotHaveDuplicates();
    }

    private static ByteChefAppCurrentPlan newCurrentPlan(@Nullable List<PlannedAgent> agents) {
        PlannedTable table = new PlannedTable(
            "requests", 5L, null, null, List.of("item", "requester", "status"),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), "requester", List.of("item"),
            Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting")));

        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            "Requests", "Asks for equipment", 7L, List.of("My requests"), List.of(table),
            List.of(new PlannedWorkflow("approve", "Approves a request", "uuid", 9L)), agents);

        return new ByteChefAppCurrentPlan(plan, AppNeeds.empty(), Map.of(), Map.of(), Map.of(), Set.of(), Set.of(),
            Map.of());
    }
}

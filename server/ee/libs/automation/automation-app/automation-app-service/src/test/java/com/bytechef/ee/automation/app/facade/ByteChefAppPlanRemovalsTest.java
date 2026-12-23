/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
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
class ByteChefAppPlanRemovalsTest {

    private static final Set<AppDataTableOperation> CREATE = Set.of(AppDataTableOperation.CREATE);
    private static final Set<AppDataTableOperation> READ = Set.of(AppDataTableOperation.READ);

    @Test
    void testNewPlanTakesNothingAway() {
        ByteChefAppCurrentPlan currentPlan = ByteChefAppCurrentPlan.empty();

        assertThat(getRemovals(currentPlan.plan(), newPlan(newTable("requests", READ, null, List.of(), 1))))
            .isEmpty();
    }

    @Test
    void testSameValuesWrittenInAnotherWayAreNoRemoval() {
        assertThat(
            getRemovals(
                newPlan(newTable("requests", CREATE, "requester", List.of("item"), 1)),
                newPlan(newTable("requests", CREATE, "Requester", List.of("Item"), 1.0)))).isEmpty();
    }

    @Test
    void testAnotherOwnerColumnIsListed() {
        assertThat(
            getRemovals(
                newPlan(newTable("requests", READ, "requester", List.of(), 1)),
                newPlan(newTable("requests", READ, "approver", List.of(), 1)))).containsExactly(
                    "Data table 'requests': the owner of a row is read from 'approver' instead of 'requester'");
    }

    @Test
    void testRenamedKeyStillShowsWhatOpensUp() {
        assertThat(
            getRemovals(
                newPlan(newTable("requests", READ, "requester", List.of(), 1)),
                newPlan(newTable("all-requests", CREATE, null, List.of("item"), 2)))).containsExactly(
                    "The app no longer uses the data table 'name of requests' as 'requests'",
                    "Data table 'all-requests': people are no longer limited to their own rows (owner column "
                        + "'requester')",
                    "Data table 'all-requests': the app can now also add rows",
                    "Data table 'all-requests': the app can now also write 'item'",
                    "Data table 'all-requests': the server sets another value in 'priority'");
    }

    @Test
    void testWorkflowBuiltForAPlannedKeyIsNoRemoval() {
        ByteChefAppPlanDTO currentPlan = newPlan(new PlannedWorkflow("approve", "Approves", null, null));

        assertThat(
            getRemovals(currentPlan, newPlan(new PlannedWorkflow("approve", "Approves", "uuid", null)))).isEmpty();
        assertThat(getRemovals(currentPlan, newPlan(new PlannedWorkflow("reject", "Rejects", null, null))))
            .containsExactly("The planned workflow 'approve' is no longer built");
    }

    private static List<String> getRemovals(ByteChefAppPlanDTO currentPlan, ByteChefAppPlanDTO plan) {
        return ByteChefAppPlanRemovals.getRemovals(
            currentPlan, plan, table -> "name of " + table.key(), workflow -> "name of " + workflow.key());
    }

    private static ByteChefAppPlanDTO newPlan(PlannedTable table) {
        return new ByteChefAppPlanDTO("Requests", null, null, null, List.of(table), null);
    }

    private static ByteChefAppPlanDTO newPlan(PlannedWorkflow workflow) {
        return new ByteChefAppPlanDTO("Requests", null, null, null, null, List.of(workflow));
    }

    private static PlannedTable newTable(
        String key, Set<AppDataTableOperation> operations, @Nullable String ownerColumn, List<String> writableColumns,
        Object priority) {

        return new PlannedTable(
            key, 5L, null, null, List.of("item", "requester", "approver", "priority"), operations, ownerColumn,
            writableColumns,
            Map.of("priority", new AppServerSetValue(AppServerSetValueType.CONSTANT, priority)));
    }
}

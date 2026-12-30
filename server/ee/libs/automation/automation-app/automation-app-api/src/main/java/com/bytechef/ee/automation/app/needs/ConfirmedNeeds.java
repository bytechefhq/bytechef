/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.needs;

import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record ConfirmedNeeds(
    Map<String, List<Confirmed<WorkflowNeed>>> workflows, Map<String, List<Confirmed<TableNeed>>> tables,
    Map<String, List<Confirmed<ConnectionNeed>>> connections,
    Map<String, List<Confirmed<ApiCollectionNeed>>> apiCollections,
    Map<String, List<Confirmed<AgentNeed>>> agents) {

    public ConfirmedNeeds {
        agents = agents == null ? Map.of() : agents;
    }

    public ConfirmedNeeds(
        Map<String, List<Confirmed<WorkflowNeed>>> workflows, Map<String, List<Confirmed<TableNeed>>> tables,
        Map<String, List<Confirmed<ConnectionNeed>>> connections,
        Map<String, List<Confirmed<ApiCollectionNeed>>> apiCollections) {

        this(workflows, tables, connections, apiCollections, Map.of());
    }

    @SuppressFBWarnings("EI")
    public record Confirmed<T>(T need, @Nullable Long fillingId, Map<String, Long> linkedDataTableIds) {

        public Confirmed(T need, @Nullable Long fillingId) {
            this(need, fillingId, Map.of());
        }
    }
}

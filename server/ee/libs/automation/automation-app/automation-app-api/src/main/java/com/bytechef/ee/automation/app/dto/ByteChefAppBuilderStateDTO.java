/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.fasterxml.jackson.annotation.JsonInclude;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record ByteChefAppBuilderStateDTO(
    long appId, long previewInstanceId, long projectId, String name, ByteChefAppPlanDTO plan,
    String planSha256, List<String> pendingWorkflowKeys, List<NeededTable> tables, List<NeededWorkflow> workflows,
    List<String> missingNeeds, boolean draftAccepted, boolean needsAccepted, @Nullable String acceptedSourceSha256,
    boolean sourceUnread, boolean sourceUndoable, @Nullable Boolean workflowsDeployed,
    boolean planPublishOpen, boolean planDeploymentOpen, List<NeededAgent> neededAgents) {

    public record NeededAgent(String key, AppAgentAbilitiesDTO abilities) {
    }

    @SuppressFBWarnings("EI")
    public record NeededTable(
        String key, String tableName, Map<String, ColumnType> columns, Set<AppDataTableOperation> operations,
        @Nullable String ownerColumn, List<String> writableColumns, List<String> serverSetColumns,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, LinkNeed> links) {
    }

    public record NeededWorkflow(
        String key, @Nullable String name, @Nullable String inputSchema, @Nullable String outputSchema) {
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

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
public record ByteChefAppPlanReviewDTO(
    List<String> problems, @Nullable String projectName, Map<String, String> tableNames,
    Map<String, List<String>> fileColumnNames, Map<String, String> workflowNames,
    Map<String, List<String>> triggeredWorkflowNames, List<String> changes, List<String> builtWorkflowKeys,
    boolean planPublishOpen, boolean planDeploymentOpen, List<PlanLink> links, List<PlannedAgentReview> agents) {

    public ByteChefAppPlanReviewDTO withBuiltWorkflowKeys(List<String> builtWorkflowKeys) {
        return new ByteChefAppPlanReviewDTO(
            problems, projectName, tableNames, fileColumnNames, workflowNames, triggeredWorkflowNames, changes,
            builtWorkflowKeys, planPublishOpen, planDeploymentOpen, links, agents);
    }

    public ByteChefAppPlanReviewDTO withOpenPlanSteps(boolean planPublishOpen, boolean planDeploymentOpen) {
        return new ByteChefAppPlanReviewDTO(
            problems, projectName, tableNames, fileColumnNames, workflowNames, triggeredWorkflowNames, changes,
            builtWorkflowKeys, planPublishOpen, planDeploymentOpen, links, agents);
    }

    @SuppressFBWarnings("EI")
    public record PlanLink(
        String key, String column, String tableName, List<String> columns, String labelColumn, boolean writable,
        boolean blocksDeletes) {
    }

    public record PlannedAgentReview(String key, @Nullable String projectName, AppAgentAbilitiesDTO abilities) {
    }
}

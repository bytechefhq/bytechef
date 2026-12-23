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
    Map<String, String> workflowNames, Map<String, List<String>> triggeredWorkflowNames,
    List<String> changes, List<String> builtWorkflowKeys, boolean planDeploymentOpen) {

    public ByteChefAppPlanReviewDTO withBuiltWorkflowKeys(List<String> builtWorkflowKeys) {
        return new ByteChefAppPlanReviewDTO(
            problems, projectName, tableNames, workflowNames, triggeredWorkflowNames, changes, builtWorkflowKeys,
            planDeploymentOpen);
    }

    public ByteChefAppPlanReviewDTO withPlanDeploymentOpen(boolean planDeploymentOpen) {
        return new ByteChefAppPlanReviewDTO(
            problems, projectName, tableNames, workflowNames, triggeredWorkflowNames, changes, builtWorkflowKeys,
            planDeploymentOpen);
    }
}

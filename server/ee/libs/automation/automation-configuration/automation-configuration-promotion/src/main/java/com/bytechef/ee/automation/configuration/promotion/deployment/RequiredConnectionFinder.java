/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RequiredConnectionFinder {

    private final ComponentConnectionFacade componentConnectionFacade;

    @SuppressFBWarnings("EI")
    public RequiredConnectionFinder(ComponentConnectionFacade componentConnectionFacade) {
        this.componentConnectionFacade = componentConnectionFacade;
    }

    public List<ComponentConnection> findMissingConnections(
        Workflow workflow, Set<WorkflowNodeConnection> boundConnections) {

        List<ComponentConnection> componentConnections = new ArrayList<>();

        for (WorkflowTrigger workflowTrigger : WorkflowTrigger.of(workflow)) {
            componentConnections.addAll(componentConnectionFacade.getComponentConnections(workflowTrigger));
        }

        List<String> disabledTaskNames = WorkflowTaskUtils.getDisabledTaskNames(workflow.getTasks());

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            if (!disabledTaskNames.contains(workflowTask.getName())) {
                componentConnections.addAll(componentConnectionFacade.getComponentConnections(workflowTask));
            }
        }

        return componentConnections.stream()
            .filter(ComponentConnection::required)
            .filter(componentConnection -> !boundConnections.contains(
                new WorkflowNodeConnection(componentConnection.workflowNodeName(), componentConnection.key())))
            .toList();
    }

    public static String missingConnectionWarning(
        String workflowLabel, List<ComponentConnection> missingConnections, boolean newToTarget) {

        List<String> componentNames = missingConnections.stream()
            .map(ComponentConnection::componentName)
            .distinct()
            .sorted()
            .toList();

        return "Workflow %s needs a connection for %s in the target and was %s".formatted(
            workflowLabel, String.join(", ", componentNames), newToTarget ? "added disabled" : "disabled");
    }

    public record WorkflowNodeConnection(String workflowNodeName, String key) {
    }
}

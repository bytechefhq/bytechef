/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.platform.variable.facade.WorkspaceVariableFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class WorkspaceVariableGraphQlController {

    private final WorkspaceVariableFacade workspaceVariableFacade;

    @SuppressFBWarnings("EI")
    WorkspaceVariableGraphQlController(WorkspaceVariableFacade workspaceVariableFacade) {
        this.workspaceVariableFacade = workspaceVariableFacade;
    }

    @QueryMapping
    public List<VariableResponse> workspaceVariables(@Argument long workspaceId, @Argument long environmentId) {
        return workspaceVariableFacade.getWorkspaceVariables(workspaceId, environmentId)
            .stream()
            .map(VariableResponse::of)
            .toList();
    }

    @MutationMapping
    public VariableResponse createWorkspaceVariable(
        @Argument long workspaceId, @Argument long environmentId, @Argument VariableInput input) {

        return VariableResponse.of(
            workspaceVariableFacade.createWorkspaceVariable(workspaceId, environmentId, input.name(), input.value()));
    }

    @MutationMapping
    public VariableResponse updateWorkspaceVariable(
        @Argument long workspaceId, @Argument long environmentId, @Argument long id, @Argument VariableInput input) {

        return VariableResponse.of(
            workspaceVariableFacade.updateWorkspaceVariable(
                workspaceId, environmentId, id, input.name(), input.value()));
    }

    @MutationMapping
    public boolean deleteWorkspaceVariable(
        @Argument long workspaceId, @Argument long environmentId, @Argument long id) {

        workspaceVariableFacade.deleteWorkspaceVariable(workspaceId, environmentId, id);

        return true;
    }
}

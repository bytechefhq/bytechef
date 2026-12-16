/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.agent.eval.security;

import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.LongFunction;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentEvalOwnershipResolver implements ResourceOwnershipResolver {

    private static final String WORKFLOW = "Workflow";

    private final ObjectProvider<PermissionService> permissionServiceProvider;
    private final String resourceType;
    private final LongFunction<Optional<String>> workflowIdFunction;

    AiAgentEvalOwnershipResolver(
        String resourceType, LongFunction<Optional<String>> workflowIdFunction,
        ObjectProvider<PermissionService> permissionServiceProvider) {

        this.permissionServiceProvider = permissionServiceProvider;
        this.resourceType = resourceType;
        this.workflowIdFunction = workflowIdFunction;
    }

    @Override
    public String resourceType() {
        return resourceType;
    }

    @Override
    public ResourceOwner resolveOwner(long id) {
        Optional<String> workflowId = workflowIdFunction.apply(id);
        PermissionService permissionService = permissionServiceProvider.getIfAvailable();

        if (workflowId.isEmpty() || permissionService == null) {
            return ResourceOwner.unknown();
        }

        OptionalLong workspaceId = permissionService.fetchResourceWorkspaceId(workflowId.get(), WORKFLOW);

        if (workspaceId.isEmpty()) {
            return ResourceOwner.unknown();
        }

        return ResourceOwner.ofWorkspace(workspaceId.getAsLong());
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.web.graphql;

import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy.OperationType;
import com.bytechef.ee.platform.component.policy.dto.ComponentPolicyDTO;
import com.bytechef.ee.platform.component.policy.facade.ComponentPolicyFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnEEVersion
public class ComponentPolicyGraphQlController {

    private final ComponentPolicyFacade componentPolicyFacade;

    @SuppressFBWarnings("EI2")
    public ComponentPolicyGraphQlController(ComponentPolicyFacade componentPolicyFacade) {
        this.componentPolicyFacade = componentPolicyFacade;
    }

    @QueryMapping
    public List<ComponentOperationPolicy> componentOperationPolicies(@Argument String componentName) {
        return componentPolicyFacade.getComponentOperationPolicies(componentName);
    }

    @QueryMapping
    public Page<ComponentPolicyDTO> componentPolicies(
        @Argument @Nullable String search, @Argument int pageNumber, @Argument int pageSize) {

        return componentPolicyFacade.getComponentPolicies(search, pageNumber, pageSize);
    }

    @MutationMapping
    public boolean updateComponentOperationPolicy(
        @Argument String componentName, @Argument OperationType operationType, @Argument String operationName,
        @Argument boolean enabled) {

        componentPolicyFacade.updateComponentOperationPolicy(componentName, operationType, operationName, enabled);

        return true;
    }

    @MutationMapping
    public ComponentPolicyDTO updateComponentPolicy(@Argument String name, @Argument boolean enabled) {
        return componentPolicyFacade.updateComponentPolicy(name, enabled);
    }
}

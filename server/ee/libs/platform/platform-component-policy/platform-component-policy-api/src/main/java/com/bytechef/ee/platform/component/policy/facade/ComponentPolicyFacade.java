/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.facade;

import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy.OperationType;
import com.bytechef.ee.platform.component.policy.dto.ComponentPolicyDTO;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ComponentPolicyFacade {

    List<ComponentOperationPolicy> getComponentOperationPolicies(String componentName);

    Page<ComponentPolicyDTO> getComponentPolicies(@Nullable String search, int pageNumber, int pageSize);

    void updateComponentOperationPolicy(
        String componentName, OperationType operationType, String operationName, boolean enabled);

    ComponentPolicyDTO updateComponentPolicy(String componentName, boolean enabled);
}

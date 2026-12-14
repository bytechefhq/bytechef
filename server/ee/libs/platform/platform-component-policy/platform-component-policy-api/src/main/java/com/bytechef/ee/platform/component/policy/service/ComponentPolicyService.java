/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.service;

import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy;
import com.bytechef.ee.platform.component.policy.domain.ComponentPolicy;
import java.util.List;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ComponentPolicyService {

    Set<String> getDisabledComponentNames();

    ComponentPolicy updateComponentPolicy(String componentName, boolean enabled);

    Set<String> getDisabledOperationKeys();

    List<ComponentOperationPolicy> getComponentOperationPolicies(String componentName);

    void updateComponentOperationPolicy(
        String componentName, ComponentOperationPolicy.OperationType operationType, String operationName,
        boolean enabled);
}

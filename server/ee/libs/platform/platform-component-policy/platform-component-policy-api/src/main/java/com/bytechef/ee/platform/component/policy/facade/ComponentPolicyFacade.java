/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.facade;

import com.bytechef.ee.platform.component.policy.dto.ComponentPolicyDTO;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ComponentPolicyFacade {

    List<ComponentPolicyDTO> getComponentPolicies();

    ComponentPolicyDTO updateComponentPolicy(String componentName, boolean enabled);
}

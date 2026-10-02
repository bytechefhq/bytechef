/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.service;

import com.bytechef.ee.platform.component.policy.domain.ComponentPolicy;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ComponentPolicyService {

    Set<String> getDisabledComponentNames();

    ComponentPolicy updateComponentPolicy(String componentName, boolean enabled);
}

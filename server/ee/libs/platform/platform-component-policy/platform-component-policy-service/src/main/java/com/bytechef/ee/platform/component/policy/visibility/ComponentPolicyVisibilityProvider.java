/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.visibility;

import com.bytechef.ee.platform.component.policy.service.ComponentPolicyService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.tenant.TenantContext;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ComponentPolicyVisibilityProvider implements ComponentVisibilityProvider {

    private final Cache<String, Set<String>> disabledComponentNamesCache = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofSeconds(10))
        .build();
    private final ComponentPolicyService componentPolicyService;

    public ComponentPolicyVisibilityProvider(ComponentPolicyService componentPolicyService) {
        this.componentPolicyService = componentPolicyService;
    }

    @Override
    public boolean isVisible(String componentName) {
        Set<String> disabledComponentNames = disabledComponentNamesCache.get(
            TenantContext.getCurrentTenantId(), tenantId -> componentPolicyService.getDisabledComponentNames());

        return !disabledComponentNames.contains(componentName);
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.client.service;

import com.bytechef.ee.platform.component.rule.ComponentRule;
import com.bytechef.ee.platform.component.rule.ComponentRuleService;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteComponentRuleServiceClient implements ComponentRuleService {

    private static final String CONFIGURATION_APP = "configuration-app";
    private static final String COMPONENT_RULE_SERVICE = "/remote/component-rule-service";

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteComponentRuleServiceClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public List<ComponentRule> getComponentRules() {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ComponentRule> getComponentRules(String componentName) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ComponentRule getComponentRule(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    @Cacheable(cacheNames = ENABLED_COMPONENT_RULES_CACHE)
    public List<ComponentRule> getEnabledComponentRules(String componentName, @Nullable Long workspaceId) {
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(CONFIGURATION_APP)
                .path(COMPONENT_RULE_SERVICE + "/get-enabled-component-rules/{componentName}")
                .queryParamIfPresent("workspaceId", Optional.ofNullable(workspaceId))
                .build(componentName),
            new ParameterizedTypeReference<>() {});
    }

    @Override
    public ComponentRule saveComponentRule(ComponentRule componentRule) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteComponentRule(long id) {
        throw new UnsupportedOperationException();
    }
}

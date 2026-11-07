/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.client.service;

import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteComponentRuleSettingsServiceClient implements ComponentRuleSettingsService {

    private static final String CONFIGURATION_APP = "configuration-app";
    private static final String COMPONENT_RULE_SETTINGS_SERVICE = "/remote/component-rule-settings-service";

    private static final Logger log = LoggerFactory.getLogger(RemoteComponentRuleSettingsServiceClient.class);

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteComponentRuleSettingsServiceClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public void deleteWorkspaceOverride(long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ComponentRuleSettings getSettings(@Nullable Long workspaceId) {
        try {
            return loadBalancedRestClient.get(
                uriBuilder -> uriBuilder
                    .host(CONFIGURATION_APP)
                    .path(COMPONENT_RULE_SETTINGS_SERVICE + "/get-settings")
                    .queryParamIfPresent("workspaceId", Optional.ofNullable(workspaceId))
                    .build(),
                ComponentRuleSettings.class);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not read component rule settings; falling back to the default (observe mode off)",
                exception);

            return ComponentRuleSettings.DEFAULT;
        }
    }

    @Override
    public Optional<ComponentRuleSettings> fetchWorkspaceOverride(@Nullable Long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ComponentRuleSettings saveSettings(ComponentRuleSettings componentRuleSettings, @Nullable Long workspaceId) {
        throw new UnsupportedOperationException();
    }
}

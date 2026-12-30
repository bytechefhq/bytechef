/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.teardown;

import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceFacade;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.teardown.TenantTeardownContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Disables the tenant's embedded integrations. An integration instance configuration stays enabled while one of its
 * triggers cannot be disabled, which is how the next teardown finds it again.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
@ConditionalOnMultiTenant
public class IntegrationInstanceTenantTeardownContributor implements TenantTeardownContributor {

    private final ConnectedUserService connectedUserService;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationInstanceFacade integrationInstanceFacade;
    private final IntegrationInstanceService integrationInstanceService;

    @SuppressFBWarnings("EI")
    public IntegrationInstanceTenantTeardownContributor(
        ConnectedUserService connectedUserService,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceFacade integrationInstanceFacade, IntegrationInstanceService integrationInstanceService) {

        this.connectedUserService = connectedUserService;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationInstanceFacade = integrationInstanceFacade;
        this.integrationInstanceService = integrationInstanceService;
    }

    @Override
    public List<String> tearDown() {
        List<String> failures = new ArrayList<>();

        for (IntegrationInstanceConfiguration integrationInstanceConfiguration : integrationInstanceConfigurationService
            .getIntegrationInstanceConfigurations()) {

            if (!integrationInstanceConfiguration.isEnabled()) {
                continue;
            }

            long integrationInstanceConfigurationId = Objects.requireNonNull(
                integrationInstanceConfiguration.getId(), "id");

            try {
                List<String> triggerFailures = disableTriggers(integrationInstanceConfigurationId);

                if (triggerFailures.isEmpty()) {
                    integrationInstanceConfigurationService.updateEnabled(integrationInstanceConfigurationId, false);
                }

                failures.addAll(triggerFailures);
            } catch (RuntimeException runtimeException) {
                failures.add(
                    "integration instance configuration " + integrationInstanceConfigurationId + ": " +
                        runtimeException.getMessage());
            }
        }

        return failures;
    }

    private List<String> disableTriggers(long integrationInstanceConfigurationId) {
        List<String> failures = new ArrayList<>();

        for (IntegrationInstance integrationInstance : integrationInstanceService.getIntegrationInstances(
            integrationInstanceConfigurationId)) {

            if (!integrationInstance.isEnabled()) {
                continue;
            }

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                integrationInstance.getConnectedUserId());

            if (!connectedUser.isEnabled()) {
                continue;
            }

            long integrationInstanceId = Objects.requireNonNull(integrationInstance.getId(), "id");

            for (String triggerFailure : integrationInstanceFacade.disableIntegrationInstanceTriggers(
                integrationInstanceId)) {

                failures.add("integration instance " + integrationInstanceId + ", " + triggerFailure);
            }
        }

        return failures;
    }
}

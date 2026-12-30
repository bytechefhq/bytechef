/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.instance.accessor;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.embedded.configuration.util.IntegrationWorkflowInputUtils;
import com.bytechef.ee.embedded.configuration.util.InternalOnlyInputUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalSummary;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class IntegrationJobPrincipalAccessor implements JobPrincipalAccessor {

    private static final Logger log = LoggerFactory.getLogger(IntegrationJobPrincipalAccessor.class);

    private final boolean embeddedEnabled;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;
    private final IntegrationInstanceService integrationInstanceService;
    private final IntegrationInstanceWorkflowService integrationInstanceWorkflowService;
    private final IntegrationService integrationService;
    private final IntegrationWorkflowService integrationWorkflowService;
    private final ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverObjectProvider;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public IntegrationJobPrincipalAccessor(
        ApplicationProperties applicationProperties,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService,
        IntegrationInstanceService integrationInstanceService,
        IntegrationInstanceWorkflowService integrationInstanceWorkflowService, IntegrationService integrationService,
        IntegrationWorkflowService integrationWorkflowService, WorkflowService workflowService,
        ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverObjectProvider) {

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        this.embeddedEnabled = embedded.isEnabled();
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationInstanceConfigurationWorkflowService = integrationInstanceConfigurationWorkflowService;
        this.integrationInstanceService = integrationInstanceService;
        this.integrationInstanceWorkflowService = integrationInstanceWorkflowService;
        this.integrationService = integrationService;
        this.integrationWorkflowService = integrationWorkflowService;
        this.workflowService = workflowService;
        this.workflowVariablesResolverObjectProvider = workflowVariablesResolverObjectProvider;
    }

    @Override
    public boolean isConnectionUsed(long connectionId) {
        return integrationInstanceConfigurationWorkflowService.isConnectionUsed(connectionId) ||
            integrationInstanceService.existsByConnectionId(connectionId);
    }

    @Override
    public boolean isJobPrincipalPresent(long jobPrincipalId) {
        Optional<IntegrationInstance> integrationInstance =
            integrationInstanceService.fetchIntegrationInstance(jobPrincipalId);

        return integrationInstance.isPresent();
    }

    @Override
    public boolean isJobPrincipalWorkflowPresent(long jobPrincipalId, long jobPrincipalWorkflowId) {
        List<IntegrationInstanceWorkflow> integrationInstanceWorkflows =
            integrationInstanceWorkflowService.getIntegrationInstanceWorkflows(jobPrincipalId);

        return integrationInstanceWorkflows.stream()
            .anyMatch(integrationInstanceWorkflow -> Objects.equals(
                integrationInstanceWorkflow.getId(), jobPrincipalWorkflowId));
    }

    @Override
    public boolean isWorkflowEnabled(long jobPrincipalId, String workflowUuid) {
        if (!embeddedEnabled) {
            return false;
        }

        IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(jobPrincipalId);

        long integrationInstanceConfigurationId = integrationInstance.getIntegrationInstanceConfigurationId();

        boolean workflowEnabled = false;

        if (integrationInstanceConfigurationService
            .isIntegrationInstanceConfigurationEnabled(integrationInstanceConfigurationId) &&
            integrationInstanceConfigurationWorkflowService.isIntegrationInstanceWorkflowEnabled(
                integrationInstanceConfigurationId, getWorkflowId(jobPrincipalId, workflowUuid))) {

            workflowEnabled = true;
        }

        return workflowEnabled;
    }

    @Override
    public long getEnvironmentId(long jobPrincipalId) {
        IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(jobPrincipalId);

        IntegrationInstanceConfiguration integrationInstanceConfiguration = integrationInstanceConfigurationService
            .getIntegrationInstanceConfiguration(integrationInstance.getIntegrationInstanceConfigurationId());

        Environment environment = integrationInstanceConfiguration.getEnvironment();

        return environment.ordinal();
    }

    @Override
    public Map<String, ?> getInputMap(long jobPrincipalId, String workflowUuid) {
        IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(jobPrincipalId);

        String workflowId = getWorkflowId(jobPrincipalId, workflowUuid);

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                integrationInstance.getIntegrationInstanceConfigurationId(), workflowId);

        Map<String, ?> connectedUserInputs = integrationInstanceWorkflowService
            .fetchIntegrationInstanceWorkflow(jobPrincipalId, workflowId)
            .<Map<String, ?>>map(IntegrationInstanceWorkflow::getInputs)
            .orElse(Map.of());

        Workflow workflow = workflowService.getWorkflow(workflowId);

        Map<String, ?> configurationInputs = integrationInstanceConfigurationWorkflow.getInputs();

        String missingInputName = InternalOnlyInputUtils.findMissingRequiredInternalOnlyInput(
            workflow, configurationInputs);

        if (missingInputName != null) {
            log.warn(
                "Integration instance configuration {} has no value for the required internal-only input '{}' of " +
                    "workflow {}",
                integrationInstance.getIntegrationInstanceConfigurationId(), missingInputName, workflowId);
        }

        return WorkflowVariablesResolver.withVariables(
            workflowVariablesResolverObjectProvider.getIfAvailable(),
            IntegrationWorkflowInputUtils.mergeInputs(workflow, configurationInputs, connectedUserInputs),
            jobPrincipalId, PlatformType.EMBEDDED);
    }

    @Override
    public Map<String, ?> getMetadataMap(long jobPrincipalId) {
        return Map.of();
    }

    @Override
    public JobPrincipalSummary getJobPrincipalSummary(long jobPrincipalId, String workflowId) {
        IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(jobPrincipalId);

        IntegrationInstanceConfiguration integrationInstanceConfiguration = integrationInstanceConfigurationService
            .getIntegrationInstanceConfiguration(integrationInstance.getIntegrationInstanceConfigurationId());

        Long integrationId = integrationInstanceConfiguration.getIntegrationId();

        String integrationName = null;

        if (integrationId != null) {
            try {
                Integration integration = integrationService.getIntegration(integrationId);

                integrationName = integration.getName();
            } catch (NoSuchElementException noSuchElementException) {
                integrationName = null;
            }
        }

        Integer integrationVersion;

        try {
            IntegrationWorkflow integrationWorkflow = integrationWorkflowService.getWorkflowIntegrationWorkflow(
                workflowId);

            integrationVersion = integrationWorkflow.getIntegrationVersion();
        } catch (IllegalArgumentException illegalArgumentException) {
            integrationVersion = integrationInstanceConfiguration.getIntegrationVersion();
        }

        return new JobPrincipalSummary(
            integrationInstanceConfiguration.getEnvironmentId(), integrationId, integrationName, integrationVersion);
    }

    @Override
    public PlatformType getType() {
        return PlatformType.EMBEDDED;
    }

    @Override
    public String getWorkflowId(long jobPrincipalId, String workflowUuid) {
        return integrationWorkflowService.getWorkflowId(jobPrincipalId, workflowUuid);
    }

    @Override
    public String getLastWorkflowId(String workflowUuid) {
        return integrationWorkflowService.getLastWorkflowId(workflowUuid);
    }

    @Override
    public String getWorkflowUuid(String workflowId) {
        IntegrationWorkflow integrationWorkflow = integrationWorkflowService.getWorkflowIntegrationWorkflow(
            workflowId);

        return integrationWorkflow.getUuidAsString();
    }
}

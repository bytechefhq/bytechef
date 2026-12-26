/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.ee.embedded.configuration.audit.IntegrationWorkflowAuditMapper;
import com.bytechef.ee.embedded.configuration.audit.WorkflowAuditEvents;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationVersion;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.dto.IntegrationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.dto.VersionWorkflowChange;
import com.bytechef.platform.configuration.dto.VersionWorkflowChangeCalculator;
import com.bytechef.platform.configuration.dto.VersionWorkflowChanges;
import com.bytechef.platform.configuration.facade.WorkflowFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowDefinitionDiffService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import com.bytechef.platform.configuration.workflow.WorkflowUpdateGuard;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class IntegrationWorkflowFacadeImpl implements IntegrationWorkflowFacade {

    private static final String DEVELOPMENT = "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT";

    private final EnvironmentService environmentService;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;
    private final IntegrationService integrationService;
    private final IntegrationWorkflowService integrationWorkflowService;
    private final WorkflowCacheManager workflowCacheManager;
    private final WorkflowDefinitionDiffService workflowDefinitionDiffService;
    private final List<WorkflowPreDeleteListener> workflowPreDeleteListeners;
    private final WorkflowService workflowService;
    private final WorkflowFacade workflowFacade;
    private final WorkflowValidatorFacade workflowValidatorFacade;
    private final ObjectProvider<WorkflowNodeTestOutputFacade> workflowNodeTestOutputFacadeProvider;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;
    private final List<WorkflowUpdateGuard> workflowUpdateGuards;

    @SuppressFBWarnings("EI")
    public IntegrationWorkflowFacadeImpl(
        EnvironmentService environmentService,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService,
        IntegrationService integrationService, IntegrationWorkflowService integrationWorkflowService,
        WorkflowCacheManager workflowCacheManager, WorkflowDefinitionDiffService workflowDefinitionDiffService,
        WorkflowService workflowService, WorkflowFacade workflowFacade, WorkflowValidatorFacade workflowValidatorFacade,
        ObjectProvider<WorkflowNodeTestOutputFacade> workflowNodeTestOutputFacadeProvider,
        WorkflowTestConfigurationService workflowTestConfigurationService,
        List<WorkflowPreDeleteListener> workflowPreDeleteListeners, List<WorkflowUpdateGuard> workflowUpdateGuards) {

        this.environmentService = environmentService;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationInstanceConfigurationWorkflowService = integrationInstanceConfigurationWorkflowService;
        this.integrationService = integrationService;
        this.integrationWorkflowService = integrationWorkflowService;
        this.workflowCacheManager = workflowCacheManager;
        this.workflowDefinitionDiffService = workflowDefinitionDiffService;
        this.workflowService = workflowService;
        this.workflowPreDeleteListeners = workflowPreDeleteListeners;
        this.workflowFacade = workflowFacade;
        this.workflowValidatorFacade = workflowValidatorFacade;
        this.workflowNodeTestOutputFacadeProvider = workflowNodeTestOutputFacadeProvider;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
        this.workflowUpdateGuards = workflowUpdateGuards;
    }

    @Override
    @Audited(
        event = WorkflowAuditEvents.INTEGRATION_WORKFLOW_CREATED, mapper = IntegrationWorkflowAuditMapper.class,
        data = {
            @AuditData(key = "integrationId", value = "#integrationId"),
            @AuditData(key = "integrationWorkflowId", value = "#result")
        })
    @PreAuthorize("hasResourceScopeInEnvironment(#integrationId, 'Integration', 'WORKFLOW_CREATE', " + DEVELOPMENT
        + ")")
    public long addWorkflow(long integrationId, String definition) {
        workflowValidatorFacade.validateNoDuplicateNodeNames(definition);
        workflowValidatorFacade.validateHasEnabledTrigger(definition);
        workflowValidatorFacade.validateNoReservedInputNames(definition);
        workflowValidatorFacade.validateNoReservedNodeNames(definition);

        Integration integration = integrationService.getIntegration(integrationId);

        Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        IntegrationWorkflow integrationWorkflow = integrationWorkflowService.addWorkflow(
            integrationId, integration.getLastIntegrationVersion(), workflow.getId());

        return integrationWorkflow.getId();
    }

    @Override
    @Audited(event = WorkflowAuditEvents.INTEGRATION_WORKFLOW_DELETED, data = {
        @AuditData(key = "workflowId", value = "#workflowId")
    })
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_DELETE', " + DEVELOPMENT + ")")
    public void deleteWorkflow(String workflowId) {
        Integration integration = integrationService.getWorkflowIntegration(workflowId);

        List<IntegrationInstanceConfiguration> integrationInstanceConfigurations =
            integrationInstanceConfigurationService.getIntegrationInstanceConfigurations(integration.getId());

        for (IntegrationInstanceConfiguration integrationInstanceConfiguration : integrationInstanceConfigurations) {
            List<IntegrationInstanceConfigurationWorkflow> integrationInstanceConfigurationWorkflows =
                integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflows(
                    Validate.notNull(integrationInstanceConfiguration.getId(), "id"));

            if (CollectionUtils.anyMatch(
                integrationInstanceConfigurationWorkflows,
                integrationInstanceConfigurationWorkflow -> Objects.equals(
                    integrationInstanceConfigurationWorkflow.getWorkflowId(), workflowId))) {

                integrationInstanceConfigurationWorkflows.stream()
                    .filter(
                        integrationInstanceConfigurationWorkflow -> Objects.equals(
                            integrationInstanceConfigurationWorkflow.getWorkflowId(), workflowId))
                    .findFirst()
                    .ifPresent(
                        integrationInstanceConfigurationWorkflow -> integrationInstanceConfigurationWorkflowService
                            .delete(integrationInstanceConfigurationWorkflow.getId()));
            }
        }

        integrationWorkflowService.delete(
            integration.getId(), integration.getLastIntegrationVersion(), workflowId);

        workflowTestConfigurationService.delete(workflowId);

        for (WorkflowPreDeleteListener workflowPreDeleteListener : workflowPreDeleteListeners) {
            workflowPreDeleteListener.onWorkflowPreDelete(workflowId);
        }

        workflowService.delete(workflowId);
    }

    @Override
    @Audited(event = WorkflowAuditEvents.INTEGRATION_WORKFLOW_PERMISSION_EXPRESSION_UPDATED, data = {
        @AuditData(key = "integrationWorkflowId", value = "#integrationWorkflowId"),
        @AuditData(key = "permissionExpression", value = "#permissionExpression")
    })
    @PreAuthorize("hasPermission(#integrationWorkflowId, 'IntegrationWorkflow', 'INTEGRATION_SETTINGS')")
    public void updatePermissionExpression(long integrationWorkflowId, String permissionExpression) {
        integrationWorkflowService.updatePermissionExpression(integrationWorkflowId, permissionExpression);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')")
    public IntegrationWorkflowDTO getIntegrationWorkflow(String workflowId) {
        IntegrationWorkflow integrationWorkflow = integrationWorkflowService.getWorkflowIntegrationWorkflow(workflowId);

        return new IntegrationWorkflowDTO(workflowFacade.getWorkflow(workflowId), integrationWorkflow);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#integrationWorkflowId, 'IntegrationWorkflow', 'WORKFLOW_VIEW')")
    public IntegrationWorkflowDTO getIntegrationWorkflow(long integrationWorkflowId) {
        IntegrationWorkflow integrationWorkflow = integrationWorkflowService.getIntegrationWorkflow(
            integrationWorkflowId);

        return new IntegrationWorkflowDTO(
            workflowFacade.getWorkflow(integrationWorkflow.getWorkflowId()), integrationWorkflow);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasEmbeddedScope('WORKFLOW_VIEW')")
    public List<IntegrationWorkflowDTO> getIntegrationWorkflows() {
        return integrationWorkflowService.getIntegrationWorkflows()
            .stream()
            .map(integrationWorkflows -> workflowFacade.fetchWorkflow(integrationWorkflows.getWorkflowId())
                .map(workflowDTO -> new IntegrationWorkflowDTO(workflowDTO, integrationWorkflows))
                .orElse(null))
            .filter(Objects::nonNull)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#integrationId, 'Integration', 'WORKFLOW_VIEW')")
    public List<IntegrationWorkflowDTO> getIntegrationWorkflows(long integrationId) {
        Integration integration = integrationService.getIntegration(integrationId);

        return integrationWorkflowService
            .getIntegrationWorkflows(integration.getId(), integration.getLastIntegrationVersion())
            .stream()
            .map(integrationWorkflow -> new IntegrationWorkflowDTO(
                workflowFacade.getWorkflow(integrationWorkflow.getWorkflowId()), integrationWorkflow))
            .sorted(
                (integrationWorkflow1, integrationWorkflow2) -> {
                    String label1 = integrationWorkflow1.getLabel();
                    String label2 = integrationWorkflow2.getLabel();

                    return label1.compareToIgnoreCase(label2);
                })
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'Integration', 'WORKFLOW_VIEW')")
    public List<IntegrationWorkflowDTO> getIntegrationVersionWorkflows(
        long id, int integrationVersion, boolean includeAllFields) {

        List<IntegrationWorkflow> integrationWorkflows = integrationWorkflowService.getIntegrationWorkflows(
            id, integrationVersion);

        if (includeAllFields) {
            return CollectionUtils.map(
                integrationWorkflows,
                integrationWorkflow -> new IntegrationWorkflowDTO(
                    workflowFacade.getWorkflow(integrationWorkflow.getWorkflowId()), integrationWorkflow));
        } else {
            return CollectionUtils.map(
                integrationWorkflows,
                integrationWorkflow -> new IntegrationWorkflowDTO(
                    workflowService.getWorkflow(integrationWorkflow.getWorkflowId()), integrationWorkflow));
        }
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#integrationId, 'Integration', 'WORKFLOW_VIEW')")
    public VersionWorkflowChange getIntegrationVersionWorkflowChange(
        long integrationId, int integrationVersion, String workflowUuid) {

        Integer baseVersion = getBaseVersion(integrationId, integrationVersion);

        return VersionWorkflowChangeCalculator.fetchChange(
            baseVersion, integrationVersion, workflowUuid, getWorkflows(integrationId, baseVersion),
            getWorkflows(integrationId, integrationVersion), workflowDefinitionDiffService)
            .orElseThrow(() -> new IllegalArgumentException(
                "Workflow uuid=%s not found in integration version v=%s".formatted(workflowUuid, integrationVersion)));
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#integrationId, 'Integration', 'WORKFLOW_VIEW')")
    public VersionWorkflowChanges getIntegrationVersionWorkflowChanges(long integrationId, int integrationVersion) {
        Integer baseVersion = getBaseVersion(integrationId, integrationVersion);

        return VersionWorkflowChangeCalculator.summarize(
            baseVersion, integrationVersion, getWorkflows(integrationId, baseVersion),
            getWorkflows(integrationId, integrationVersion), workflowDefinitionDiffService);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public SampleOutputSaveResult saveWorkflowNodeSampleOutput(
        String workflowId, String workflowNodeName, Object sampleOutput, long environmentId) {

        integrationWorkflowService.getWorkflowIntegrationWorkflow(workflowId);

        WorkflowNodeTestOutputFacade workflowNodeTestOutputFacade = workflowNodeTestOutputFacadeProvider.getObject();

        return workflowNodeTestOutputFacade.saveWorkflowNodeSampleOutputIfSupported(
            workflowId, workflowNodeName, sampleOutput, environmentId);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public IntegrationWorkflowDTO updateWorkflow(String workflowId, String definition, int version) {
        checkUpdatable(workflowId);

        workflowValidatorFacade.validateNoReservedInputNames(definition);
        workflowValidatorFacade.validateNoReservedNodeNames(definition);

        workflowFacade.update(workflowId, definition, version);

        for (String cacheName : WorkflowNodeOutputFacade.WORKFLOW_CACHE_NAMES) {
            for (Environment environment : environmentService.getEnvironments()) {
                workflowCacheManager.clearCacheForWorkflow(workflowId, cacheName, environment.ordinal());
            }
        }

        return getIntegrationWorkflow(workflowId);
    }

    private void checkUpdatable(String workflowId) {
        for (WorkflowUpdateGuard workflowUpdateGuard : workflowUpdateGuards) {
            workflowUpdateGuard.checkUpdatable(workflowId);
        }
    }

    private @Nullable Integer getBaseVersion(long integrationId, int integrationVersion) {
        Integration integration = integrationService.getIntegration(integrationId);

        List<Integer> versions =
            CollectionUtils.map(integration.getIntegrationVersions(), IntegrationVersion::getVersion);

        if (!versions.contains(integrationVersion)) {
            throw new IllegalArgumentException("Integration version v=%s not found".formatted(integrationVersion));
        }

        return VersionWorkflowChangeCalculator.resolveBaseVersion(versions, integrationVersion);
    }

    private Map<String, Workflow> getWorkflows(long integrationId, @Nullable Integer integrationVersion) {
        Map<String, Workflow> workflows = new LinkedHashMap<>();

        if (integrationVersion == null) {
            return workflows;
        }

        for (IntegrationWorkflow integrationWorkflow : integrationWorkflowService.getIntegrationWorkflows(
            integrationId, integrationVersion)) {

            workflows.put(
                integrationWorkflow.getUuidAsString(),
                workflowService.getWorkflow(integrationWorkflow.getWorkflowId()));
        }

        return workflows;
    }
}

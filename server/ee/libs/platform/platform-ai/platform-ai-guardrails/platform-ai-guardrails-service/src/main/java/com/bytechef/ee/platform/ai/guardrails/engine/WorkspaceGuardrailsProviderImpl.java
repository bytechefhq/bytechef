/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.ee.platform.ai.guardrails.exception.GuardrailsViolationException;
import com.bytechef.ee.platform.ai.guardrails.service.WorkspaceGuardrailsSettingsService;
import com.bytechef.ee.platform.job.workspace.IntegrationWorkflowAccessor;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceAccessor;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.ai.guardrails.GuardrailsTarget;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.sensitivedata.RegexPiiDetector;
import com.bytechef.platform.ai.sensitivedata.RegexSecretDetector;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class WorkspaceGuardrailsProviderImpl implements WorkspaceGuardrailsProvider {

    static final Set<String> DEFINITION_WRITING_TOOL_NAMES = Set.of(
        "addAiAgentElement", "createApiConnector", "createCodeWorkflow", "createCustomComponent",
        "createEmbeddedAutomationCodeWorkflow", "createIntegrationCodeWorkflow", "createIntegrationWorkflow",
        "createProjectWorkflow", "setDataSyncElement", "updateAiAgent", "updateAiAgentElement", "updateApiConnector",
        "updateApiConnectorEndpoints", "updateCodeWorkflowSource", "updateCustomComponentSource",
        "updateDataSyncElement", "updateEmbeddedAutomationCodeWorkflowSource", "updateIntegrationCodeWorkflowSource",
        "updateScriptComponentCode", "updateWorkflow");

    static final Set<String> LABEL_RECEIVING_TOOL_NAMES = Set.of(
        "buildCodeWorkflow", "buildCustomComponent", "buildWorkflow", "importWorkflow");

    private static final Logger log = LoggerFactory.getLogger(WorkspaceGuardrailsProviderImpl.class);

    private final ObjectProvider<IntegrationWorkflowAccessor> integrationWorkflowAccessorProvider;
    private final ApplicationProperties.Ai.Guardrails guardrailsProperties;
    private final GuardrailsMetrics guardrailsMetrics;
    private final JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor;
    private final JobPrincipalWorkspaceResolver jobPrincipalWorkspaceResolver;
    private final ObjectMapper objectMapper;
    private final SensitiveDataRedactor sensitiveDataRedactor;
    private final WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService;

    @SuppressFBWarnings("EI2")
    public WorkspaceGuardrailsProviderImpl(
        ApplicationProperties applicationProperties,
        ObjectProvider<IntegrationWorkflowAccessor> integrationWorkflowAccessorProvider,
        GuardrailsMetrics guardrailsMetrics,
        JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor,
        JobPrincipalWorkspaceResolver jobPrincipalWorkspaceResolver, ObjectMapper objectMapper,
        WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService) {

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        this.integrationWorkflowAccessorProvider = integrationWorkflowAccessorProvider;
        this.guardrailsProperties = ai.getGuardrails();
        this.guardrailsMetrics = guardrailsMetrics;
        this.jobPrincipalWorkspaceAccessor = jobPrincipalWorkspaceAccessor;
        this.jobPrincipalWorkspaceResolver = jobPrincipalWorkspaceResolver;
        this.objectMapper = objectMapper;
        this.sensitiveDataRedactor = SensitiveDataRedactor
            .strict(List.of(new RegexPiiDetector(), new RegexSecretDetector()))
            .withOverlapRemaindersRedacted();
        this.workspaceGuardrailsSettingsService = workspaceGuardrailsSettingsService;
    }

    @Override
    public Optional<WorkspaceGuardrails> getWorkspaceGuardrails(GuardrailsTarget guardrailsTarget) {
        GuardrailsPolicy guardrailsPolicy = createPolicy(guardrailsTarget);

        return guardrailsTarget.isAssistant()
            ? createWorkspaceGuardrails(guardrailsPolicy, DEFINITION_WRITING_TOOL_NAMES, LABEL_RECEIVING_TOOL_NAMES)
            : createWorkspaceGuardrails(guardrailsPolicy, Set.of(), Set.of());
    }

    @Override
    public Optional<WorkspaceGuardrails> getWorkspaceGuardrails(
        @Nullable PlatformType platformType, @Nullable Long jobPrincipalId, @Nullable String workflowId) {

        return createWorkspaceGuardrails(
            createPolicy(fetchSettings(platformType, jobPrincipalId, workflowId).orElse(null)), Set.of(), Set.of());
    }

    private void checkUnresolvedTarget(@Nullable Long jobPrincipalId, @Nullable String workflowId) {
        log.warn("A model call has no workspace (jobPrincipalId={}, workflowId={})", jobPrincipalId, workflowId);

        guardrailsMetrics.record("workspace_unresolved");

        GuardrailsPolicy installationPolicy = createPolicy((WorkspaceGuardrailsSettings) null);
        List<WorkspaceGuardrailsSettings> settings =
            workspaceGuardrailsSettingsService.getWorkspaceGuardrailsSettings();

        boolean policySwitchedOn = !installationPolicy.isEmpty() || settings.stream()
            .map(this::createPolicy)
            .anyMatch(guardrailsPolicy -> !guardrailsPolicy.isEmpty());

        if (policySwitchedOn) {
            throw new GuardrailsViolationException(
                "The workspace guardrails cannot be applied because the model call has no workspace");
        }
    }

    private Optional<WorkspaceGuardrails> createWorkspaceGuardrails(
        GuardrailsPolicy guardrailsPolicy, Set<String> secretRestoringToolNames,
        Set<String> labelReceivingToolNames) {

        if (guardrailsPolicy.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(
            new WorkspaceGuardrailsImpl(
                guardrailsPolicy, sensitiveDataRedactor, guardrailsMetrics, objectMapper, secretRestoringToolNames,
                labelReceivingToolNames));
    }

    private GuardrailsPolicy createPolicy(GuardrailsTarget guardrailsTarget) {
        if (guardrailsTarget.isUnresolved()) {
            checkUnresolvedTarget(null, null);
        }

        GuardrailsPolicy guardrailsPolicy = createPolicy(fetchSettings(guardrailsTarget).orElse(null));
        GuardrailsTarget parentGuardrailsTarget = guardrailsTarget.parent();

        if (parentGuardrailsTarget == null) {
            return guardrailsPolicy;
        }

        GuardrailsPolicy parentGuardrailsPolicy = createPolicy(parentGuardrailsTarget);

        return parentGuardrailsPolicy.union(guardrailsPolicy);
    }

    private GuardrailsPolicy createPolicy(@Nullable WorkspaceGuardrailsSettings settings) {
        Set<String> blockedTerms = new LinkedHashSet<>(guardrailsProperties.getBlockedTerms());
        Set<String> maskedTerms = new LinkedHashSet<>();
        Set<SensitiveKind> redactedKinds = EnumSet.noneOf(SensitiveKind.class);

        if (guardrailsProperties.isRedactPii() || (settings != null && settings.redactPii())) {
            redactedKinds.add(SensitiveKind.PII);
        }

        if (guardrailsProperties.isRedactSecrets() || (settings != null && settings.redactSecrets())) {
            redactedKinds.add(SensitiveKind.SECRET);
        }

        if (settings != null) {
            Set<String> workspaceTerms = settings.blockingMode() == BlockingMode.BLOCK ? blockedTerms : maskedTerms;

            workspaceTerms.addAll(settings.blockedTerms());
        }

        blockedTerms.removeIf(String::isBlank);
        maskedTerms.removeIf(String::isBlank);

        return new GuardrailsPolicy(
            redactedKinds, guardrailsProperties.isScanResponses() || (settings != null && settings.scanResponses()),
            List.copyOf(blockedTerms), List.copyOf(maskedTerms));
    }

    private Optional<WorkspaceGuardrailsSettings> fetchSettings(GuardrailsTarget guardrailsTarget) {
        if (guardrailsTarget.isUnresolved() || guardrailsTarget.installationScoped() ||
            guardrailsTarget.connectedUserId() != null || guardrailsTarget.platformType() == PlatformType.EMBEDDED) {

            return Optional.empty();
        }

        Long workspaceId = guardrailsTarget.workspaceId();

        if (guardrailsTarget.jobPrincipalId() == null && workspaceId != null &&
            !isWorkflowOfAnotherWorkspace(guardrailsTarget, workspaceId)) {

            return workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(workspaceId);
        }

        return fetchSettings(
            guardrailsTarget.platformType(), guardrailsTarget.jobPrincipalId(), guardrailsTarget.workflowId());
    }

    private boolean isWorkflowOfAnotherWorkspace(GuardrailsTarget guardrailsTarget, Long workspaceId) {
        String workflowId = guardrailsTarget.workflowId();

        if (workflowId == null) {
            return false;
        }

        Long workflowWorkspaceId = jobPrincipalWorkspaceResolver.resolveByWorkflowId(
            guardrailsTarget.platformType(), workflowId);

        return workflowWorkspaceId != null && !workflowWorkspaceId.equals(workspaceId);
    }

    private Optional<WorkspaceGuardrailsSettings> fetchSettings(
        @Nullable PlatformType platformType, @Nullable Long jobPrincipalId, @Nullable String workflowId) {

        Long workspaceId = jobPrincipalWorkspaceResolver.resolve(platformType, jobPrincipalId);

        if (workspaceId != null && jobPrincipalId != null) {
            return jobPrincipalWorkspaceAccessor.isEmbeddedJobPrincipal(jobPrincipalId)
                ? Optional.empty() : workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(workspaceId);
        }

        workspaceId = jobPrincipalWorkspaceResolver.resolveByWorkflowId(platformType, workflowId);

        if (workspaceId != null && workflowId != null) {
            return jobPrincipalWorkspaceAccessor.isEmbeddedWorkflow(workflowId)
                ? Optional.empty() : workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(workspaceId);
        }

        if (platformType != PlatformType.EMBEDDED && !isIntegrationWorkflow(workflowId)) {
            checkUnresolvedTarget(jobPrincipalId, workflowId);
        }

        return Optional.empty();
    }

    private boolean isIntegrationWorkflow(@Nullable String workflowId) {
        return workflowId != null && integrationWorkflowAccessorProvider.orderedStream()
            .anyMatch(integrationWorkflowAccessor -> integrationWorkflowAccessor.isIntegrationWorkflow(workflowId));
    }
}

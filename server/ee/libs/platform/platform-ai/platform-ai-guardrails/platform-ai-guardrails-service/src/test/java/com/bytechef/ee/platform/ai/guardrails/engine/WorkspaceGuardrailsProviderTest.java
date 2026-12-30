/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import com.bytechef.platform.constant.PlatformType;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkspaceGuardrailsProviderTest {

    private static final long JOB_PRINCIPAL_ID = 5L;
    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final long UNKNOWN_JOB_PRINCIPAL_ID = 99L;
    private static final String WORKFLOW_ID = "workflow1";
    private static final long WORKSPACE_ID = 7L;

    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final ChatModel chatModel = mock(ChatModel.class);
    private final IntegrationWorkflowAccessor integrationWorkflowAccessor = mock(IntegrationWorkflowAccessor.class);
    private final ObjectProvider<IntegrationWorkflowAccessor> integrationWorkflowAccessorProvider = mock(
        ObjectProvider.class);
    private final JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor = mock(
        JobPrincipalWorkspaceAccessor.class);
    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final ObjectProvider<MeterRegistry> meterRegistryProvider = mock(ObjectProvider.class);
    private final WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService = mock(
        WorkspaceGuardrailsSettingsService.class);

    private WorkspaceGuardrailsProviderImpl workspaceGuardrailsProvider;

    @BeforeEach
    void beforeEach() {
        when(meterRegistryProvider.getIfAvailable()).thenReturn(meterRegistry);
        when(integrationWorkflowAccessorProvider.orderedStream())
            .thenAnswer(_ -> Stream.of(integrationWorkflowAccessor));

        workspaceGuardrailsProvider = new WorkspaceGuardrailsProviderImpl(
            applicationProperties, integrationWorkflowAccessorProvider, new GuardrailsMetrics(meterRegistryProvider),
            jobPrincipalWorkspaceAccessor,
            new JobPrincipalWorkspaceResolver(jobPrincipalWorkspaceAccessor), JsonMapper.builder()
                .build(),
            workspaceGuardrailsSettingsService);

        when(jobPrincipalWorkspaceAccessor.fetchJobPrincipalWorkspaceId(JOB_PRINCIPAL_ID)).thenReturn(WORKSPACE_ID);
        when(jobPrincipalWorkspaceAccessor.fetchJobPrincipalWorkspaceId(UNKNOWN_JOB_PRINCIPAL_ID)).thenReturn(null);
        when(jobPrincipalWorkspaceAccessor.fetchWorkflowWorkspaceId(WORKFLOW_ID)).thenReturn(WORKSPACE_ID);
        when(jobPrincipalWorkspaceAccessor.fetchWorkflowWorkspaceId("integration-workflow")).thenReturn(null);
        when(jobPrincipalWorkspaceAccessor.fetchWorkflowWorkspaceId("unknown")).thenReturn(null);

        saveSettings(new WorkspaceGuardrailsSettings(true, false, false, List.of(), BlockingMode.BLOCK));
    }

    @Test
    void testDeployedRunIsGuarded() {
        assertThat(isModelGuarded(PlatformType.AUTOMATION, JOB_PRINCIPAL_ID, WORKFLOW_ID)).isTrue();
    }

    @Test
    void testEditorTestRunIsGuardedThroughItsWorkflow() {
        assertThat(isModelGuarded(null, null, WORKFLOW_ID)).isTrue();
    }

    @Test
    void testRunOfConnectedUserIsNotGuardedByTheWorkspace() {
        when(jobPrincipalWorkspaceAccessor.isEmbeddedJobPrincipal(JOB_PRINCIPAL_ID)).thenReturn(true);
        when(jobPrincipalWorkspaceAccessor.isEmbeddedWorkflow(WORKFLOW_ID)).thenReturn(true);

        assertThat(isModelGuarded(PlatformType.AUTOMATION, JOB_PRINCIPAL_ID, WORKFLOW_ID)).isFalse();
        assertThat(isModelGuarded(null, null, WORKFLOW_ID)).isFalse();

        verify(workspaceGuardrailsSettingsService, never()).fetchWorkspaceGuardrailsSettings(anyLong());
    }

    @Test
    void testInstallationPolicyAppliesToEveryRun() {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ai.getGuardrails()
            .setRedactSecrets(true);

        when(jobPrincipalWorkspaceAccessor.isEmbeddedJobPrincipal(JOB_PRINCIPAL_ID)).thenReturn(true);

        assertThat(isModelGuarded(PlatformType.AUTOMATION, JOB_PRINCIPAL_ID, WORKFLOW_ID)).isTrue();
        assertThat(isModelGuarded(PlatformType.EMBEDDED, JOB_PRINCIPAL_ID, WORKFLOW_ID)).isTrue();
    }

    @Test
    void testNoComponentToolCanCarryTheNameOfAToolThatGetsSecrets() {
        assertThat(WorkspaceGuardrailsProviderImpl.DEFINITION_WRITING_TOOL_NAMES).noneMatch(
            toolName -> toolName.contains("_"));
    }

    @Test
    void testEachSwitchHidesItsOwnKind() {
        String text = "jane.doe@example.com AKIAIOSFODNN7EXAMPLE";

        assertThat(redactForMemory(text)).isEqualTo("[REDACTED_EMAIL_ADDRESS] AKIAIOSFODNN7EXAMPLE");

        saveSettings(new WorkspaceGuardrailsSettings(false, true, false, List.of(), BlockingMode.BLOCK));

        assertThat(redactForMemory(text)).isEqualTo("jane.doe@example.com [REDACTED_SECRET]");
    }

    @Test
    void testWorkspaceCannotSwitchOffTheInstallationPolicy() {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Guardrails guardrails = ai.getGuardrails();

        guardrails.setBlockedTerms(List.of("falcon"));
        guardrails.setRedactSecrets(true);

        saveSettings(new WorkspaceGuardrailsSettings(false, false, false, List.of(), BlockingMode.BLOCK));

        assertThat(redactForMemory("AKIAIOSFODNN7EXAMPLE")).isEqualTo("[REDACTED_SECRET]");

        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails().orElseThrow();

        assertThatThrownBy(() -> workspaceGuardrails.checkUserMessages(List.of(new UserMessage("falcon"))))
            .isInstanceOf(GuardrailsViolationException.class);
    }

    @Test
    void testTermsOfTheInstallationAlwaysStopTheRun() {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ai.getGuardrails()
            .setBlockedTerms(List.of("falcon"));

        saveSettings(
            new WorkspaceGuardrailsSettings(
                false, false, false, List.of("cat", "category"), BlockingMode.REDACT_AND_CONTINUE));

        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails().orElseThrow();

        assertThatThrownBy(() -> workspaceGuardrails.checkUserMessages(List.of(new UserMessage("falcon"))))
            .isInstanceOf(GuardrailsViolationException.class);
        assertThat(workspaceGuardrails.checkUserMessages(List.of(new UserMessage("a category"))))
            .extracting(Message::getText)
            .containsExactly("a [BLOCKED]");
    }

    @Test
    void testNothingSwitchedOnGivesNoGuardrails() {
        saveSettings(new WorkspaceGuardrailsSettings(false, false, false, List.of(), BlockingMode.BLOCK));

        assertThat(getWorkspaceGuardrails()).isEmpty();

        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .thenReturn(Optional.empty());

        assertThat(getWorkspaceGuardrails()).isEmpty();
    }

    @Test
    void testUnreadableSettingsAndFailedLookupFailTheRun() {
        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .thenThrow(new IllegalStateException("settings"));

        assertThatThrownBy(this::getWorkspaceGuardrails).hasMessage("settings");

        when(jobPrincipalWorkspaceAccessor.fetchJobPrincipalWorkspaceId(JOB_PRINCIPAL_ID))
            .thenThrow(new IllegalStateException("lookup"));

        assertThatThrownBy(this::getWorkspaceGuardrails).hasMessage("lookup");
    }

    @Test
    void testBlockedTermStopsTheRunWithoutNamingTheTerm() {
        saveSettings(
            new WorkspaceGuardrailsSettings(false, false, false, List.of("Project Falcon"), BlockingMode.BLOCK));

        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails().orElseThrow();

        assertThatThrownBy(
            () -> workspaceGuardrails.checkUserMessages(List.of(new UserMessage("What is PROJECT falcon?"))))
                .isInstanceOf(GuardrailsViolationException.class)
                .hasMessageContaining("blocked term")
                .hasMessageNotContaining("alcon");
        assertThat(workspaceGuardrails.guard(chatModel, false)).isSameAs(chatModel);
    }

    @Test
    void testBlockedTermIsMaskedInUserMessagesOnly() {
        saveSettings(
            new WorkspaceGuardrailsSettings(
                false, false, false, List.of("falcon", "a+b"), BlockingMode.REDACT_AND_CONTINUE));

        List<Message> messages = getWorkspaceGuardrails().orElseThrow()
            .checkUserMessages(List.of(new SystemMessage("About falcon"), new UserMessage("Falcon and a+b and aab")));

        assertThat(messages.stream()
            .map(Message::getText)).containsExactly("About falcon", "[BLOCKED] and [BLOCKED] and aab");
    }

    @Test
    void testTargetOfAWorkspaceUsesItsSettings() {
        assertThat(isModelGuarded(builder().workspaceId(WORKSPACE_ID))).isTrue();
        assertThat(isModelGuarded(builder().workspaceId(OTHER_WORKSPACE_ID))).isFalse();
    }

    @Test
    void testTargetOfAWorkflowUsesTheSettingsOfItsWorkspace() {
        assertThat(isModelGuarded(builder().workflowId(WORKFLOW_ID))).isTrue();
    }

    @Test
    void testWorkflowWithoutAWorkspacePassesAndIsCountedWhenNoPolicyIsSwitchedOn() {
        assertThat(isModelGuarded(builder().workflowId("unknown"))).isFalse();
        assertThat(isModelGuarded(PlatformType.AUTOMATION, UNKNOWN_JOB_PRINCIPAL_ID, "unknown")).isFalse();

        assertThat(getMetric("workspace_unresolved")).isEqualTo(2);
    }

    @Test
    void testWorkflowWithoutAWorkspaceIsRefusedWhenAnyWorkspaceHasAPolicy() {
        when(workspaceGuardrailsSettingsService.getWorkspaceGuardrailsSettings()).thenReturn(
            List.of(new WorkspaceGuardrailsSettings(true, false, false, List.of(), BlockingMode.BLOCK)));

        assertThatThrownBy(() -> isModelGuarded(builder().workflowId("unknown")))
            .isInstanceOf(GuardrailsException.class);
        assertThatThrownBy(() -> isModelGuarded(PlatformType.AUTOMATION, UNKNOWN_JOB_PRINCIPAL_ID, "unknown"))
            .isInstanceOf(GuardrailsException.class);
        assertThatThrownBy(() -> isModelGuarded(null, null, null)).isInstanceOf(GuardrailsException.class);
    }

    @Test
    void testWorkflowOfAnIntegrationUsesTheInstallationPolicyOnly() {
        when(workspaceGuardrailsSettingsService.getWorkspaceGuardrailsSettings()).thenReturn(
            List.of(new WorkspaceGuardrailsSettings(true, false, false, List.of(), BlockingMode.BLOCK)));
        when(integrationWorkflowAccessor.isIntegrationWorkflow("integration-workflow")).thenReturn(true);

        assertThat(isModelGuarded(builder().workflowId("integration-workflow"))).isFalse();
        assertThat(isModelGuarded(null, null, "integration-workflow")).isFalse();
        assertThat(isModelGuarded(PlatformType.EMBEDDED, UNKNOWN_JOB_PRINCIPAL_ID, "unknown")).isFalse();
        assertThat(meterRegistry.find("bytechef_ai_guardrails")
            .counter()).isNull();
    }

    @Test
    void testWorkflowOfAnotherWorkspaceUsesTheSettingsOfItsOwnWorkspace() {
        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(OTHER_WORKSPACE_ID))
            .thenReturn(Optional.empty());

        assertThat(isModelGuarded(builder().workspaceId(OTHER_WORKSPACE_ID))).isFalse();
        assertThat(isModelGuarded(builder().workspaceId(OTHER_WORKSPACE_ID)
            .workflowId(WORKFLOW_ID))).isTrue();
    }

    @Test
    void testTargetOfAConnectedUserOrAnEmbeddedRunUsesTheInstallationPolicyOnly() {
        assertThat(isModelGuarded(builder().workspaceId(WORKSPACE_ID)
            .connectedUserId(5L))).isFalse();
        assertThat(isModelGuarded(builder().workspaceId(WORKSPACE_ID)
            .platformType(PlatformType.EMBEDDED))).isFalse();
        assertThat(isModelGuarded(builder().workspaceId(WORKSPACE_ID)
            .guardrailsRun(GuardrailsRun.ofInstallation()))).isFalse();

        when(jobPrincipalWorkspaceAccessor.isEmbeddedWorkflow(WORKFLOW_ID)).thenReturn(true);

        assertThat(isModelGuarded(builder().workflowId(WORKFLOW_ID))).isFalse();

        verify(workspaceGuardrailsSettingsService, never()).fetchWorkspaceGuardrailsSettings(anyLong());

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ai.getGuardrails()
            .setRedactPii(true);

        assertThat(isModelGuarded(builder().connectedUserId(5L))).isTrue();
        assertThat(isModelGuarded(builder().guardrailsRun(GuardrailsRun.ofInstallation()))).isTrue();
    }

    @Test
    void testUnresolvedTargetPassesAndIsCountedWhenNoPolicyIsSwitchedOn() {
        when(workspaceGuardrailsSettingsService.getWorkspaceGuardrailsSettings()).thenReturn(
            List.of(new WorkspaceGuardrailsSettings(false, false, false, List.of(), BlockingMode.BLOCK)));

        assertThat(workspaceGuardrailsProvider.getWorkspaceGuardrails(GuardrailsTarget.of(null))).isEmpty();
        assertThat(getMetric("workspace_unresolved")).isEqualTo(1);
    }

    @Test
    void testUnresolvedTargetFailsWhenAnyWorkspaceHasAPolicy() {
        when(workspaceGuardrailsSettingsService.getWorkspaceGuardrailsSettings()).thenReturn(
            List.of(new WorkspaceGuardrailsSettings(false, true, false, List.of(), BlockingMode.BLOCK)));

        assertThatThrownBy(() -> workspaceGuardrailsProvider.getWorkspaceGuardrails(GuardrailsTarget.of(null)))
            .isInstanceOf(GuardrailsViolationException.class)
            .hasMessageContaining("no workspace");
    }

    @Test
    void testUnresolvedTargetFailsWhenTheInstallationHasAPolicy() {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ai.getGuardrails()
            .setScanResponses(true);

        assertThatThrownBy(() -> workspaceGuardrailsProvider.getWorkspaceGuardrails(GuardrailsTarget.of(null)))
            .isInstanceOf(GuardrailsViolationException.class);
    }

    @Test
    void testHelperForAnotherWorkspaceGetsThePolicyOfBothWorkspaces() {
        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(OTHER_WORKSPACE_ID)).thenReturn(
            Optional.of(new WorkspaceGuardrailsSettings(false, true, false, List.of("falcon"), BlockingMode.BLOCK)));

        AiUsageContext aiUsageContext = builder().workspaceId(WORKSPACE_ID)
            .build();

        WorkspaceGuardrails workspaceGuardrails = workspaceGuardrailsProvider
            .getWorkspaceGuardrails(GuardrailsTarget.of(aiUsageContext.inWorkspace(OTHER_WORKSPACE_ID)))
            .orElseThrow();

        List<Message> messages = workspaceGuardrails.redactForMemory(
            List.of(new UserMessage("jane.doe@example.com AKIAIOSFODNN7EXAMPLE")));

        assertThat(messages).extracting(Message::getText)
            .containsExactly("[REDACTED_EMAIL_ADDRESS] [REDACTED_SECRET]");
        assertThatThrownBy(() -> workspaceGuardrails.checkUserMessages(List.of(new UserMessage("falcon"))))
            .isInstanceOf(GuardrailsViolationException.class);
    }

    @Test
    void testUnreadableSettingsOfATargetFail() {
        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .thenThrow(new IllegalStateException("settings"));

        assertThatThrownBy(() -> isModelGuarded(builder().workspaceId(WORKSPACE_ID))).hasMessage("settings");
    }

    private static AiUsageContext.Builder builder() {
        return AiUsageContext.builder(AiUsageSource.AI_HUB);
    }

    private double getMetric(String event) {
        return meterRegistry.get("bytechef_ai_guardrails")
            .tag("event", event)
            .counter()
            .count();
    }

    private boolean isModelGuarded(AiUsageContext.Builder builder) {
        return workspaceGuardrailsProvider.getWorkspaceGuardrails(GuardrailsTarget.of(builder.build()))
            .map(workspaceGuardrails -> workspaceGuardrails.guard(chatModel, false) != chatModel)
            .orElse(false);
    }

    private Optional<WorkspaceGuardrails> getWorkspaceGuardrails() {
        return workspaceGuardrailsProvider.getWorkspaceGuardrails(
            PlatformType.AUTOMATION, JOB_PRINCIPAL_ID, WORKFLOW_ID);
    }

    private boolean isModelGuarded(PlatformType platformType, Long jobPrincipalId, String workflowId) {
        return workspaceGuardrailsProvider.getWorkspaceGuardrails(platformType, jobPrincipalId, workflowId)
            .map(workspaceGuardrails -> workspaceGuardrails.guard(chatModel, false) != chatModel)
            .orElse(false);
    }

    private String redactForMemory(String text) {
        List<Message> messages = getWorkspaceGuardrails().orElseThrow()
            .redactForMemory(List.of(new UserMessage(text)));

        return messages.getFirst()
            .getText();
    }

    private void saveSettings(WorkspaceGuardrailsSettings settings) {
        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .thenReturn(Optional.of(settings));
    }
}

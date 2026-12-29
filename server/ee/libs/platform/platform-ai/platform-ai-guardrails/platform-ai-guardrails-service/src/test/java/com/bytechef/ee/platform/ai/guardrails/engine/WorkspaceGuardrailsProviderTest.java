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
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceAccessor;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.constant.PlatformType;
import java.util.List;
import java.util.Optional;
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
    private static final String WORKFLOW_ID = "workflow1";
    private static final long WORKSPACE_ID = 7L;

    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final ChatModel chatModel = mock(ChatModel.class);
    private final JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor = mock(
        JobPrincipalWorkspaceAccessor.class);
    private final WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService = mock(
        WorkspaceGuardrailsSettingsService.class);

    private final WorkspaceGuardrailsProviderImpl workspaceGuardrailsProvider = new WorkspaceGuardrailsProviderImpl(
        applicationProperties, new GuardrailsMetrics(mock(ObjectProvider.class)), jobPrincipalWorkspaceAccessor,
        new JobPrincipalWorkspaceResolver(jobPrincipalWorkspaceAccessor), JsonMapper.builder()
            .build(),
        workspaceGuardrailsSettingsService);

    @BeforeEach
    void beforeEach() {
        when(jobPrincipalWorkspaceAccessor.fetchJobPrincipalWorkspaceId(JOB_PRINCIPAL_ID)).thenReturn(WORKSPACE_ID);
        when(jobPrincipalWorkspaceAccessor.fetchWorkflowWorkspaceId(WORKFLOW_ID)).thenReturn(WORKSPACE_ID);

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
        assertThat(isModelGuarded(null, null, null)).isTrue();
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

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.tool.exception.EmbeddedAutomationToolErrorType;
import com.bytechef.ee.embedded.configuration.tool.model.EmbeddedAutomationInfo;
import com.bytechef.exception.ExecutionException;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedAutomationToolsTest {

    private AutomationProjectFacade automationProjectFacade;
    private EmbeddedAutomationTools embeddedAutomationTools;

    @BeforeEach
    void beforeEach() {
        automationProjectFacade = mock(AutomationProjectFacade.class);
        embeddedAutomationTools = new EmbeddedAutomationTools(automationProjectFacade);
    }

    @Test
    void testListEmbeddedAutomationsMapsThePublicationState() {
        when(automationProjectFacade.getProjects()).thenReturn(
            List.of(automationProjectDTO(5L, true, 2, Instant.EPOCH, false, 1)));

        assertThat(embeddedAutomationTools.listEmbeddedAutomations())
            .containsExactly(new EmbeddedAutomationInfo(5L, "Sync", "Syncs", true, 2, Instant.EPOCH, false, 1));
    }

    @Test
    void testCreateEmbeddedAutomationAnswersWithoutReadingTheProjectBack() {
        when(automationProjectFacade.createProject("Sync", "", null, List.of(), null)).thenReturn(9L);

        EmbeddedAutomationInfo embeddedAutomationInfo = embeddedAutomationTools.createEmbeddedAutomation("Sync", null);

        assertThat(embeddedAutomationInfo)
            .isEqualTo(new EmbeddedAutomationInfo(9L, "Sync", null, false, null, null, true, 0));
        verify(automationProjectFacade, never()).getProject(anyLong());
    }

    @Test
    void testPublishEmbeddedAutomationPassesABlankDescriptionAsNone() {
        when(automationProjectFacade.publishProject(5L, null)).thenReturn(3);

        assertThat(embeddedAutomationTools.publishEmbeddedAutomation(5L, "  "))
            .contains("published as version 3");
    }

    @Test
    void testAnUnknownEmbeddedAutomationIsReportedByItsMessage() {
        when(automationProjectFacade.getProject(7L)).thenThrow(new NoSuchElementException("Project 7 not found"));

        assertThatThrownBy(() -> embeddedAutomationTools.getEmbeddedAutomation(7L))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Project 7 not found")
            .extracting(throwable -> ((ExecutionException) throwable).getErrorKey())
            .isEqualTo(EmbeddedAutomationToolErrorType.GET.getErrorKey());
    }

    @Test
    void testAWorkspaceProjectCannotBePublishedAsAnEmbeddedAutomation() {
        when(automationProjectFacade.publishProject(8L, null))
            .thenThrow(new IllegalArgumentException("Project with id 8 is not an automation project"));

        assertThatThrownBy(() -> embeddedAutomationTools.publishEmbeddedAutomation(8L, null))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("is not an automation project");
    }

    private static AutomationProjectDTO automationProjectDTO(
        long id, boolean published, Integer lastPublishedVersion, Instant lastPublishedDate, boolean unpublishedChanges,
        int configurationCount) {

        return new AutomationProjectDTO(
            id, "Sync", "Syncs", null, List.of(), published, 3, lastPublishedVersion, List.of(), null, false, false,
            configurationCount, lastPublishedDate, unpublishedChanges);
    }
}

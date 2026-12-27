/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.ai.workspaceprompt.audit.WorkspaceSystemPromptAuditEvents;
import com.bytechef.ee.platform.ai.workspaceprompt.config.WorkspaceSystemPromptIntTestConfiguration;
import com.bytechef.ee.platform.ai.workspaceprompt.domain.WorkspaceSystemPrompt;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = WorkspaceSystemPromptIntTestConfiguration.class,
    properties = {
        "bytechef.audit.enabled=true", "bytechef.edition=ee"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class WorkspaceSystemPromptFacadeIntTest {

    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private WorkspaceSystemPromptFacade workspaceSystemPromptFacade;

    @BeforeEach
    public void beforeEach() {
        persistenceAuditEventRepository.deleteAll();
        propertyRepository.deleteAll();

        authenticate(AuthorityConstants.ADMIN);
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        persistenceAuditEventRepository.deleteAll();
        propertyRepository.deleteAll();
    }

    @Test
    public void testSavedPromptBelongsToItsWorkspaceOnly() {
        workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(WORKSPACE_ID, "  Always answer in German.  ");

        assertThat(workspaceSystemPromptFacade.fetchWorkspaceSystemPrompt(WORKSPACE_ID))
            .contains(new WorkspaceSystemPrompt(WORKSPACE_ID, "Always answer in German."));
        assertThat(workspaceSystemPromptFacade.fetchWorkspaceSystemPrompt(OTHER_WORKSPACE_ID)).isEmpty();
    }

    @Test
    public void testBlankPromptClearsTheSavedOne() {
        workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(WORKSPACE_ID, "Always answer in German.");

        assertThat(workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(WORKSPACE_ID, "  ")).isEmpty();
        assertThat(workspaceSystemPromptFacade.fetchWorkspaceSystemPrompt(WORKSPACE_ID)).isEmpty();
        assertThat(propertyRepository.count()).isZero();
    }

    @Test
    public void testPromptOverTheLimitIsRejectedAndKeepsTheSavedOne() {
        String longestPrompt = "a".repeat(WorkspaceSystemPrompt.MAX_LENGTH);

        workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(WORKSPACE_ID, longestPrompt);

        assertThatThrownBy(
            () -> workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(WORKSPACE_ID, longestPrompt + "a"))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("4000");

        assertThat(workspaceSystemPromptFacade.fetchWorkspaceSystemPrompt(WORKSPACE_ID))
            .contains(new WorkspaceSystemPrompt(WORKSPACE_ID, longestPrompt));
    }

    @Test
    public void testOnlyAdminsReadAndSave() {
        authenticate(AuthorityConstants.USER);

        assertThatThrownBy(() -> workspaceSystemPromptFacade.fetchWorkspaceSystemPrompt(WORKSPACE_ID))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(WORKSPACE_ID, "Be brief."))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(propertyRepository.count()).isZero();
    }

    @Test
    public void testSavingIsAuditedWithoutTheText() {
        workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(WORKSPACE_ID, "Always answer in German.");

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType())
            .isEqualTo(WorkspaceSystemPromptAuditEvents.WORKSPACE_SYSTEM_PROMPT_UPDATED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("alice");

        Map<String, String> data = persistentAuditEvent.getData();

        assertThat(data)
            .containsEntry("action", "updated")
            .containsEntry("workspaceId", String.valueOf(WORKSPACE_ID))
            .doesNotContainKeys("captureError", "dataError", "mapperError", "prompt");
        assertThat(data.values()).noneMatch(value -> value.contains("German"));
    }

    @Test
    public void testClearingIsAudited() {
        workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(WORKSPACE_ID, null);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getData()).containsEntry("action", "cleared");
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken("alice", "n/a", List.of(new SimpleGrantedAuthority(authority))));

        SecurityContextHolder.setContext(securityContext);
    }

    private PersistentAuditEvent findSingleEvent() {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }
}

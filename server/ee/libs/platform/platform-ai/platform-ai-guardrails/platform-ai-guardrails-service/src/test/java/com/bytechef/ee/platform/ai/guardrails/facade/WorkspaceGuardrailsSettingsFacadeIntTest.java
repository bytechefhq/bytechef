/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.ai.guardrails.audit.WorkspaceGuardrailsAuditEvents;
import com.bytechef.ee.platform.ai.guardrails.config.WorkspaceGuardrailsIntTestConfiguration;
import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.ee.platform.ai.guardrails.service.WorkspaceGuardrailsSettingsService;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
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
    classes = WorkspaceGuardrailsIntTestConfiguration.class,
    properties = {
        "bytechef.audit.enabled=true", "bytechef.edition=ee"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class WorkspaceGuardrailsSettingsFacadeIntTest {

    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private PropertyService propertyService;

    @Autowired
    private WorkspaceGuardrailsSettingsFacade workspaceGuardrailsSettingsFacade;

    @Autowired
    private WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService;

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
    public void testSavedSettingsBelongToTheirWorkspaceOnly() {
        WorkspaceGuardrailsSettings settings = new WorkspaceGuardrailsSettings(
            true, false, true, List.of("Project Falcon"), BlockingMode.REDACT_AND_CONTINUE);

        workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(WORKSPACE_ID, settings);

        assertThat(workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .contains(settings);
        assertThat(workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(OTHER_WORKSPACE_ID)).isEmpty();
    }

    @Test
    public void testSettingsOfEveryWorkspaceAreRead() {
        WorkspaceGuardrailsSettings settings = createSettings(List.of("falcon"));
        WorkspaceGuardrailsSettings otherSettings = createSettings(List.of("eagle"));

        workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(WORKSPACE_ID, settings);
        workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(OTHER_WORKSPACE_ID, otherSettings);

        assertThat(workspaceGuardrailsSettingsService.getWorkspaceGuardrailsSettings())
            .containsExactlyInAnyOrder(settings, otherSettings);
    }

    @Test
    public void testSecondSaveReplacesTheFirst() {
        WorkspaceGuardrailsSettings settings = createSettings(List.of());

        workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(
            WORKSPACE_ID, createSettings(List.of("falcon")));
        workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(WORKSPACE_ID, settings);

        assertThat(workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .contains(settings);
        assertThat(propertyRepository.count()).isOne();
    }

    @Test
    public void testBlockedTermsAreStrippedAndBlankOnesDropped() {
        WorkspaceGuardrailsSettings savedSettings = workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(
            WORKSPACE_ID, createSettings(List.of("  falcon ", " ", "falcon", "acme, inc.")));

        assertThat(savedSettings.blockedTerms()).containsExactly("falcon", "acme, inc.");
        assertThat(workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .contains(savedSettings);
    }

    @Test
    public void testBlockedTermsOverTheLimitsAreRejected() {
        String longestTerm = "a".repeat(WorkspaceGuardrailsSettings.MAX_BLOCKED_TERM_LENGTH);
        List<String> tooManyTerms = IntStream.rangeClosed(0, WorkspaceGuardrailsSettings.MAX_BLOCKED_TERMS)
            .mapToObj(index -> "term" + index)
            .toList();

        workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(
            WORKSPACE_ID, createSettings(List.of(longestTerm)));

        assertThatThrownBy(
            () -> workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(
                WORKSPACE_ID, createSettings(List.of(longestTerm + "a"))))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("200 characters");
        assertThatThrownBy(
            () -> workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(
                WORKSPACE_ID, createSettings(tooManyTerms)))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("200 blocked terms");

        assertThat(workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .contains(createSettings(List.of(longestTerm)));
    }

    @Test
    public void testUnreadableSettingsAreAnError() {
        propertyService.save(
            WorkspaceGuardrailsSettings.PROPERTY_KEY, Map.of("redactPii", "maybe"), Property.Scope.WORKSPACE,
            WORKSPACE_ID);

        assertThatThrownBy(() -> workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .isInstanceOf(RuntimeException.class);
    }

    @Test
    public void testOnlyAdminsReadAndSave() {
        authenticate(AuthorityConstants.USER);

        assertThatThrownBy(() -> workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(
                WORKSPACE_ID, createSettings(List.of())))
                    .isInstanceOf(AccessDeniedException.class);

        assertThat(propertyRepository.count()).isZero();
    }

    @Test
    public void testSavingIsAuditedWithoutTheBlockedTerms() {
        workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(
            WORKSPACE_ID, createSettings(List.of("falcon", "acme")));

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType())
            .isEqualTo(WorkspaceGuardrailsAuditEvents.WORKSPACE_GUARDRAILS_UPDATED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("alice");

        Map<String, String> data = persistentAuditEvent.getData();

        assertThat(data)
            .containsEntry("workspaceId", String.valueOf(WORKSPACE_ID))
            .containsEntry("redactPii", "true")
            .containsEntry("redactSecrets", "true")
            .containsEntry("scanResponses", "false")
            .containsEntry("blockedTermCount", "2")
            .containsEntry("blockingMode", "BLOCK")
            .doesNotContainKeys("captureError", "dataError", "mapperError", "settings");
        assertThat(data.values()).noneMatch(value -> value.contains("falcon"));
    }

    private static WorkspaceGuardrailsSettings createSettings(List<String> blockedTerms) {
        return new WorkspaceGuardrailsSettings(true, true, false, blockedTerms, BlockingMode.BLOCK);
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

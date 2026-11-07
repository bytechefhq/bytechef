/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        ComponentRuleIntTestConfiguration.class, ComponentRuleFacadeIntTest.MethodSecurityConfiguration.class
    },
    properties = "bytechef.edition=ee")
@Import(PostgreSQLContainerConfiguration.class)
public class ComponentRuleFacadeIntTest {

    @Autowired
    private ComponentRuleFacade componentRuleFacade;

    @Autowired
    private ComponentRuleRepository componentRuleRepository;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long otherWorkspaceId;
    private long workspaceId;

    @BeforeEach
    public void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("rules workspace"));
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other rules workspace"));

        workspaceId = workspace.getId();
        otherWorkspaceId = otherWorkspace.getId();
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        componentRuleRepository.deleteAll();
        propertyRepository.deleteAll();
        workspaceRepository.deleteAllById(List.of(workspaceId, otherWorkspaceId));
    }

    @Test
    public void testNonAdminCannotReadRulesOrSettings() {
        authenticate("ROLE_USER");

        assertThatThrownBy(() -> componentRuleFacade.getComponentRules(null, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentRuleFacade.getSettings(workspaceId))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentRuleFacade.isSettingsInherited(workspaceId))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testNonAdminCannotChangeRulesOrSettings() {
        ComponentRule componentRule = componentRuleRepository.save(createComponentRule(null));

        authenticate("ROLE_USER");

        assertThatThrownBy(() -> componentRuleFacade.saveComponentRule(createComponentRule(workspaceId)))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentRuleFacade.deleteComponentRule(componentRule.getId()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentRuleFacade.saveSettings(new ComponentRuleSettings(false, 24), null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentRuleFacade.resetSettings(workspaceId))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(componentRuleRepository.findAll())
            .extracting(ComponentRule::getId)
            .containsExactly(componentRule.getId());
        assertThat(propertyRepository.count()).isZero();
    }

    @Test
    public void testAdminChangesRulesAndSettings() {
        authenticate(AuthorityConstants.ADMIN);

        ComponentRule componentRule = componentRuleFacade.saveComponentRule(createComponentRule(workspaceId));

        assertThat(componentRuleRepository.findById(componentRule.getId())).isPresent();

        componentRuleFacade.saveSettings(new ComponentRuleSettings(true, 24), workspaceId);

        assertThat(componentRuleFacade.getSettings(workspaceId)).isEqualTo(new ComponentRuleSettings(true, 24));

        componentRuleFacade.deleteComponentRule(componentRule.getId());

        assertThat(componentRuleRepository.findById(componentRule.getId())).isEmpty();
    }

    @Test
    public void testGetComponentRulesWithAWorkspaceReturnsItsOwnAndTheTenantWideRules() {
        ComponentRule workspaceComponentRule = componentRuleRepository.save(createComponentRule(workspaceId));
        ComponentRule tenantWideComponentRule = componentRuleRepository.save(createComponentRule(null));

        componentRuleRepository.save(createComponentRule(otherWorkspaceId));

        authenticate(AuthorityConstants.ADMIN);

        assertThat(componentRuleFacade.getComponentRules(null, workspaceId))
            .extracting(ComponentRule::getId)
            .containsExactlyInAnyOrder(workspaceComponentRule.getId(), tenantWideComponentRule.getId());
        assertThat(componentRuleFacade.getComponentRules(null, null)).hasSize(3);
    }

    @Test
    public void testGetComponentRulesWithAComponentNameNarrows() {
        ComponentRule componentRule = componentRuleRepository.save(createComponentRule(null));
        ComponentRule otherComponentRule = createComponentRule(null);

        otherComponentRule.setComponentName("github");

        componentRuleRepository.save(otherComponentRule);

        authenticate(AuthorityConstants.ADMIN);

        assertThat(componentRuleFacade.getComponentRules("slack", null))
            .extracting(ComponentRule::getId)
            .containsExactly(componentRule.getId());
    }

    @Test
    public void testSettingsAreInheritedOnlyWhenTheWorkspaceHasNoOverrideOfItsOwn() {
        authenticate(AuthorityConstants.ADMIN);

        componentRuleFacade.saveSettings(new ComponentRuleSettings(true, 24), null);

        assertThat(componentRuleFacade.isSettingsInherited(null)).isFalse();
        assertThat(componentRuleFacade.isSettingsInherited(workspaceId)).isTrue();
        assertThat(componentRuleFacade.getSettings(workspaceId)).isEqualTo(new ComponentRuleSettings(true, 24));

        componentRuleFacade.saveSettings(new ComponentRuleSettings(true, 24), workspaceId);

        assertThat(componentRuleFacade.isSettingsInherited(workspaceId)).isFalse();
    }

    @Test
    public void testResettingAWorkspaceMakesItInheritTheTenantDefaultAgain() {
        authenticate(AuthorityConstants.ADMIN);

        componentRuleFacade.saveSettings(new ComponentRuleSettings(false, 48), null);
        componentRuleFacade.saveSettings(new ComponentRuleSettings(true, 12), workspaceId);

        assertThat(componentRuleFacade.resetSettings(workspaceId)).isEqualTo(new ComponentRuleSettings(false, 48));
        assertThat(componentRuleFacade.isSettingsInherited(workspaceId)).isTrue();
        assertThat(componentRuleFacade.getSettings(null)).isEqualTo(new ComponentRuleSettings(false, 48));
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken("user", "n/a", List.of(new SimpleGrantedAuthority(authority))));
    }

    private static ComponentRule createComponentRule(@Nullable Long workspaceId) {
        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName("slack");
        componentRule.setToolName("sendMessage");
        componentRule.setWorkspaceId(workspaceId);
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(RuleAction.BLOCK);
        componentRule.setCondition("true");
        componentRule.setEnabled(true);

        return componentRule;
    }

    @EnableMethodSecurity
    static class MethodSecurityConfiguration {
    }
}

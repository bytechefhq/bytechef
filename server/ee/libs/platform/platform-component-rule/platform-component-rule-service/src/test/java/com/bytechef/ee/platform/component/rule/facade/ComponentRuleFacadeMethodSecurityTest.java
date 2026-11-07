/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.component.rule.ComponentRule;
import com.bytechef.ee.platform.component.rule.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.ComponentRuleSettingsService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringJUnitConfig(ComponentRuleFacadeMethodSecurityTest.MethodSecurityTestConfiguration.class)
class ComponentRuleFacadeMethodSecurityTest {

    @Autowired
    private ComponentRuleFacade componentRuleFacade;

    @Autowired
    private ComponentRuleService componentRuleService;

    @Autowired
    private ComponentRuleSettingsService componentRuleSettingsService;

    @BeforeEach
    void setUp() {
        reset(componentRuleService, componentRuleSettingsService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testNonAdminCannotReadRulesOrSettings() {
        authenticate("ROLE_USER");

        assertThatThrownBy(() -> componentRuleFacade.getComponentRules(null, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentRuleFacade.getSettings(7L))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentRuleFacade.isSettingsInherited(7L))
            .isInstanceOf(AccessDeniedException.class);

        verify(componentRuleService, never()).getComponentRules();
        verify(componentRuleSettingsService, never()).getSettings(any());
        verify(componentRuleSettingsService, never()).fetchWorkspaceOverride(any());
    }

    @Test
    void testNonAdminCannotChangeRulesOrSettings() {
        authenticate("ROLE_USER");

        assertThatThrownBy(() -> componentRuleFacade.saveComponentRule(new ComponentRule()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentRuleFacade.deleteComponentRule(5L))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentRuleFacade.saveSettings(new ComponentRuleSettings(false, 24), null))
            .isInstanceOf(AccessDeniedException.class);

        verify(componentRuleService, never()).saveComponentRule(any());
        verify(componentRuleService, never()).deleteComponentRule(anyLong());
        verify(componentRuleSettingsService, never()).saveSettings(any(), any());
    }

    @Test
    void testAdminReadsTheRules() {
        authenticate(AuthorityConstants.ADMIN);

        when(componentRuleService.getComponentRules()).thenReturn(List.of());

        assertThat(componentRuleFacade.getComponentRules(null, null)).isEmpty();
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", "password", authority));

        SecurityContextHolder.setContext(securityContext);
    }

    @EnableMethodSecurity
    static class MethodSecurityTestConfiguration {

        @Bean
        ComponentRuleService componentRuleService() {
            return mock(ComponentRuleService.class);
        }

        @Bean
        ComponentRuleSettingsService componentRuleSettingsService() {
            return mock(ComponentRuleSettingsService.class);
        }

        @Bean
        ComponentRuleFacade componentRuleFacade(
            ComponentRuleService componentRuleService, ComponentRuleSettingsService componentRuleSettingsService) {

            return new ComponentRuleFacadeImpl(componentRuleService, componentRuleSettingsService);
        }
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowDraftFacade;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.platform.security.constant.AuthorityConstants;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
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
@SpringJUnitConfig(AutomationProjectCodeWorkflowFacadeMethodSecurityTest.MethodSecurityTestConfiguration.class)
class AutomationProjectCodeWorkflowFacadeMethodSecurityTest {

    @Autowired
    private AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade;

    @Autowired
    private AutomationProjectFacade automationProjectFacade;

    @BeforeEach
    void beforeEach() {
        reset(automationProjectFacade);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testListingPublishedProjectsIsForbiddenForNonAdmin() {
        authenticate("ROLE_USER");

        assertThatThrownBy(() -> automationProjectCodeWorkflowFacade.getPublishedProjects())
            .isInstanceOf(AccessDeniedException.class);

        verify(automationProjectFacade, never()).getPublishedProjects();
    }

    @Test
    void testListingPublishedProjectsIsAllowedForAdmin() {
        authenticate(AuthorityConstants.ADMIN);

        when(automationProjectFacade.getPublishedProjects()).thenReturn(List.of());

        assertThat(automationProjectCodeWorkflowFacade.getPublishedProjects()).isEmpty();
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", "password", authority));

        SecurityContextHolder.setContext(securityContext);
    }

    @EnableMethodSecurity
    static class MethodSecurityTestConfiguration {

        @Bean
        AutomationProjectFacade automationProjectFacade() {
            return mock(AutomationProjectFacade.class);
        }

        @Bean
        AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade(
            AutomationProjectFacade automationProjectFacade) {

            return new AutomationProjectCodeWorkflowFacadeImpl(
                new ApplicationProperties(), mock(AutomationProjectConfigurationFacade.class), automationProjectFacade,
                mock(CacheManager.class), mock(CodeWorkflowContainerService.class),
                mock(CodeWorkflowFileStorage.class), mock(ProjectCodeWorkflowDraftFacade.class),
                mock(ProjectCodeWorkflowService.class), mock(ProjectService.class));
        }
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.component.policy.config.ComponentPolicyIntTestConfiguration;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy.OperationType;
import com.bytechef.ee.platform.component.policy.dto.ComponentPolicyDTO;
import com.bytechef.ee.platform.component.policy.repository.ComponentOperationPolicyRepository;
import com.bytechef.ee.platform.component.policy.repository.ComponentPolicyRepository;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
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
        ComponentPolicyIntTestConfiguration.class, ComponentPolicyFacadeIntTest.MethodSecurityConfiguration.class
    },
    properties = "bytechef.edition=ee")
@Import(PostgreSQLContainerConfiguration.class)
class ComponentPolicyFacadeIntTest {

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ComponentOperationPolicyRepository componentOperationPolicyRepository;

    @Autowired
    private ComponentPolicyFacade componentPolicyFacade;

    @Autowired
    private ComponentPolicyRepository componentPolicyRepository;

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        reset(componentDefinitionService);

        componentOperationPolicyRepository.deleteAll();
        componentPolicyRepository.deleteAll();
    }

    @Test
    void testNonAdminIsDenied() {
        authenticate("ROLE_USER");

        assertThatThrownBy(() -> componentPolicyFacade.getComponentPolicies(null, 0, 50))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentPolicyFacade.updateComponentPolicy("slack", false))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> componentPolicyFacade.getComponentOperationPolicies("slack"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> componentPolicyFacade.updateComponentOperationPolicy(
                "slack", OperationType.ACTION, "sendMessage", false))
                    .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testGetComponentPoliciesMergesDisabledFlagSortedByTitle() {
        authenticate(AuthorityConstants.ADMIN);

        ComponentDefinition slackComponentDefinition = mockComponentDefinition("slack", "Slack", 1);
        ComponentDefinition mailchimpComponentDefinition = mockComponentDefinition("mailchimp", "Mailchimp", 1);

        when(componentDefinitionService.getComponentDefinitions())
            .thenReturn(List.of(slackComponentDefinition, mailchimpComponentDefinition));
        when(componentDefinitionService.getComponentDefinition("slack", null)).thenReturn(slackComponentDefinition);

        componentPolicyFacade.updateComponentPolicy("slack", false);

        assertThat(componentPolicyFacade.getComponentPolicies(null, 0, 50))
            .extracting(ComponentPolicyDTO::name, ComponentPolicyDTO::enabled)
            .containsExactly(tuple("mailchimp", true), tuple("slack", false));
    }

    @Test
    void testGetComponentPoliciesCollapsesSameNamedDefinitionsToHighestVersion() {
        authenticate(AuthorityConstants.ADMIN);

        ComponentDefinition redisComponentDefinition = mockComponentDefinition("redis", "Redis", 1);
        ComponentDefinition redisVectorStoreComponentDefinition = mockComponentDefinition("redis", "Redis", 2);

        when(componentDefinitionService.getComponentDefinitions())
            .thenReturn(List.of(redisComponentDefinition, redisVectorStoreComponentDefinition));

        assertThat(componentPolicyFacade.getComponentPolicies(null, 0, 50))
            .extracting(ComponentPolicyDTO::name, ComponentPolicyDTO::version)
            .containsExactly(tuple("redis", 2));
    }

    @Test
    void testGetComponentPoliciesReturnsTheRequestedPage() {
        authenticate(AuthorityConstants.ADMIN);

        List<ComponentDefinition> componentDefinitions = List.of(
            mockComponentDefinition("slack", "Slack", 1), mockComponentDefinition("asana", "Asana", 1),
            mockComponentDefinition("mailchimp", "Mailchimp", 1));

        when(componentDefinitionService.getComponentDefinitions()).thenReturn(componentDefinitions);

        Page<ComponentPolicyDTO> firstPage = componentPolicyFacade.getComponentPolicies(null, 0, 2);

        assertThat(firstPage.getContent())
            .extracting(ComponentPolicyDTO::name)
            .containsExactly("asana", "mailchimp");
        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);

        assertThat(componentPolicyFacade.getComponentPolicies(null, 1, 2))
            .extracting(ComponentPolicyDTO::name)
            .containsExactly("slack");
        assertThat(componentPolicyFacade.getComponentPolicies(null, 2, 2)).isEmpty();
    }

    @Test
    void testGetComponentPoliciesSearchesTitleAndNameOfTheWholeCatalog() {
        authenticate(AuthorityConstants.ADMIN);

        List<ComponentDefinition> componentDefinitions = List.of(
            mockComponentDefinition("asana", "Asana", 1), mockComponentDefinition("googleMail", "Gmail", 1),
            mockComponentDefinition("slack", "Slack", 1));

        when(componentDefinitionService.getComponentDefinitions()).thenReturn(componentDefinitions);

        Page<ComponentPolicyDTO> componentPolicyPage = componentPolicyFacade.getComponentPolicies(" SLA ", 0, 1);

        assertThat(componentPolicyPage.getContent())
            .extracting(ComponentPolicyDTO::name)
            .containsExactly("slack");
        assertThat(componentPolicyPage.getTotalElements()).isEqualTo(1);

        assertThat(componentPolicyFacade.getComponentPolicies("googlemail", 0, 1))
            .extracting(ComponentPolicyDTO::title)
            .containsExactly("Gmail");
    }

    @Test
    void testUpdateComponentPolicyReturnsComponentWithNewFlag() {
        authenticate(AuthorityConstants.ADMIN);

        ComponentDefinition slackComponentDefinition = mockComponentDefinition("slack", "Slack", 1);

        when(componentDefinitionService.getComponentDefinition("slack", null)).thenReturn(slackComponentDefinition);

        ComponentPolicyDTO componentPolicyDTO = componentPolicyFacade.updateComponentPolicy("slack", false);

        assertThat(componentPolicyDTO.name()).isEqualTo("slack");
        assertThat(componentPolicyDTO.title()).isEqualTo("Slack");
        assertThat(componentPolicyDTO.enabled()).isFalse();
    }

    @Test
    void testUpdateComponentOperationPolicyRoundTrip() {
        authenticate(AuthorityConstants.ADMIN);

        componentPolicyFacade.updateComponentOperationPolicy("slack", OperationType.ACTION, "sendMessage", false);

        assertThat(componentPolicyFacade.getComponentOperationPolicies("slack"))
            .extracting(ComponentOperationPolicy::getOperationType, ComponentOperationPolicy::getOperationName)
            .containsExactly(tuple(OperationType.ACTION, "sendMessage"));

        componentPolicyFacade.updateComponentOperationPolicy("slack", OperationType.ACTION, "sendMessage", true);

        assertThat(componentPolicyFacade.getComponentOperationPolicies("slack")).isEmpty();
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken("user", "n/a", List.of(new SimpleGrantedAuthority(authority))));
    }

    private static ComponentDefinition mockComponentDefinition(String name, String title, int version) {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn(name);
        when(componentDefinition.getTitle()).thenReturn(title);
        when(componentDefinition.getVersion()).thenReturn(version);

        return componentDefinition;
    }

    @EnableMethodSecurity
    static class MethodSecurityConfiguration {
    }
}

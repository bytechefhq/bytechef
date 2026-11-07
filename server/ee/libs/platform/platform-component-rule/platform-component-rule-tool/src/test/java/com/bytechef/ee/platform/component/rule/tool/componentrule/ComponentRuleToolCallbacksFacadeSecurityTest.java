/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.audit.aspect.AuditAspect;
import com.bytechef.ee.platform.audit.aspect.AuditCaptureAspect;
import com.bytechef.ee.platform.audit.aspect.AuditMapperResolver;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.service.AuditEventService;
import com.bytechef.ee.platform.component.rule.ComponentRule;
import com.bytechef.ee.platform.component.rule.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.ComponentRuleSettingsService;
import com.bytechef.ee.platform.component.rule.audit.ComponentRuleAuditEvents;
import com.bytechef.ee.platform.component.rule.audit.ComponentRuleAuditMapper;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacadeImpl;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringJUnitConfig(ComponentRuleToolCallbacksFacadeSecurityTest.FacadeSecurityTestConfiguration.class)
@TestPropertySource(properties = {
    "bytechef.audit.enabled=true", "bytechef.edition=ee"
})
class ComponentRuleToolCallbacksFacadeSecurityTest {

    private static final String CREATE_INPUT = """
        {"componentName": "slack", "toolName": "sendMessage", "phase": "BEFORE", "ruleAction": "BLOCK",
         "condition": "true"}""";

    private final JsonMapper jsonMapper = new JsonMapper();

    @Autowired
    private AuditEventService auditEventService;

    @Autowired
    private ComponentRuleService componentRuleService;

    @Autowired
    private ComponentRuleToolCallbacksFactory componentRuleToolCallbacksFactory;

    @BeforeEach
    void beforeEach() {
        reset(auditEventService, componentRuleService);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testNonAdminCannotCreateARuleThroughTheTool() throws Exception {
        authenticate("ROLE_USER");

        ToolCallback toolCallback = findToolCallback(CreateComponentRuleToolCallback.TOOL_NAME);

        JsonNode node = jsonMapper.readTree(toolCallback.call(CREATE_INPUT, toolContext()));

        assertThat(node.has("error")).isTrue();

        verify(componentRuleService, never()).saveComponentRule(any());
    }

    @Test
    void testNonAdminCannotListRulesThroughTheTool() throws Exception {
        authenticate("ROLE_USER");

        ToolCallback toolCallback = findToolCallback(ListComponentRulesToolCallback.TOOL_NAME);

        JsonNode node = jsonMapper.readTree(toolCallback.call("{}", toolContext()));

        assertThat(node.has("error")).isTrue();

        verify(componentRuleService, never()).getComponentRules();
        verify(componentRuleService, never()).getComponentRules(anyString());
    }

    @Test
    void testCreatingARuleThroughTheToolRecordsTheAuditEvent() throws Exception {
        authenticate(AuthorityConstants.ADMIN);

        when(componentRuleService.saveComponentRule(any())).thenAnswer(invocation -> {
            ComponentRule componentRule = invocation.getArgument(0);

            componentRule.setId(42L);

            return componentRule;
        });

        ToolCallback toolCallback = findToolCallback(CreateComponentRuleToolCallback.TOOL_NAME);

        JsonNode node = jsonMapper.readTree(toolCallback.call(CREATE_INPUT, toolContext()));

        JsonNode componentRuleIdNode = node.get("componentRuleId");

        assertThat(componentRuleIdNode.asLong()).isEqualTo(42L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PersistentAuditEvent>> auditEventsCaptor = ArgumentCaptor.forClass(List.class);

        verify(auditEventService, atLeastOnce()).saveAll(auditEventsCaptor.capture());

        List<PersistentAuditEvent> persistentAuditEvents = auditEventsCaptor.getAllValues()
            .stream()
            .flatMap(Collection::stream)
            .filter(persistentAuditEvent -> ComponentRuleAuditEvents.COMPONENT_RULE_CHANGED.equals(
                persistentAuditEvent.getEventType()))
            .toList();

        assertThat(persistentAuditEvents).hasSize(1);

        PersistentAuditEvent persistentAuditEvent = persistentAuditEvents.getFirst();

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("action", "created")
            .containsEntry("ruleId", "42")
            .containsEntry("workspaceId", "7")
            .containsEntry("ruleAction", "BLOCK");
    }

    private ToolCallback findToolCallback(String toolName) {
        return componentRuleToolCallbacksFactory.writeToolCallbacks()
            .stream()
            .filter(toolCallback -> {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                return toolName.equals(toolDefinition.name());
            })
            .findFirst()
            .orElseThrow();
    }

    private static ToolContext toolContext() {
        return new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .build()
                .toToolContext());
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("alice", "password", authority));

        SecurityContextHolder.setContext(securityContext);
    }

    @Configuration
    @EnableAspectJAutoProxy
    @EnableMethodSecurity
    @Import({
        AuditAspect.class, AuditCaptureAspect.class, AuditMapperResolver.class, ComponentRuleAuditMapper.class,
        ComponentRuleFacadeImpl.class
    })
    static class FacadeSecurityTestConfiguration {

        @Bean
        ApplicationProperties applicationProperties() {
            return new ApplicationProperties();
        }

        @Bean
        AuditEventService auditEventService() {
            return mock(AuditEventService.class);
        }

        @Bean
        ComponentRuleService componentRuleService() {
            return mock(ComponentRuleService.class);
        }

        @Bean
        ComponentRuleSettingsService componentRuleSettingsService() {
            return mock(ComponentRuleSettingsService.class);
        }

        @Bean
        ComponentRuleToolCallbacksFactory componentRuleToolCallbacksFactory(
            ComponentRuleFacade componentRuleFacade) {

            return new ComponentRuleToolCallbacksFactory(
                componentRuleFacade, mock(ComponentDefinitionService.class),
                mock(ClusterElementDefinitionService.class), SpelEvaluator.builder()
                    .build());
        }
    }
}

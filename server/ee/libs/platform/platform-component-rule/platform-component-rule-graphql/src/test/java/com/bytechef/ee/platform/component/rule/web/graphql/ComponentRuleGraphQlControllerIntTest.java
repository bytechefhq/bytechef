/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.RiskLevel;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.test.config.graphql.GraphQLScalarTypes;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = {
        ComponentRuleGraphQlController.class, ComponentRuleGraphQlControllerIntTest.GraphQlScalarConfiguration.class
    })
@GraphQlTest(
    controllers = ComponentRuleGraphQlController.class,
    properties = {
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class ComponentRuleGraphQlControllerIntTest {

    private static final String SAVE_COMPONENT_RULE = """
        mutation saveComponentRule(
            $id: ID, $toolName: String, $phase: ComponentRulePhase!, $ruleAction: ComponentRuleActionType!,
            $condition: String!, $description: String, $enabled: Boolean!, $strict: Boolean!,
            $approvalChannels: [ComponentRuleApprovalChannelInput!], $workspaceId: ID
        ) {
            saveComponentRule(
                id: $id, componentName: "slack", toolName: $toolName, phase: $phase, ruleAction: $ruleAction,
                condition: $condition, description: $description, enabled: $enabled, strict: $strict,
                approvalChannels: $approvalChannels, workspaceId: $workspaceId
            ) {
                approvalChannels {
                    componentName
                    connectionId
                    parameters
                }
                id
                workspaceId
            }
        }
        """;

    @MockitoBean
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @MockitoBean
    private ComponentDefinitionService componentDefinitionService;

    @MockitoBean
    private ComponentRuleFacade componentRuleFacade;

    @Autowired
    private GraphQlTester graphQlTester;

    @BeforeEach
    void beforeEach() {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn("slack");
        when(componentDefinition.getTitle()).thenReturn("Slack");
        when(componentDefinition.getIcon()).thenReturn("slack.svg");
        when(componentDefinition.getVersion()).thenReturn(1);

        when(componentDefinitionService.getComponentDefinitions()).thenReturn(List.of(componentDefinition));
    }

    @Test
    void testComponentRulesMapsEveryRuleTheFacadeReturns() {
        ComponentRule componentRule = createComponentRule(1L);

        componentRule.setWorkspaceId(42L);

        when(componentRuleFacade.getComponentRules(null, null)).thenReturn(List.of(componentRule));

        graphQlTester
            .document("""
                query {
                    componentRules {
                        id
                        componentName
                        componentTitle
                        componentIcon
                        toolName
                        phase
                        ruleAction
                        condition
                        enabled
                        strict
                        workspaceId
                    }
                }
                """)
            .execute()
            .path("componentRules[0].id")
            .entity(String.class)
            .isEqualTo("1")
            .path("componentRules[0].componentName")
            .entity(String.class)
            .isEqualTo("slack")
            .path("componentRules[0].componentTitle")
            .entity(String.class)
            .isEqualTo("Slack")
            .path("componentRules[0].componentIcon")
            .entity(String.class)
            .isEqualTo("slack.svg")
            .path("componentRules[0].toolName")
            .entity(String.class)
            .isEqualTo("sendMessage")
            .path("componentRules[0].phase")
            .entity(String.class)
            .isEqualTo("BEFORE")
            .path("componentRules[0].ruleAction")
            .entity(String.class)
            .isEqualTo("TAG")
            .path("componentRules[0].enabled")
            .entity(Boolean.class)
            .isEqualTo(true)
            .path("componentRules[0].workspaceId")
            .entity(String.class)
            .isEqualTo("42");
    }

    @Test
    void testComponentRulesPassesTheComponentNameAndTheParsedWorkspaceToTheFacade() {
        when(componentRuleFacade.getComponentRules("slack", 42L)).thenReturn(List.of(createComponentRule(1L)));

        graphQlTester
            .document("""
                query {
                    componentRules(componentName: "slack", workspaceId: "42") {
                        id
                    }
                }
                """)
            .execute()
            .path("componentRules")
            .entityList(Object.class)
            .hasSize(1);
    }

    @Test
    void testComponentRulesTreatsABlankWorkspaceAsNone() {
        when(componentRuleFacade.getComponentRules(null, null)).thenReturn(List.of());

        graphQlTester
            .document("""
                query {
                    componentRules(workspaceId: " ") {
                        id
                    }
                }
                """)
            .execute()
            .path("componentRules")
            .entityList(Object.class)
            .hasSize(0);

        verify(componentRuleFacade).getComponentRules(null, null);
    }

    @Test
    void testComponentRulesAreSortedByComponentTitleThenId() {
        ComponentRule unknownComponentRule = createComponentRule(1L);

        unknownComponentRule.setComponentName("airtable");

        when(componentRuleFacade.getComponentRules(null, null))
            .thenReturn(List.of(createComponentRule(3L), createComponentRule(2L), unknownComponentRule));

        graphQlTester
            .document("""
                query {
                    componentRules {
                        id
                    }
                }
                """)
            .execute()
            .path("componentRules[*].id")
            .entityList(String.class)
            .containsExactly("1", "2", "3");
    }

    @Test
    void testAComponentRuleWithoutAToolNameHasNoToolRiskLevel() {
        ComponentRule componentRule = createComponentRule(1L);

        componentRule.setToolName(null);

        when(componentRuleFacade.getComponentRules(null, null)).thenReturn(List.of(componentRule));

        graphQlTester
            .document("""
                query {
                    componentRules {
                        toolRiskLevel
                    }
                }
                """)
            .execute()
            .path("componentRules[0].toolRiskLevel")
            .valueIsNull();

        verifyNoInteractions(clusterElementDefinitionService);
    }

    @Test
    void testAKnownToolResolvesItsRiskLevelFromTheClusterElementDefinition() {
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getRiskLevel()).thenReturn(RiskLevel.CRITICAL);
        when(componentRuleFacade.getComponentRules(null, null)).thenReturn(List.of(createComponentRule(1L)));
        when(
            clusterElementDefinitionService.getClusterElementDefinition(
                "slack", 1, "sendMessage", BaseToolFunction.TOOLS.name()))
                    .thenReturn(clusterElementDefinition);

        graphQlTester
            .document("""
                query {
                    componentRules {
                        toolRiskLevel
                    }
                }
                """)
            .execute()
            .path("componentRules[0].toolRiskLevel")
            .entity(String.class)
            .isEqualTo("CRITICAL");
    }

    @Test
    void testAMissingToolFallsBackToTheNameInferredRiskLevel() {
        when(componentRuleFacade.getComponentRules(null, null)).thenReturn(List.of(createComponentRule(1L)));
        when(
            clusterElementDefinitionService.getClusterElementDefinition(
                "slack", 1, "sendMessage", BaseToolFunction.TOOLS.name()))
                    .thenThrow(new IllegalStateException("slack no longer ships sendMessage"));

        graphQlTester
            .document("""
                query {
                    componentRules {
                        toolRiskLevel
                    }
                }
                """)
            .execute()
            .path("componentRules[0].toolRiskLevel")
            .entity(String.class)
            .isEqualTo("HIGH");
    }

    @Test
    void testSaveComponentRuleWithoutAnIdCreatesAWorkspaceRule() {
        when(componentRuleFacade.saveComponentRule(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));

        graphQlTester
            .document(SAVE_COMPONENT_RULE)
            .variable("toolName", "sendMessage")
            .variable("phase", "BEFORE")
            .variable("ruleAction", "BLOCK")
            .variable("condition", "inputParameters['x'] == 1")
            .variable("description", "block when x is one")
            .variable("enabled", true)
            .variable("strict", false)
            .variable("workspaceId", "42")
            .execute()
            .path("saveComponentRule.workspaceId")
            .entity(String.class)
            .isEqualTo("42");

        ComponentRule componentRule = captureSavedComponentRule();

        assertThat(componentRule.getId()).isNull();
        assertThat(componentRule.getComponentName()).isEqualTo("slack");
        assertThat(componentRule.getToolName()).isEqualTo("sendMessage");
        assertThat(componentRule.getPhase()).isEqualTo(RulePhase.BEFORE);
        assertThat(componentRule.getRuleAction()).isEqualTo(RuleAction.BLOCK);
        assertThat(componentRule.getCondition()).isEqualTo("inputParameters['x'] == 1");
        assertThat(componentRule.getDescription()).isEqualTo("block when x is one");
        assertThat(componentRule.isEnabled()).isTrue();
        assertThat(componentRule.getWorkspaceId()).isEqualTo(42L);
    }

    @Test
    void testSaveComponentRuleWithAnIdUpdatesThatRule() {
        when(componentRuleFacade.saveComponentRule(any())).thenAnswer(invocation -> invocation.getArgument(0));

        graphQlTester
            .document(SAVE_COMPONENT_RULE)
            .variable("id", "5")
            .variable("phase", "AFTER")
            .variable("ruleAction", "TAG")
            .variable("condition", "output['ok'] == false")
            .variable("enabled", false)
            .variable("strict", false)
            .execute()
            .path("saveComponentRule.id")
            .entity(String.class)
            .isEqualTo("5");

        ComponentRule componentRule = captureSavedComponentRule();

        assertThat(componentRule.getId()).isEqualTo(5L);
        assertThat(componentRule.getToolName()).isNull();
        assertThat(componentRule.getPhase()).isEqualTo(RulePhase.AFTER);
        assertThat(componentRule.isEnabled()).isFalse();
        assertThat(componentRule.getWorkspaceId()).isNull();
    }

    @Test
    void testSaveComponentRuleCarriesStrictAndRequireApproval() {
        when(componentRuleFacade.saveComponentRule(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));

        graphQlTester
            .document(SAVE_COMPONENT_RULE)
            .variable("toolName", "sendMessage")
            .variable("phase", "BEFORE")
            .variable("ruleAction", "REQUIRE_APPROVAL")
            .variable("condition", "true")
            .variable("enabled", true)
            .variable("strict", true)
            .execute()
            .path("saveComponentRule.workspaceId")
            .valueIsNull();

        ComponentRule componentRule = captureSavedComponentRule();

        assertThat(componentRule.getRuleAction()).isEqualTo(RuleAction.REQUIRE_APPROVAL);
        assertThat(componentRule.isStrict()).isTrue();
        assertThat(componentRule.getWorkspaceId()).isNull();
    }

    @Test
    void testSaveComponentRuleCarriesTheApprovalChannels() {
        when(componentRuleFacade.saveComponentRule(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));

        graphQlTester
            .document(SAVE_COMPONENT_RULE)
            .variable("phase", "BEFORE")
            .variable("ruleAction", "REQUIRE_APPROVAL")
            .variable("condition", "true")
            .variable("enabled", true)
            .variable("strict", false)
            .variable(
                "approvalChannels",
                List.of(
                    Map.of(
                        "componentName", "slack", "componentVersion", 1, "clusterElementName", "approvalRequest",
                        "parameters", Map.of("channel", "C-ADMINS"), "connectionId", "3")))
            .execute()
            .path("saveComponentRule.approvalChannels[0].componentName")
            .entity(String.class)
            .isEqualTo("slack")
            .path("saveComponentRule.approvalChannels[0].connectionId")
            .entity(String.class)
            .isEqualTo("3")
            .path("saveComponentRule.approvalChannels[0].parameters.channel")
            .entity(String.class)
            .isEqualTo("C-ADMINS");

        ComponentRule componentRule = captureSavedComponentRule();

        assertThat(componentRule.getApprovalChannels())
            .containsExactly(
                new ComponentRuleApprovalChannel(
                    "slack", 1, "approvalRequest", Map.of("channel", "C-ADMINS"), 3L));
    }

    @Test
    void testDeleteComponentRuleDelegatesToTheFacade() {
        graphQlTester
            .document("""
                mutation {
                    deleteComponentRule(id: "5")
                }
                """)
            .execute()
            .path("deleteComponentRule")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(componentRuleFacade).deleteComponentRule(5L);
    }

    @Test
    void testComponentRuleSettingsReturnsTheSettingsAndWhetherTheyAreInherited() {
        when(componentRuleFacade.getSettings(42L)).thenReturn(new ComponentRuleSettings(true, 24));
        when(componentRuleFacade.isSettingsInherited(42L)).thenReturn(true);

        graphQlTester
            .document("""
                query {
                    componentRuleSettings(workspaceId: "42") {
                        observeMode
                        approvalExpiresInHours
                        inherited
                    }
                }
                """)
            .execute()
            .path("componentRuleSettings.observeMode")
            .entity(Boolean.class)
            .isEqualTo(true)
            .path("componentRuleSettings.approvalExpiresInHours")
            .entity(Integer.class)
            .isEqualTo(24)
            .path("componentRuleSettings.inherited")
            .entity(Boolean.class)
            .isEqualTo(true);
    }

    @Test
    void testUpdateComponentRuleSettingsSavesThemAndIsNeverInherited() {
        when(componentRuleFacade.saveSettings(new ComponentRuleSettings(false, 12), 42L))
            .thenReturn(new ComponentRuleSettings(false, 12));

        graphQlTester
            .document("""
                mutation {
                    updateComponentRuleSettings(observeMode: false, approvalExpiresInHours: 12, workspaceId: "42") {
                        observeMode
                        approvalExpiresInHours
                        inherited
                    }
                }
                """)
            .execute()
            .path("updateComponentRuleSettings.approvalExpiresInHours")
            .entity(Integer.class)
            .isEqualTo(12)
            .path("updateComponentRuleSettings.inherited")
            .entity(Boolean.class)
            .isEqualTo(false);

        verify(componentRuleFacade).saveSettings(new ComponentRuleSettings(false, 12), 42L);
    }

    @Test
    void testResetComponentRuleSettingsReturnsTheInheritedTenantDefault() {
        when(componentRuleFacade.resetSettings(42L)).thenReturn(new ComponentRuleSettings(true, 48));

        graphQlTester
            .document("""
                mutation {
                    resetComponentRuleSettings(workspaceId: "42") {
                        observeMode
                        approvalExpiresInHours
                        inherited
                    }
                }
                """)
            .execute()
            .path("resetComponentRuleSettings.approvalExpiresInHours")
            .entity(Integer.class)
            .isEqualTo(48)
            .path("resetComponentRuleSettings.inherited")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(componentRuleFacade).resetSettings(42L);
    }

    private ComponentRule captureSavedComponentRule() {
        ArgumentCaptor<ComponentRule> componentRuleCaptor = ArgumentCaptor.forClass(ComponentRule.class);

        verify(componentRuleFacade).saveComponentRule(componentRuleCaptor.capture());

        return componentRuleCaptor.getValue();
    }

    private static ComponentRule createComponentRule(long id) {
        ComponentRule componentRule = new ComponentRule();

        componentRule.setId(id);
        componentRule.setComponentName("slack");
        componentRule.setToolName("sendMessage");
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(RuleAction.TAG);
        componentRule.setCondition("true");
        componentRule.setEnabled(true);

        return componentRule;
    }

    private static ComponentRule withId(ComponentRule componentRule) {
        ComponentRule savedComponentRule = new ComponentRule();

        savedComponentRule.setId(1L);
        savedComponentRule.setApprovalChannels(componentRule.getApprovalChannels());
        savedComponentRule.setComponentName(componentRule.getComponentName());
        savedComponentRule.setToolName(componentRule.getToolName());
        savedComponentRule.setWorkspaceId(componentRule.getWorkspaceId());
        savedComponentRule.setPhase(componentRule.getPhase());
        savedComponentRule.setRuleAction(componentRule.getRuleAction());
        savedComponentRule.setCondition(componentRule.getCondition());
        savedComponentRule.setEnabled(componentRule.isEnabled());
        savedComponentRule.setStrict(componentRule.isStrict());

        return savedComponentRule;
    }

    @Configuration
    static class GraphQlScalarConfiguration {

        @Bean
        RuntimeWiringConfigurer mapScalarRuntimeWiringConfigurer() {
            return builder -> builder.scalar(GraphQLScalarTypes.mapScalar());
        }
    }
}

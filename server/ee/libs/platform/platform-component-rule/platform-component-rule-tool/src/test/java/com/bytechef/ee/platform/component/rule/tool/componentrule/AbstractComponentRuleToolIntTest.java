/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.ee.platform.component.rule.tool.config.ComponentRuleToolIntTestConfiguration;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = ComponentRuleToolIntTestConfiguration.class, properties = "bytechef.edition=ee")
abstract class AbstractComponentRuleToolIntTest {

    protected static final long OTHER_WORKSPACE_ID = 9402;
    protected static final long WORKSPACE_ID = 9401;

    protected final JsonMapper jsonMapper = new JsonMapper();

    @Autowired
    protected ComponentRuleFacade componentRuleFacade;

    @Autowired
    protected ComponentRuleRepository componentRuleRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PropertyService propertyService;

    @BeforeEach
    void beforeEachComponentRuleToolIntTest() {
        componentRuleRepository.deleteAll();

        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            deleteWorkspace(workspaceId);

            JdbcClient.StatementSpec statementSpec = jdbcClient.sql(
                "INSERT INTO workspace " +
                    "(id, name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                    "VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)");

            statementSpec = statementSpec.params(workspaceId, "component-rule-tool-workspace-" + workspaceId);

            statementSpec.update();
        }
    }

    @AfterEach
    void afterEachComponentRuleToolIntTest() {
        reset(propertyService);

        componentRuleRepository.deleteAll();

        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            deleteWorkspace(workspaceId);
        }
    }

    protected ComponentRule saveComponentRule(@Nullable Long workspaceId) {
        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName("slack");
        componentRule.setToolName("sendMessage");
        componentRule.setWorkspaceId(workspaceId);
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(RuleAction.TAG);
        componentRule.setCondition("true");
        componentRule.setEnabled(true);

        return componentRuleRepository.save(componentRule);
    }

    protected void enableObserveMode(long workspaceId) {
        Property property = new Property();

        property.setValue(Map.of("approvalExpiresInHours", 1440, "observeMode", true));

        when(propertyService.fetchProperty(ComponentRuleSettings.PROPERTY_KEY, Scope.WORKSPACE, workspaceId))
            .thenReturn(Optional.of(property));
    }

    protected boolean observeMode(String result) {
        JsonNode node = jsonMapper.readTree(result);

        JsonNode observeModeNode = node.get("observeMode");

        return observeModeNode.asBoolean();
    }

    protected static ToolContext toolContext(long workspaceId) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }

    protected static ToolContext organizationToolContext(@Nullable Long workspaceId) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .build();

        Map<String, Object> context = invocationContext.toToolContext();

        context.put(ComponentRuleScope.TOOL_CONTEXT_RULE_LEVEL_KEY, ComponentRuleScope.ORGANIZATION_RULE_LEVEL);

        return new ToolContext(context);
    }

    private void deleteWorkspace(long workspaceId) {
        JdbcClient.StatementSpec statementSpec = jdbcClient.sql("DELETE FROM workspace WHERE id = ?");

        statementSpec = statementSpec.param(workspaceId);

        statementSpec.update();
    }
}

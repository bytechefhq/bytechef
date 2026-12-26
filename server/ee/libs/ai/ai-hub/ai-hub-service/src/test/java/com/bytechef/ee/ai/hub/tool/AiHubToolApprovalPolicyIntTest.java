/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.ee.ai.hub.config.AiHubAgentFixtures;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRuleRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubToolApprovalPolicyIntTest {

    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubToolApprovalPolicy aiHubToolApprovalPolicy;

    @BeforeEach
    public void beforeEach() {
        aiHubToolApprovalPolicy = new AiHubToolApprovalPolicy(
            AiHubAgentFixtures.withBuildWorkflow()
                .agentToolCallbackContributorProvider(),
            aiHubToolApprovalRuleRepository);
    }

    @AfterEach
    public void afterEach() {
        aiHubToolApprovalRuleRepository.deleteAll();
    }

    @Test
    public void testBuiltInDefaultsAreGatedWithNoRules() {
        AiHubToolApprovalPolicy.Decision decision = aiHubToolApprovalPolicy.decide(WORKSPACE_ID);

        assertThat(decision.isGated("deleteProject")).isTrue();
        assertThat(decision.isGated("dropDataTable")).isTrue();
        assertThat(decision.isGated("deleteKnowledgeBase")).isTrue();
        assertThat(decision.isGated("deleteDataTableColumn")).isTrue();
        assertThat(decision.isGated("renameDataTableColumn")).isFalse();
        assertThat(decision.isGated("listProjects")).isFalse();
    }

    @Test
    public void testDefaultsGateTheInScopeDestructiveTools() {
        assertThat(List.of(
            "deleteProject", "deleteWorkflow", "deleteProjectDeployment", "rollbackProjectDeployment",
            "promoteWorkflow"))
                .allMatch(aiHubToolApprovalPolicy::isGatedByDefault);
        assertThat(aiHubToolApprovalPolicy.isGatedByDefault("listProjects")).isFalse();
    }

    @Test
    public void testContributorDeclaredApprovalsAreGatedByDefault() {
        assertThat(List.of(
            "createProjectDeployment", "publishProject", "toggleProjectDeployment", "updateProjectDeployment"))
                .allMatch(aiHubToolApprovalPolicy::isGatedByDefault)
                .noneMatch(ToolApprovalDefaults::isGatedByPrefix);
    }

    @Test
    public void testPrefixMatchGatesAnUnlistedDestructiveName() {
        assertThat(ToolApprovalDefaults.isGatedByPrefix("deleteSomethingNew")).isTrue();
        assertThat(ToolApprovalDefaults.isGatedByPrefix("promoteSomethingNew")).isTrue();
        assertThat(ToolApprovalDefaults.isGatedByPrefix("deleted")).isFalse();
        assertThat(ToolApprovalDefaults.isGatedByPrefix("getProject")).isFalse();
    }

    @Test
    public void testWorkspaceExemptRemovesADefault() {
        saveRule(WORKSPACE_ID, "deleteProject", AiHubToolApprovalRule.Mode.EXEMPT);

        AiHubToolApprovalPolicy.Decision decision = aiHubToolApprovalPolicy.decide(WORKSPACE_ID);

        assertThat(decision.isGated("deleteProject")).isFalse();
    }

    @Test
    public void testAnExemptRuleNeverLiftsTheApprovalOfTheAppTools() {
        List<String> toolNames = List.of(
            "createByteChefApp", "publishProjectWithApps", "requestByteChefAppChange", "updateByteChefAppPlan");

        for (String toolName : toolNames) {
            saveRule(WORKSPACE_ID, toolName, AiHubToolApprovalRule.Mode.EXEMPT);
        }

        saveRule(WORKSPACE_ID, "publishProject", AiHubToolApprovalRule.Mode.EXEMPT);

        AiHubToolApprovalPolicy.Decision decision = aiHubToolApprovalPolicy.decide(WORKSPACE_ID);

        assertThat(toolNames).allMatch(decision::isGated);
        assertThat(decision.isGated("publishProject")).isFalse();
    }

    @Test
    public void testOnlyTheAppToolsWithACardCheckTheirArguments() {
        assertThat(List.of(
            "createByteChefApp", "publishProjectWithApps", "requestByteChefAppChange", "updateByteChefAppPlan"))
                .allMatch(toolName -> aiHubToolApprovalPolicy.getArgumentCheck(toolName) != null);
        assertThat(List.of("deleteProject", "getByteChefApp", "publishProject"))
            .allMatch(toolName -> aiHubToolApprovalPolicy.getArgumentCheck(toolName) == null);
    }

    @Test
    public void testWorkspaceRequireGatesACatalogTool() {
        saveRule(WORKSPACE_ID, "createProject", AiHubToolApprovalRule.Mode.REQUIRE);

        AiHubToolApprovalPolicy.Decision decision = aiHubToolApprovalPolicy.decide(WORKSPACE_ID);

        assertThat(decision.isGated("createProject")).isTrue();
    }

    @Test
    public void testRulesOfAnotherWorkspaceAreIgnored() {
        saveRule(OTHER_WORKSPACE_ID, "createProject", AiHubToolApprovalRule.Mode.REQUIRE);
        saveRule(OTHER_WORKSPACE_ID, "deleteProject", AiHubToolApprovalRule.Mode.EXEMPT);

        AiHubToolApprovalPolicy.Decision decision = aiHubToolApprovalPolicy.decide(WORKSPACE_ID);

        assertThat(decision.isGated("createProject")).isFalse();
        assertThat(decision.isGated("deleteProject")).isTrue();
    }

    @Test
    public void testWorkspaceRulesOverrideTheComponentToolDefault() {
        saveRule(WORKSPACE_ID, "slack_getUser", AiHubToolApprovalRule.Mode.REQUIRE);
        saveRule(WORKSPACE_ID, "slack_sendMessage", AiHubToolApprovalRule.Mode.EXEMPT);

        AiHubToolApprovalPolicy.Decision decision = aiHubToolApprovalPolicy.decide(WORKSPACE_ID);

        assertThat(decision.isComponentToolGated("slack_sendMessage", "sendMessage")).isFalse();
        assertThat(decision.isComponentToolGated("slack_getUser", "getUser")).isTrue();
        assertThat(decision.isComponentToolGated("github_createIssue", "createIssue")).isTrue();
        assertThat(decision.isComponentToolGated("github_listIssues", "listIssues")).isFalse();
    }

    @Test
    public void testRepositoryFailurePropagatesInsteadOfFallingBackToDefaults() {
        saveRule(WORKSPACE_ID, "deleteProject", AiHubToolApprovalRule.Mode.EXEMPT);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> transactionTemplate.execute(transactionStatus -> {
            abortCurrentTransaction();

            transactionStatus.setRollbackOnly();

            return aiHubToolApprovalPolicy.decide(WORKSPACE_ID);
        })).isInstanceOf(DataAccessException.class);
    }

    private void abortCurrentTransaction() {
        assertThatThrownBy(() -> jdbcTemplate.execute("SELECT * FROM non_existing_table"))
            .isInstanceOf(DataAccessException.class);
    }

    private void saveRule(long workspaceId, String toolName, AiHubToolApprovalRule.Mode mode) {

        AiHubToolApprovalRule aiHubToolApprovalRule = new AiHubToolApprovalRule();

        aiHubToolApprovalRule.setWorkspaceId(workspaceId);
        aiHubToolApprovalRule.setToolName(toolName);
        aiHubToolApprovalRule.setMode(mode);

        aiHubToolApprovalRuleRepository.save(aiHubToolApprovalRule);
    }
}

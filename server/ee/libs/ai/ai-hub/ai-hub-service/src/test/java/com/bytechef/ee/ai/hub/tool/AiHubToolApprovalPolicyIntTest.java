/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.ai.hub.config.AiHubAgentFixtures;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalDefaults;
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
    private AiHubToolApprovalRuleRepository ruleRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubToolApprovalPolicy policy;

    @BeforeEach
    public void beforeEach() {
        policy = new AiHubToolApprovalPolicy(
            AiHubAgentFixtures.withBuildWorkflow()
                .agentToolCallbackContributorProvider(),
            ruleRepository);
    }

    @AfterEach
    public void afterEach() {
        ruleRepository.deleteAll();
    }

    @Test
    public void testBuiltInDefaultsAreGatedWithNoRules() {
        AiHubToolApprovalPolicy.Decision decision = policy.decide(WORKSPACE_ID);

        assertThat(decision.isGated("deleteProject")).isTrue();
        assertThat(decision.isGated("dropDataTable")).isTrue();
        assertThat(decision.isGated("deleteKnowledgeBase")).isTrue();
        assertThat(decision.isGated("listProjects")).isFalse();
    }

    @Test
    public void testDefaultsGateTheInScopeDestructiveTools() {
        assertThat(List.of(
            "deleteProject", "deleteWorkflow", "deleteProjectDeployment", "rollbackProjectDeployment",
            "promoteWorkflow"))
                .allMatch(policy::isGatedByDefault);
        assertThat(policy.isGatedByDefault("listProjects")).isFalse();
    }

    @Test
    public void testContributorDeclaredApprovalsAreGatedByDefault() {
        assertThat(List.of(
            "createProjectDeployment", "publishProject", "toggleProjectDeployment", "updateProjectDeployment"))
                .allMatch(policy::isGatedByDefault)
                .noneMatch(AiHubToolApprovalDefaults::isGatedByPrefix);
    }

    @Test
    public void testPrefixMatchGatesAnUnlistedDestructiveName() {
        assertThat(AiHubToolApprovalDefaults.isGatedByPrefix("deleteSomethingNew")).isTrue();
        assertThat(AiHubToolApprovalDefaults.isGatedByPrefix("promoteSomethingNew")).isTrue();
        assertThat(AiHubToolApprovalDefaults.isGatedByPrefix("deleted")).isFalse();
        assertThat(AiHubToolApprovalDefaults.isGatedByPrefix("getProject")).isFalse();
    }

    @Test
    public void testWorkspaceExemptRemovesADefault() {
        saveRule(WORKSPACE_ID, "deleteProject", AiHubToolApprovalRule.Mode.EXEMPT);

        AiHubToolApprovalPolicy.Decision decision = policy.decide(WORKSPACE_ID);

        assertThat(decision.isGated("deleteProject")).isFalse();
    }

    @Test
    public void testWorkspaceRequireGatesACatalogTool() {
        saveRule(WORKSPACE_ID, "createProject", AiHubToolApprovalRule.Mode.REQUIRE);

        AiHubToolApprovalPolicy.Decision decision = policy.decide(WORKSPACE_ID);

        assertThat(decision.isGated("createProject")).isTrue();
    }

    @Test
    public void testRulesOfAnotherWorkspaceAreIgnored() {
        saveRule(OTHER_WORKSPACE_ID, "createProject", AiHubToolApprovalRule.Mode.REQUIRE);
        saveRule(OTHER_WORKSPACE_ID, "deleteProject", AiHubToolApprovalRule.Mode.EXEMPT);

        AiHubToolApprovalPolicy.Decision decision = policy.decide(WORKSPACE_ID);

        assertThat(decision.isGated("createProject")).isFalse();
        assertThat(decision.isGated("deleteProject")).isTrue();
    }

    @Test
    public void testWorkspaceRulesOverrideTheComponentToolDefault() {
        saveRule(WORKSPACE_ID, "slack_getUser", AiHubToolApprovalRule.Mode.REQUIRE);
        saveRule(WORKSPACE_ID, "slack_sendMessage", AiHubToolApprovalRule.Mode.EXEMPT);

        AiHubToolApprovalPolicy.Decision decision = policy.decide(WORKSPACE_ID);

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

            return policy.decide(WORKSPACE_ID);
        })).isInstanceOf(DataAccessException.class);
    }

    private void abortCurrentTransaction() {
        assertThatThrownBy(() -> jdbcTemplate.execute("SELECT * FROM non_existing_table"))
            .isInstanceOf(DataAccessException.class);
    }

    private void saveRule(long workspaceId, String toolName, AiHubToolApprovalRule.Mode mode) {

        AiHubToolApprovalRule rule = new AiHubToolApprovalRule();

        rule.setWorkspaceId(workspaceId);
        rule.setToolName(toolName);
        rule.setMode(mode);

        ruleRepository.save(rule);
    }
}

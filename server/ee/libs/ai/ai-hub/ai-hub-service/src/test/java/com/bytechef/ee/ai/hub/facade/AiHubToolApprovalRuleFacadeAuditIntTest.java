/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.config.AiHubAuditIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRuleRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubAuditIntTestConfiguration.class,
    properties = {
        "bytechef.audit.enabled=true", "bytechef.edition=ee",
        "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-audit-testint.xml"
    })
@Import({
    AiHubToolApprovalRuleFacadeAuditIntTest.AiHubToolApprovalRuleFacadeAuditIntTestConfiguration.class,
    PostgreSQLContainerConfiguration.class
})
@MockitoBean(types = AiHubChatService.class)
public class AiHubToolApprovalRuleFacadeAuditIntTest {

    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private AiHubToolApprovalRuleFacade aiHubToolApprovalRuleFacade;

    @Autowired
    private AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @BeforeEach
    public void beforeEach() {
        persistenceAuditEventRepository.deleteAll();

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "alice", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        aiHubToolApprovalRuleRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    public void testCreateRuleRecordsTheRule() {
        AiHubToolApprovalRule aiHubToolApprovalRule = aiHubToolApprovalRuleFacade.createRule(
            WORKSPACE_ID, " createProject ", AiHubToolApprovalRule.Mode.REQUIRE);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType())
            .isEqualTo(AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_RULE_CHANGED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("alice");
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("action", "created")
            .containsEntry("workspaceId", String.valueOf(WORKSPACE_ID))
            .containsEntry("ruleId", String.valueOf(aiHubToolApprovalRule.getId()))
            .containsEntry("toolName", "createProject")
            .containsEntry("mode", "REQUIRE")
            .doesNotContainKeys("dataError", "mapperError");
    }

    @Test
    public void testDeleteRuleRecordsTheDeletedRule() {
        AiHubToolApprovalRule aiHubToolApprovalRule = new AiHubToolApprovalRule();

        aiHubToolApprovalRule.setWorkspaceId(WORKSPACE_ID);
        aiHubToolApprovalRule.setToolName("deleteProject");
        aiHubToolApprovalRule.setMode(AiHubToolApprovalRule.Mode.EXEMPT);

        AiHubToolApprovalRule savedRule = aiHubToolApprovalRuleRepository.save(aiHubToolApprovalRule);

        aiHubToolApprovalRuleFacade.deleteRule(WORKSPACE_ID, savedRule.getId());

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType())
            .isEqualTo(AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_RULE_CHANGED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("action", "deleted")
            .containsEntry("workspaceId", String.valueOf(WORKSPACE_ID))
            .containsEntry("ruleId", String.valueOf(savedRule.getId()))
            .containsEntry("toolName", "deleteProject")
            .containsEntry("mode", "EXEMPT")
            .doesNotContainKeys("captureError", "dataError", "mapperError");
    }

    private PersistentAuditEvent findSingleEvent() {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }

    @Configuration
    static class AiHubToolApprovalRuleFacadeAuditIntTestConfiguration {

        @Bean
        AiHubToolApprovalRuleService
            aiHubToolApprovalRuleService(AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository) {
            return new AiHubToolApprovalRuleServiceImpl(aiHubToolApprovalRuleRepository);
        }

        @Bean
        AiHubToolApprovalRuleFacade aiHubToolApprovalRuleFacade(
            ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
            AiHubToolApprovalRuleService aiHubToolApprovalRuleService,
            AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository) {

            return new AiHubToolApprovalRuleFacadeImpl(
                new AiHubAgents(List.of()), globalToolCatalogProvider, aiHubToolApprovalRuleService,
                new AiHubToolApprovalPolicy(emptyAgentToolCallbackContributorProvider(),
                    aiHubToolApprovalRuleRepository));
        }

        @SuppressWarnings("unchecked")
        private static ObjectProvider<AgentToolCallbackContributor> emptyAgentToolCallbackContributorProvider() {
            return mock(ObjectProvider.class);
        }
    }
}

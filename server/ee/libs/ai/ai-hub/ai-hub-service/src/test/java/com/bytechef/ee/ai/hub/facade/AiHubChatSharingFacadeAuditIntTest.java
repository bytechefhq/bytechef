/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.config.AiHubAuditIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatParticipation;
import com.bytechef.ee.ai.hub.security.AiHubChatVisibilityPolicy;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleService;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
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
    AiHubChatSharingFacadeAuditIntTest.AiHubChatSharingFacadeAuditIntTestConfiguration.class,
    PostgreSQLContainerConfiguration.class
})
@MockitoBean(
    types = {
        AiHubChatAccessService.class, AiHubToolApprovalRuleService.class, ResourceGrantService.class,
        WorkspaceUserService.class
    })
public class AiHubChatSharingFacadeAuditIntTest {

    private static final long CHAT_ID = 42L;
    private static final long GUEST_USER_ID = 11L;
    private static final long OWNER_USER_ID = 10L;
    private static final long WORKSPACE_ID = 7L;

    @MockitoBean
    private AiHubChatService aiHubChatService;

    @Autowired
    private AiHubChatSharingFacade aiHubChatSharingFacade;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @MockitoBean
    private UserService userService;

    @Autowired
    private WorkspaceUserService workspaceUserService;

    @BeforeEach
    public void beforeEach() {
        persistenceAuditEventRepository.deleteAll();

        AiHubChat aiHubChat = new AiHubChat(OWNER_USER_ID);

        aiHubChat.setId(CHAT_ID);

        User user = new User();

        user.setId(OWNER_USER_ID);

        when(aiHubChatService.fetchChat(CHAT_ID)).thenReturn(Optional.of(aiHubChat));
        when(aiHubChatService.getChat(CHAT_ID, WORKSPACE_ID)).thenReturn(aiHubChat);
        when(userService.getCurrentUser()).thenReturn(user);
        when(workspaceUserService.isWorkspaceMember(GUEST_USER_ID, WORKSPACE_ID)).thenReturn(true);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken("alice", "n/a", List.of()));
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    public void testGrantChatAccessRecordsTheUser() {
        aiHubChatSharingFacade.grantChatAccess(WORKSPACE_ID, CHAT_ID, GUEST_USER_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(AiHubAuditEvents.AI_HUB_CHAT_ACCESS_GRANTED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("alice");
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("chatId", String.valueOf(CHAT_ID))
            .containsEntry("workspaceId", String.valueOf(WORKSPACE_ID))
            .containsEntry("targetUserId", String.valueOf(GUEST_USER_ID))
            .doesNotContainKeys("dataError", "mapperError");
    }

    @Test
    public void testRevokeChatAccessRecordsTheUser() {
        aiHubChatSharingFacade.revokeChatAccess(WORKSPACE_ID, CHAT_ID, GUEST_USER_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(AiHubAuditEvents.AI_HUB_CHAT_ACCESS_REVOKED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("chatId", String.valueOf(CHAT_ID))
            .containsEntry("targetUserId", String.valueOf(GUEST_USER_ID))
            .doesNotContainKeys("dataError", "mapperError");
    }

    @Test
    public void testSetChatVisibilityRecordsTheChange() {
        aiHubChatSharingFacade.setChatVisibility(
            WORKSPACE_ID, CHAT_ID, ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(AiHubAuditEvents.AI_HUB_CHAT_VISIBILITY_CHANGED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("chatId", String.valueOf(CHAT_ID))
            .containsEntry("workspaceId", String.valueOf(WORKSPACE_ID))
            .containsEntry("fromVisibility", "PRIVATE")
            .containsEntry("toVisibility", "WORKSPACE")
            .containsEntry("participation", "PARTICIPATE")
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
    static class AiHubChatSharingFacadeAuditIntTestConfiguration {

        @Bean
        AiHubChatSharingFacade aiHubChatSharingFacade(
            AiHubChatAccessService aiHubChatAccessService, AiHubChatService aiHubChatService,
            ResourceGrantService resourceGrantService, UserService userService,
            WorkspaceUserService workspaceUserService) {

            return new AiHubChatSharingFacadeImpl(
                aiHubChatAccessService, aiHubChatService, resourceGrantService,
                new ResourceVisibilityPolicyRegistry(List.of(new AiHubChatVisibilityPolicy())), userService,
                workspaceUserService);
        }
    }
}

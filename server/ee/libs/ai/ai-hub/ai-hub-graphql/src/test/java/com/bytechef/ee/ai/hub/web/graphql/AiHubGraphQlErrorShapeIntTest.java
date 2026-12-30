/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubChatTitleGenerator;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.agent.WorkflowChatRequestFollower;
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.exception.AiHubToolApprovalErrorType;
import com.bytechef.ee.ai.hub.facade.AiHubChatArtifactFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacadeImpl;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalFacade;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalRuleFacade;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.security.web.expression.PlatformUserSecurity;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = {
        AiHubChatArtifactGraphQlController.class, AiHubChatGraphQlController.class,
        AiHubChatArtifactFacadeImpl.class, AiHubChatFacadeImpl.class,
        AiHubGraphQlTestConfiguration.class,
        AiHubGraphQlErrorShapeIntTest.MethodSecurityConfiguration.class, AiHubToolApprovalGraphQlController.class,
        AiHubToolApprovalRuleGraphQlController.class, PlatformUserSecurity.class
    })
@GraphQlTest(
    controllers = {
        AiHubChatArtifactGraphQlController.class, AiHubChatGraphQlController.class,
        AiHubToolApprovalGraphQlController.class, AiHubToolApprovalRuleGraphQlController.class
    },
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class AiHubGraphQlErrorShapeIntTest {

    @MockitoBean
    private AiHubAgents aiHubAgents;

    @MockitoBean
    private AiHubChatArtifactService aiHubChatArtifactService;

    @MockitoBean
    private AiHubChatService aiHubChatService;

    @MockitoBean
    private AiHubChatStreamer aiHubChatStreamer;

    @MockitoBean
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private JsonMapper jsonMapper;

    @Autowired
    private PermissionService permissionService;

    @MockitoBean
    private AiHubChatTitleGenerator aiHubChatTitleGenerator;

    @MockitoBean
    private ProjectDeploymentFacade projectDeploymentFacade;

    @MockitoBean
    private PropertyService propertyService;

    @MockitoBean
    private WebhookBridgeAgent webhookBridgeAgent;

    @MockitoBean
    private WorkflowChatRequestFollower workflowChatRequestFollower;

    @MockitoBean
    private AiHubToolApprovalFacade aiHubToolApprovalFacade;

    @MockitoBean
    private AiHubToolApprovalRuleFacade aiHubToolApprovalRuleFacade;

    @MockitoBean
    private AiHubToolApprovalService aiHubToolApprovalService;

    @MockitoBean
    private UserService userService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void setUp() {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", "password", "ROLE_USER"));

        SecurityContextHolder.setContext(securityContext);

        User user = mock(User.class);

        when(user.getId()).thenReturn(10L);
        when(userService.getCurrentUser()).thenReturn(user);
        reset(permissionService);

        when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);
        when(permissionService.isResourceOwner(anyString(), anyLong())).thenReturn(true);
    }

    @Test
    void testMessagesOfAnotherUsersChatAreNotFoundWithNoData() {
        when(aiHubChatService.loadMessages(42L, 7L))
            .thenThrow(new NotFoundException("AiHubChat not found", AiHubChatErrorType.CHAT_NOT_FOUND));

        graphQlTester
            .document("query { aiHubChatMessages(workspaceId: 7, id: 42) { role content } }")
            .execute()
            .errors()
            .satisfy(errors -> {
                assertThat(errors)
                    .hasSize(1);
                assertThat(errors.get(0)
                    .getErrorType())
                        .hasToString("NOT_FOUND");
                assertThat(errors.get(0)
                    .getMessage())
                        .isEqualTo("AiHubChat not found");
            })
            .path("aiHubChatMessages")
            .pathDoesNotExist();
    }

    @Test
    void testCancelRunOnAnotherUsersChatIsNotFoundWithNoData() {
        when(aiHubChatService.cancelAiHubRun(42L, 7L, "run-1"))
            .thenThrow(new NotFoundException("AiHubChat not found", AiHubChatErrorType.CHAT_NOT_FOUND));

        graphQlTester
            .document("mutation { cancelAiHubRun(workspaceId: 7, id: 42, runId: \"run-1\") }")
            .execute()
            .errors()
            .satisfy(errors -> {
                assertThat(errors)
                    .hasSize(1);
                assertThat(errors.get(0)
                    .getErrorType())
                        .hasToString("NOT_FOUND");
            })
            .path("cancelAiHubRun")
            .pathDoesNotExist();
    }

    @Test
    void testMissingChatAndForeignChatProduceTheSameError() {
        when(aiHubChatService.loadMessages(1L, 7L))
            .thenThrow(new NotFoundException("AiHubChat not found", AiHubChatErrorType.CHAT_NOT_FOUND));
        when(aiHubChatService.loadMessages(2L, 7L))
            .thenThrow(new NotFoundException("AiHubChat not found", AiHubChatErrorType.CHAT_NOT_FOUND));

        String missing = firstErrorSignature("query { aiHubChatMessages(workspaceId: 7, id: 1) { role } }");
        String foreign = firstErrorSignature("query { aiHubChatMessages(workspaceId: 7, id: 2) { role } }");

        assertThat(missing)
            .isEqualTo(foreign);
    }

    @Test
    void testChatWithoutTheViewScopeIsForbiddenWithNoData() {
        when(permissionService.hasResourceScope(42L, "AiHubChat", "AI_HUB_VIEW")).thenReturn(false);

        graphQlTester
            .document("query { aiHubChatMessages(workspaceId: 99, id: 42) { role } }")
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors.get(0)
                .getErrorType())
                    .hasToString("FORBIDDEN"))
            .path("aiHubChatMessages")
            .pathDoesNotExist();
    }

    @Test
    void testExpiredApprovalIsAConflict() {
        when(aiHubToolApprovalFacade.resolve(anyLong(), anyLong(), anyBoolean(),
            any()))
                .thenThrow(
                    new ConflictException("Approval has expired", AiHubToolApprovalErrorType.TOOL_APPROVAL_EXPIRED));

        graphQlTester
            .document(
                "mutation { resolveAiHubToolApproval(workspaceId: 7, approvalId: 5, approved: true) " +
                    "{ runId } }")
            .execute()
            .errors()
            .satisfy(errors -> {
                assertThat(errors.get(0)
                    .getErrorType())
                        .hasToString("CONFLICT");
                assertThat(errors.get(0)
                    .getMessage())
                        .isEqualTo("Approval has expired");
            });
    }

    @Test
    void testDeletingANonReferenceArtifactIsABadRequest() {
        doThrow(new IllegalArgumentException("Only reference artifacts can be deleted"))
            .when(aiHubChatArtifactService)
            .delete(5L, 7L);

        graphQlTester
            .document(
                "mutation { deleteAiHubChatArtifact(input: {workspaceId: 7, artifactId: 5}) }")
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors.get(0)
                .getErrorType())
                    .hasToString("BAD_REQUEST"));
    }

    @Test
    void testDeletingAnArtifactWithoutTheViewScopeIsForbidden() {
        when(permissionService.hasResourceScope(5L, "AiHubChatArtifact", "AI_HUB_VIEW")).thenReturn(false);

        graphQlTester
            .document("mutation { deleteAiHubChatArtifact(input: {workspaceId: 99, artifactId: 5}) }")
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors.get(0)
                .getErrorType())
                    .hasToString("FORBIDDEN"));

        verifyNoInteractions(aiHubChatArtifactService);
    }

    private String firstErrorSignature(String document) {
        String[] signature = new String[1];

        graphQlTester.document(document)
            .execute()
            .errors()
            .satisfy(errors -> signature[0] = errors.get(0)
                .getErrorType() + "|"
                + errors.get(0)
                    .getMessage()
                + "|" + errors.get(0)
                    .getExtensions());

        return signature[0];
    }

    @Configuration
    @EnableMethodSecurity
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    static class MethodSecurityConfiguration {

        @Bean
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }
    }
}

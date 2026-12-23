/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalFacade;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalFacade.Resolution;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGateToolCallback;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.AppPublishReviewFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.configuration.facade.WorkspaceUserFacade;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    properties = {
        "bytechef.ai.copilot.enabled=true", "spring.quartz.scheduler-name=byteChefAppPublishApprovalScheduler"
    })
@Import({
    PostgreSQLContainerConfiguration.class, ServerApplicationIntTest.ServerApplicationIntTestConfiguration.class
})
class ByteChefAppPublishApprovalIntTest {

    private static final String PUBLISH_TOOL_NAME = "publishProjectWithApps";
    private static final String UPDATE_PLAN_TOOL_NAME = "updateByteChefAppPlan";

    @Autowired
    private AiHubAgents aiHubAgents;

    @Autowired
    private AiHubChatFacade aiHubChatFacade;

    @Autowired
    private AiHubSessionMemory aiHubSessionMemory;

    @Autowired
    private AiHubToolApprovalFacade aiHubToolApprovalFacade;

    @Autowired
    private AiHubToolApprovalService aiHubToolApprovalService;

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppPublishReviewFacade appPublishReviewFacade;

    @Autowired
    private AuthorityService authorityService;

    @Autowired
    private ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @Autowired
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceUserFacade workspaceUserFacade;

    private User admin;
    private long appId;
    private long projectId;
    private String unreadKey;

    @BeforeEach
    void beforeEach() {
        admin = createUser("admin", AuthorityConstants.ADMIN, WorkspaceRole.ADMIN);

        authenticate(admin, AuthorityConstants.ADMIN);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            Workspace.DEFAULT_WORKSPACE_ID,
            new ByteChefAppPlanDTO(
                "Approval " + UUID.randomUUID(), null, null, List.of("A greeting"), List.of(), List.of()));

        appId = state.appId();
        projectId = state.projectId();

        byteChefAppSourceFacade.saveSource(
            appId, "export default function App() { return <p>Hello</p>; }", state.acceptedSourceSha256());

        assertThat(appPublishReviewFacade.review(projectId)).singleElement()
            .satisfies(review -> assertThat(review.state()).isEqualTo(AppPublishReviewDTO.State.SOURCE_UNREAD))
            .satisfies(review -> unreadKey = Objects.requireNonNull(review.contentKey()));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testApprovalOfAPersonWhoMayNotManageAppsPublishesNothing() {
        User editor = createUser("editor", AuthorityConstants.USER, WorkspaceRole.EDITOR);

        authenticate(editor, AuthorityConstants.USER);

        AiHubToolApproval aiHubToolApproval = approvePublish(editor);

        assertThat(aiHubToolApproval.getDecidedByUserId()).isEqualTo(editor.getId());
        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(aiHubToolApproval.getExecutionError()).contains(
            "Nobody has read the accepted source", "permission to manage the app");

        authenticate(admin, AuthorityConstants.ADMIN);

        assertThat(getDraftProjectVersion()).isEqualTo(1);
        assertThat(isSourceUnread()).isTrue();
    }

    @Test
    void testApprovalOfAPersonWhoMayManageAppsPublishes() {
        AiHubToolApproval aiHubToolApproval = approvePublish(admin);

        assertThat(aiHubToolApproval.getExecutionError()).isNull();
        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(getDraftProjectVersion()).isEqualTo(2);
        assertThat(isSourceUnread()).isFalse();
    }

    @Test
    void testApprovalOfAPlanThatStartedFromAnOlderOneIsRefused() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        ByteChefAppPlanDTO plan = state.plan();

        String arguments = JsonUtils.write(
            Map.of(
                "appId", appId, "expectedPlanSha256", state.planSha256(), "plan",
                Map.of("name", plan.name(), "screens", List.of("Another greeting"))));

        AiHubToolApproval aiHubToolApproval = approve(
            admin, UPDATE_PLAN_TOOL_NAME, arguments,
            () -> appFacade.updateApp(appId, null, "Changed by a person", null, null));

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.getState(appId);

        ByteChefAppPlanDTO changedPlan = changedState.plan();

        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(aiHubToolApproval.getExecutionError()).contains(
            "The app was changed since its plan was read", "getByteChefApp");
        assertThat(changedPlan.description()).isEqualTo("Changed by a person");
        assertThat(changedPlan.screens()).containsExactly("A greeting");
    }

    private AiHubToolApproval approvePublish(User user) {
        String arguments = JsonUtils.write(
            Map.of("projectId", projectId, "contentKeys", List.of(), "unreadKeys", List.of(unreadKey)));

        return approve(user, PUBLISH_TOOL_NAME, arguments, () -> assertThat(getDraftProjectVersion()).isEqualTo(1));
    }

    private AiHubToolApproval approve(
        User user, String toolName, String arguments, Runnable whilePendingRunnable) {

        String threadId = "thread-" + UUID.randomUUID();

        AiHubChat aiHubChat = aiHubChatFacade.createChat(
            Workspace.DEFAULT_WORKSPACE_ID, Environment.DEVELOPMENT.ordinal(), threadId);

        long chatId = Objects.requireNonNull(aiHubChat.getId());

        ToolCallback toolCallback = getToolCallback(toolName);

        assertThat(toolCallback.call(arguments, createToolContext(user, threadId)))
            .contains(AiHubApprovalGateToolCallback.ENVELOPE_KIND);

        List<AiHubToolApproval> aiHubToolApprovals = aiHubToolApprovalService.list(chatId);

        assertThat(aiHubToolApprovals).singleElement()
            .satisfies(
                pendingApproval -> assertThat(pendingApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING));

        whilePendingRunnable.run();

        AiHubToolApproval pendingApproval = aiHubToolApprovals.getFirst();

        long approvalId = Objects.requireNonNull(pendingApproval.getId());

        recordToolCall(threadId, toolName, arguments);
        aiHubToolApprovalService.recordToolCallId(chatId, approvalId, "call-tool");

        Resolution resolution = aiHubToolApprovalFacade.resolve(
            Workspace.DEFAULT_WORKSPACE_ID, approvalId, true, null);

        return resolution.approval();
    }

    private static void authenticate(User user, String authorityName) {
        SecurityContextHolder.getContext()
            .setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                    user.getLogin(), null, List.of(new SimpleGrantedAuthority(authorityName))));
    }

    private static ToolContext createToolContext(User user, String threadId) {
        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(Workspace.DEFAULT_WORKSPACE_ID)
            .userId(Objects.requireNonNull(user.getId()))
            .environmentId((long) Environment.DEVELOPMENT.ordinal())
            .conversationId(threadId)
            .tenantId(TenantContext.getCurrentTenantId())
            .build();

        Map<String, Object> toolContext = new HashMap<>(agentToolInvocationContext.toToolContext());

        toolContext.put(AiHubApprovalGateToolCallback.TOOL_CONTEXT_MODE_KEY, Mode.BUILD.name());

        return new ToolContext(toolContext);
    }

    private User createUser(String loginPrefix, String authorityName, WorkspaceRole workspaceRole) {
        String login = (loginPrefix + "-" + UUID.randomUUID()).toLowerCase(Locale.ENGLISH);

        Set<Authority> authorities = authorityService.getAuthorities()
            .stream()
            .filter(
                authority -> List.of(authorityName, AuthorityConstants.USER)
                    .contains(authority.getName()))
            .collect(Collectors.toSet());

        User user = new User();

        user.setActivated(true);
        user.setAuthorities(authorities);
        user.setEmail(login + "@example.com");
        user.setFirstName(loginPrefix);
        user.setLangKey("en");
        user.setLastName("Tester");
        user.setLogin(login);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID()
            .toString()));

        userService.save(user);

        User savedUser = userService.getUser(login);

        authenticate(savedUser, AuthorityConstants.ADMIN);

        workspaceUserFacade.addWorkspaceUser(
            Objects.requireNonNull(savedUser.getId()), Workspace.DEFAULT_WORKSPACE_ID, workspaceRole, null);

        return savedUser;
    }

    private int getDraftProjectVersion() {
        ProjectDTO project = projectFacade.getProject(projectId);

        return project.lastProjectVersion();
    }

    private ToolCallback getToolCallback(String toolName) {
        AiHubSpringAIAgent aiHubSpringAIAgent = aiHubAgents.get(Mode.BUILD);

        return aiHubSpringAIAgent.getToolCallbacks()
            .stream()
            .filter(
                toolCallback -> toolName.equals(
                    toolCallback.getToolDefinition()
                        .name()))
            .findFirst()
            .orElseThrow();
    }

    private boolean isSourceUnread() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        return state.sourceUnread();
    }

    private void recordToolCall(String threadId, String toolName, String arguments) {
        SessionService sessionService = aiHubSessionMemory.sessionService();

        sessionService.create(
            CreateSessionRequest.builder()
                .id(threadId)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());

        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new ToolCall("call-tool", "function", toolName, arguments)))
            .build();

        sessionService.appendEvent(
            SessionEvent.builder()
                .sessionId(threadId)
                .message(assistantMessage)
                .build());
    }
}

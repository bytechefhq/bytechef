/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Approval;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Block;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Kind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Tool;
import com.bytechef.ee.automation.app.dto.AppAgentDTO;
import com.bytechef.ee.automation.app.dto.AppBindableAgentDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.facade.AppAgentFacade;
import com.bytechef.ee.automation.app.facade.AppConfirmedNeedsFacade;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = AppGraphQlTestConfiguration.class, properties = "bytechef.edition=ee")
class AppAgentGraphQlControllerIntTest {

    private static final String AGENT_FIELDS = """
        key projectUuid projectName workflowUuid projectDeploymentId usedAsWorkflow
        abilities {
            state source label chatMemory mayAskByItself notesAndSkillChangesOff rulesRead
            tools { kind label componentName name approval block viaAgent depth state }
        }
        """;
    private static final UUID PROJECT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001");
    private static final String WORKFLOW_UUID = "2b6a1c3d-58a4-4c1f-9a4d-1f1c2d3e4f51";

    @MockitoBean
    private AppAgentFacade appAgentFacade;

    @MockitoBean
    private AppConfirmedNeedsFacade appConfirmedNeedsFacade;

    @MockitoBean
    private AppDeploymentFacade appDeploymentFacade;

    @MockitoBean
    private AppDraftFacade appDraftFacade;

    @Autowired
    private ExecutionGraphQlServiceTester graphQlTester;

    @BeforeEach
    void beforeEach() {
        authenticate(WORKSPACE_ADMIN);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testAppAgents() {
        when(appAgentFacade.getAppAgents(10L)).thenReturn(List.of(newAppAgent()));

        assertAgent(execute("query { appAgents(appId: \"10\") { " + AGENT_FIELDS + " } }"), "appAgents[0]");
    }

    @Test
    void testAppInstanceAgents() {
        when(appAgentFacade.getAppInstanceAgents(30L)).thenReturn(List.of(newAppAgent()));

        assertAgent(
            execute("query { appInstanceAgents(appInstanceId: \"30\") { " + AGENT_FIELDS + " } }"),
            "appInstanceAgents[0]");
    }

    @Test
    void testAppInstanceAgentsOfAVersionWithChosenDeployments() {
        AppNeedChoices choices = new AppNeedChoices(
            Map.of(), Map.of(), Map.of("ask", 12L), Map.of(), Map.of("helper", 11L));

        when(appAgentFacade.getAppInstanceAgents(30L, 5, choices)).thenReturn(List.of(newAppAgent()));

        assertAgent(
            execute("""
                query {
                    appInstanceAgents(
                        appInstanceId: "30", projectVersion: 5,
                        choices: {projectDeployments: [{key: "ask", id: "12"}], agents: [{key: "helper", id: "11"}]}) {
                """ + AGENT_FIELDS + " } }"),
            "appInstanceAgents[0]");

        execute("query { appInstanceAgents(appInstanceId: \"30\", projectVersion: 5) { key } }");

        verify(appAgentFacade).getAppInstanceAgents(30L, 5, AppNeedChoices.empty());
    }

    @Test
    void testAHiddenAgentHasOnlyItsLabel() {
        when(appAgentFacade.getAppAgents(10L)).thenReturn(
            List.of(
                new AppAgentDTO(
                    "helper", PROJECT_UUID, null, WORKFLOW_UUID, null, false,
                    AppAgentAbilitiesDTO.hidden("Order helper"))));

        GraphQlTester.Response response = execute("query { appAgents(appId: \"10\") { " + AGENT_FIELDS + " } }");

        assertValue(response, "appAgents[0].abilities.state", "HIDDEN");
        assertValue(response, "appAgents[0].abilities.label", "Order helper");

        response.path("appAgents[0].projectName")
            .valueIsNull()
            .path("appAgents[0].abilities.source")
            .valueIsNull()
            .path("appAgents[0].abilities.tools")
            .entityList(Object.class)
            .hasSize(0);
    }

    @Test
    void testAppAgentsThatAreNotSavedYet() {
        when(appAgentFacade.getAppAgents(
            10L, Map.of("helper", new AgentNeed(PROJECT_UUID, WORKFLOW_UUID, null)))).thenReturn(
                List.of(newAppAgent()));

        assertAgent(
            execute(
                "query { appAgents(appId: \"10\", agents: [{key: \"helper\", projectUuid: \"" + PROJECT_UUID +
                    "\", workflowUuid: \"" + WORKFLOW_UUID + "\"}]) { " + AGENT_FIELDS + " } }"),
            "appAgents[0]");
    }

    @Test
    void testAppBindableAgents() {
        when(appAgentFacade.getBindableAgents(30L)).thenReturn(
            List.of(
                new AppBindableAgentDTO(
                    11L, "Shop live", 3L, PROJECT_UUID.toString(), "Shop", WORKFLOW_UUID, "Order helper")));

        GraphQlTester.Response response = execute("""
            query {
                appBindableAgents(appInstanceId: "30") {
                    projectDeploymentId projectDeploymentName projectId projectUuid projectName workflowUuid label
                }
            }
            """);

        assertValue(response, "appBindableAgents[0].projectDeploymentId", "11");
        assertValue(response, "appBindableAgents[0].projectDeploymentName", "Shop live");
        assertValue(response, "appBindableAgents[0].projectId", "3");
        assertValue(response, "appBindableAgents[0].projectUuid", PROJECT_UUID.toString());
        assertValue(response, "appBindableAgents[0].projectName", "Shop");
        assertValue(response, "appBindableAgents[0].workflowUuid", WORKFLOW_UUID);
        assertValue(response, "appBindableAgents[0].label", "Order helper");
    }

    @Test
    void testWorkspaceAppAgents() {
        when(appAgentFacade.getWorkspaceAgents(1L, 3L)).thenReturn(
            List.of(
                new AppBindableAgentDTO(
                    null, null, 3L, PROJECT_UUID.toString(), "Shop", WORKFLOW_UUID, "Order helper")));

        GraphQlTester.Response response = execute("""
            query {
                workspaceAppAgents(workspaceId: "1", projectId: "3") {
                    projectId projectUuid projectName workflowUuid label
                }
            }
            """);

        assertValue(response, "workspaceAppAgents[0].projectId", "3");
        assertValue(response, "workspaceAppAgents[0].projectUuid", PROJECT_UUID.toString());
        assertValue(response, "workspaceAppAgents[0].projectName", "Shop");
        assertValue(response, "workspaceAppAgents[0].workflowUuid", WORKFLOW_UUID);
        assertValue(response, "workspaceAppAgents[0].label", "Order helper");

        execute("query { workspaceAppAgents(workspaceId: \"1\") { label } }");

        verify(appAgentFacade).getWorkspaceAgents(1L, null);
    }

    @Test
    void testUpdateAppNeedsWritesAndReadsAnAgent() {
        when(appDraftFacade.updateNeeds(eq(10L), any(AppNeeds.class))).thenReturn(
            newAppDraft(newAgentNeeds("Order helper")));

        GraphQlTester.Response response = execute(
            updateNeedsDocument(
                "agents: [{key: \"helper\", projectUuid: \"%s\", workflowUuid: \"%s\"}]".formatted(
                    PROJECT_UUID, WORKFLOW_UUID)));

        verify(appDraftFacade).updateNeeds(10L, newAgentNeeds(null));

        assertValue(response, "updateAppNeeds.needs.agents[0].key", "helper");
        assertValue(response, "updateAppNeeds.needs.agents[0].projectUuid", PROJECT_UUID.toString());
        assertValue(response, "updateAppNeeds.needs.agents[0].workflowUuid", WORKFLOW_UUID);
        assertValue(response, "updateAppNeeds.needs.agents[0].label", "Order helper");
    }

    @Test
    void testUpdateAppNeedsWithoutAgentsIsRefused() {
        graphQlTester.document(updateNeedsDocument(""))
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors).singleElement()
                .satisfies(error -> {
                    assertThat(error.getErrorType()).isEqualTo(graphql.ErrorType.ValidationError);
                    assertThat(error.getMessage()).contains("missing required fields", "agents");
                }));

        verifyNoInteractions(appDraftFacade);
    }

    @Test
    void testUpdateAppNeedsWithAnEmptyListRemovesTheAgents() {
        when(appDraftFacade.updateNeeds(eq(10L), any(AppNeeds.class))).thenReturn(newAppDraft(AppNeeds.empty()));

        execute(updateNeedsDocument("agents: []"));

        verify(appDraftFacade).updateNeeds(10L, AppNeeds.empty());
    }

    @Test
    void testUpdateAppNeedsRefusesAnAgentKeyListedTwice() {
        String agent = "{key: \"helper\", projectUuid: \"%s\", workflowUuid: \"%s\"}".formatted(
            PROJECT_UUID, WORKFLOW_UUID);

        graphQlTester.document(updateNeedsDocument("agents: [%s, %s]".formatted(agent, agent)))
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors).singleElement()
                .extracting(ResponseError::getMessage)
                .asString()
                .contains("'helper' is listed more than once"));

        verifyNoInteractions(appDraftFacade);
    }

    @Test
    void testConfirmAppNeedsPassesTheChoiceOfAnAgent() {
        when(appConfirmedNeedsFacade.confirm(anyLong(), anyInt(), any())).thenReturn(newConfirmedNeeds());

        GraphQlTester.Response response = execute(
            """
                mutation {
                    confirmAppNeeds(appInstanceId: "30", projectVersion: 1, choices: {agents: [{key: "helper", id: "12"}]}) {
                        needs { kind key fillingId }
                    }
                }
                """);

        ArgumentCaptor<AppNeedChoices> choicesCaptor = ArgumentCaptor.forClass(AppNeedChoices.class);

        verify(appConfirmedNeedsFacade).confirm(eq(30L), eq(1), choicesCaptor.capture());

        assertThat(choicesCaptor.getValue()).isEqualTo(
            new AppNeedChoices(Map.of(), Map.of(), Map.of(), Map.of(), Map.of("helper", 12L)));
        assertValue(response, "confirmAppNeeds.needs[0].kind", "AGENT");
        assertValue(response, "confirmAppNeeds.needs[0].fillingId", "12");
    }

    @Test
    void testWithdrawAppNeedOfAnAgent() {
        when(appConfirmedNeedsFacade.withdraw(anyLong(), anyString(), anyString(), anyString()))
            .thenReturn(newConfirmedNeeds());

        execute("""
            mutation {
                withdrawAppNeed(appInstanceId: "30", kind: AGENT, key: "helper", needHash: "need-hash") {
                    appInstanceId
                }
            }
            """);

        verify(appConfirmedNeedsFacade).withdraw(30L, "agent", "helper", "need-hash");
    }

    @Test
    void testAppVersionsNamesTheAgentsAVersionNeeds() {
        when(appDeploymentFacade.getAppVersions(10L)).thenReturn(
            List.of(
                new AppVersionDTO(71L, 10L, 2, null, null, newAgentNeeds("Order helper"), "alice", null)));

        GraphQlTester.Response response = execute(
            "query { appVersions(appId: \"10\") { neededAgents { key projectUuid workflowUuid label } } }");

        assertValue(response, "appVersions[0].neededAgents[0].key", "helper");
        assertValue(response, "appVersions[0].neededAgents[0].projectUuid", PROJECT_UUID.toString());
        assertValue(response, "appVersions[0].neededAgents[0].workflowUuid", WORKFLOW_UUID);
        assertValue(response, "appVersions[0].neededAgents[0].label", "Order helper");
    }

    @Test
    void testTheSchemaKnowsEveryValue() {
        assertEnumValues("AppPublishReviewState", AppPublishReviewDTO.State.values());
        assertEnumValues("AppAgentApproval", Approval.values());
        assertEnumValues("AppAgentBlock", Block.values());
        assertEnumValues("AppAgentSource", Source.values());
        assertEnumValues("AppAgentState", State.values());
        assertEnumValues("AppAgentToolKind", Kind.values());
    }

    private static void assertAgent(GraphQlTester.Response response, String path) {
        assertValue(response, path + ".key", "helper");
        assertValue(response, path + ".projectUuid", PROJECT_UUID.toString());
        assertValue(response, path + ".projectName", "Shop");
        assertValue(response, path + ".workflowUuid", WORKFLOW_UUID);
        assertValue(response, path + ".projectDeploymentId", "11");
        assertValue(response, path + ".usedAsWorkflow", "true");
        assertValue(response, path + ".abilities.state", "AVAILABLE");
        assertValue(response, path + ".abilities.source", "DEPLOYED");
        assertValue(response, path + ".abilities.label", "Order helper");
        assertValue(response, path + ".abilities.chatMemory", "true");
        assertValue(response, path + ".abilities.mayAskByItself", "false");
        assertValue(response, path + ".abilities.notesAndSkillChangesOff", "true");
        assertValue(response, path + ".abilities.rulesRead", "false");
        assertValue(response, path + ".abilities.tools[0].kind", "TOOL");
        assertValue(response, path + ".abilities.tools[0].label", "Slack: Send message");
        assertValue(response, path + ".abilities.tools[0].componentName", "slack");
        assertValue(response, path + ".abilities.tools[0].name", "sendMessage");
        assertValue(response, path + ".abilities.tools[0].approval", "MAY_ASK");
        assertValue(response, path + ".abilities.tools[0].block", "MAY");
        assertValue(response, path + ".abilities.tools[0].viaAgent", "Researcher");
        response.path(path + ".abilities.tools[0].depth")
            .entity(Integer.class)
            .isEqualTo(1);
        assertValue(response, path + ".abilities.tools[0].state", "AVAILABLE");
    }

    private void assertEnumValues(String typeName, Enum<?>[] values) {
        execute("query { __type(name: \"%s\") { enumValues { name } } }".formatted(typeName))
            .path("__type.enumValues[*].name")
            .entityList(String.class)
            .satisfies(names -> assertThat(names).containsExactlyInAnyOrderElementsOf(
                Stream.of(values)
                    .map(Enum::name)
                    .toList()));
    }

    private static void assertValue(GraphQlTester.Response response, String path, String value) {
        response.path(path)
            .entity(Object.class)
            .satisfies(actual -> assertThat(String.valueOf(actual)).isEqualTo(value));
    }

    private GraphQlTester.Response execute(String document) {
        GraphQlTester.Response response = graphQlTester.document(document)
            .execute();

        response.errors()
            .verify();

        return response;
    }

    private static AppNeeds newAgentNeeds(String label) {
        return new AppNeeds(
            Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of("helper", new AgentNeed(PROJECT_UUID, WORKFLOW_UUID, label)));
    }

    private static AppAgentDTO newAppAgent() {
        return new AppAgentDTO(
            "helper", PROJECT_UUID, "Shop", WORKFLOW_UUID, 11L, true,
            new AppAgentAbilitiesDTO(
                State.AVAILABLE, Source.DEPLOYED, "Order helper", true, false, true, false,
                List.of(
                    new Tool(
                        Kind.TOOL, "Slack: Send message", "slack", "sendMessage", Approval.MAY_ASK, Block.MAY,
                        "Researcher", 1, State.AVAILABLE))));
    }

    private static AppDraftDTO newAppDraft(AppNeeds needs) {
        return new AppDraftDTO(
            10L, AppKind.STANDALONE, false, null, needs, "needs-hash", "full-needs-hash", false, null, null,
            "accepted-needs-hash", null, false,
            null, false, null, null, null, null);
    }

    private static ConfirmedNeedsDTO newConfirmedNeeds() {
        return new ConfirmedNeedsDTO(
            30L,
            List.of(
                new ConfirmedNeedDTO(
                    "agent", "helper", "need-hash", Map.of("workflowUuid", WORKFLOW_UUID), 12L, true, false, List.of(),
                    List.of())));
    }

    private static String updateNeedsDocument(String agents) {
        return """
            mutation { \
                updateAppNeeds( \
                    appId: "10", needs: {workflows: [], tables: [], connections: [], apiCollections: [], %s}) { \
                    needs { agents { key projectUuid workflowUuid label } } \
                } \
            } \
            """.formatted(agents);
    }
}

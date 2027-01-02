/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.DEVELOPMENT_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.EDITOR;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PROJECT;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_A;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.stubTenant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanNamesDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanNamesDTO.PlannedAgentName;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlanLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlannedAgentReview;
import com.bytechef.ee.automation.app.dto.ByteChefAppPublishSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = AppGraphQlTestConfiguration.class, properties = "bytechef.edition=ee")
class ByteChefAppBuilderGraphQlControllerIntTest {

    private static final AppAgentAbilitiesDTO ABILITIES = new AppAgentAbilitiesDTO(
        State.AVAILABLE, Source.DRAFT, "Order helper", true, false, false, true, List.of());

    private static final Map<String, Object> ABILITIES_DATA = Map.of(
        "state", "AVAILABLE", "source", "DRAFT", "label", "Order helper", "tools", List.of());

    private static final ByteChefAppPlanDTO PLAN = new ByteChefAppPlanDTO(
        "Requests", "Asks for equipment", null, List.of("List of requests"),
        List.of(
            new PlannedTable(
                "requests", null, "requests", List.of(new PlannedColumn("title", ColumnType.STRING)), List.of(),
                Set.of(AppDataTableOperation.READ), null, List.of(), Map.of(),
                Map.of("customer", new PlannedLink(5L, List.of("name"), null)))),
        List.of(new PlannedWorkflow("notify", "Tells the manager", null, null)),
        List.of(new PlannedAgent("helper", "agent-uuid", 9L)));

    private static final Map<String, Object> PLAN_INPUT = Map.of(
        "name", "Requests", "description", "Asks for equipment", "screens", List.of("List of requests"), "tables",
        List.of(
            Map.of(
                "key", "requests", "newTableName", "requests", "newColumns",
                List.of(Map.of("name", "title", "type", "STRING")), "operations", List.of("READ"), "links",
                Map.of("customer", Map.of("dataTableId", "5", "columns", List.of("name"))))),
        "workflows", List.of(Map.of("key", "notify", "purpose", "Tells the manager")), "agents",
        List.of(Map.of("key", "helper", "workflowUuid", "agent-uuid", "projectDeploymentId", "9")));

    private static final String NAMES_DOCUMENT = """
        query($workspaceId: ID!, $appId: ID, $plan: Map!) {
            byteChefAppPlanNames(workspaceId: $workspaceId, appId: $appId, plan: $plan) {
                appName
                projectId
                projectName
                tableNames
                workflowNames
                agents {
                    key
                    label
                    projectName
                }
            }
        }
        """;

    private static final String REVIEW_DOCUMENT = """
        query($workspaceId: ID!, $appId: ID, $plan: Map!, $expectedPlanSha256: String) {
            byteChefAppPlanReview(
                workspaceId: $workspaceId, appId: $appId, plan: $plan, expectedPlanSha256: $expectedPlanSha256
            ) {
                problems projectName tableNames fileColumnNames workflowNames triggeredWorkflowNames changes
                builtWorkflowKeys planPublishOpen planDeploymentOpen
                links { key column tableName columns labelColumn writable blocksDeletes }
                agents { key projectName abilities { state source label tools { label } } }
            }
        }""";

    private static final String PUBLISH_SOURCE_DOCUMENT = """
        query($appId: ID!) {
            byteChefAppPublishSource(appId: $appId) {
                appId appName publishedProjectVersion publishedSource publishedSourceMissing
                acceptedSource acceptedSha256
                publishedNeeds { tables { key } }
                acceptedNeeds { tables { key columns { name type } operations } }
                contentKey
            }
        }""";

    private static final String STATE_DOCUMENT = """
        query($appId: ID!) {
            byteChefAppBuilderState(appId: $appId) {
                appId previewInstanceId projectId name plan planSha256 pendingWorkflowKeys
                tables {
                    key tableName columns { name type } operations ownerColumn writableColumns serverSetColumns
                    links { column tableName columns { name type } labelColumn }
                }
                workflows { key name inputSchema outputSchema }
                missingNeeds draftAccepted needsAccepted acceptedSourceSha256 sourceUnread sourceUndoable
                workflowsDeployed planPublishOpen planDeploymentOpen
                neededAgents { key abilities { state source label tools { label } } }
            }
        }""";

    private static final String UNDO_DOCUMENT = """
        mutation($appId: ID!, $expectedSha256: String!) {
            undoByteChefAppSource(appId: $appId, expectedSha256: $expectedSha256)
        }""";

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
        new ParameterizedTypeReference<>() {};

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @MockitoSpyBean
    private ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @MockitoSpyBean
    private ByteChefAppPublishFacade byteChefAppPublishFacade;

    @MockitoSpyBean
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ExecutionGraphQlServiceTester graphQlTester;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    @BeforeEach
    void beforeEach() {
        stubTenant(
            appInstanceService, appService, connectionService, projectRepository, projectService, userService,
            workspaceConnectionRepository, workspaceUserRepository);

        authenticate(WORKSPACE_ADMIN);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testPlanReviewOfANewApp() {
        ByteChefAppPlanReviewDTO planReview = new ByteChefAppPlanReviewDTO(
            List.of("The app needs a table"), null, Map.of("requests", "requests"),
            Map.of("requests", List.of("photo")), Map.of("notify", "Notify"), Map.of("requests", List.of("Audit")),
            List.of(), List.of(), false, false,
            List.of(
                new PlanLink("requests", "customer", "customers", List.of("name"), "name", true, false)),
            List.of(new PlannedAgentReview("helper", "Office", ABILITIES)));

        doReturn(planReview).when(getTarget(byteChefAppBuilderFacade))
            .reviewNewPlan(anyLong(), any());

        Map<String, Object> data = execute(
            REVIEW_DOCUMENT, Map.of("workspaceId", WORKSPACE_A, "plan", PLAN_INPUT)).path("byteChefAppPlanReview")
                .entity(MAP_TYPE)
                .get();

        assertThat(data).containsEntry("problems", List.of("The app needs a table"))
            .containsEntry("projectName", null)
            .containsEntry("tableNames", Map.of("requests", "requests"))
            .containsEntry("fileColumnNames", Map.of("requests", List.of("photo")))
            .containsEntry("workflowNames", Map.of("notify", "Notify"))
            .containsEntry("triggeredWorkflowNames", Map.of("requests", List.of("Audit")))
            .containsEntry("changes", List.of())
            .containsEntry(
                "links",
                List.of(
                    Map.of(
                        "key", "requests", "column", "customer", "tableName", "customers", "columns", List.of("name"),
                        "labelColumn", "name", "writable", true, "blocksDeletes", false)))
            .containsEntry(
                "agents", List.of(Map.of("key", "helper", "projectName", "Office", "abilities", ABILITIES_DATA)));

        verify(getTarget(byteChefAppBuilderFacade)).reviewNewPlan(WORKSPACE_A, PLAN);
    }

    @Test
    void testPlanReviewOfAnExistingApp() {
        ByteChefAppPlanReviewDTO planReview = new ByteChefAppPlanReviewDTO(
            List.of(), "Equipment", Map.of(), Map.of(), Map.of(), Map.of(), List.of("The app loses its description"),
            List.of("notify"), true, false, List.of(), List.of());

        doReturn(planReview).when(getTarget(byteChefAppBuilderFacade))
            .reviewChangedPlan(anyLong(), anyLong(), any(), any());

        Map<String, Object> data = execute(
            REVIEW_DOCUMENT,
            Map.of("workspaceId", WORKSPACE_A, "appId", APP, "plan", PLAN_INPUT, "expectedPlanSha256", "plan-hash"))
                .path("byteChefAppPlanReview")
                .entity(MAP_TYPE)
                .get();

        assertThat(data).containsEntry("projectName", "Equipment")
            .containsEntry("changes", List.of("The app loses its description"))
            .containsEntry("builtWorkflowKeys", List.of("notify"))
            .containsEntry("planPublishOpen", true)
            .containsEntry("planDeploymentOpen", false);

        verify(getTarget(byteChefAppBuilderFacade)).reviewChangedPlan(WORKSPACE_A, APP, PLAN, "plan-hash");
        verify(getTarget(byteChefAppBuilderFacade), never()).reviewNewPlan(anyLong(), any());
    }

    @Test
    void testPlanNames() {
        ByteChefAppPlanNamesDTO planNames = new ByteChefAppPlanNamesDTO(
            "Requests", 7L, "Equipment", Map.of("requests", "equipment_requests"), Map.of("notify", "Notify"),
            List.of(new PlannedAgentName("helper", "Order helper", "Office")));

        doReturn(planNames).when(getTarget(byteChefAppBuilderFacade))
            .getChangedPlanNames(anyLong(), anyLong(), any());
        doReturn(planNames).when(getTarget(byteChefAppBuilderFacade))
            .getNewPlanNames(anyLong(), any());

        Map<String, Object> data = execute(
            NAMES_DOCUMENT, Map.of("workspaceId", WORKSPACE_A, "appId", APP, "plan", PLAN_INPUT))
                .path("byteChefAppPlanNames")
                .entity(MAP_TYPE)
                .get();

        assertThat(data).containsEntry("appName", "Requests")
            .containsEntry("projectId", "7")
            .containsEntry("projectName", "Equipment")
            .containsEntry("tableNames", Map.of("requests", "equipment_requests"))
            .containsEntry("workflowNames", Map.of("notify", "Notify"))
            .containsEntry(
                "agents", List.of(Map.of("key", "helper", "label", "Order helper", "projectName", "Office")));

        execute(NAMES_DOCUMENT, Map.of("workspaceId", WORKSPACE_A, "plan", PLAN_INPUT));

        verify(getTarget(byteChefAppBuilderFacade)).getChangedPlanNames(WORKSPACE_A, APP, PLAN);
        verify(getTarget(byteChefAppBuilderFacade)).getNewPlanNames(WORKSPACE_A, PLAN);
    }

    @Test
    void testPlanNamesOfADeletedApp() {
        doThrow(new ConfigurationException("App not found", AppErrorType.APP_NOT_FOUND))
            .when(getTarget(byteChefAppBuilderFacade))
            .getChangedPlanNames(anyLong(), anyLong(), any());
        doReturn(new ByteChefAppPlanNamesDTO(null, null, null, Map.of("requests", "requests"), Map.of(), List.of()))
            .when(getTarget(byteChefAppBuilderFacade))
            .getNewPlanNames(anyLong(), any());

        Map<String, Object> data = execute(
            NAMES_DOCUMENT, Map.of("workspaceId", WORKSPACE_A, "appId", APP, "plan", PLAN_INPUT))
                .path("byteChefAppPlanNames")
                .entity(MAP_TYPE)
                .get();

        assertThat(data).containsEntry("appName", null)
            .containsEntry("tableNames", Map.of("requests", "requests"));
    }

    @Test
    void testMalformedPlanNamesThePlaceThatIsWrong() {
        assertInvalidPlan(
            Map.of("name", "Requests", "tables", List.of(Map.of("key", "requests", "operations", List.of("DROP")))),
            "The plan is not valid at tables[0].operations[0]");
        assertInvalidPlan(
            Map.of("name", "Requests", "workflows", "notify"),
            "The plan is not valid at workflows: it must be a JSON array");
        assertInvalidPlan(
            Map.of("name", "Requests", "projectId", "forty"), "The plan is not valid at projectId");

        for (Object projectId : List.of("", "null", 40.7)) {
            assertInvalidPlan(
                Map.of("name", "Requests", "projectId", projectId), "The plan is not valid at projectId");
        }

        assertInvalidPlan(
            Map.of("name", "Requests", "tables", List.of(Map.of("operations", List.of(3)))),
            "The plan is not valid at tables[0].operations[0]");

        verify(getTarget(byteChefAppBuilderFacade), never()).reviewNewPlan(anyLong(), any());
    }

    @Test
    void testUnknownPlanFieldsAreRefused() {
        assertInvalidPlan(
            Map.of("name", "Requests", "tables", List.of(Map.of("key", "requests", "ownerColum", "requester"))),
            "The plan has an unknown field at tables[0].ownerColum");
        assertInvalidPlan(
            Map.of("name", "Requests", "tables", List.of(Map.of("key", "requests", "serverSetValue", Map.of()))),
            "The plan has an unknown field at tables[0].serverSetValue");
        assertInvalidPlan(
            Map.of("name", "Requests", "projectID", 40), "The plan has an unknown field at projectID");

        verify(getTarget(byteChefAppBuilderFacade), never()).reviewNewPlan(anyLong(), any());
    }

    @Test
    void testPublishSource() {
        AppNeeds acceptedNeeds = new AppNeeds(
            Map.of(),
            Map.of(
                "requests",
                new TableNeed(
                    "requests", Map.of("title", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null,
                    List.of(), Map.of())),
            Map.of(), Map.of());

        doReturn(
            new ByteChefAppPublishSourceDTO(
                APP, "Requests", 3, "published", false, "accepted", "abc", AppNeeds.empty(), acceptedNeeds,
                "app:1:unread:2"))
                    .when(getTarget(byteChefAppPublishFacade))
                    .getPublishSource(APP);

        Map<String, Object> data = execute(PUBLISH_SOURCE_DOCUMENT, Map.of("appId", APP))
            .path("byteChefAppPublishSource")
            .entity(MAP_TYPE)
            .get();

        assertThat(data).containsEntry("appId", String.valueOf(APP))
            .containsEntry("appName", "Requests")
            .containsEntry("publishedProjectVersion", 3)
            .containsEntry("publishedSource", "published")
            .containsEntry("publishedSourceMissing", false)
            .containsEntry("acceptedSource", "accepted")
            .containsEntry("acceptedSha256", "abc")
            .containsEntry("publishedNeeds", Map.of("tables", List.of()))
            .containsEntry(
                "acceptedNeeds",
                Map.of(
                    "tables",
                    List.of(
                        Map.of(
                            "key", "requests", "columns", List.of(Map.of("name", "title", "type", "STRING")),
                            "operations", List.of("READ")))))
            .containsEntry("contentKey", "app:1:unread:2");
    }

    @Test
    void testBuilderState() {
        doReturn(
            new ByteChefAppBuilderStateDTO(
                APP, 30L, PROJECT, "Requests", PLAN, "plan-hash", List.of("notify"),
                List.of(
                    new NeededTable(
                        "requests", "requests", Map.of("title", ColumnType.STRING), Set.of(AppDataTableOperation.READ),
                        "owner", List.of("title"), List.of("status"),
                        Map.of(
                            "customer",
                            new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")))),
                List.of(new NeededWorkflow("approve", "Approve", "{}", null)), List.of("requests"), true, false,
                "abc", true, true, false, true, false, List.of(new NeededAgent("helper", ABILITIES))))
                    .when(getTarget(byteChefAppBuilderFacade))
                    .getState(APP);

        Map<String, Object> data = execute(STATE_DOCUMENT, Map.of("appId", APP)).path("byteChefAppBuilderState")
            .entity(MAP_TYPE)
            .get();

        assertThat(data).containsEntry("appId", String.valueOf(APP))
            .containsEntry("previewInstanceId", "30")
            .containsEntry("projectId", String.valueOf(PROJECT))
            .containsEntry("name", "Requests")
            .containsEntry("planSha256", "plan-hash")
            .containsEntry("pendingWorkflowKeys", List.of("notify"))
            .containsEntry(
                "tables",
                List.of(
                    Map.of(
                        "key", "requests", "tableName", "requests", "columns",
                        List.of(Map.of("name", "title", "type", "STRING")), "operations", List.of("READ"),
                        "ownerColumn", "owner", "writableColumns", List.of("title"), "serverSetColumns",
                        List.of("status"), "links",
                        List.of(
                            Map.of(
                                "column", "customer", "tableName", "customers", "columns",
                                List.of(Map.of("name", "name", "type", "STRING")), "labelColumn", "name")))))
            .containsEntry("missingNeeds", List.of("requests"))
            .containsEntry("draftAccepted", true)
            .containsEntry("needsAccepted", false)
            .containsEntry("acceptedSourceSha256", "abc")
            .containsEntry("sourceUnread", true)
            .containsEntry("sourceUndoable", true)
            .containsEntry("workflowsDeployed", false)
            .containsEntry("planPublishOpen", true)
            .containsEntry("planDeploymentOpen", false)
            .containsEntry("neededAgents", List.of(Map.of("key", "helper", "abilities", ABILITIES_DATA)));
        assertThat(data.get("plan"))
            .asInstanceOf(InstanceOfAssertFactories.map(String.class, Object.class))
            .containsEntry("name", "Requests")
            .containsEntry("screens", List.of("List of requests"));
        assertThat(data.get("workflows"))
            .asInstanceOf(InstanceOfAssertFactories.list(Map.class))
            .singleElement()
            .satisfies(workflow -> assertThat(workflow.get("name")).isEqualTo("Approve"));
    }

    @Test
    void testApps() {
        doReturn(List.of(new ByteChefAppSummaryDTO(APP, PROJECT, "Requests", List.of("notify"))))
            .when(getTarget(byteChefAppBuilderFacade))
            .getApps(WORKSPACE_A);

        execute(
            "query { byteChefApps(workspaceId: \"1\") { appId projectId name pendingWorkflowKeys } }", Map.of())
                .path("byteChefApps[0]")
                .entity(MAP_TYPE)
                .isEqualTo(
                    Map.of(
                        "appId", String.valueOf(APP), "projectId", String.valueOf(PROJECT), "name", "Requests",
                        "pendingWorkflowKeys", List.of("notify")));
    }

    @Test
    void testUndoReturnsTheHashOfTheSourceItWentBackTo() {
        doReturn("earlier").when(getTarget(byteChefAppSourceFacade))
            .undo(APP, "abc");

        execute(UNDO_DOCUMENT, Map.of("appId", APP, "expectedSha256", "abc")).path("undoByteChefAppSource")
            .entity(String.class)
            .isEqualTo("earlier");
    }

    @Test
    void testPublishSourceIsOpenToAnAdminOfDevelopment() {
        ByteChefAppPublishSourceDTO publishSource = new ByteChefAppPublishSourceDTO(
            APP, "Requests", 3, null, true, "accepted", "abc", null, AppNeeds.empty(), null);

        doReturn(publishSource).when(getTarget(byteChefAppPublishFacade))
            .getPublishSource(APP);

        authenticate(DEVELOPMENT_ADMIN);

        execute(PUBLISH_SOURCE_DOCUMENT, Map.of("appId", APP)).path("byteChefAppPublishSource.publishedSource")
            .valueIsNull()
            .path("byteChefAppPublishSource.publishedSourceMissing")
            .entity(Boolean.class)
            .isEqualTo(true);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        EDITOR, OUTSIDER
    })
    void testEveryOperationNeedsAppManage(String login) {
        authenticate(login);

        assertRefused(REVIEW_DOCUMENT, Map.of("workspaceId", WORKSPACE_A, "plan", PLAN_INPUT));
        assertRefused(REVIEW_DOCUMENT,
            Map.of("workspaceId", WORKSPACE_A, "appId", APP, "plan", PLAN_INPUT, "expectedPlanSha256", "plan-hash"));
        assertRefused(PUBLISH_SOURCE_DOCUMENT, Map.of("appId", APP));
        assertRefused(STATE_DOCUMENT, Map.of("appId", APP));
        assertRefused("query { byteChefApps(workspaceId: \"1\") { appId } }", Map.of());
        assertRefused(UNDO_DOCUMENT, Map.of("appId", APP, "expectedSha256", "abc"));
    }

    private void assertInvalidPlan(Map<String, Object> plan, String message) {
        graphQlTester.document(REVIEW_DOCUMENT)
            .variable("workspaceId", WORKSPACE_A)
            .variable("plan", plan)
            .execute()
            .errors()
            .satisfy(responseErrors -> {
                assertThat(responseErrors).hasSize(1);

                ResponseError responseError = responseErrors.getFirst();

                assertThat(responseError.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
                assertThat(responseError.getMessage()).isEqualTo(message);
                assertThat(responseError.getExtensions())
                    .containsEntry("errorKey", AppErrorType.APP_PLAN_INVALID.getErrorKey());
            });
    }

    private void assertRefused(String document, Map<String, Object> variables) {
        execute(document, variables).errors()
            .satisfy(responseErrors -> {
                assertThat(responseErrors).hasSize(1);

                ResponseError responseError = responseErrors.getFirst();

                assertThat(responseError.getErrorType() == ErrorType.FORBIDDEN || isAppNotFound(responseError))
                    .as(responseError.toString())
                    .isTrue();
            });
    }

    private GraphQlTester.Response execute(String document, Map<String, Object> variables) {
        GraphQlTester.Request<?> request = graphQlTester.document(document);

        for (Map.Entry<String, Object> entry : variables.entrySet()) {
            request = request.variable(entry.getKey(), entry.getValue());
        }

        return request.execute();
    }

    private static <T> T getTarget(T facade) {
        return AopTestUtils.getUltimateTargetObject(facade);
    }

    private static boolean isAppNotFound(ResponseError responseError) {
        Map<String, Object> extensions = responseError.getExtensions();

        return Integer.valueOf(AppErrorType.APP_NOT_FOUND.getErrorKey())
            .equals(extensions.get("errorKey"));
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.webhook.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.configuration.domain.AppEvent;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.exception.AppEventErrorType;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.service.AppEventService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacade;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppEventTriggerFacadeTest {

    private static final long APP_EVENT_ID = 1050L;
    private static final String AUTOMATION_UUID = "00000000-0000-0000-0000-000000000001";
    private static final long CONNECTED_USER_ID = 3L;
    private static final String EVENT_NAME = "order.placed";
    private static final String EXTERNAL_USER_ID = "user-1";
    private static final long INTEGRATION_INSTANCE_ID = 5L;
    private static final String KEY = "order-17-placed";
    private static final Logger log = (Logger) LoggerFactory.getLogger(AppEventTriggerFacadeImpl.class);

    private final AppEventDispatchFacade appEventDispatchFacade = mock(AppEventDispatchFacade.class);
    private final AppEventService appEventService = mock(AppEventService.class);
    private final ConnectedUserService connectedUserService = mock(ConnectedUserService.class);
    private final ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade = mock(
        ConnectedUserWorkflowReferenceFacade.class);
    private final IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService =
        mock(IntegrationInstanceConfigurationWorkflowService.class);
    private final IntegrationInstanceService integrationInstanceService = mock(IntegrationInstanceService.class);
    private final IntegrationInstanceWorkflowService integrationInstanceWorkflowService = mock(
        IntegrationInstanceWorkflowService.class);
    private final IntegrationWorkflowService integrationWorkflowService = mock(IntegrationWorkflowService.class);
    private final ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WebhookWorkflowExecutor webhookWorkflowExecutor = mock(WebhookWorkflowExecutor.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private final AppEventTriggerFacade appEventTriggerFacade = new AppEventTriggerFacadeImpl(
        appEventDispatchFacade, appEventService, connectedUserService, connectedUserWorkflowReferenceFacade,
        integrationInstanceConfigurationWorkflowService, integrationInstanceService,
        integrationInstanceWorkflowService, integrationWorkflowService, projectDeploymentService,
        projectWorkflowService, webhookWorkflowExecutor, workflowService);

    private final List<IntegrationInstanceWorkflow> integrationInstanceWorkflows = new ArrayList<>();

    @BeforeEach
    void beforeEach() {
        AppEvent appEvent = new AppEvent();

        appEvent.setId(APP_EVENT_ID);
        appEvent.setName(EVENT_NAME);

        when(appEventService.fetchAppEvent(EVENT_NAME)).thenReturn(Optional.of(appEvent));
        when(connectedUserService.getConnectedUser(EXTERNAL_USER_ID, Environment.PRODUCTION)).thenReturn(
            new ConnectedUser(Map.of(), "user@example.com", true, EXTERNAL_USER_ID, CONNECTED_USER_ID, "User", 0));
        when(appEventDispatchFacade.dispatch(any())).thenReturn(new AppEventDispatchResultDTO(false, List.of()));
        when(integrationInstanceWorkflowService.getIntegrationInstanceWorkflows(INTEGRATION_INSTANCE_ID))
            .thenReturn(integrationInstanceWorkflows);

        listAppender.start();

        log.addAppender(listAppender);
    }

    @AfterEach
    void afterEach() {
        log.detachAppender(listAppender);
    }

    static Stream<Object> matchingAppEventIds() {
        return Stream.of(1050, 1050L, "1050");
    }

    @ParameterizedTest
    @MethodSource("matchingAppEventIds")
    void testTriggerWithTheIdOfTheEventIsFired(Object appEventId) {
        String workflowUuid = addIntegrationWorkflow(30, workflow(trigger("trigger_1", appEventId)));

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).containsExactly(integrationId(workflowUuid, "trigger_1"));
        assertThat(listAppender.list).isEmpty();
    }

    static Stream<Object> otherAppEventIds() {
        return Stream.of(1051, 1051L, "1051");
    }

    @ParameterizedTest
    @MethodSource("otherAppEventIds")
    void testTriggerWithAnotherIdIsNotFired(Object appEventId) {
        addIntegrationWorkflow(30, workflow(trigger("trigger_1", appEventId)));

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).isEmpty();
        assertThat(listAppender.list).isEmpty();
    }

    static Stream<Object> invalidAppEventIds() {
        return Stream.of(1050.5, "1050.5", "=1050", "${trigger_1.id}", "abc", true, List.of(1050));
    }

    @ParameterizedTest
    @MethodSource("invalidAppEventIds")
    void testTriggerWithAnInvalidIdIsNotFiredAndLogsAWarning(Object appEventId) {
        addIntegrationWorkflow(30, workflow(trigger("trigger_1", appEventId)));

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).isEmpty();
        assertThat(warnings())
            .singleElement()
            .asString()
            .contains("trigger_1", "workflow-30")
            .doesNotContain(String.valueOf(appEventId));
    }

    @Test
    void testTriggerWithoutAnEventIsNotFiredAndLogsAWarning() {
        addIntegrationWorkflow(30, workflow(trigger("trigger_1", null)));
        addIntegrationWorkflow(31, workflow(trigger("trigger_2", "")));

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).isEmpty();
        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getLevel)
            .containsExactly(Level.WARN, Level.WARN);
        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getFormattedMessage)
            .anyMatch(message -> message.contains("trigger_1") && message.contains("workflow-30"))
            .anyMatch(message -> message.contains("trigger_2") && message.contains("workflow-31"));
    }

    @Test
    void testOnlyTheMatchingTriggerOfAWorkflowIsFired() {
        String workflowUuid = addIntegrationWorkflow(
            30, workflow(trigger("trigger_1", 1051), trigger("trigger_2", 1050)));

        fire();

        assertThat(dispatchedIds()).containsExactly(integrationId(workflowUuid, "trigger_2"));
    }

    @Test
    void testAllMatchingTriggersOfAWorkflowAreFired() {
        String workflowUuid = addIntegrationWorkflow(
            30, workflow(trigger("trigger_1", 1050), trigger("trigger_2", 1050)));

        fire();

        assertThat(dispatchedIds()).containsExactly(
            integrationId(workflowUuid, "trigger_1"), integrationId(workflowUuid, "trigger_2"));
    }

    @Test
    void testDisabledTriggerAndOtherTriggerTypesAreNotFired() {
        Map<String, Object> disabledTrigger = new LinkedHashMap<>(trigger("trigger_1", 1050));

        disabledTrigger.put("disabled", true);

        Map<String, Object> otherTrigger = new LinkedHashMap<>(trigger("trigger_2", 1050));

        otherTrigger.put("type", "request/v1/newRequest");

        addIntegrationWorkflow(30, workflow(disabledTrigger, otherTrigger));

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).isEmpty();
    }

    @Test
    void testReferenceModeWorkflowIsFiredThroughItsDeployment() {
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(CONNECTED_USER_ID))
            .thenReturn(List.of(reference(AUTOMATION_UUID, 77L, true, false)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(77L, AUTOMATION_UUID))
            .thenReturn(Optional.of("automation-1"));

        stubWorkflow("automation-1", workflow(trigger("trigger_1", 1050)));

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).containsExactly(
            text(WorkflowExecutionId.of(PlatformType.AUTOMATION, 77L, AUTOMATION_UUID, "trigger_1")));
    }

    @Test
    void testCopyModeWorkflowIsFiredThroughTheDeploymentOfItsProject() {
        String workflowUuid = addCopyModeWorkflow();

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).containsExactly(
            text(WorkflowExecutionId.of(PlatformType.AUTOMATION, 500L, workflowUuid, "trigger_1")));
    }

    @Test
    void testUnpublishedCopyIsNotReportedAndTheOthersAreFired() {
        String workflowUuid = addIntegrationWorkflow(30, workflow(trigger("trigger_1", 1050)));

        addCopyModeWorkflow();

        when(projectDeploymentService.fetchProjectDeployment(6L, Environment.PRODUCTION))
            .thenReturn(Optional.empty());
        when(projectDeploymentService.getProjectDeploymentId(6L, Environment.PRODUCTION))
            .thenThrow(new NoSuchElementException("No value present"));

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).containsExactly(integrationId(workflowUuid, "trigger_1"));
        assertThat(listAppender.list).isEmpty();
    }

    @Test
    void testCopyWhoseDeploymentCannotBeReadIsReported() {
        addCopyModeWorkflow();

        when(projectDeploymentService.fetchProjectDeployment(6L, Environment.PRODUCTION))
            .thenThrow(new IllegalStateException("UNAVAILABLE: configuration-app:9090"));

        assertThat(fire()).containsExactly("connectedUserProjectWorkflow:2");
        assertThat(dispatchedIds()).isEmpty();
    }

    @Test
    void testDisabledOrDanglingReferencesAreNotFired() {
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(CONNECTED_USER_ID))
            .thenReturn(
                List.of(
                    reference(AUTOMATION_UUID, 77L, false, false), reference(AUTOMATION_UUID, 78L, true, true)));

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).isEmpty();
        assertThat(listAppender.list).isEmpty();
        verifyNoInteractions(projectWorkflowService, workflowService);
    }

    @Test
    void testReferenceWithoutItsDeployedWorkflowIsNotFiredAndLogsAWarning() {
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(CONNECTED_USER_ID))
            .thenReturn(
                List.of(
                    reference(AUTOMATION_UUID, null, true, false), reference(AUTOMATION_UUID, 77L, true, false)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(77L, AUTOMATION_UUID))
            .thenReturn(Optional.empty());

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).isEmpty();
        assertThat(warnings())
            .hasSize(2)
            .allMatch(message -> message.contains("connected user workflow 1 "));
    }

    @Test
    void testDisabledIntegrationWorkflowIsNotFired() {
        addIntegrationWorkflow(30, workflow(trigger("trigger_1", 1050)));

        IntegrationInstanceWorkflow integrationInstanceWorkflow = integrationInstanceWorkflows.getFirst();

        integrationInstanceWorkflow.setEnabled(false);

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).isEmpty();
        verifyNoInteractions(workflowService);
    }

    @Test
    void testWorkflowsThatTheExecutorReportsAsDisabledAreNotFired() {
        addIntegrationWorkflow(30, workflow(trigger("trigger_1", 1050)));
        addCopyModeWorkflow();

        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).isEmpty();
    }

    @Test
    void testUnreadableIntegrationWorkflowIsReportedAndTheOthersAreFired() {
        String unreadableWorkflowUuid = addIntegrationWorkflow(30, workflow(trigger("trigger_1", 1050)));
        String workflowUuid = addIntegrationWorkflow(31, workflow(trigger("trigger_1", 1050)));

        when(workflowService.getWorkflow("workflow-30")).thenThrow(new IllegalStateException("broken definition"));

        assertThat(fire()).containsExactly(unreadableWorkflowUuid);
        assertThat(dispatchedIds()).containsExactly(integrationId(workflowUuid, "trigger_1"));
    }

    @Test
    void testIntegrationWorkflowWithoutConfigurationIsReportedAndTheOthersAreFired() {
        addIntegrationWorkflow(30, workflow(trigger("trigger_1", 1050)));

        String workflowUuid = addIntegrationWorkflow(31, workflow(trigger("trigger_1", 1050)));

        when(integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(30))
            .thenThrow(new IllegalStateException("missing row"));

        assertThat(fire()).containsExactly("integrationInstanceWorkflow:30");
        assertThat(dispatchedIds()).containsExactly(integrationId(workflowUuid, "trigger_1"));
    }

    @Test
    void testUnreadableAutomationWorkflowIsReportedAndTheOthersAreFired() {
        String workflowUuid = addIntegrationWorkflow(30, workflow(trigger("trigger_1", 1050)));

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(CONNECTED_USER_ID))
            .thenReturn(List.of(reference(AUTOMATION_UUID, 77L, true, false)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(77L, AUTOMATION_UUID))
            .thenThrow(new IllegalStateException("missing row"));

        assertThat(fire()).containsExactly(AUTOMATION_UUID);
        assertThat(dispatchedIds()).containsExactly(integrationId(workflowUuid, "trigger_1"));
    }

    @Test
    void testFailedDispatchesAreReportedOncePerWorkflow() {
        String failedWorkflowUuid = addIntegrationWorkflow(
            30, workflow(trigger("trigger_1", 1050), trigger("trigger_2", 1050)));

        addIntegrationWorkflow(31, workflow(trigger("trigger_1", 1050)));

        when(appEventDispatchFacade.dispatch(any())).thenReturn(
            new AppEventDispatchResultDTO(
                false,
                List.of(
                    WorkflowExecutionId.parse(integrationId(failedWorkflowUuid, "trigger_1")),
                    WorkflowExecutionId.parse(integrationId(failedWorkflowUuid, "trigger_2")))));

        assertThat(fire()).containsExactly(failedWorkflowUuid);
        assertThat(warnings())
            .containsExactly("App event 1050 of connected user 3 did not start 1 workflow(s)");
    }

    @Test
    void testUnknownEventIsRefusedBeforeAnyLookup() {
        when(appEventService.fetchAppEvent("order.unknown")).thenReturn(Optional.empty());

        NotFoundException notFoundException = catchThrowableOfType(
            NotFoundException.class,
            () -> appEventTriggerFacade.fireAppEvent(
                EXTERNAL_USER_ID, Environment.PRODUCTION, "order.unknown", KEY, Map.of()));

        assertThat(notFoundException.getErrorKey()).isEqualTo(AppEventErrorType.EVENT_NOT_FOUND.getErrorKey());
        verifyNoInteractions(
            appEventDispatchFacade, connectedUserService, connectedUserWorkflowReferenceFacade,
            integrationInstanceService, workflowService);
    }

    @Test
    void testAnotherPayloadForTheSameKeyIsRefusedWithoutNamingTheKey() {
        when(appEventDispatchFacade.dispatch(any())).thenReturn(new AppEventDispatchResultDTO(true, List.of()));

        ConflictException conflictException = catchThrowableOfType(ConflictException.class, this::fire);

        assertThat(conflictException.getErrorKey()).isEqualTo(AppEventErrorType.PAYLOAD_CONFLICT.getErrorKey());
        assertThat(conflictException.getMessage()).doesNotContain(KEY);
    }

    @Test
    void testFailureOfTheDispatchIsAnIllegalStateWithItsCause() {
        assertFailsWithCause(
            appEventDispatchFacade.dispatch(any()), new IllegalArgumentException("UNAVAILABLE: execution-app:9090"));
    }

    @Test
    void testFailedLookupsAreAnIllegalStateWithTheirCause() {
        assertFailsWithCause(
            connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(CONNECTED_USER_ID),
            new ConflictException("details", AppEventErrorType.PAYLOAD_CONFLICT));
        assertFailsWithCause(
            integrationInstanceService.getConnectedUserIntegrationInstances(CONNECTED_USER_ID, true),
            new NotFoundException("details", AppEventErrorType.EVENT_NOT_FOUND));
        assertFailsWithCause(
            connectedUserService.getConnectedUser(EXTERNAL_USER_ID, Environment.PRODUCTION),
            new IllegalArgumentException("Connected user not found"));
        assertFailsWithCause(
            appEventService.fetchAppEvent(EVENT_NAME), new NotFoundException(
                "details", AppEventErrorType.EVENT_NOT_FOUND));

        verify(appEventDispatchFacade, never()).dispatch(any());
    }

    @Test
    void testEventWithoutSubscribersIsStillDispatched() {
        assertThat(fire()).isEmpty();
        assertThat(dispatchedIds()).isEmpty();
    }

    static Stream<Object> payloads() {
        return Stream.of(Map.of("orderId", 17), List.of(1, "two"), 1.1, "text", false);
    }

    @ParameterizedTest
    @MethodSource("payloads")
    void testRequestCarriesTheUserTheEventTheKeyAndThePayload(Object payload) {
        appEventTriggerFacade.fireAppEvent(EXTERNAL_USER_ID, Environment.PRODUCTION, EVENT_NAME, KEY, payload);

        assertThat(dispatchedRequest()).isEqualTo(
            new AppEventDispatchRequestDTO(CONNECTED_USER_ID, APP_EVENT_ID, KEY, payload, List.of()));
    }

    @Test
    void testMissingPayloadBecomesAnEmptyMap() {
        appEventTriggerFacade.fireAppEvent(EXTERNAL_USER_ID, Environment.PRODUCTION, EVENT_NAME, KEY, null);

        AppEventDispatchRequestDTO appEventDispatchRequestDTO = dispatchedRequest();

        assertThat(appEventDispatchRequestDTO.payload()).isEqualTo(Map.of());
    }

    @Test
    void testOnlyTheWorkflowsOfTheUserInTheEnvironmentAreRead() {
        when(connectedUserService.getConnectedUser(EXTERNAL_USER_ID, Environment.STAGING)).thenReturn(
            new ConnectedUser(Map.of(), "user@example.com", true, EXTERNAL_USER_ID, 4L, "User", 0));

        appEventTriggerFacade.fireAppEvent(EXTERNAL_USER_ID, Environment.STAGING, EVENT_NAME, KEY, null);

        verify(integrationInstanceService).getConnectedUserIntegrationInstances(4L, true);
        verify(connectedUserWorkflowReferenceFacade).getConnectedUserWorkflows(4L);
        verify(integrationInstanceService, never()).getConnectedUserIntegrationInstances(CONNECTED_USER_ID, true);
        verify(connectedUserWorkflowReferenceFacade, never()).getConnectedUserWorkflows(CONNECTED_USER_ID);
    }

    private void assertFailsWithCause(Object stubbedCall, RuntimeException cause) {
        when(stubbedCall).thenThrow(cause);

        assertThatThrownBy(this::fire)
            .isExactlyInstanceOf(IllegalStateException.class)
            .hasCause(cause)
            .satisfies(throwable -> assertThat(throwable.getMessage()).doesNotContain(KEY, "secret"));
        assertThat(listAppender.list).isEmpty();
    }

    private String addCopyModeWorkflow() {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setId(500L);

        ProjectWorkflow projectWorkflow = new ProjectWorkflow(6L, 2, "copy-1", UUID.randomUUID());
        String workflowUuid = projectWorkflow.getUuidAsString();

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(CONNECTED_USER_ID)).thenReturn(
            List.of(new ConnectedUserProjectWorkflow(2L, 5L, 200L, 1, null, null, true, false, null, 0)));
        when(projectWorkflowService.getProjectWorkflow(200L)).thenReturn(projectWorkflow);
        when(projectDeploymentService.fetchProjectDeployment(6L, Environment.PRODUCTION))
            .thenReturn(Optional.of(projectDeployment));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(500L, workflowUuid))
            .thenReturn(Optional.of("copy-1"));

        stubWorkflow("copy-1", workflow(trigger("trigger_1", 1050)));

        return workflowUuid;
    }

    private String addIntegrationWorkflow(long id, Workflow workflow) {
        String workflowId = "workflow-" + id;

        IntegrationInstance integrationInstance = new IntegrationInstance();

        integrationInstance.setId(INTEGRATION_INSTANCE_ID);

        when(integrationInstanceService.getConnectedUserIntegrationInstances(CONNECTED_USER_ID, true))
            .thenReturn(List.of(integrationInstance));

        IntegrationInstanceWorkflow integrationInstanceWorkflow = new IntegrationInstanceWorkflow();

        integrationInstanceWorkflow.setEnabled(true);
        integrationInstanceWorkflow.setId(id);
        integrationInstanceWorkflow.setIntegrationInstanceConfigurationWorkflowId(id);

        integrationInstanceWorkflows.add(integrationInstanceWorkflow);

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            new IntegrationInstanceConfigurationWorkflow();

        integrationInstanceConfigurationWorkflow.setWorkflowId(workflowId);

        when(integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(id))
            .thenReturn(integrationInstanceConfigurationWorkflow);

        IntegrationWorkflow integrationWorkflow = new IntegrationWorkflow(9L, 1, workflowId, UUID.randomUUID());

        when(integrationWorkflowService.getWorkflowIntegrationWorkflow(workflowId)).thenReturn(integrationWorkflow);

        stubWorkflow(workflowId, workflow);

        return integrationWorkflow.getUuidAsString();
    }

    private List<String> dispatchedIds() {
        AppEventDispatchRequestDTO appEventDispatchRequestDTO = dispatchedRequest();

        return appEventDispatchRequestDTO.workflowExecutionIds()
            .stream()
            .map(AppEventTriggerFacadeTest::text)
            .toList();
    }

    private AppEventDispatchRequestDTO dispatchedRequest() {
        ArgumentCaptor<AppEventDispatchRequestDTO> argumentCaptor = ArgumentCaptor.forClass(
            AppEventDispatchRequestDTO.class);

        verify(appEventDispatchFacade).dispatch(argumentCaptor.capture());

        return argumentCaptor.getValue();
    }

    private List<String> fire() {
        return appEventTriggerFacade.fireAppEvent(
            EXTERNAL_USER_ID, Environment.PRODUCTION, EVENT_NAME, KEY, Map.of("token", "secret"));
    }

    private static String integrationId(String workflowUuid, String triggerName) {
        return text(
            WorkflowExecutionId.of(PlatformType.EMBEDDED, INTEGRATION_INSTANCE_ID, workflowUuid, triggerName));
    }

    private static ConnectedUserProjectWorkflow reference(
        String automationUuid, @Nullable Long projectDeploymentId, boolean enabled, boolean dangling) {

        return new ConnectedUserProjectWorkflow(
            1L, 5L, null, 1, automationUuid, projectDeploymentId, enabled, dangling, null, 0);
    }

    private void stubWorkflow(String workflowId, Workflow workflow) {
        when(workflowService.getWorkflow(workflowId)).thenReturn(workflow);
    }

    private List<String> warnings() {
        return listAppender.list.stream()
            .filter(loggingEvent -> loggingEvent.getLevel() == Level.WARN)
            .map(ILoggingEvent::getFormattedMessage)
            .toList();
    }

    private static String text(WorkflowExecutionId workflowExecutionId) {
        return workflowExecutionId.toString();
    }

    private static Map<String, Object> trigger(String name, @Nullable Object appEventId) {
        Map<String, Object> parameters = appEventId == null ? Map.of() : Map.of("appEventId", appEventId);

        return Map.of("name", name, "type", "appEvent/v1/newEvent", "parameters", parameters);
    }

    @SafeVarargs
    private static Workflow workflow(Map<String, Object>... triggers) {
        String definition = JsonUtils.write(
            Map.of("label", "Workflow", "tasks", List.of(), "triggers", List.of(triggers)));

        return new Workflow(definition, Workflow.Format.JSON);
    }
}

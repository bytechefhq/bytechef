/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowDTO;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowSummaryRendererTest {

    private static final String FINAL_STEP_TYPE = "acme/v1/notify";

    @Test
    void testRendersScheduleStepsAndDestination() {
        Workflow workflow = new Workflow(
            """
                {"label":"Weekly Feedback Digest",
                 "triggers":[{"name":"trigger_1","label":"Every Week","type":"schedule/v1/everyWeek",
                              "parameters":{"hour":9,"minute":0,"dayOfWeek":6,"timezone":"Europe/Zagreb"}}],
                 "tasks":[{"name":"zendesk_1","label":"Get Zendesk tickets","type":"zendesk/v1/getTickets"},
                          {"name":"llm_1","label":"Group feedback by theme","type":"openAi/v1/ask"},
                          {"name":"notify_1","label":"Post the digest","type":"acme/v1/notify",
                           "parameters":{"group":"group-42","result":"${llm_1}"}}]}
                """,
            Workflow.Format.JSON);

        String summary = WorkflowSummaryRenderer.render(workflow, FINAL_STEP_TYPE, List.of(), List.of(), Set.of(),
            ConnectedUserWorkflowDTO.Status.PAUSED);

        assertThat(summary)
            .contains("Weekly Feedback Digest")
            .contains("Every Friday at 09:00 (Europe/Zagreb)")
            .contains("1. Get Zendesk tickets")
            .contains("2. Group feedback by theme")
            .contains("3. Post the digest")
            .contains("Each run ends with the \"Post the digest\" step.")
            .doesNotContain("approval")
            .doesNotContain("Connect")
            .doesNotContain("#")
            .doesNotContain("—");
    }

    @Test
    void testActiveWorkflowSaysItRunsThisVersion() {
        String summary = WorkflowSummaryRenderer.render(
            newDigestWorkflow(), FINAL_STEP_TYPE, List.of(), List.of(), Set.of(),
            ConnectedUserWorkflowDTO.Status.ACTIVE);

        assertThat(summary)
            .contains("Digest is updated. It is on and runs this version.")
            .contains("Say \"run it now\" to test it.")
            .doesNotContain("not turned on yet")
            .doesNotContain("turn it on");
    }

    @Test
    void testSaysWhenConnectionsCouldNotBeChecked() {
        String summary = WorkflowSummaryRenderer.render(
            newDigestWorkflow(), FINAL_STEP_TYPE, List.of(), false, List.of(), Set.of(),
            ConnectedUserWorkflowDTO.Status.PAUSED);

        assertThat(summary)
            .contains("Could not check which apps it needs connected. Check the connections before turning it on.")
            .doesNotContain("Connect ");
    }

    @Test
    void testPausedWorkflowSaysItIsNotTurnedOnYet() {
        String summary = WorkflowSummaryRenderer.render(
            newDigestWorkflow(), FINAL_STEP_TYPE, List.of(), List.of(), Set.of(),
            ConnectedUserWorkflowDTO.Status.PAUSED);

        assertThat(summary)
            .contains("Digest is ready. It is not turned on yet.")
            .contains("Say \"run it now\" to test it, or \"turn it on\" to start it.");
    }

    @Test
    void testNamesApprovalSteps() {
        Workflow workflow = new Workflow(
            """
                {"label":"Ticket triage",
                 "triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
                 "tasks":[{"name":"approval_1","label":"Confirm the refund","type":"approval/v1/requestApproval"},
                          {"name":"aiAgent_1","label":"Triage tickets","type":"aiAgent/v1/chat",
                           "clusterElements":{"tools":[
                             {"name":"getTicket_1","label":"Get ticket","type":"zendesk/v1/getTicket"},
                             {"name":"approvalToolGate_1","type":"aiAgentUtils/v1/approvalToolGate",
                              "clusterElements":{"tools":[
                                {"name":"updateTicket_1","label":"Update ticket","type":"zendesk/v1/updateTicket"}
                              ]}}]}},
                          {"name":"llm_1","label":"Summarize","type":"openAi/v1/ask"}]}
                """,
            Workflow.Format.JSON);

        String summary = WorkflowSummaryRenderer.render(workflow, FINAL_STEP_TYPE, List.of(), List.of(), Set.of(),
            ConnectedUserWorkflowDTO.Status.PAUSED);

        assertThat(summary)
            .contains("Runs when you start it.")
            .contains("Waits for your approval: Confirm the refund, Update ticket.")
            .doesNotContain("Get ticket,")
            .contains("Each run ends without sending its result.");
    }

    @Test
    void testNamesStepsThatRunWithoutApproval() {
        Workflow workflow = new Workflow(
            """
                {"label":"Ticket triage",
                 "triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
                 "tasks":[{"name":"zendesk_1","label":"Close stale tickets","type":"zendesk/v1/updateTicket"},
                          {"name":"aiAgent_1","label":"Triage tickets","type":"aiAgent/v1/chat",
                           "clusterElements":{
                             "model":{"name":"model_1","label":"Model","type":"openAi/v1/model"},
                             "tools":[
                               {"name":"getTicket_1","label":"Get ticket","type":"zendesk/v1/getTicket"},
                               {"name":"approvalToolGate_1","type":"aiAgentUtils/v1/approvalToolGate",
                                "clusterElements":{"tools":[
                                  {"name":"updateTicket_1","label":"Update ticket","type":"zendesk/v1/updateTicket"}
                                ]}}]}},
                          {"name":"loop_1","label":"Each ticket","type":"loop/v1",
                           "parameters":{"items":[],
                             "iteratee":[{"name":"slack_1","label":"Notify Slack","type":"slack/v1/sendMessage"}]}},
                          {"name":"logger_1","label":"Log it","type":"logger/v1/info"},
                          {"name":"notify_1","label":"Post","type":"acme/v1/notify",
                           "parameters":{"group":"group-42","result":"done"}}]}
                """,
            Workflow.Format.JSON);

        String summary = WorkflowSummaryRenderer.render(
            workflow, FINAL_STEP_TYPE, List.of(), List.of(), Set.of("zendesk", "slack", "openAi"),
            ConnectedUserWorkflowDTO.Status.PAUSED);

        assertThat(summary)
            .contains("Runs without approval: Close stale tickets, Notify Slack, Get ticket.")
            .contains("Waits for your approval: Update ticket.")
            .doesNotContain("Model")
            .doesNotContain("Log it.");
    }

    @Test
    void testOmitsRunsWithoutApprovalWhenEveryConnectedStepIsGated() {
        Workflow workflow = new Workflow(
            """
                {"label":"Ticket triage",
                 "triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
                 "tasks":[{"name":"aiAgent_1","label":"Triage tickets","type":"aiAgent/v1/chat",
                           "clusterElements":{"tools":[
                             {"name":"approvalToolGate_1","type":"aiAgentUtils/v1/approvalToolGate",
                              "clusterElements":{"tools":[
                                {"name":"updateTicket_1","label":"Update ticket","type":"zendesk/v1/updateTicket"}
                              ]}}]}},
                          {"name":"logger_1","label":"Log it","type":"logger/v1/info"}]}
                """,
            Workflow.Format.JSON);

        String summary =
            WorkflowSummaryRenderer.render(workflow, FINAL_STEP_TYPE, List.of(), List.of(), Set.of("zendesk"),
                ConnectedUserWorkflowDTO.Status.PAUSED);

        assertThat(summary).doesNotContain("Runs without approval");
    }

    @Test
    void testNamesMissingConnectionsAndOmittedSystems() {
        Workflow workflow = new Workflow(
            """
                {"label":"Digest","triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
                 "tasks":[{"name":"notify_1","label":"Post","type":"acme/v1/notify",
                           "parameters":{"group":"group-42","result":"done"}}]}
                """,
            Workflow.Format.JSON);

        String summary = WorkflowSummaryRenderer.render(
            workflow, FINAL_STEP_TYPE, List.of("Zendesk", "Intercom"), List.of("Gong"), Set.of(),
            ConnectedUserWorkflowDTO.Status.PAUSED);

        assertThat(summary)
            .contains("Connect Zendesk, Intercom before turning it on.")
            .contains("Left out because there is no connector: Gong.");
    }

    private static Workflow newDigestWorkflow() {
        return new Workflow(
            """
                {"label":"Digest","triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
                 "tasks":[{"name":"notify_1","label":"Post","type":"acme/v1/notify",
                           "parameters":{"group":"group-42","result":"done"}}]}
                """,
            Workflow.Format.JSON);
    }
}

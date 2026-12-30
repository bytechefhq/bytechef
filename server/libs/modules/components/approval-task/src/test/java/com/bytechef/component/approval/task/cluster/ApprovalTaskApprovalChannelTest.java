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

package com.bytechef.component.approval.task.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApprovalTaskApprovalChannelTest {

    private static final List<String> EMAILS = List.of("ana@example.com", "bob@example.com");

    private final ApprovalTaskFacade approvalTaskFacade = mock(ApprovalTaskFacade.class);

    @Test
    void testARequestWithoutAListCreatesOneTaskWithoutAnAssignee() {
        perform(Map.of());

        assertOneTaskWithoutAnAssignee();

        verify(approvalTaskFacade, never()).createRespondentApprovalTasks(any(), anyList(), anyBoolean());
    }

    @Test
    void testARequestWithAListCreatesATaskForEveryone() {
        when(approvalTaskFacade.createRespondentApprovalTasks(any(), anyList(), anyBoolean()))
            .thenReturn(RespondentApprovalTasks.CREATED);

        perform(Map.of("respondentEmails", EMAILS, "respondentsRestricted", true));

        ArgumentCaptor<ApprovalTask> approvalTaskArgumentCaptor = ArgumentCaptor.forClass(ApprovalTask.class);

        verify(approvalTaskFacade).createRespondentApprovalTasks(
            approvalTaskArgumentCaptor.capture(), eq(EMAILS), eq(false));
        verify(approvalTaskFacade, never()).createApprovalTask(any());

        assertApprovalTask(approvalTaskArgumentCaptor.getValue());
    }

    @ParameterizedTest
    @EnumSource(value = RespondentApprovalTasks.class, names = {
        "NO_ACCOUNT", "NOT_SUPPORTED"
    })
    void testARequestWhoseListHasNoAccountCreatesATaskWithoutAnAssignee(
        RespondentApprovalTasks respondentApprovalTasks) {

        when(approvalTaskFacade.createRespondentApprovalTasks(any(), anyList(), anyBoolean()))
            .thenReturn(respondentApprovalTasks);

        perform(Map.of("respondentEmails", EMAILS, "respondentsRestricted", true));

        assertOneTaskWithoutAnAssignee();
    }

    @Test
    void testAListWithoutAByteChefAccountCreatesATaskWithoutAnAssignee() {
        perform(Map.of("respondentEmails", List.of(), "respondentsRestricted", true));

        assertOneTaskWithoutAnAssignee();

        verify(approvalTaskFacade, never()).createRespondentApprovalTasks(any(), anyList(), anyBoolean());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "FORM", "QUESTION"
    })
    void testAQuestionWithAListKeepsItsTaskWithoutAnAssignee(String requestKind) {
        perform(Map.of("requestKind", requestKind, "respondentEmails", EMAILS, "respondentsRestricted", true));

        assertOneTaskWithoutAnAssignee();

        verify(approvalTaskFacade, never()).createRespondentApprovalTasks(any(), anyList(), anyBoolean());
    }

    @Test
    void testAFailedTaskFailsTheChannel() {
        when(approvalTaskFacade.createRespondentApprovalTasks(any(), anyList(), anyBoolean()))
            .thenThrow(new IllegalStateException("down"));

        assertThatThrownBy(() -> perform(Map.of("respondentEmails", EMAILS, "respondentsRestricted", true)))
            .isInstanceOf(IllegalStateException.class);
    }

    private void perform(Map<String, Object> parameters) {
        Map<String, Object> inputParameters = new HashMap<>(
            Map.of(
                "expiresAt", "2099-01-01T00:00:00Z", "formDescription", "It goes to all customers.", "formTitle",
                "Approve the order", "resumeId", "token"));

        inputParameters.putAll(parameters);

        ApprovalTaskApprovalChannel.perform(ParametersFactory.create(inputParameters), approvalTaskFacade);
    }

    private void assertOneTaskWithoutAnAssignee() {
        ArgumentCaptor<ApprovalTask> approvalTaskArgumentCaptor = ArgumentCaptor.forClass(ApprovalTask.class);

        verify(approvalTaskFacade).createApprovalTask(approvalTaskArgumentCaptor.capture());

        assertApprovalTask(approvalTaskArgumentCaptor.getValue());
    }

    private static void assertApprovalTask(ApprovalTask approvalTask) {
        assertThat(approvalTask.getName()).isEqualTo("Approve the order");
        assertThat(approvalTask.getDescription()).isEqualTo("It goes to all customers.");
        assertThat(approvalTask.getDueDate()).isEqualTo(Instant.parse("2099-01-01T00:00:00Z"));
        assertThat(approvalTask.getJobResumeId()).isEqualTo("token");
        assertThat(approvalTask.getPriority()).isEqualTo(ApprovalTask.Priority.MEDIUM);
        assertThat(approvalTask.getStatus()).isEqualTo(ApprovalTask.Status.OPEN);
        assertThat(approvalTask.getAssigneeId()).isNull();
    }
}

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

package com.bytechef.platform.component.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.approval.ApprovalChannelDeliveryUtils.DeliveredChannel;
import com.bytechef.platform.component.approval.ApprovalChannelDeliveryUtils.DeliveryResult;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApprovalChannelDeliveryUtilsTest {

    private static final String FORM_URL = "https://example.com/form";

    private final ActionContextAware actionContext = mock(ActionContextAware.class);
    private final ClusterElementDefinitionService service = mock(ClusterElementDefinitionService.class);

    @Test
    void testToRequestParametersCarriesTheServerOwnedValues() {
        ApprovalLinks approvalLinks =
            new ApprovalLinks("https://example.com", "id", "https://example.com/r", FORM_URL, "s");

        Map<String, Object> parameters = ApprovalChannelDeliveryUtils.toRequestParameters(
            "Title", "Description", Instant.parse("2030-01-01T00:00:00Z"), approvalLinks);

        assertThat(parameters)
            .containsEntry(ApprovalChannelFunction.FORM_TITLE, "Title")
            .containsEntry(ApprovalChannelFunction.FORM_DESCRIPTION, "Description")
            .containsEntry(ApprovalChannelFunction.EXPIRES_AT, "2030-01-01T00:00:00Z")
            .containsEntry(ApprovalChannelFunction.PUBLIC_URL, "https://example.com")
            .containsEntry(ApprovalChannelFunction.RESUME_ID, "id")
            .containsEntry(ApprovalChannelFunction.RESUME_URL, "https://example.com/r")
            .containsEntry(ApprovalChannelFunction.SHORT_RESUME_ID, "s")
            .doesNotContainKey(ApprovalChannelFunction.REQUEST_KIND);
    }

    @Test
    void testFallbackIsSkippedOnceAnotherChannelDelivered() {
        ApprovalChannel regular = channel("slack", false);
        ApprovalChannel fallback = channel("chat", true);

        DeliveryResult result = ApprovalChannelDeliveryUtils.deliverAll(
            List.of(fallback, regular), Map.of(), FORM_URL, 0, service, actionContext);

        assertThat(result.deliveredCount()).isEqualTo(1);
        assertThat(result.lastException()).isNull();

        verify(service).executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), anyMap(), eq(FORM_URL), any(), eq(actionContext));
        verify(service, never()).executeApprovalChannel(
            eq("chat"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
    }

    @Test
    void testFallbackIsSkippedWhenADeliverySucceededBeforeTheCall() {
        DeliveryResult result = ApprovalChannelDeliveryUtils.deliverAll(
            List.of(channel("chat", true)), Map.of(), FORM_URL, 1, service, actionContext);

        assertThat(result.deliveredCount()).isEqualTo(1);

        verifyNoInteractions(service);
    }

    @Test
    void testFallbackIsUsedWhenTheOthersFail() {
        ApprovalChannel regular = channel("slack", false);
        ApprovalChannel fallback = channel("chat", true);
        IllegalStateException failure = new IllegalStateException("down");

        doThrow(failure).when(service)
            .executeApprovalChannel(eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any());

        DeliveryResult result = ApprovalChannelDeliveryUtils.deliverAll(
            List.of(regular, fallback), Map.of(), FORM_URL, 0, service, actionContext);

        assertThat(result.deliveredCount()).isEqualTo(1);
        assertThat(result.lastException()).isSameAs(failure);

        verify(service).executeApprovalChannel(
            eq("chat"), anyInt(), anyString(), anyMap(), eq(FORM_URL), any(), eq(actionContext));
    }

    @Test
    void testOneFailureDoesNotStopTheOthers() {
        IllegalStateException failure = new IllegalStateException("down");

        doThrow(failure).when(service)
            .executeApprovalChannel(eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any());

        DeliveryResult result = ApprovalChannelDeliveryUtils.deliverAll(
            List.of(channel("slack", false), channel("telegram", false)), Map.of(), FORM_URL, 0, service,
            actionContext);

        assertThat(result.deliveredCount()).isEqualTo(1);
        assertThat(result.lastException()).isSameAs(failure);

        verify(service).executeApprovalChannel(
            eq("telegram"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
    }

    @Test
    void testADisabledChannelIsAFailedChannelWhoseTextIsKept() {
        ComponentDisabledException disabledException = new ComponentDisabledException(
            "Component 'slack' is disabled.", mock(ErrorType.class));

        doThrow(disabledException).when(service)
            .executeApprovalChannel(eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
        doThrow(new IllegalStateException("https://example.com/secret")).when(service)
            .executeApprovalChannel(eq("telegram"), anyInt(), anyString(), anyMap(), anyString(), any(), any());

        DeliveryResult result = ApprovalChannelDeliveryUtils.deliverAll(
            List.of(channel("slack", false), channel("slack", false), channel("telegram", false)), Map.of(), FORM_URL,
            0, service, actionContext);

        assertThat(result.deliveredCount()).isZero();
        assertThat(result.describeFailure("Nobody was asked."))
            .isEqualTo("Nobody was asked. Component 'slack' is disabled.");
    }

    @Test
    void testAFallbackIsUsedWhenTheOtherChannelIsDisabled() {
        ComponentDisabledException disabledException = new ComponentDisabledException(
            "Component 'slack' is disabled.", mock(ErrorType.class));

        doThrow(disabledException).when(service)
            .executeApprovalChannel(eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any());

        DeliveryResult result = ApprovalChannelDeliveryUtils.deliverAll(
            List.of(channel("slack", false), channel("chat", true)), Map.of(), FORM_URL, 0, service, actionContext);

        assertThat(result.deliveredComponentNames()).containsExactly("chat");
    }

    @Test
    void testResultNamesOnlyTheChannelsThatDelivered() {
        doThrow(new IllegalStateException("down")).when(service)
            .executeApprovalChannel(eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any());

        DeliveryResult result = ApprovalChannelDeliveryUtils.deliverAll(
            List.of(channel("chat", true), channel("slack", false), channel("email", false)), Map.of(), FORM_URL, 0,
            service, actionContext);

        assertThat(result.deliveredComponentNames()).containsExactly("email");
    }

    @Test
    void testResultCarriesTheReceiptOfEachChannel() {
        ApprovalChannel slackChannel = channel("slack", false);
        ApprovalChannel telegramChannel = channel("telegram", false);
        ApprovalChannel emailChannel = channel("email", false);
        DeliveryReceipt deliveryReceipt = new DeliveryReceipt("C1", null, "1710304378.475129");

        when(service.executeApprovalChannel(eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
            .thenReturn(deliveryReceipt);
        when(
            service.executeApprovalChannel(eq("telegram"), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
                .thenReturn(Map.of("ok", true));

        DeliveryResult result = ApprovalChannelDeliveryUtils.deliverAll(
            List.of(slackChannel, telegramChannel, emailChannel), Map.of(), FORM_URL, 0, service, actionContext);

        assertThat(result.deliveredChannels()).containsExactly(
            new DeliveredChannel(slackChannel, deliveryReceipt), new DeliveredChannel(telegramChannel, null),
            new DeliveredChannel(emailChannel, null));
        assertThat(result.deliveredComponentNames()).containsExactly("slack", "telegram", "email");
        assertThat(result.deliveredCount()).isEqualTo(3);
    }

    @Test
    void testChannelParametersCannotSetWhoCanAnswer() {
        ApprovalChannel channel = new ApprovalChannel(
            "slack", 1, "slack",
            Map.of(
                "respondents", List.of(Map.of("place", "SLACK", "id", "U1ABC")), "respondentConnectionIds",
                List.of(10L), "respondentPlaces", List.of("SLACK"), "respondentsRestricted", true),
            null);

        ApprovalChannelDeliveryUtils.deliver(channel, Map.of(), FORM_URL, service, actionContext);

        verify(service).executeApprovalChannel("slack", 1, "slack", Map.of(), FORM_URL, null, actionContext);
    }

    @Test
    void testOnlyTheChatAndTheApprovalTaskChannelGetTheEmails() {
        List<ApprovalChannel> channels = List.of(
            channel("chat", false), channel("approvalTask", false), channel("slack", false),
            channel("myApprovals", false));

        ApprovalChannelDeliveryUtils.deliverAll(
            channels, Map.of("respondentEmails", List.of("ana@example.com"), "respondentsRestricted", true), FORM_URL,
            0, service, actionContext);

        for (String componentName : List.of("chat", "approvalTask")) {
            assertThat(deliveredParameters(componentName))
                .containsEntry("respondentEmails", List.of("ana@example.com"));
        }

        for (String componentName : List.of("slack", "myApprovals")) {
            assertThat(deliveredParameters(componentName))
                .containsEntry("respondentsRestricted", true)
                .doesNotContainKey("respondentEmails");
        }
    }

    @Test
    void testAnEmailInTheParametersOfAChannelIsNotUsed() {
        ApprovalChannel channel = new ApprovalChannel(
            "chat", 1, "chat", Map.of("respondentEmails", List.of("eve@example.com")), null);

        ApprovalChannelDeliveryUtils.deliver(channel, Map.of(), FORM_URL, service, actionContext);

        assertThat(deliveredParameters()).doesNotContainKey("respondentEmails");
    }

    @Test
    void testEmptyListDeliversNothing() {
        DeliveryResult result = ApprovalChannelDeliveryUtils.deliverAll(
            List.of(), Map.of(), FORM_URL, 0, service, actionContext);

        assertThat(result.deliveredCount()).isEqualTo(0);
        assertThat(result.lastException()).isNull();

        verifyNoInteractions(service);
    }

    @Test
    void testChannelCannotChooseTheRequestKind() {
        ApprovalChannel channel = new ApprovalChannel(
            "slack", 1, "slack", Map.of(ApprovalChannelFunction.REQUEST_KIND, "QUESTION", "channel", "C1"), null);

        ApprovalChannelDeliveryUtils.deliver(channel, Map.of(), FORM_URL, service, actionContext);

        assertThat(deliveredParameters()).containsEntry("channel", "C1")
            .doesNotContainKey(ApprovalChannelFunction.REQUEST_KIND);
    }

    @Test
    void testRequestSetsTheRequestKind() {
        ApprovalChannel channel = new ApprovalChannel(
            "slack", 1, "slack", Map.of(ApprovalChannelFunction.REQUEST_KIND, "OTHER"), null);

        ApprovalChannelDeliveryUtils.deliver(
            channel, Map.of(ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_QUESTION),
            FORM_URL, service, actionContext);

        assertThat(deliveredParameters())
            .containsEntry(ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_QUESTION);
    }

    @Test
    void testChannelCannotSetTheShortResumeId() {
        ApprovalChannel channel = new ApprovalChannel(
            "slack", 1, "slack", Map.of(ApprovalChannelFunction.SHORT_RESUME_ID, "forged"), null);

        ApprovalChannelDeliveryUtils.deliver(channel, Map.of(), FORM_URL, service, actionContext);

        assertThat(deliveredParameters()).doesNotContainKey(ApprovalChannelFunction.SHORT_RESUME_ID);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> deliveredParameters() {
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);

        verify(service).executeApprovalChannel(
            anyString(), anyInt(), anyString(), captor.capture(), anyString(), any(), any());

        return captor.getValue();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> deliveredParameters(String componentName) {
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);

        verify(service).executeApprovalChannel(
            eq(componentName), anyInt(), anyString(), captor.capture(), anyString(), any(), any());

        return captor.getValue();
    }

    private static ApprovalChannel channel(String name, boolean fallback) {
        return new ApprovalChannel(
            name, 1, name, Map.of(ApprovalChannelFunction.FALLBACK, fallback), null);
    }
}

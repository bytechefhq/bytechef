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

package com.bytechef.platform.component.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SuspendUtilsTest {

    private static final Instant INSTANT = Instant.parse("2026-10-16T10:15:30Z");

    @Test
    void testExtractSuspendExpiresAtReadsAnIsoString() {
        assertThat(SuspendUtils.extractSuspendExpiresAt(Map.of("suspend", Map.of("expiresAt", INSTANT.toString()))))
            .isEqualTo(INSTANT);
    }

    @Test
    void testExtractSuspendExpiresAtReadsEpochMilliseconds() {
        assertThat(
            SuspendUtils.extractSuspendExpiresAt(Map.of("suspend", Map.of("expiresAt", INSTANT.toEpochMilli()))))
                .isEqualTo(INSTANT);
    }

    @Test
    void testExtractSuspendExpiresAtIgnoresAnUnparseableValue() {
        assertThat(SuspendUtils.extractSuspendExpiresAt(Map.of("suspend", Map.of("expiresAt", "tomorrow")))).isNull();
        assertThat(SuspendUtils.extractSuspendExpiresAt(Map.of())).isNull();
    }

    @Test
    void testExtractSuspendExpiresAtReadsASuspendInstance() {
        Suspend suspend = new Suspend(Map.of("approvalRaisedAt", INSTANT.toString()), INSTANT.plusSeconds(60));

        Map<String, ?> metadata = Map.of("suspend", suspend);

        assertThat(SuspendUtils.extractSuspendExpiresAt(metadata)).isEqualTo(INSTANT.plusSeconds(60));
        assertThat(SuspendUtils.extractApprovalRaisedAt(metadata)).isEqualTo(INSTANT);
    }

    @Test
    void testExtractApprovalRaisedAtReadsTheContinueParameters() {
        Map<String, ?> metadata = Map.of(
            "suspend", Map.of("continueParameters", Map.of("approvalRaisedAt", INSTANT.toString())));

        assertThat(SuspendUtils.extractApprovalRaisedAt(metadata)).isEqualTo(INSTANT);
        assertThat(SuspendUtils.extractApprovalRaisedAt(Map.of("suspend", Map.of()))).isNull();
    }

    @Test
    void testExtractDeliveredChannelsReadsTheContinueParameters() {
        assertThat(
            SuspendUtils.extractDeliveredChannels(
                Map.of("suspend", Map.of("continueParameters", Map.of("deliveredChannels", List.of("chat", 1))))))
                    .containsExactly("chat");
        assertThat(
            SuspendUtils.extractDeliveredChannels(
                Map.of("suspend", new Suspend(Map.of("deliveredChannels", List.of("slack")), INSTANT))))
                    .containsExactly("slack");
        assertThat(
            SuspendUtils.extractDeliveredChannels(
                Map.of("suspend", Map.of("continueParameters", Map.of("deliveredChannels", "chat")))))
                    .isEmpty();
        assertThat(SuspendUtils.extractDeliveredChannels(Map.of("suspend", Map.of("continueParameters", Map.of()))))
            .isEmpty();
        assertThat(SuspendUtils.extractDeliveredChannels(Map.of())).isEmpty();
    }

    @Test
    void testExtractRespondentsReadsTheContinueParameters() {
        Object storedRespondents = List.of(Map.of("place", "SLACK", "id", "U1", "name", "Ana"));

        Map<String, ?> metadata = Map.of(
            "suspend", Map.of("continueParameters", Map.of("respondents", storedRespondents)));

        Respondent respondent = new Respondent(Place.SLACK, "U1", "Ana");

        assertThat(SuspendUtils.extractRespondents(metadata)).contains(List.of(respondent));
        assertThat(
            SuspendUtils.extractRespondents(
                Map.of("suspend", new Suspend(Map.of("respondents", storedRespondents), INSTANT))))
                    .contains(List.of(respondent));
    }

    @Test
    void testExtractRespondentsTellsAnEmptyListFromNoList() {
        assertThat(
            SuspendUtils.extractRespondents(
                Map.of("suspend", Map.of("continueParameters", Map.of("respondents", List.of())))))
                    .contains(List.of());
        assertThat(SuspendUtils.extractRespondents(Map.of("suspend", Map.of("continueParameters", Map.of()))))
            .isEmpty();
        assertThat(SuspendUtils.extractRespondents(Map.of("suspend", Map.of()))).isEmpty();
        assertThat(SuspendUtils.extractRespondents(Map.of())).isEmpty();
    }

    @Test
    void testExtractRespondentConnectionIdsReadsTheContinueParameters() {
        assertThat(
            SuspendUtils.extractRespondentConnectionIds(
                Map.of("suspend", Map.of("continueParameters", Map.of("respondentConnectionIds", List.of(10, 11))))))
                    .containsExactlyInAnyOrder(10L, 11L);
        assertThat(
            SuspendUtils.extractRespondentConnectionIds(
                Map.of("suspend", new Suspend(Map.of("respondentConnectionIds", List.of(10L)), INSTANT))))
                    .containsExactly(10L);
        assertThat(SuspendUtils.extractRespondentConnectionIds(Map.of("suspend", Map.of()))).isEmpty();
        assertThat(SuspendUtils.extractRespondentConnectionIds(Map.of())).isEmpty();
    }

    @Test
    void testExtractRespondentsFailsForAnUnreadableList() {
        Map<String, ?> metadata = Map.of(
            "suspend", Map.of("continueParameters", Map.of("respondents", List.of("U1"))));

        assertThatThrownBy(() -> SuspendUtils.extractRespondents(metadata))
            .isInstanceOf(IllegalArgumentException.class);
    }
}

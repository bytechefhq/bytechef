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

package com.bytechef.platform.ai.approval;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApprovalRequestEventsTest {

    @Test
    void testBuildApprovalRequestEventDataKeepsAQuestionKind() {
        Map<String, Object> eventData = ApprovalRequestEvents.buildApprovalRequestEventData(
            ParametersFactory.create(
                Map.of(
                    ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_QUESTION,
                    ApprovalChannelFunction.RESUME_ID, "abc123")),
            "https://example.com/resume/abc123");

        assertThat(eventData).containsEntry(ApprovalChannelFunction.REQUEST_KIND, "QUESTION");
    }

    @Test
    void testBuildApprovalRequestEventDataKeepsAFormKind() {
        Map<String, Object> eventData = ApprovalRequestEvents.buildApprovalRequestEventData(
            ParametersFactory.create(
                Map.of(
                    ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_FORM,
                    ApprovalChannelFunction.RESUME_ID, "abc123")),
            "https://example.com/resume/abc123");

        assertThat(eventData).containsEntry(ApprovalChannelFunction.REQUEST_KIND, "FORM");
    }

    @Test
    void testBuildApprovalRequestEventDataTellsWhenTheRequestWasRaised() {
        Instant startedAt = Instant.now();

        Map<String, Object> eventData = ApprovalRequestEvents.buildApprovalRequestEventData(
            ParametersFactory.create(Map.of(ApprovalChannelFunction.RESUME_ID, "abc123")),
            "https://example.com/resume/abc123");

        assertThat(Instant.parse((String) eventData.get(ApprovalRequestEvents.REQUESTED_AT)))
            .isBetween(startedAt, Instant.now());
    }

    @Test
    void testBuildApprovalRequestEventDataHasNoKindForAnApproval() {
        Map<String, Object> eventData = ApprovalRequestEvents.buildApprovalRequestEventData(
            ParametersFactory.create(Map.of(ApprovalChannelFunction.RESUME_ID, "abc123")),
            "https://example.com/resume/abc123");

        assertThat(eventData).doesNotContainKey(ApprovalChannelFunction.REQUEST_KIND);
    }
}

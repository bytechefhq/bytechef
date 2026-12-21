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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApprovalChannelDescriptionsTest {

    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);

    @Test
    void testDescribeChannelsLabelsTheChannelsOfOneComponentByTheirElementTitles() {
        stubTitle("sms", "SMS");
        stubTitle("whatsApp", "WhatsApp");

        assertThat(
            ApprovalChannelDescriptions.describeChannels(
                List.of(createApprovalChannel("sms"), createApprovalChannel("whatsApp")),
                clusterElementDefinitionService))
                    .containsExactly(
                        Map.of("clusterElementName", "sms", "componentName", "twilio", "label", "SMS"),
                        Map.of("clusterElementName", "whatsApp", "componentName", "twilio", "label", "WhatsApp"));
    }

    @Test
    void testDescribeChannelsLabelsAChannelWithoutADefinitionByItsElementName() {
        when(clusterElementDefinitionService.getClusterElementDefinition("twilio", 1, "sms"))
            .thenThrow(new IllegalArgumentException("Component definition not found"));
        stubTitle("whatsApp", "WhatsApp");

        assertThat(
            ApprovalChannelDescriptions.describeChannels(
                List.of(createApprovalChannel("sms"), createApprovalChannel("whatsApp")),
                clusterElementDefinitionService))
                    .containsExactly(
                        Map.of("clusterElementName", "sms", "componentName", "twilio", "label", "sms"),
                        Map.of("clusterElementName", "whatsApp", "componentName", "twilio", "label", "WhatsApp"));
    }

    @Test
    void testDescribeChannelsLabelsAChannelWithoutATitleByItsElementName() {
        stubTitle("sms", null);

        assertThat(
            ApprovalChannelDescriptions.describeChannels(
                List.of(createApprovalChannel("sms")), clusterElementDefinitionService))
                    .containsExactly(
                        Map.of("clusterElementName", "sms", "componentName", "twilio", "label", "sms"));
    }

    @Test
    void testDescribeChannelsLeavesOutTheFallbackChannelsWhenAnotherChannelIsConfigured() {
        stubTitle("sms", "SMS");
        stubTitle("whatsApp", "WhatsApp");

        assertThat(
            ApprovalChannelDescriptions.describeChannels(
                List.of(createFallbackApprovalChannel("sms"), createApprovalChannel("whatsApp")),
                clusterElementDefinitionService))
                    .containsExactly(
                        Map.of("clusterElementName", "whatsApp", "componentName", "twilio", "label", "WhatsApp"));
    }

    @Test
    void testDescribeChannelsKeepsTheFallbackChannelsWhenNoOtherChannelIsConfigured() {
        stubTitle("sms", "SMS");
        stubTitle("whatsApp", "WhatsApp");

        assertThat(
            ApprovalChannelDescriptions.describeChannels(
                List.of(createFallbackApprovalChannel("sms"), createFallbackApprovalChannel("whatsApp")),
                clusterElementDefinitionService))
                    .containsExactly(
                        Map.of("clusterElementName", "sms", "componentName", "twilio", "label", "SMS"),
                        Map.of("clusterElementName", "whatsApp", "componentName", "twilio", "label", "WhatsApp"));
    }

    private static ApprovalChannel createApprovalChannel(String clusterElementName) {
        return new ApprovalChannel("twilio", 1, clusterElementName, Map.of(), null);
    }

    private static ApprovalChannel createFallbackApprovalChannel(String clusterElementName) {
        return new ApprovalChannel("twilio", 1, clusterElementName, Map.of("fallback", true), null);
    }

    private void stubTitle(String clusterElementName, @Nullable String title) {
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getTitle()).thenReturn(title);
        when(clusterElementDefinitionService.getClusterElementDefinition("twilio", 1, clusterElementName))
            .thenReturn(clusterElementDefinition);
    }
}

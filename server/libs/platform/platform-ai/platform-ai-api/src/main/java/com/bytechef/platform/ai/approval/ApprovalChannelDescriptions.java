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

import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class ApprovalChannelDescriptions {

    private static final String CLUSTER_ELEMENT_NAME = "clusterElementName";
    private static final String COMPONENT_NAME = "componentName";
    private static final String LABEL = "label";

    private static final Logger log = LoggerFactory.getLogger(ApprovalChannelDescriptions.class);

    private ApprovalChannelDescriptions() {
    }

    public static List<Map<String, String>> describeChannels(
        List<ApprovalChannel> approvalChannels, ClusterElementDefinitionService clusterElementDefinitionService) {

        boolean onlyFallbackChannels = approvalChannels.stream()
            .allMatch(ApprovalChannel::fallback);

        return approvalChannels.stream()
            .filter(approvalChannel -> onlyFallbackChannels || !approvalChannel.fallback())
            .map(approvalChannel -> Map.of(
                CLUSTER_ELEMENT_NAME, approvalChannel.clusterElementName(),
                COMPONENT_NAME, approvalChannel.componentName(),
                LABEL, getLabel(approvalChannel, clusterElementDefinitionService)))
            .toList();
    }

    private static String getLabel(
        ApprovalChannel approvalChannel, ClusterElementDefinitionService clusterElementDefinitionService) {

        try {
            ClusterElementDefinition clusterElementDefinition =
                clusterElementDefinitionService.getClusterElementDefinition(
                    approvalChannel.componentName(), approvalChannel.componentVersion(),
                    approvalChannel.clusterElementName());

            String title = clusterElementDefinition.getTitle();

            if (title != null && !title.isBlank()) {
                return title;
            }
        } catch (RuntimeException exception) {
            log.warn(
                "The title of approval channel {}/{} could not be read, so its name is used instead",
                approvalChannel.componentName(), approvalChannel.clusterElementName(), exception);
        }

        return approvalChannel.clusterElementName();
    }
}

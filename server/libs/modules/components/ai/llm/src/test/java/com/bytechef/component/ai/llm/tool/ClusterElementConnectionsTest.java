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

package com.bytechef.component.ai.llm.tool;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ClusterElementConnectionsTest {

    private static final Map<String, Object> SCRIPT_TOOL = Map.of(
        "name", "script_1", "type", "script/v1/javaScript", "connections",
        Map.of("gmail", Map.of("componentName", "gmail", "componentVersion", 1)));
    private static final Map<String, Object> SKILLS_TOOL = Map.of(
        "name", "aiAgentUtils_1", "type", "aiAgentUtils/v1/skillsTool");

    @Test
    void testOfLeavesOutTheConnectionsOfOtherElements() {
        ClusterElementMap clusterElementMap = createClusterElementMap(SKILLS_TOOL, SCRIPT_TOOL);

        assertThat(getConnectionNames(clusterElementMap, "aiAgentUtils_1", "openAi_1", "gmail", "slack"))
            .containsExactlyInAnyOrder("slack");
        assertThat(getConnectionNames(clusterElementMap, "script_1", "openAi_1", "gmail", "slack"))
            .containsExactlyInAnyOrder("gmail", "slack");
    }

    @Test
    void testOfLeavesOutTheConnectionsOfNestedElements() {
        Map<String, Object> approvalGate = Map.of(
            "name", "aiAgentUtils_2", "type", "aiAgentUtils/v1/approvalToolGate", "clusterElements",
            Map.of("tools", List.of(SCRIPT_TOOL)));

        ClusterElementMap clusterElementMap = createClusterElementMap(SKILLS_TOOL, approvalGate);

        assertThat(getConnectionNames(clusterElementMap, "aiAgentUtils_1", "gmail", "slack"))
            .containsExactlyInAnyOrder("slack");
        assertThat(getConnectionNames(clusterElementMap, "aiAgentUtils_2", "gmail", "slack"))
            .containsExactlyInAnyOrder("gmail", "slack");
    }

    @Test
    void testOfKeepsAConnectionThatTwoElementsDeclare() {
        Map<String, Object> pythonTool = Map.of(
            "name", "script_2", "type", "script/v1/python", "connections",
            Map.of("gmail", Map.of("componentName", "gmail", "componentVersion", 1)));

        ClusterElementMap clusterElementMap = createClusterElementMap(SCRIPT_TOOL, pythonTool);

        assertThat(getConnectionNames(clusterElementMap, "script_1", "gmail")).containsExactly("gmail");
        assertThat(getConnectionNames(clusterElementMap, "script_2", "gmail")).containsExactly("gmail");
    }

    @Test
    void testOfWarnsWhenASkillLosesAConnectionToAnElementWithTheSameName() {
        assertThat(getWarnings("aiAgentUtils_1", "gmail")).singleElement(InstanceOfAssertFactories.STRING)
            .contains("aiAgentUtils_1", "gmail");
    }

    @Test
    void testOfDoesNotWarnAboutAConnectionThatIsNotNamedAfterItsComponent() {
        assertThat(getWarnings("aiAgentUtils_1", "slack")).isEmpty();
    }

    @Test
    void testOfDoesNotWarnAboutAnotherElementThanTheSkills() {
        assertThat(getWarnings("openAi_1", "gmail")).isEmpty();
    }

    private static ClusterElementMap createClusterElementMap(Map<String, Object> tool1, Map<String, Object> tool2) {
        return ClusterElementMap.of(
            Map.of(
                "clusterElements",
                Map.of(
                    "model", Map.of("name", "openAi_1", "type", "openAi/v1/model"), "tools",
                    List.of(tool1, tool2))));
    }

    private static List<String> getConnectionNames(
        ClusterElementMap clusterElementMap, String workflowNodeName, String... connectionNames) {

        ClusterElement clusterElement = clusterElementMap.getClusterElement(
            BaseToolFunction.TOOLS, workflowNodeName);

        Map<String, ComponentConnection> componentConnections = new HashMap<>();

        for (String connectionName : connectionNames) {
            componentConnections.put(connectionName, new ComponentConnection("test", 1, 1L, Map.of(), null));
        }

        Map<String, ComponentConnection> elementConnections = ClusterElementConnections.of(
            clusterElementMap, clusterElement, componentConnections);

        return List.copyOf(elementConnections.keySet());
    }

    private static List<String> getWarnings(String workflowNodeName, String connectionComponentName) {
        Map<String, Object> imageTool = Map.of("name", "openAi_1", "type", "openAi/v1/createImage");

        ClusterElementMap clusterElementMap = ClusterElementMap.of(
            Map.of("clusterElements", Map.of("tools", List.of(SKILLS_TOOL, SCRIPT_TOOL, imageTool))));

        Logger logger = (Logger) LoggerFactory.getLogger(ClusterElementConnections.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        logger.addAppender(listAppender);

        try {
            ClusterElementConnections.of(
                clusterElementMap, clusterElementMap.getClusterElement(BaseToolFunction.TOOLS, workflowNodeName),
                Map.of("gmail", new ComponentConnection(connectionComponentName, 1, 1L, Map.of(), null)));
        } finally {
            logger.detachAppender(listAppender);
        }

        return listAppender.list.stream()
            .filter(loggingEvent -> loggingEvent.getLevel() == Level.WARN)
            .map(ILoggingEvent::getFormattedMessage)
            .toList();
    }
}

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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowViewerShaperTest {

    private static final String DEFINITION_JSON =
        "{\"label\":\"Test\",\"triggers\":[{\"name\":\"trigger_1\",\"type\":\"manual/v1/manual\"}]}";
    private static final String OUTLINE_RESULT = "{\"id\":\"abc\",\"outline\":\"version 1\"}";

    private final ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);

    @Test
    void testShapeReadsTheDefinitionString() {
        assertDefinition(
            newShaper(null).shape("{\"id\":\"abc\",\"definition\":" + JsonUtils.write(DEFINITION_JSON) + "}"));
    }

    @Test
    void testShapeReadsADefinitionObject() {
        assertDefinition(newShaper(null).shape("{\"id\":\"abc\",\"definition\":" + DEFINITION_JSON + "}"));
    }

    @Test
    void testShapeLoadsTheDefinitionOfAnOutlineResultById() {
        ProjectWorkflowDTO projectWorkflowDTO = mock(ProjectWorkflowDTO.class);

        when(projectWorkflowDTO.getDefinition()).thenReturn(DEFINITION_JSON);
        when(projectWorkflowFacade.getProjectWorkflow("abc")).thenReturn(projectWorkflowDTO);

        assertDefinition(newShaper(projectWorkflowFacade).shape(OUTLINE_RESULT));
    }

    @Test
    void testShapeHidesTheRespondentsOfAnAgentWorkflow() {
        ProjectWorkflowDTO projectWorkflowDTO = mock(ProjectWorkflowDTO.class);

        when(projectWorkflowDTO.getDefinition()).thenReturn("""
            {"tasks": [{"name": "aiAgent_1", "clusterElements": {"tools": [
                {"name": "approval_1", "type": "approval/v1/requestApproval", "parameters": {
                    "respondents": [{"place": "BYTECHEF", "id": "ana@example.com"}]}}]}}]}""");
        when(projectWorkflowDTO.getProjectWorkflowType()).thenReturn(ProjectWorkflowType.AI_AGENT);
        when(projectWorkflowFacade.getProjectWorkflow("abc")).thenReturn(projectWorkflowDTO);

        assertThat(JsonUtils.write(newShaper(projectWorkflowFacade).shape(OUTLINE_RESULT)))
            .contains("approval_1")
            .doesNotContain("respondents", "ana@example.com");
    }

    @Test
    void testShapeReturnsNullWhenTheDefinitionCannotBeLoaded() {
        when(projectWorkflowFacade.getProjectWorkflow("abc")).thenThrow(new IllegalStateException("gone"));

        assertThat(newShaper(projectWorkflowFacade).shape(OUTLINE_RESULT)).isNull();
        assertThat(newShaper(null).shape(OUTLINE_RESULT)).isNull();
    }

    @Test
    void testShapeReturnsNullWithoutADefinition() {
        assertThat(newShaper(null).shape("{\"error\":\"Workflow not found\"}")).isNull();
        assertThat(newShaper(null).shape("{\"id\":\"abc\",\"definition\":\" \"}")).isNull();
    }

    @SuppressWarnings("unchecked")
    private static void assertDefinition(Map<String, Object> structuredContent) {
        assertThat(structuredContent).containsOnlyKeys("definition");

        Map<String, Object> definition = (Map<String, Object>) structuredContent.get("definition");

        assertThat(definition).containsEntry("label", "Test");
        assertThat(definition.get("triggers")).isInstanceOf(List.class);
    }

    private static WorkflowViewerShaper newShaper(ProjectWorkflowFacade projectWorkflowFacade) {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        if (projectWorkflowFacade != null) {
            beanFactory.registerSingleton("projectWorkflowFacade", projectWorkflowFacade);
        }

        return new WorkflowViewerShaper(beanFactory.getBeanProvider(ProjectWorkflowFacade.class));
    }
}

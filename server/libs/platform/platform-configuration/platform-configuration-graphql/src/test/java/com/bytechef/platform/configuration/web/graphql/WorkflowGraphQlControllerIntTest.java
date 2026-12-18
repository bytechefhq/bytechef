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

package com.bytechef.platform.configuration.web.graphql;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.dto.WorkflowDTO;
import com.bytechef.platform.configuration.dto.WorkflowTaskDTO;
import com.bytechef.platform.configuration.web.graphql.config.PlatformConfigurationGraphQlConfigurationSharedMocks;
import com.bytechef.platform.configuration.web.graphql.config.PlatformConfigurationGraphQlTestConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.ContextConfiguration;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    PlatformConfigurationGraphQlTestConfiguration.class,
    WorkflowGraphQLController.class,
    WorkflowGraphQlControllerIntTest.TestWorkflowGraphQlController.class
})
@ExtendWith(ObjectMapperSetupExtension.class)
@GraphQlTest(
    controllers = {
        WorkflowGraphQLController.class, WorkflowGraphQlControllerIntTest.TestWorkflowGraphQlController.class
    },
    properties = {
        "bytechef.coordinator.enabled=true",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
@PlatformConfigurationGraphQlConfigurationSharedMocks
public class WorkflowGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @Test
    void testWorkflowTasksTellWhetherTheyAreDisabled() {
        this.graphQlTester
            .document("""
                query {
                    testWorkflow {
                        tasks {
                            name
                            disabled
                        }
                    }
                }
                """)
            .execute()
            .path("testWorkflow.tasks[*].disabled")
            .entityList(Boolean.class)
            .containsExactly(true, false);
    }

    @Controller
    static class TestWorkflowGraphQlController {

        @QueryMapping
        WorkflowDTO testWorkflow() {
            Workflow workflow = new Workflow("{\"label\": \"Workflow\"}", Workflow.Format.JSON);

            return new WorkflowDTO(
                workflow,
                List.of(
                    workflowTaskDTO(Map.of("name", "slack_1", "type", "slack/v1/sendMessage", "disabled", true)),
                    workflowTaskDTO(Map.of("name", "slack_2", "type", "slack/v1/sendMessage"))),
                List.of());
        }

        private static WorkflowTaskDTO workflowTaskDTO(Map<String, ?> source) {
            return new WorkflowTaskDTO(new WorkflowTask(source), false, ClusterElementMap.of(Map.of()), List.of());
        }
    }
}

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

import static com.bytechef.platform.workflow.task.dispatcher.definition.TaskDispatcherDsl.array;
import static com.bytechef.platform.workflow.task.dispatcher.definition.TaskDispatcherDsl.task;
import static com.bytechef.platform.workflow.task.dispatcher.definition.TaskDispatcherDsl.taskDispatcher;
import static org.mockito.Mockito.when;

import com.bytechef.platform.configuration.web.graphql.config.PlatformConfigurationGraphQlConfigurationSharedMocks;
import com.bytechef.platform.configuration.web.graphql.config.PlatformConfigurationGraphQlTestConfiguration;
import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    PlatformConfigurationGraphQlTestConfiguration.class,
    TaskDispatcherDefinitionGraphQlController.class
})
@GraphQlTest(
    controllers = TaskDispatcherDefinitionGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
@PlatformConfigurationGraphQlConfigurationSharedMocks
class TaskDispatcherDefinitionGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private TaskDispatcherDefinitionService taskDispatcherDefinitionService;

    @Test
    void testTaskDispatcherDefinitionsReturnsTaskProperties() {
        when(taskDispatcherDefinitionService.getTaskDispatcherDefinitions()).thenReturn(
            List.of(
                new TaskDispatcherDefinition(
                    taskDispatcher("loop")
                        .taskProperties(task("iteratee"), array("branches").items(task("branch"))))));

        this.graphQlTester
            .document("""
                query {
                    taskDispatcherDefinitions {
                        taskProperties {
                            __typename
                            name
                            type
                            ... on ArrayProperty {
                                items {
                                    __typename
                                    name
                                }
                            }
                        }
                    }
                }
                """)
            .execute()
            .path("taskDispatcherDefinitions[0].taskProperties")
            .matchesJson("""
                [
                    {
                        "__typename": "TaskProperty",
                        "name": "iteratee",
                        "type": "TASK"
                    },
                    {
                        "__typename": "ArrayProperty",
                        "name": "branches",
                        "type": "ARRAY",
                        "items": [
                            {
                                "__typename": "TaskProperty",
                                "name": "branch"
                            }
                        ]
                    }
                ]
                """);
    }
}

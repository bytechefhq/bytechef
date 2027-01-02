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

package com.bytechef.component.script.action;

import static com.bytechef.platform.component.definition.ScriptComponentDefinition.SCRIPT;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.DOCKER;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.TASK_RUNNER;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.TYPE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.TaskRunnerRegistry;
import com.bytechef.platform.component.runner.docker.DockerTaskRunnerBackend;
import com.bytechef.platform.component.runner.external.RemoteTaskRunner;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Runs the default script of every language in its default image. The images take about 7 GB, so the test runs only
 * when asked for: set BYTECHEF_SCRIPT_LANGUAGE_IMAGES_TEST=true after changing an image or an interpreter.
 *
 * @author Ivica Cardic
 */
@EnabledIfEnvironmentVariable(named = "BYTECHEF_SCRIPT_LANGUAGE_IMAGES_TEST", matches = "true")
@ExtendWith(ObjectMapperSetupExtension.class)
class ScriptLanguageActionIntTest {

    private final TaskRunnerRegistry taskRunnerRegistry = mock(TaskRunnerRegistry.class);

    @ParameterizedTest
    @EnumSource(ScriptLanguage.class)
    void testTheDefaultScriptRunsInTheDefaultImage(ScriptLanguage scriptLanguage) throws Exception {
        when(taskRunnerRegistry.getTaskRunner(DOCKER))
            .thenReturn(new RemoteTaskRunner(new DockerTaskRunnerBackend(), new ApplicationProperties()));

        MultipleConnectionsPerformFunction performFunction = ScriptLanguageAction.of(scriptLanguage, taskRunnerRegistry)
            .getPerform()
            .orElseThrow();

        Object output = performFunction.apply(
            ParametersFactory.create(
                Map.of(SCRIPT, scriptLanguage.getDefaultScript(), TASK_RUNNER, Map.of(TYPE, DOCKER))),
            Map.of(), ParametersFactory.create(Map.of()), mock(ActionContext.class));

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) output;

        String greeting = "Hello from " + scriptLanguage.getTitle();

        assertThat(result)
            .containsEntry("exitCode", 0)
            .containsEntry("vars", Map.of("greeting", greeting));
        assertThat((String) result.get("stdout")).contains(greeting);
    }
}

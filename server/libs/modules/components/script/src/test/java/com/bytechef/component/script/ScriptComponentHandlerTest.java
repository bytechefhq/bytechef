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

package com.bytechef.component.script;

import static com.bytechef.platform.component.runner.TaskRunnerConstants.CPU;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.CREDENTIALS;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.DELETE;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.DOCKER;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.ENTRYPOINT;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.ENV;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.EXTRA_HOSTS;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.GRAALVM;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.IMAGE;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.INPUT_FILES;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.KILL_GRACE_PERIOD;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.MEMORY;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.NETWORK_MODE;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.OUTPUT_FILES;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.PRIVILEGED;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.PROCESS;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.PULL_POLICY;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.RESUME;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.TASK_RUNNER;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.TIMEOUT;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.TYPE;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.USER;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.WAIT_UNTIL_COMPLETION;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.WAIT_UNTIL_RUNNING;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ObjectProperty;
import com.bytechef.component.definition.Property.StringProperty;
import com.bytechef.component.script.action.ScriptLanguage;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.runner.GraalVmTaskRunner;
import com.bytechef.platform.component.runner.TaskRunnerRegistry;
import com.bytechef.platform.component.runner.TaskRunnerRegistryImpl;
import com.bytechef.platform.component.runner.docker.DockerTaskRunnerBackend;
import com.bytechef.platform.component.runner.external.ProcessTaskRunner;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Matija Petanjek
 * @author Ivica Cardic
 */
public class ScriptComponentHandlerTest {

    private static final List<String> ALWAYS_VISIBLE_PROPERTY_NAMES = List.of("input", "script", TASK_RUNNER);

    private static final List<String> GRAALVM_ACTION_NAMES = List.of("javascript", "python");

    private final ComponentDefinition componentDefinition = new ScriptComponentHandler(
        null, createTaskRunnerRegistry()).getDefinition();

    @Test
    public void testGetDefinition() {
        JsonFileAssert.assertEquals("definition/script_v1.json", componentDefinition);
    }

    @Test
    public void testTheJavaScriptAndPythonActionsOfferEveryEnabledTaskRunner() {
        List<ActionDefinition> actionDefinitions = componentDefinition.getActions();

        assertThat(actionDefinitions).isNotEmpty();

        for (ActionDefinition actionDefinition : actionDefinitions) {
            if (!GRAALVM_ACTION_NAMES.contains(actionDefinition.getName())) {
                continue;
            }

            StringProperty typeProperty = findTaskRunnerTypeProperty(actionDefinition);

            assertThat(optionValues(typeProperty)).containsExactly(DOCKER, GRAALVM, PROCESS);
            assertThat(typeProperty.getDefaultValue()).contains(GRAALVM);
        }
    }

    @Test
    public void testEveryOtherActionOffersOnlyTheExternalTaskRunners() {
        List<ActionDefinition> actionDefinitions = componentDefinition.getActions()
            .stream()
            .filter(actionDefinition -> !GRAALVM_ACTION_NAMES.contains(actionDefinition.getName()))
            .toList();

        assertThat(actionDefinitions).hasSize(ScriptLanguage.values().length + 1);

        for (ActionDefinition actionDefinition : actionDefinitions) {
            StringProperty typeProperty = findTaskRunnerTypeProperty(actionDefinition);

            assertThat(optionValues(typeProperty)).containsExactly(DOCKER, PROCESS);
            assertThat(typeProperty.getDefaultValue()).contains(PROCESS);
        }
    }

    @Test
    public void testEveryActionOffersTheDockerRunnerProperties() {
        List<ActionDefinition> actionDefinitions = componentDefinition.getActions();

        for (ActionDefinition actionDefinition : actionDefinitions) {
            ObjectProperty taskRunnerProperty = findTaskRunnerProperty(actionDefinition);

            Map<String, Optional<String>> displayConditions = displayConditionsByName(
                taskRunnerProperty.getProperties());

            assertThat(displayConditions).containsKeys(
                CPU, ENTRYPOINT, EXTRA_HOSTS, IMAGE, MEMORY, NETWORK_MODE, PULL_POLICY, USER, PRIVILEGED, CREDENTIALS,
                KILL_GRACE_PERIOD, RESUME, DELETE, WAIT_UNTIL_RUNNING, WAIT_UNTIL_COMPLETION);
        }
    }

    @Test
    public void testEveryRunnerContributedPropertyCarriesADisplayCondition() {
        List<ActionDefinition> actionDefinitions = componentDefinition.getActions();

        for (ActionDefinition actionDefinition : actionDefinitions) {
            Map<String, Optional<String>> displayConditions = displayConditionsByName(
                actionDefinition.getProperties());

            ALWAYS_VISIBLE_PROPERTY_NAMES.forEach(displayConditions::remove);

            assertThat(displayConditions).containsKeys(ENV, INPUT_FILES, OUTPUT_FILES, TIMEOUT);

            assertDisplayConditionsArePresent(displayConditions, actionDefinition.getName());

            ObjectProperty taskRunnerProperty = findTaskRunnerProperty(actionDefinition);

            Map<String, Optional<String>> runnerDisplayConditions = displayConditionsByName(
                taskRunnerProperty.getProperties());

            runnerDisplayConditions.remove(TYPE);

            assertDisplayConditionsArePresent(runnerDisplayConditions, actionDefinition.getName());
        }
    }

    private static void assertDisplayConditionsArePresent(
        Map<String, Optional<String>> displayConditions, String actionName) {

        for (Map.Entry<String, Optional<String>> entry : displayConditions.entrySet()) {
            assertThat(entry.getValue())
                .as("property '%s' of action '%s' must be shown only for the runners that support it",
                    entry.getKey(), actionName)
                .isPresent();
        }
    }

    private static Map<String, Optional<String>> displayConditionsByName(List<? extends Property> properties) {
        Map<String, Optional<String>> displayConditions = new LinkedHashMap<>();

        for (Property property : properties) {
            displayConditions.put(property.getName(), property.getDisplayCondition());
        }

        return displayConditions;
    }

    private static List<String> optionValues(StringProperty typeProperty) {
        return typeProperty.getOptions()
            .stream()
            .map(Option::getValue)
            .toList();
    }

    private static StringProperty findTaskRunnerTypeProperty(ActionDefinition actionDefinition) {
        ObjectProperty taskRunnerProperty = findTaskRunnerProperty(actionDefinition);

        return taskRunnerProperty.getProperties()
            .stream()
            .filter(property -> TYPE.equals(property.getName()))
            .map(StringProperty.class::cast)
            .findFirst()
            .orElseThrow();
    }

    private static ObjectProperty findTaskRunnerProperty(ActionDefinition actionDefinition) {
        List<? extends Property> properties = actionDefinition.getProperties();

        return properties.stream()
            .filter(property -> TASK_RUNNER.equals(property.getName()))
            .map(ObjectProperty.class::cast)
            .findFirst()
            .orElseThrow();
    }

    private static TaskRunnerRegistry createTaskRunnerRegistry() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Script script = applicationProperties.getScript();

        Map<String, ApplicationProperties.Script.Runner> runners = new HashMap<>();

        for (String type : List.of(DOCKER, GRAALVM, PROCESS)) {
            ApplicationProperties.Script.Runner runner = new ApplicationProperties.Script.Runner();

            runner.setEnabled(true);

            runners.put(type, runner);
        }

        script.setRunners(runners);

        return new TaskRunnerRegistryImpl(
            List.of(new GraalVmTaskRunner(null, applicationProperties), new ProcessTaskRunner(applicationProperties)),
            List.of(new DockerTaskRunnerBackend()), applicationProperties);
    }
}

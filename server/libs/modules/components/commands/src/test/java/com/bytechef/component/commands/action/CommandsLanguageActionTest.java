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

package com.bytechef.component.commands.action;

import static com.bytechef.component.commands.constant.CommandsConstants.COMMANDS;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.PROCESS;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.TASK_RUNNER;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.TYPE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.TaskRunner;
import com.bytechef.platform.component.runner.TaskRunnerRegistry;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.TaskRunnerResult;
import com.bytechef.platform.component.runner.external.ExternalLanguage;
import com.bytechef.platform.component.runner.external.ProcessTaskRunner;
import com.bytechef.platform.component.runner.remote.DefaultImages;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CommandsLanguageActionTest {

    private final TaskRunnerRegistry taskRunnerRegistry = mock(TaskRunnerRegistry.class);

    @ParameterizedTest
    @EnumSource(CommandsLanguage.class)
    void testTheTaskRunnersKnowEachLanguage(CommandsLanguage commandsLanguage) throws Exception {
        TaskRunner taskRunner = mock(TaskRunner.class);

        when(taskRunnerRegistry.getTaskRunner(PROCESS)).thenReturn(taskRunner);
        when(taskRunner.run(any())).thenReturn(new TaskRunnerResult(Map.of(), 0, "", "", Map.of()));

        perform(commandsLanguage, List.of("first", "second"));

        ArgumentCaptor<TaskRunnerRequest> requestCaptor = ArgumentCaptor.forClass(TaskRunnerRequest.class);

        verify(taskRunner).run(requestCaptor.capture());

        TaskRunnerRequest taskRunnerRequest = requestCaptor.getValue();

        assertThat(taskRunnerRequest.commands()).containsExactly("first", "second");
        assertThat(ExternalLanguage.find(taskRunnerRequest.languageId())).isPresent();
        assertThat(DefaultImages.find(taskRunnerRequest.languageId())).isPresent();
    }

    @ParameterizedTest
    @MethodSource("lines")
    void testTheLinesRunAsOneFile(CommandsLanguage commandsLanguage, List<String> lines) throws Exception {
        ExternalLanguage externalLanguage = ExternalLanguage.of(commandsLanguage.getName());

        List<String> interpreter = externalLanguage.getInterpreter();

        assumeTrue(isOnPath(interpreter.getFirst()));

        when(taskRunnerRegistry.getTaskRunner(PROCESS))
            .thenReturn(new ProcessTaskRunner(new ApplicationProperties()));

        assertThat(perform(commandsLanguage, lines))
            .containsEntry("exitCode", 0)
            .containsEntry("stdout", "42\n");
    }

    static Stream<Arguments> lines() {
        return Stream.of(
            Arguments.of(CommandsLanguage.BUN, List.of("const value: number = 21;", "console.log(value * 2);")),
            Arguments.of(
                CommandsLanguage.GO,
                List.of(
                    "package main", "import \"fmt\"", "func main() {", "value := 21", "fmt.Println(value * 2)", "}")),
            Arguments.of(CommandsLanguage.PERL, List.of("my $value = 21;", "print $value * 2, \"\\n\";")),
            Arguments.of(CommandsLanguage.PHP, List.of("<?php", "$value = 21;", "echo $value * 2, PHP_EOL;")),
            Arguments.of(CommandsLanguage.RUBY, List.of("value = 21", "puts value * 2")));
    }

    private static boolean isOnPath(String command) {
        String path = System.getenv("PATH");

        return path != null && Stream.of(path.split(File.pathSeparator))
            .filter(entry -> !entry.isBlank())
            .map(entry -> Path.of(entry)
                .resolve(command))
            .anyMatch(Files::isExecutable);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> perform(CommandsLanguage commandsLanguage, List<String> lines) throws Exception {
        MultipleConnectionsPerformFunction performFunction = CommandsLanguageAction.of(
            commandsLanguage, taskRunnerRegistry)
            .getPerform()
            .orElseThrow();

        return (Map<String, Object>) performFunction.apply(
            ParametersFactory.create(Map.of(COMMANDS, lines, TASK_RUNNER, Map.of(TYPE, PROCESS))), Map.of(),
            ParametersFactory.create(Map.of()), mock(ActionContext.class));
    }
}

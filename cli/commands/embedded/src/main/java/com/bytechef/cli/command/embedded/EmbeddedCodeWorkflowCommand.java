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

package com.bytechef.cli.command.embedded;

import com.bytechef.cli.client.embeddedconfiguration.ApiException;
import com.bytechef.cli.client.embeddedconfiguration.model.AutomationProjectCodeWorkflowDeployResultModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.output.OutputRenderer;
import com.bytechef.cli.core.skeleton.Skeleton;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class EmbeddedCodeWorkflowCommand {

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();

    @SuppressFBWarnings(
        value = "PATH_TRAVERSAL_IN", justification = "The project file path is supplied by the CLI user on purpose.")
    @Command(name = "embedded code-workflow deploy", description = "Deploy a code workflow into the embedded catalog.")
    public void codeWorkflowDeploy(
        @Option(longName = "file", required = true) String file,
        @Option(
            longName = "release",
            description = "also point the configuration of the profile environment at the published version",
            defaultValue = "false") boolean release,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        File projectFile = new File(file);

        if (!projectFile.exists()) {
            throw new CliException(1, "Project file not found: " + file);
        }

        CliConfig config = resolve(profile, host, token, environment);

        try {
            AutomationProjectCodeWorkflowDeployResultModel result = EmbeddedSupport.required(
                EmbeddedConfigurationClientFactory.automationProjectCodeWorkflowApi(config)
                    .deployAutomationProjectCodeWorkflow(projectFile, null, release),
                "the deployed project");

            OutputRenderer outputRenderer = new OutputRenderer(System.out);

            outputRenderer.message("Project deployed.");

            List<String> warnings = result.getWarnings();

            if (warnings != null) {
                for (String warning : warnings) {
                    outputRenderer.message("WARNING: " + warning);
                }
            }
        } catch (ApiException exception) {
            throw EmbeddedConfigurationClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "embedded code-workflow init",
        description = "Write a JavaScript, Python or Java catalog project skeleton to deploy with 'embedded "
            + "code-workflow deploy'.")
    public void codeWorkflowInit(
        @Option(longName = "java", description = "write a Java Gradle project", defaultValue = "false") boolean java,
        @Option(longName = "js", description = "write a JavaScript file", defaultValue = "false") boolean javascript,
        @Option(longName = "name", shortName = 'n', description = "project name", required = true) String name,
        @Option(
            longName = "output-path", shortName = 'o', description = "where to write the generated files",
            required = true) String outputPath,
        @Option(longName = "python", description = "write a Python file", defaultValue = "false") boolean python,
        @Option(longName = "version", shortName = 'v', defaultValue = "1") int version) {

        List<Path> paths = Skeleton.writeCodeWorkflow(
            Skeleton.CodeWorkflow.PROJECT, Skeleton.language(java, javascript, python), name, outputPath, version);

        for (Path path : paths) {
            System.out.println(path);
        }
    }

    @Command(
        name = "embedded code-workflow list",
        description = "List catalog projects in the embedded automation bridge.")
    public void codeWorkflowList(
        @Option(longName = "output", defaultValue = "json") String output,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = resolve(profile, host, token, environment);

        try {
            new OutputRenderer(System.out).render(
                EmbeddedConfigurationClientFactory.automationProjectCodeWorkflowApi(config)
                    .listAutomationProjectCodeWorkflows(),
                output);
        } catch (ApiException exception) {
            throw EmbeddedConfigurationClientFactory.toCliException(exception);
        }
    }

    @SuppressFBWarnings(
        value = "PATH_TRAVERSAL_IN",
        justification = "The integration file path is supplied by the CLI user on purpose.")
    @Command(name = "embedded integration deploy", description = "Deploy a code based integration.")
    public void integrationDeploy(
        @Option(longName = "file", required = true) String file,
        @Option(
            longName = "enable",
            description = "also create or move the integration's instance configuration in the profile environment "
                + "to the published version and enable it",
            defaultValue = "false") boolean enable,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        File integrationFile = new File(file);

        if (!integrationFile.exists()) {
            throw new CliException(1, "Integration file not found: " + file);
        }

        CliConfig config = resolve(profile, host, token, environment);

        try {
            EmbeddedConfigurationClientFactory.integrationCodeWorkflowApi(config)
                .deployIntegrationCodeWorkflow(integrationFile, null, enable);

            new OutputRenderer(System.out).message("Integration deployed.");
        } catch (ApiException exception) {
            throw EmbeddedConfigurationClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "embedded integration init",
        description = "Write a JavaScript, Python or Java code integration skeleton to deploy with 'embedded "
            + "integration deploy'.")
    public void integrationInit(
        @Option(longName = "java", description = "write a Java Gradle project", defaultValue = "false") boolean java,
        @Option(longName = "js", description = "write a JavaScript file", defaultValue = "false") boolean javascript,
        @Option(
            longName = "name", shortName = 'n',
            description = "integration name; its camelCase form is the component name", required = true) String name,
        @Option(
            longName = "output-path", shortName = 'o', description = "where to write the generated files",
            required = true) String outputPath,
        @Option(longName = "python", description = "write a Python file", defaultValue = "false") boolean python,
        @Option(longName = "version", shortName = 'v', defaultValue = "1") int version) {

        List<Path> paths = Skeleton.writeCodeWorkflow(
            Skeleton.CodeWorkflow.INTEGRATION, Skeleton.language(java, javascript, python), name, outputPath, version);

        for (Path path : paths) {
            System.out.println(path);
        }
    }

    void setConfigPath(Path configPath) {
        this.configPath = configPath;
    }

    void setEnvironmentVariables(Map<String, String> environmentVariables) {
        this.environmentVariables = environmentVariables;
    }

    private CliConfig resolve(String profile, String host, String token, String environment) {
        return EmbeddedSupport.resolve(configPath, environmentVariables, profile, host, token, environment);
    }
}

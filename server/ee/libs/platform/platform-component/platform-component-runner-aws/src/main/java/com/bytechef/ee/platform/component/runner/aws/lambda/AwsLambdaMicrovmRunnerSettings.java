/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.lambda;

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.IMAGE;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.aws.AwsParameters;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineParameters;
import com.bytechef.platform.component.runner.remote.DefaultImages;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @param image the container image the MicroVM image is built from; absent when a run is only looked up
 * @author Ivica Cardic
 * @version ee
 */
record AwsLambdaMicrovmRunnerSettings(
    String image, String buildRoleArn, @Nullable String executionRoleArn, String architecture, int memory,
    List<String> egressNetworkConnectors) {

    static final String ARCHITECTURE = "architecture";
    static final String BUILD_ROLE_ARN = "buildRoleArn";
    static final String EGRESS_NETWORK_CONNECTORS = "egressNetworkConnectors";
    static final String EXECUTION_ROLE_ARN = "executionRoleArn";
    static final String MEMORY = "memory";

    static final String ARM_64 = "ARM_64";
    /** Newer than the AWS SDK's own list of architectures. */
    static final String X86_64 = "X86_64";

    private static final int DEFAULT_MEMORY = 2048;
    private static final Pattern IMAGE_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._:/@-]{0,511}$");
    private static final List<Integer> MEMORIES = List.of(512, 1024, 2048, 4096, 8192);
    private static final String TYPE = AwsLambdaMicrovmTaskRunnerBackend.TYPE;

    /** The languages whose default image is JBang's. */
    private static final Set<String> X86_ONLY_LANGUAGES = Set.of("java", "jshell", "kotlin");

    AwsLambdaMicrovmRunnerSettings {
        egressNetworkConnectors = List.copyOf(egressNetworkConnectors);
    }

    static AwsLambdaMicrovmRunnerSettings of(String languageId, Parameters parameters) {
        String architecture = architecture(parameters);
        String image = VirtualMachineParameters.text(parameters, IMAGE);

        if (image == null) {
            image = DefaultImages.find(languageId)
                .orElseThrow(() -> new IllegalArgumentException(
                    "The %s runner has no default image for language '%s'; name one on the task runner".formatted(
                        TYPE, languageId)));

            if (X86_ONLY_LANGUAGES.contains(languageId) && architecture.equals(ARM_64)) {
                throw new IllegalArgumentException(
                    ("The %s runner's default image for %s is published for x86 only; set the " +
                        "architecture to X86_64 or name another image").formatted(
                            TYPE, languageId));
            }
        }

        // The image becomes a line of a Dockerfile.
        if (!IMAGE_PATTERN.matcher(image)
            .matches()) {

            throw new IllegalArgumentException(
                "The %s runner's image '%s' is not an image reference".formatted(TYPE, image));
        }

        String buildRoleArn = AwsParameters.roleArn(TYPE, parameters, BUILD_ROLE_ARN);

        if (buildRoleArn == null) {
            throw new IllegalArgumentException(
                "The %s runner needs a build role, which Lambda uses to build the MicroVM image".formatted(TYPE));
        }

        int memory = parameters.getInteger(MEMORY, DEFAULT_MEMORY);

        if (!MEMORIES.contains(memory)) {
            throw new IllegalArgumentException(
                "The %s runner's memory %d MiB is not a MicroVM size; use one of %s".formatted(
                    TYPE, memory, MEMORIES));
        }

        return new AwsLambdaMicrovmRunnerSettings(
            image, buildRoleArn, AwsParameters.roleArn(TYPE, parameters, EXECUTION_ROLE_ARN),
            architecture, memory,
            parameters.getList(EGRESS_NETWORK_CONNECTORS, String.class, List.of())
                .stream()
                .map(String::trim)
                .filter(networkConnector -> !networkConnector.isEmpty())
                .toList());
    }

    static List<ModifiableValueProperty<?, ?>> properties() {
        return List.of(
            string(IMAGE)
                .label("Image")
                .description(
                    "The container image the MicroVM image is built from, as a registry reference. It needs sh, tar " +
                        "and the interpreter for the action's language. Defaults to an image for the language, such " +
                        "as Ubuntu for Bash and shell commands, Node.js for JavaScript and Python for Python. The " +
                        "first run with an image waits a few minutes while Lambda builds the MicroVM image.")
                .required(false),
            VirtualMachineParameters.entrypointProperty("in the image"),
            string(BUILD_ROLE_ARN)
                .label("Build Role ARN")
                .description(
                    "The role Lambda uses to build the MicroVM image. It needs to read the staging bucket and to " +
                        "write CloudWatch logs.")
                .required(true),
            AwsParameters.bucketProperty(),
            string(ARCHITECTURE)
                .label("Architecture")
                .description(
                    "The processor the MicroVM has. The image must be published for it: the default image for Java, " +
                        "JShell and Kotlin is published for x86 only. Defaults to ARM.")
                .options(option("ARM", ARM_64), option("x86", X86_64))
                .defaultValue(ARM_64)
                .required(false),
            integer(MEMORY)
                .label("Memory (MiB)")
                .description(
                    "The memory the MicroVM starts with: 512, 1024, 2048, 4096 or 8192. It has one vCPU for every " +
                        "2048 MiB and can grow to four times its size. Defaults to 2048.")
                .defaultValue(DEFAULT_MEMORY)
                .required(false),
            string(EXECUTION_ROLE_ARN)
                .label("Execution Role ARN")
                .description(
                    "The role of the MicroVM, for the code's own AWS calls and for its CloudWatch logs. The runner " +
                        "itself needs none.")
                .required(false),
            array(EGRESS_NETWORK_CONNECTORS)
                .label("Egress Network Connectors")
                .description(
                    "The ARNs of the connectors outbound traffic takes, for example into a VPC. S3 has to stay " +
                        "reachable. Defaults to the public internet.")
                .items(string())
                .required(false),
            VirtualMachineParameters.completionCheckIntervalProperty());
    }

    private static String architecture(Parameters parameters) {
        String architecture = VirtualMachineParameters.text(parameters, ARCHITECTURE);

        if (architecture == null) {
            return ARM_64;
        }

        if (!architecture.equals(ARM_64) && !architecture.equals(X86_64)) {
            throw new IllegalArgumentException(
                "The %s runner does not know the architecture '%s'; use ARM_64 or X86_64".formatted(
                    TYPE, architecture));
        }

        return architecture;
    }
}

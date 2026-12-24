/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.lambda;

import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.context;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.parameters;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.component.runner.vm.MachineCleanup;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import software.amazon.awssdk.services.lambdamicrovms.model.MicrovmState;

/**
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AwsLambdaMicrovmTaskRunnerBackendTest {

    private static final Map<String, Object> PARAMETERS = Map.of(
        "bucket", "acme-staging", "buildRoleArn", "arn:aws:iam::123456789012:role/build");

    private final AwsLambdaMicrovmTaskRunnerBackend backend = new AwsLambdaMicrovmTaskRunnerBackend();

    @Test
    void testValidateAcceptsTheDefaults() {
        validate(PARAMETERS, Duration.ofMinutes(470));
    }

    @ParameterizedTest
    @CsvSource({
        "architecture,arm", "buildRoleArn,build", "executionRoleArn,run", "memory,3000", "image,python:3 AS x"
    })
    void testValidateRefusesAnUnusableParameter(String name, String value) {
        Map<String, Object> parameters = new HashMap<>(PARAMETERS);

        parameters.put(name, value);

        assertThatThrownBy(() -> validate(parameters, Duration.ofHours(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("aws-lambda-microvm");
    }

    @Test
    void testValidateNeedsABuildRole() {
        assertThatThrownBy(() -> validate(Map.of("bucket", "acme-staging"), Duration.ofHours(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("needs a build role");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "java", "jshell", "kotlin"
    })
    void testValidateRefusesADefaultImageThatIsNotPublishedForArm(String languageId) {
        assertThatThrownBy(() -> AwsLambdaMicrovmRunnerSettings.of(languageId, parameters(PARAMETERS)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("set the architecture to X86_64");

        for (Map<String, Object> change : List.<Map<String, Object>>of(
            Map.of("architecture", "X86_64"), Map.of("image", "acme/jbang:1"))) {

            Map<String, Object> parameters = new HashMap<>(PARAMETERS);

            parameters.putAll(change);

            assertThat(AwsLambdaMicrovmRunnerSettings.of(languageId, parameters(parameters))).isNotNull();
        }
    }

    @Test
    void testAMicrovmWhoseResultsStayIsEnded() {
        assertThat(backend.detachedMachineCleanup(parameters(PARAMETERS))).isEqualTo(MachineCleanup.DELETE);
    }

    @Test
    void testValidateRefusesATaskThatOutlivesAMicrovm() {
        assertThatThrownBy(() -> validate(PARAMETERS, Duration.ofHours(8)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("lives for 8 hours");
    }

    @Test
    void testTheImageNameChangesWithWhatTheImageIsBuiltFrom() {
        assertThat(imageName(Map.of())).matches("bytechef-[0-9a-f]{32}")
            .isEqualTo(imageName(Map.of("executionRoleArn", "arn:aws:iam::123456789012:role/run")))
            .isNotEqualTo(imageName(Map.of("image", "acme/python:1")))
            .isNotEqualTo(imageName(Map.of("memory", 4096)))
            .isNotEqualTo(imageName(Map.of("architecture", "X86_64")));
    }

    @Test
    void testTheArtifactHoldsTheDockerfileAndTheAgent() throws Exception {
        MicrovmImageArtifact artifact = MicrovmImageArtifact.of("acme/python:1");

        List<String> names = new ArrayList<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(artifact.zip()))) {
            for (ZipEntry zipEntry = zipInputStream.getNextEntry(); zipEntry != null; zipEntry =
                zipInputStream.getNextEntry()) {

                names.add(zipEntry.getName());

                assertThat(new String(zipInputStream.readAllBytes(), StandardCharsets.UTF_8)).isNotBlank();
            }
        }

        assertThat(names).containsExactly("Dockerfile", "agent.go");
        assertThat(artifact.dockerfile()).contains("\nFROM acme/python:1\n", "ENTRYPOINT [\"/bytechef/agent\"");
    }

    @Test
    void testStates() {
        assertThat(SdkAwsLambdaMicrovmOperations.state(MicrovmState.PENDING)).isEqualTo(State.STARTING);
        assertThat(SdkAwsLambdaMicrovmOperations.state(MicrovmState.RUNNING)).isEqualTo(State.RUNNING);
        assertThat(SdkAwsLambdaMicrovmOperations.state(MicrovmState.TERMINATING)).isEqualTo(State.ENDED);
    }

    private static String imageName(Map<String, Object> changes) {
        Map<String, Object> parameters = new HashMap<>(PARAMETERS);

        parameters.putAll(changes);

        AwsLambdaMicrovmRunnerSettings runnerSettings = AwsLambdaMicrovmRunnerSettings.of(
            "python", parameters(parameters));

        return MicrovmImageArtifact.of(runnerSettings.image())
            .imageName(runnerSettings);
    }

    private void validate(Map<String, Object> parameters, Duration completionBudget) {
        backend.validate(request("python", parameters), context(parameters, completionBudget));
    }
}

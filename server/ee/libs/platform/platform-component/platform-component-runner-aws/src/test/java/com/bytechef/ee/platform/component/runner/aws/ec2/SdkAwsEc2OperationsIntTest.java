/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.ec2;

import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.CONNECTION_SETTINGS;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.deadline;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.parameters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Timeout(value = 5, unit = TimeUnit.MINUTES)
class SdkAwsEc2OperationsIntTest {

    private static final String BUCKET = "acme-staging";

    private static GenericContainer<?> container;
    private static URI endpoint;

    @TempDir
    private Path tempDir;

    @BeforeAll
    static void beforeAll() {
        assumeTrue(
            DockerClientFactory.instance()
                .isDockerAvailable(),
            "no docker daemon, so the AWS emulator cannot start");

        container = new GenericContainer<>(DockerImageName.parse("motoserver/moto:5.1.18")).withExposedPorts(5000);

        container.start();

        endpoint = URI.create("http://" + container.getHost() + ":" + container.getMappedPort(5000));

        try (S3Client s3Client = S3Client.builder()
            .endpointOverride(endpoint)
            .region(Region.US_EAST_1)
            .forcePathStyle(true)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
            .build()) {

            s3Client.createBucket(builder -> builder.bucket(BUCKET));
        }
    }

    @AfterAll
    static void afterAll() {
        if (container != null) {
            container.stop();
        }
    }

    @Test
    void testTheLifeOfAMachine() {
        try (SdkAwsEc2Operations operations = operations()) {
            assertThat(operations.getMachine("i-0123456789abcdef0")).isNull();
            assertThat(operations.findMachines(KEY)).isEmpty();

            String id = operations.createMachine(
                new VirtualMachineRequest(
                    "m-1", "bytechef/m-1/", KEY, "https://script", "#!/bin/sh\n", Duration.ofMinutes(70)),
                deadline());

            VirtualMachine virtualMachine = operations.getMachine(id);

            assertThat(virtualMachine.state()).isEqualTo(State.RUNNING);
            assertThat(virtualMachine.prefix()).isEqualTo("bytechef/m-1/");
            assertThat(virtualMachine.createdAt()).isNotNull();
            assertThat(operations.findMachines(KEY)).extracting(VirtualMachine::id)
                .containsExactly(id);
            assertThat(operations.findMachines(new RemoteJobKey("public-100-8", 100L))).isEmpty();
            assertThat(operations.readConsole(id)).isNotNull();

            operations.deleteMachine(id);

            assertThat(operations.getMachine(id)
                .state()).isEqualTo(State.ENDED);

            operations.deleteMachine("i-0123456789abcdef0");
        }
    }

    @Test
    void testTheResultOfAnInstanceEc2HasForgottenIsFound() throws Exception {
        RemoteJobKey key = new RemoteJobKey("public-200-1", 200L);
        String prefix = "bytechef/" + VirtualMachineNames.namePrefix(key) + "00000000/";
        Path file = Files.writeString(tempDir.resolve("exit"), "0");

        try (SdkAwsEc2Operations operations = operations()) {
            operations.putObject(prefix + "run.sh", file);

            assertThat(operations.findMachines(key)).isEmpty();

            operations.putObject(prefix + "exit", file);

            assertThat(operations.findMachines(key)).singleElement()
                .satisfies(virtualMachine -> {
                    assertThat(virtualMachine.prefix()).isEqualTo(prefix);
                    assertThat(virtualMachine.state()).isEqualTo(State.ENDED);

                    operations.deleteMachine(virtualMachine.id());
                });
        }
    }

    @Test
    void testStagedObjects() throws Exception {
        Path file = Files.writeString(tempDir.resolve("input.tar"), "input");

        try (SdkAwsEc2Operations operations = operations(); HttpClient httpClient = HttpClient.newHttpClient()) {
            operations.putObject("bytechef/m-1/input.tar", file);

            assertThat(
                httpClient.send(
                    HttpRequest.newBuilder(
                        URI.create(operations.signGetUrl("bytechef/m-1/input.tar", Duration.ofMinutes(5))))
                        .build(),
                    HttpResponse.BodyHandlers.ofString())
                    .body()).isEqualTo("input");

            httpClient.send(
                HttpRequest.newBuilder(
                    URI.create(operations.signPutUrl("bytechef/m-1/exit", Duration.ofMinutes(5))))
                    .PUT(HttpRequest.BodyPublishers.ofString("0"))
                    .build(),
                HttpResponse.BodyHandlers.discarding());

            assertThat(operations.objectExists("bytechef/m-1/exit")).isTrue();

            try (InputStream inputStream = operations.getObject("bytechef/m-1/exit")) {
                assertThat(inputStream.readAllBytes()).isEqualTo("0".getBytes());
            }

            operations.deleteObject("bytechef/m-1/exit");
            operations.deleteObject("bytechef/m-1/exit");

            assertThat(operations.objectExists("bytechef/m-1/exit")).isFalse();
            assertThat(operations.getObject("bytechef/m-1/exit")).isNull();
        }
    }

    private static SdkAwsEc2Operations operations() {
        return new SdkAwsEc2Operations(
            CONNECTION_SETTINGS, BUCKET,
            AwsEc2RunnerSettings.of(parameters(Map.of("imageId", "ami-12c6146b"))), Duration.ofHours(1), endpoint);
    }
}

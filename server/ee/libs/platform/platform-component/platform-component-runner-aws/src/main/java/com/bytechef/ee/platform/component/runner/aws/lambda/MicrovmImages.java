/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.lambda;

import com.bytechef.ee.platform.component.runner.aws.batch.S3StagingStorage;
import com.bytechef.platform.component.runner.remote.Deadline;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.lambdamicrovms.LambdaMicrovmsClient;
import software.amazon.awssdk.services.lambdamicrovms.model.CodeArtifact;
import software.amazon.awssdk.services.lambdamicrovms.model.ConflictException;
import software.amazon.awssdk.services.lambdamicrovms.model.CpuConfiguration;
import software.amazon.awssdk.services.lambdamicrovms.model.GetMicrovmImageResponse;
import software.amazon.awssdk.services.lambdamicrovms.model.HookState;
import software.amazon.awssdk.services.lambdamicrovms.model.Hooks;
import software.amazon.awssdk.services.lambdamicrovms.model.MicrovmImageState;
import software.amazon.awssdk.services.lambdamicrovms.model.MicrovmImageSummary;
import software.amazon.awssdk.services.lambdamicrovms.model.ResourceNotFoundException;
import software.amazon.awssdk.services.lambdamicrovms.model.Resources;

/**
 * Builds the MicroVM image a task needs, once for each account, region and combination of settings, and builds it again
 * when it is old: Lambda stops running an image some months after a newer base system came out, and the container image
 * may have changed under the same tag.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class MicrovmImages {

    static final String LOG_GROUP_PREFIX = "/aws/lambda-microvms/";

    private static final Logger log = LoggerFactory.getLogger(MicrovmImages.class);

    private static final Duration MAX_AGE = Duration.ofDays(30);
    private static final int READY_TIMEOUT_SECONDS = 300;
    private static final int RUN_TIMEOUT_SECONDS = 30;

    private final MicrovmImageArtifact artifact;
    private final String bucket;
    private final LambdaMicrovmsClient client;
    private final Clock clock;
    private final String name;
    private final Duration pollInterval;
    private final Region region;
    private final AwsLambdaMicrovmRunnerSettings runnerSettings;
    private final S3StagingStorage stagingStorage;

    MicrovmImages(
        LambdaMicrovmsClient client, S3StagingStorage stagingStorage, String bucket, Region region,
        AwsLambdaMicrovmRunnerSettings runnerSettings, Duration pollInterval, Clock clock) {

        this.artifact = MicrovmImageArtifact.of(runnerSettings.image());
        this.bucket = bucket;
        this.client = client;
        this.clock = clock;
        this.name = artifact.imageName(runnerSettings);
        this.pollInterval = pollInterval;
        this.region = region;
        this.runnerSettings = runnerSettings;
        this.stagingStorage = stagingStorage;
    }

    /**
     * Returns the ARN of an image that is ready to run. Another run may be building the same image, which this one then
     * waits for.
     */
    String ensure(Deadline deadline) throws InterruptedException {
        boolean built = false;

        while (true) {
            GetMicrovmImageResponse image = find();
            MicrovmImageState state = image == null ? MicrovmImageState.DELETED : image.state();

            switch (state) {
                case CREATED, UPDATED -> {
                    if (built || !isOld(image)) {
                        return image.imageArn();
                    }

                    update(image.imageArn());

                    built = true;
                }
                case CREATE_FAILED, DELETE_FAILED -> {
                    if (built) {
                        throw buildFailure(state);
                    }

                    // Left by an earlier run, whose cause may be gone by now.
                    delete(image.imageArn());
                }
                case DELETED -> {
                    create();

                    built = true;
                }
                case UPDATE_FAILED -> {
                    if (built) {
                        throw buildFailure(state);
                    }

                    update(image.imageArn());

                    built = true;
                }
                default -> log.debug("The MicroVM image {} is {}", name, state);
            }

            if (deadline.isExpired()) {
                throw new IllegalStateException(
                    ("Lambda was still building the MicroVM image %s after %s. The build goes on, so a later run can " +
                        "use the image").formatted(name, deadline.getBudget()));
            }

            Thread.sleep(pollInterval.toMillis());
        }
    }

    private String artifactKey() {
        return "bytechef/microvm-images/" + name + ".zip";
    }

    private String baseImageArn() {
        return "arn:%s:lambda:%s:aws:microvm-image:al2023-1".formatted(
            region.metadata()
                .partition()
                .id(),
            region.id());
    }

    private IllegalStateException buildFailure(MicrovmImageState state) {
        return new IllegalStateException(
            "Lambda could not build the MicroVM image %s from %s (%s); its log group %s%s has the reason".formatted(
                name, runnerSettings.image(), state, LOG_GROUP_PREFIX, name));
    }

    private CodeArtifact codeArtifact() {
        stagingStorage.putObject(bucket, artifactKey(), artifact.zip());

        return CodeArtifact.fromUri("s3://" + bucket + "/" + artifactKey());
    }

    private void create() {
        CodeArtifact codeArtifact = codeArtifact();

        try {
            client.createMicrovmImage(builder -> builder.name(name)
                .baseImageArn(baseImageArn())
                .buildRoleArn(runnerSettings.buildRoleArn())
                .codeArtifact(codeArtifact)
                .cpuConfigurations(cpuConfiguration())
                .description("Built by ByteChef from " + runnerSettings.image())
                .hooks(hooks())
                .resources(resources()));
        } catch (ConflictException exception) {
            log.debug("Another run is already building the MicroVM image {}", name, exception);
        }
    }

    private CpuConfiguration cpuConfiguration() {
        return CpuConfiguration.builder()
            .architecture(runnerSettings.architecture())
            .build();
    }

    private void delete(String imageArn) {
        try {
            client.deleteMicrovmImage(builder -> builder.imageIdentifier(imageArn));
        } catch (ConflictException | ResourceNotFoundException exception) {
            log.debug("Another run is already deleting the MicroVM image {}", name, exception);
        }
    }

    @Nullable
    private GetMicrovmImageResponse find() {
        MicrovmImageSummary microvmImageSummary = client.listMicrovmImagesPaginator(
            builder -> builder.nameFilter(name))
            .items()
            .stream()
            .filter(item -> name.equals(item.name()))
            .findFirst()
            .orElse(null);

        if (microvmImageSummary == null) {
            return null;
        }

        try {
            return client.getMicrovmImage(builder -> builder.imageIdentifier(microvmImageSummary.imageArn()));
        } catch (ResourceNotFoundException exception) {
            return null;
        }
    }

    private static Hooks hooks() {
        return Hooks.builder()
            .port(MicrovmImageArtifact.HOOK_PORT)
            .microvmHooks(microvmHooks -> microvmHooks.run(HookState.ENABLED)
                .runTimeoutInSeconds(RUN_TIMEOUT_SECONDS))
            .microvmImageHooks(microvmImageHooks -> microvmImageHooks.ready(HookState.ENABLED)
                .readyTimeoutInSeconds(READY_TIMEOUT_SECONDS))
            .build();
    }

    private boolean isOld(GetMicrovmImageResponse image) {
        Instant builtAt = image.updatedAt() == null ? image.createdAt() : image.updatedAt();

        return builtAt != null && builtAt.plus(MAX_AGE)
            .isBefore(clock.instant());
    }

    private Resources resources() {
        return Resources.builder()
            .minimumMemoryInMiB(runnerSettings.memory())
            .build();
    }

    private void update(String imageArn) {
        CodeArtifact codeArtifact = codeArtifact();

        try {
            client.updateMicrovmImage(builder -> builder.imageIdentifier(imageArn)
                .baseImageArn(baseImageArn())
                .buildRoleArn(runnerSettings.buildRoleArn())
                .codeArtifact(codeArtifact)
                .cpuConfigurations(cpuConfiguration())
                .hooks(hooks())
                .resources(resources()));
        } catch (ConflictException exception) {
            log.debug("Another run is already updating the MicroVM image {}", name, exception);
        }
    }
}

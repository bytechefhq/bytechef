/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.lambda;

import com.bytechef.ee.platform.component.runner.aws.AbstractAwsOperations;
import com.bytechef.ee.platform.component.runner.aws.batch.AwsConnectionSettings;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineScript.Transfer;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.lambdamicrovms.LambdaMicrovmsClient;
import software.amazon.awssdk.services.lambdamicrovms.model.GetMicrovmResponse;
import software.amazon.awssdk.services.lambdamicrovms.model.IdlePolicy;
import software.amazon.awssdk.services.lambdamicrovms.model.MicrovmState;
import software.amazon.awssdk.services.lambdamicrovms.model.ResourceNotFoundException;
import software.amazon.awssdk.services.lambdamicrovms.model.RunMicrovmRequest;

/**
 * A MicroVM carries no tags, so an object in the staging bucket names the MicroVM of a run.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class SdkAwsLambdaMicrovmOperations extends AbstractAwsOperations {

    private static final Logger log = LoggerFactory.getLogger(SdkAwsLambdaMicrovmOperations.class);

    private static final Duration IMAGE_POLL_INTERVAL = Duration.ofSeconds(5);
    private static final int MAX_PAYLOAD_LENGTH = 4096;

    private final LambdaMicrovmsClient client;
    private final Duration imagePollInterval;
    @Nullable
    private final AwsLambdaMicrovmRunnerSettings runnerSettings;

    /**
     * @param runnerSettings what to start; not needed to look after a MicroVM that exists
     */
    SdkAwsLambdaMicrovmOperations(
        AwsConnectionSettings connectionSettings, String bucket,
        @Nullable AwsLambdaMicrovmRunnerSettings runnerSettings, Duration sessionDuration,
        @Nullable URI endpointOverride) {

        super(connectionSettings, bucket, sessionDuration, endpointOverride);

        this.client = client(LambdaMicrovmsClient.builder());
        this.imagePollInterval = endpointOverride == null ? IMAGE_POLL_INTERVAL : Duration.ofMillis(10);
        this.runnerSettings = runnerSettings;
    }

    @Override
    public Transfer transfer() {
        return new Transfer(MicrovmImageArtifact.AGENT + " get", MicrovmImageArtifact.AGENT + " put");
    }

    @Override
    public String createMachine(VirtualMachineRequest request, Deadline deadline)
        throws IOException, InterruptedException {

        if (runnerSettings == null) {
            throw new IllegalStateException("A MicroVM cannot be started without its settings");
        }

        MicrovmImages microvmImages = new MicrovmImages(
            client, stagingStorage, bucket, region, runnerSettings, imagePollInterval, Clock.systemUTC());

        String imageArn = microvmImages.ensure(deadline);

        String microvmId = client.runMicrovm(runMicrovmRequest(request, imageArn))
            .microvmId();

        boolean recorded = false;

        try {
            stagingStorage.putObject(
                bucket, request.prefix() + VirtualMachineNames.MACHINE_OBJECT,
                microvmId.getBytes(StandardCharsets.UTF_8));

            recorded = true;
        } finally {
            if (!recorded) {
                deleteMachine(microvmId);
            }
        }

        return microvmId;
    }

    @Override
    public @Nullable VirtualMachine getMachine(String id) {
        return getMachine(id, null);
    }

    @Override
    public List<VirtualMachine> findMachines(RemoteJobKey key) throws IOException {
        List<VirtualMachine> virtualMachines = new ArrayList<>();

        for (String objectKey : stagingStorage.listKeys(
            bucket, "bytechef/" + VirtualMachineNames.namePrefix(key))) {

            if (!objectKey.endsWith("/" + VirtualMachineNames.MACHINE_OBJECT)) {
                continue;
            }

            String prefix = objectKey.substring(0, objectKey.lastIndexOf('/') + 1);

            try (InputStream inputStream = stagingStorage.getObject(bucket, objectKey)) {
                if (inputStream == null) {
                    continue;
                }

                String id = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);

                VirtualMachine virtualMachine = getMachine(id, prefix);

                // Lambda forgets a MicroVM some time after it ended, while its result stays in the bucket.
                virtualMachines.add(
                    virtualMachine == null
                        ? new VirtualMachine(id, prefix, null, State.ENDED, "forgotten") : virtualMachine);
            }
        }

        return virtualMachines;
    }

    @Override
    public void deleteMachine(String id) {
        try {
            client.terminateMicrovm(builder -> builder.microvmIdentifier(id));
        } catch (ResourceNotFoundException exception) {
            log.debug("The MicroVM {} has already ended", id, exception);
        }
    }

    /**
     * What a MicroVM writes goes to CloudWatch Logs, which the reason names.
     */
    @Override
    public String readConsole(String id) {
        return "";
    }

    @Override
    public void close() {
        client.close();

        super.close();
    }

    static State state(MicrovmState microvmState) {
        return switch (microvmState) {
            case PENDING -> State.STARTING;
            case TERMINATING, TERMINATED -> State.ENDED;
            default -> State.RUNNING;
        };
    }

    private @Nullable VirtualMachine getMachine(String id, @Nullable String prefix) {
        GetMicrovmResponse getMicrovmResponse;

        try {
            getMicrovmResponse = client.getMicrovm(builder -> builder.microvmIdentifier(id));
        } catch (ResourceNotFoundException exception) {
            return null;
        }

        String imageArn = getMicrovmResponse.imageArn();
        String stateReason = getMicrovmResponse.stateReason();

        String reason = getMicrovmResponse.stateAsString() + (stateReason == null ? "" : ", " + stateReason);

        if (imageArn != null) {
            reason += ", CloudWatch log group " + MicrovmImages.LOG_GROUP_PREFIX +
                imageArn.substring(imageArn.lastIndexOf(':') + 1);
        }

        return new VirtualMachine(
            id, prefix, getMicrovmResponse.startedAt(), state(getMicrovmResponse.state()), reason);
    }

    /**
     * Lambda measures idle time by inbound requests, which a task never gets, so it must not suspend the MicroVM before
     * its time is up.
     */
    private static IdlePolicy idlePolicy(VirtualMachineRequest request) {
        return IdlePolicy.builder()
            .autoResumeEnabled(false)
            .maxIdleDurationSeconds((int) request.maxLifetime()
                .toSeconds())
            .suspendedDurationSeconds(0)
            .build();
    }

    private RunMicrovmRequest runMicrovmRequest(VirtualMachineRequest request, String imageArn) {
        String scriptUrl = request.scriptUrl();

        if (scriptUrl.length() > MAX_PAYLOAD_LENGTH) {
            throw new IllegalStateException(
                "The presigned URL of the script takes %d characters, more than the %d a MicroVM accepts".formatted(
                    scriptUrl.length(), MAX_PAYLOAD_LENGTH));
        }

        RunMicrovmRequest.Builder builder = RunMicrovmRequest.builder()
            .clientToken(request.name())
            .executionRoleArn(runnerSettings.executionRoleArn())
            .idlePolicy(idlePolicy(request))
            .imageIdentifier(imageArn)
            .ingressNetworkConnectors(
                "arn:%s:lambda:%s:aws:network-connector:aws-network-connector:NO_INGRESS".formatted(
                    region.metadata()
                        .partition()
                        .id(),
                    region.id()))
            .maximumDurationInSeconds((int) request.maxLifetime()
                .toSeconds())
            .runHookPayload(scriptUrl);

        List<String> egressNetworkConnectors = runnerSettings.egressNetworkConnectors();

        if (!egressNetworkConnectors.isEmpty()) {
            builder.egressNetworkConnectors(egressNetworkConnectors);
        }

        return builder.build();
    }
}

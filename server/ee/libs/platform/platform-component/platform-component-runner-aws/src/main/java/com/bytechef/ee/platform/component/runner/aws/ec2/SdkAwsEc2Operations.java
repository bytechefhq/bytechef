/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.ec2;

import com.bytechef.ee.platform.component.runner.aws.AbstractAwsOperations;
import com.bytechef.ee.platform.component.runner.aws.batch.AwsConnectionSettings;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import software.amazon.awssdk.services.ec2.Ec2Client;
import software.amazon.awssdk.services.ec2.model.DescribeInstancesRequest;
import software.amazon.awssdk.services.ec2.model.Ec2Exception;
import software.amazon.awssdk.services.ec2.model.GetConsoleOutputResponse;
import software.amazon.awssdk.services.ec2.model.HttpTokensState;
import software.amazon.awssdk.services.ec2.model.IamInstanceProfileSpecification;
import software.amazon.awssdk.services.ec2.model.Instance;
import software.amazon.awssdk.services.ec2.model.InstanceInterruptionBehavior;
import software.amazon.awssdk.services.ec2.model.InstanceNetworkInterfaceSpecification;
import software.amazon.awssdk.services.ec2.model.InstanceStateName;
import software.amazon.awssdk.services.ec2.model.MarketType;
import software.amazon.awssdk.services.ec2.model.Reservation;
import software.amazon.awssdk.services.ec2.model.ResourceType;
import software.amazon.awssdk.services.ec2.model.RunInstancesRequest;
import software.amazon.awssdk.services.ec2.model.ShutdownBehavior;
import software.amazon.awssdk.services.ec2.model.SpotInstanceType;
import software.amazon.awssdk.services.ec2.model.Tag;
import software.amazon.awssdk.services.ec2.model.TagSpecification;

/**
 * @author Ivica Cardic
 * @version ee
 */
final class SdkAwsEc2Operations extends AbstractAwsOperations {

    static final String TAG_JOB_ID = "bytechef.io/job-id";
    /** The id of an instance EC2 no longer lists. */
    private static final String UNKNOWN_ID = "forgotten";
    static final String TAG_KEY = "bytechef.io/key";
    static final String TAG_MANAGED_BY = "bytechef.io/managed-by";
    static final String TAG_PREFIX = "bytechef.io/prefix";

    private static final String INSTANCE_NOT_FOUND = "InvalidInstanceID.NotFound";

    private final Ec2Client ec2Client;
    private final AwsEc2RunnerSettings runnerSettings;

    SdkAwsEc2Operations(
        AwsConnectionSettings connectionSettings, String bucket, AwsEc2RunnerSettings runnerSettings,
        Duration sessionDuration, @Nullable URI endpointOverride) {

        super(connectionSettings, bucket, sessionDuration, endpointOverride);

        this.ec2Client = client(Ec2Client.builder());
        this.runnerSettings = runnerSettings;
    }

    @Override
    public String createMachine(VirtualMachineRequest request, Deadline deadline) {
        return ec2Client.runInstances(runInstancesRequest(request, runnerSettings))
            .instances()
            .getFirst()
            .instanceId();
    }

    @Override
    public @Nullable VirtualMachine getMachine(String id) {
        try {
            return describe(DescribeInstancesRequest.builder()
                .instanceIds(id)
                .build())
                    .stream()
                    .findFirst()
                    .orElse(null);
        } catch (Ec2Exception exception) {
            if (isNotFound(exception)) {
                return null;
            }

            throw exception;
        }
    }

    @Override
    public List<VirtualMachine> findMachines(RemoteJobKey key) {
        List<VirtualMachine> virtualMachines = new ArrayList<>(describe(DescribeInstancesRequest.builder()
            .filters(filter -> filter.name("tag:" + TAG_KEY)
                .values(key.value()))
            .build()));

        Set<String> prefixes = virtualMachines.stream()
            .map(VirtualMachine::prefix)
            .collect(Collectors.toSet());

        // EC2 forgets an instance about an hour after it ended, while its result stays in the bucket.
        for (String objectKey : stagingStorage.listKeys(bucket, "bytechef/" + VirtualMachineNames.namePrefix(key))) {
            String prefix = objectKey.substring(0, objectKey.lastIndexOf('/') + 1);

            if (objectKey.equals(prefix + VirtualMachineNames.EXIT_OBJECT) && prefixes.add(prefix)) {
                virtualMachines.add(new VirtualMachine(UNKNOWN_ID, prefix, null, State.ENDED, "forgotten"));
            }
        }

        return virtualMachines;
    }

    @Override
    public void deleteMachine(String id) {
        if (UNKNOWN_ID.equals(id)) {
            return;
        }

        try {
            ec2Client.terminateInstances(builder -> builder.instanceIds(id));
        } catch (Ec2Exception exception) {
            if (!isNotFound(exception)) {
                throw exception;
            }
        }
    }

    /**
     * EC2 answers with the output as of the last few minutes; asking for the latest one works on Nitro instances only.
     */
    @Override
    public String readConsole(String id) {
        try {
            return consoleOutput(id, true);
        } catch (Ec2Exception exception) {
            return consoleOutput(id, false);
        }
    }

    @Override
    public void close() {
        ec2Client.close();

        super.close();
    }

    static RunInstancesRequest runInstancesRequest(
        VirtualMachineRequest request, AwsEc2RunnerSettings runnerSettings) {

        RunInstancesRequest.Builder builder = RunInstancesRequest.builder()
            .clientToken(request.name())
            .imageId(runnerSettings.imageId())
            .instanceInitiatedShutdownBehavior(ShutdownBehavior.TERMINATE)
            .instanceType(runnerSettings.instanceType())
            .maxCount(1)
            .metadataOptions(metadataOptions -> metadataOptions.httpTokens(HttpTokensState.REQUIRED))
            .minCount(1)
            .tagSpecifications(
                Stream.of(ResourceType.INSTANCE, ResourceType.VOLUME)
                    .map(resourceType -> TagSpecification.builder()
                        .resourceType(resourceType)
                        .tags(tags(request))
                        .build())
                    .toList())
            .userData(Base64.getEncoder()
                .encodeToString(request.startupScript()
                    .getBytes(StandardCharsets.UTF_8)));

        String instanceProfile = runnerSettings.instanceProfile();

        if (instanceProfile != null) {
            builder.iamInstanceProfile(
                instanceProfile.startsWith("arn:")
                    ? IamInstanceProfileSpecification.builder()
                        .arn(instanceProfile)
                        .build()
                    : IamInstanceProfileSpecification.builder()
                        .name(instanceProfile)
                        .build());
        }

        if (runnerSettings.spot()) {
            builder.instanceMarketOptions(
                marketOptions -> marketOptions.marketType(MarketType.SPOT)
                    .spotOptions(
                        spotOptions -> spotOptions.instanceInterruptionBehavior(InstanceInterruptionBehavior.TERMINATE)
                            .maxPrice(runnerSettings.spotMaxPrice())
                            .spotInstanceType(SpotInstanceType.ONE_TIME)));
        }

        List<String> securityGroupIds = runnerSettings.securityGroupIds();

        if (runnerSettings.assignPublicIp()) {
            // EC2 takes the address only on a network interface, which then also has to name the subnet and the groups.
            InstanceNetworkInterfaceSpecification.Builder networkInterfaceBuilder =
                InstanceNetworkInterfaceSpecification.builder()
                    .associatePublicIpAddress(true)
                    .deleteOnTermination(true)
                    .deviceIndex(0)
                    .subnetId(runnerSettings.subnetId());

            if (!securityGroupIds.isEmpty()) {
                networkInterfaceBuilder.groups(securityGroupIds);
            }

            builder.networkInterfaces(networkInterfaceBuilder.build());
        } else {
            builder.subnetId(runnerSettings.subnetId());

            if (!securityGroupIds.isEmpty()) {
                builder.securityGroupIds(securityGroupIds);
            }
        }

        return builder.build();
    }

    static State state(InstanceStateName instanceStateName) {
        return switch (instanceStateName) {
            case PENDING -> State.STARTING;
            case RUNNING -> State.RUNNING;
            default -> State.ENDED;
        };
    }

    private String consoleOutput(String id, boolean latest) {
        GetConsoleOutputResponse getConsoleOutputResponse = ec2Client.getConsoleOutput(
            builder -> builder.instanceId(id)
                .latest(latest));

        String output = getConsoleOutputResponse.output();

        return output == null ? "" : new String(Base64.getMimeDecoder()
            .decode(output), StandardCharsets.UTF_8);
    }

    private List<VirtualMachine> describe(DescribeInstancesRequest describeInstancesRequest) {
        List<VirtualMachine> virtualMachines = new ArrayList<>();

        for (Reservation reservation : ec2Client.describeInstancesPaginator(describeInstancesRequest)
            .reservations()) {

            for (Instance instance : reservation.instances()) {
                virtualMachines.add(
                    new VirtualMachine(
                        instance.instanceId(), tag(instance, TAG_PREFIX), instance.launchTime(),
                        state(instance.state()
                            .name()),
                        reason(instance)));
            }
        }

        return virtualMachines;
    }

    private static boolean isNotFound(Ec2Exception exception) {
        return exception.awsErrorDetails() != null && INSTANCE_NOT_FOUND.equals(exception.awsErrorDetails()
            .errorCode());
    }

    private static String reason(Instance instance) {
        return Stream.of(
            instance.state()
                .nameAsString(),
            instance.stateTransitionReason(), instance.stateReason() == null ? null : instance.stateReason()
                .message())
            .filter(text -> text != null && !text.isBlank())
            .distinct()
            .collect(Collectors.joining(", "));
    }

    @Nullable
    private static String tag(Instance instance, String key) {
        return instance.tags()
            .stream()
            .filter(tag -> key.equals(tag.key()))
            .map(Tag::value)
            .findFirst()
            .orElse(null);
    }

    private static List<Tag> tags(VirtualMachineRequest request) {
        List<Tag> tags = new ArrayList<>();

        tags.add(tag("Name", request.name()));
        tags.add(tag(TAG_MANAGED_BY, VirtualMachineNames.MANAGED_BY));
        tags.add(tag(TAG_KEY, request.key()
            .value()));
        tags.add(tag(TAG_PREFIX, request.prefix()));

        Long jobId = request.key()
            .jobId();

        if (jobId != null) {
            tags.add(tag(TAG_JOB_ID, String.valueOf(jobId)));
        }

        return tags;
    }

    private static Tag tag(String key, String value) {
        return Tag.builder()
            .key(key)
            .value(value)
            .build();
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.ec2;

import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.context;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.parameters;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import software.amazon.awssdk.services.ec2.model.HttpTokensState;
import software.amazon.awssdk.services.ec2.model.InstanceStateName;
import software.amazon.awssdk.services.ec2.model.MarketType;
import software.amazon.awssdk.services.ec2.model.RunInstancesRequest;
import software.amazon.awssdk.services.ec2.model.ShutdownBehavior;

/**
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AwsEc2TaskRunnerBackendTest {

    private static final Map<String, Object> PARAMETERS = Map.of("bucket", "acme-staging");

    private final AwsEc2TaskRunnerBackend backend = new AwsEc2TaskRunnerBackend();

    @Test
    void testValidateAcceptsTheDefaults() {
        validate(PARAMETERS, Duration.ofHours(1));
    }

    @ParameterizedTest
    @CsvSource({
        "spotMaxPrice,cheap",
        "bucket,Not_A_Bucket", "imageId,ubuntu", "instanceType,large", "subnetId,vpc-1", "completionCheckInterval,5"
    })
    void testValidateRefusesAnUnusableParameter(String name, String value) {
        Map<String, Object> parameters = new HashMap<>(PARAMETERS);

        parameters.put(name, value);

        assertThatThrownBy(() -> validate(parameters, Duration.ofHours(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("aws-ec2")
            .hasMessageContaining(value);
    }

    @Test
    void testTheDefaultRequestStartsADisposableMachine() {
        RunInstancesRequest request = runInstancesRequest(PARAMETERS);

        assertThat(request.imageId()).startsWith("resolve:ssm:");
        assertThat(request.instanceTypeAsString()).isEqualTo("t3.small");
        assertThat(request.instanceInitiatedShutdownBehavior()).isEqualTo(ShutdownBehavior.TERMINATE);
        assertThat(request.metadataOptions()
            .httpTokens()).isEqualTo(HttpTokensState.REQUIRED);
        assertThat(request.hasNetworkInterfaces()).isFalse();
        assertThat(request.hasSecurityGroupIds()).isFalse();
        assertThat(request.iamInstanceProfile()).isNull();
        assertThat(new String(Base64.getDecoder()
            .decode(request.userData()), StandardCharsets.UTF_8)).isEqualTo("#!/bin/sh\n");
        assertThat(request.tagSpecifications()
            .getFirst()
            .tags()).extracting(tag -> tag.key() + "=" + tag.value())
                .containsExactly(
                    "Name=m-1", "bytechef.io/managed-by=bytechef", "bytechef.io/key=public-100-7",
                    "bytechef.io/prefix=bytechef/m-1/", "bytechef.io/job-id=100");
    }

    @Test
    void testAPublicAddressMovesTheNetworkToAnInterface() {
        RunInstancesRequest request = runInstancesRequest(
            Map.of(
                "assignPublicIp", true, "instanceProfile", "acme-profile", "securityGroupIds",
                List.of("sg-0123456789abcdef0"), "subnetId", "subnet-0123456789abcdef0"));

        assertThat(request.subnetId()).isNull();
        assertThat(request.hasSecurityGroupIds()).isFalse();
        assertThat(request.networkInterfaces()
            .getFirst()).satisfies(networkInterface -> {
                assertThat(networkInterface.associatePublicIpAddress()).isTrue();
                assertThat(networkInterface.groups()).containsExactly("sg-0123456789abcdef0");
                assertThat(networkInterface.subnetId()).isEqualTo("subnet-0123456789abcdef0");
            });
        assertThat(request.iamInstanceProfile()
            .name()).isEqualTo("acme-profile");
    }

    @Test
    void testASpotInstanceMayHaveAMaximumPrice() {
        assertThat(runInstancesRequest(PARAMETERS).instanceMarketOptions()).isNull();

        RunInstancesRequest request = runInstancesRequest(Map.of("spot", true, "spotMaxPrice", "0.25"));

        assertThat(request.instanceMarketOptions()
            .marketType()).isEqualTo(MarketType.SPOT);
        assertThat(request.instanceMarketOptions()
            .spotOptions()
            .maxPrice()).isEqualTo("0.25");
        assertThat(runInstancesRequest(Map.of("spot", true)).instanceMarketOptions()
            .spotOptions()
            .maxPrice()).isNull();
    }

    @Test
    void testStates() {
        assertThat(SdkAwsEc2Operations.state(InstanceStateName.PENDING)).isEqualTo(State.STARTING);
        assertThat(SdkAwsEc2Operations.state(InstanceStateName.RUNNING)).isEqualTo(State.RUNNING);
        assertThat(SdkAwsEc2Operations.state(InstanceStateName.SHUTTING_DOWN)).isEqualTo(State.ENDED);
        assertThat(SdkAwsEc2Operations.state(InstanceStateName.STOPPED)).isEqualTo(State.ENDED);
    }

    private static RunInstancesRequest runInstancesRequest(Map<String, Object> parameters) {
        return SdkAwsEc2Operations.runInstancesRequest(
            new VirtualMachineRequest(
                "m-1", "bytechef/m-1/", KEY, "https://script", "#!/bin/sh\n", Duration.ofMinutes(70)),
            AwsEc2RunnerSettings.of(parameters(parameters)));
    }

    private void validate(Map<String, Object> parameters, Duration completionBudget) {
        backend.validate(request("shell", parameters), context(parameters, completionBudget));
    }
}

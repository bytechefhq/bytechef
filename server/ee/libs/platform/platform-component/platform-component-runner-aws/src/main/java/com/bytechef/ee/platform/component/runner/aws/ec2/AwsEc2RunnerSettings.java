/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.ec2;

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.aws.AwsParameters;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineParameters;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
record AwsEc2RunnerSettings(
    String imageId, String instanceType, @Nullable String subnetId, List<String> securityGroupIds,
    @Nullable String instanceProfile, boolean assignPublicIp, boolean spot, @Nullable String spotMaxPrice) {

    static final String ASSIGN_PUBLIC_IP = "assignPublicIp";
    static final String IMAGE_ID = "imageId";
    static final String INSTANCE_PROFILE = "instanceProfile";
    static final String INSTANCE_TYPE = "instanceType";
    static final String SECURITY_GROUP_IDS = "securityGroupIds";
    static final String SPOT = "spot";
    static final String SPOT_MAX_PRICE = "spotMaxPrice";
    static final String SUBNET_ID = "subnetId";

    /** EC2 looks up the newest Amazon Linux 2023 itself. */
    static final String DEFAULT_IMAGE_ID =
        "resolve:ssm:/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64";
    static final String DEFAULT_INSTANCE_TYPE = "t3.small";

    private static final Pattern IMAGE_ID_PATTERN = Pattern.compile("^(ami-[0-9a-f]{8,17}|resolve:ssm:.+)$");
    private static final Pattern INSTANCE_TYPE_PATTERN = Pattern.compile("^[a-z0-9-]{1,40}\\.[a-z0-9-]{1,40}$");
    private static final Pattern SECURITY_GROUP_ID_PATTERN = Pattern.compile("^sg-[0-9a-f]{8,17}$");
    private static final Pattern SPOT_MAX_PRICE_PATTERN = Pattern.compile("^[0-9]{1,6}(\\.[0-9]{1,6})?$");
    private static final Pattern SUBNET_ID_PATTERN = Pattern.compile("^subnet-[0-9a-f]{8,17}$");

    AwsEc2RunnerSettings {
        securityGroupIds = List.copyOf(securityGroupIds);
    }

    static AwsEc2RunnerSettings of(Parameters parameters) {
        String imageId = text(parameters, IMAGE_ID, DEFAULT_IMAGE_ID);

        check(IMAGE_ID_PATTERN, imageId, "an AMI such as ami-0abcdef1234567890, or resolve:ssm: and a parameter");

        String instanceType = text(parameters, INSTANCE_TYPE, DEFAULT_INSTANCE_TYPE);

        check(INSTANCE_TYPE_PATTERN, instanceType, "an instance type such as t3.small");

        String subnetId = VirtualMachineParameters.text(parameters, SUBNET_ID);

        if (subnetId != null) {
            check(SUBNET_ID_PATTERN, subnetId, "a subnet such as subnet-0abcdef1234567890");
        }

        List<String> securityGroupIds = parameters.getList(SECURITY_GROUP_IDS, String.class, List.of())
            .stream()
            .map(String::trim)
            .filter(securityGroupId -> !securityGroupId.isEmpty())
            .toList();

        for (String securityGroupId : securityGroupIds) {
            check(SECURITY_GROUP_ID_PATTERN, securityGroupId, "a security group such as sg-0abcdef1234567890");
        }

        String spotMaxPrice = VirtualMachineParameters.text(parameters, SPOT_MAX_PRICE);

        if (spotMaxPrice != null) {
            check(SPOT_MAX_PRICE_PATTERN, spotMaxPrice, "a price per hour in US dollars such as 0.25");
        }

        return new AwsEc2RunnerSettings(
            imageId, instanceType, subnetId, securityGroupIds,
            VirtualMachineParameters.text(parameters, INSTANCE_PROFILE),
            parameters.getBoolean(ASSIGN_PUBLIC_IP, false), parameters.getBoolean(SPOT, false), spotMaxPrice);
    }

    static List<ModifiableValueProperty<?, ?>> properties() {
        return List.of(
            string(IMAGE_ID)
                .label("AMI")
                .description(
                    "The Linux machine image the code runs on, such as ami-0abcdef1234567890. It needs cloud-init, " +
                        "curl, tar and the interpreter for the action's language. Defaults to the newest Amazon " +
                        "Linux 2023 for x86, which has Bash and Python only.")
                .required(false),
            string(INSTANCE_TYPE)
                .label("Instance Type")
                .description("The size of the machine. Its architecture must match the AMI. Defaults to t3.small.")
                .defaultValue(DEFAULT_INSTANCE_TYPE)
                .required(false),
            VirtualMachineParameters.entrypointProperty("on the AMI"),
            AwsParameters.bucketProperty(),
            string(SUBNET_ID)
                .label("Subnet ID")
                .description(
                    "The subnet the machine joins. It needs outbound access to S3. Defaults to a subnet of the " +
                        "region's default VPC.")
                .required(false),
            array(SECURITY_GROUP_IDS)
                .label("Security Group IDs")
                .description(
                    "The machine's security groups. It needs no inbound rule. Defaults to the VPC's default group.")
                .items(string())
                .required(false),
            bool(ASSIGN_PUBLIC_IP)
                .label("Assign Public IP")
                .description(
                    "Gives the machine a public IP, which it needs to reach S3 from a public subnet that does not " +
                        "assign one itself.")
                .defaultValue(false)
                .required(false),
            string(INSTANCE_PROFILE)
                .label("Instance Profile")
                .description(
                    "The name or ARN of the instance profile the code's own AWS calls use. The runner itself needs " +
                        "none.")
                .required(false),
            bool(SPOT)
                .label("Spot Instance")
                .description(
                    "Uses cheaper spare capacity. AWS may take the machine back at any time, which fails the task.")
                .defaultValue(false)
                .required(false),
            string(SPOT_MAX_PRICE)
                .label("Maximum Spot Price")
                .description(
                    "The most a spot instance may cost per hour, in US dollars, for example 0.25. Defaults to the " +
                        "on-demand price.")
                .required(false),
            VirtualMachineParameters.completionCheckIntervalProperty());
    }

    private static void check(Pattern pattern, String value, String expected) {
        if (!pattern.matcher(value)
            .matches()) {

            throw new IllegalArgumentException(
                "The aws-ec2 runner expects %s, not '%s'".formatted(expected, value));
        }
    }

    private static String text(Parameters parameters, String name, String defaultValue) {
        String value = VirtualMachineParameters.text(parameters, name);

        return value == null ? defaultValue : value;
    }
}

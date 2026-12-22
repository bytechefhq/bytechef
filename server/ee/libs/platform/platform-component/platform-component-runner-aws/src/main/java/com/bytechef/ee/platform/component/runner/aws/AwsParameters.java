/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws;

import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineParameters;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
public final class AwsParameters {

    public static final String BUCKET = "bucket";

    private static final Pattern BUCKET_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$");
    private static final Pattern ROLE_ARN_PATTERN = Pattern.compile("^arn:aws[a-z-]*:iam::\\d{12}:role/.+$");

    private AwsParameters() {
    }

    public static String bucket(String type, Parameters parameters) {
        String bucket = VirtualMachineParameters.text(parameters, BUCKET);

        if (bucket == null || !BUCKET_PATTERN.matcher(bucket)
            .matches()) {

            throw new IllegalArgumentException(
                "The %s runner's staging bucket '%s' is not a valid S3 bucket name".formatted(
                    type, bucket == null ? "" : bucket));
        }

        return bucket;
    }

    @Nullable
    public static String roleArn(String type, Parameters parameters, String name) {
        String roleArn = VirtualMachineParameters.text(parameters, name);

        if (roleArn != null && !ROLE_ARN_PATTERN.matcher(roleArn)
            .matches()) {

            throw new IllegalArgumentException(
                "The %s runner's %s must look like arn:aws:iam::<account>:role/<name>".formatted(type, name));
        }

        return roleArn;
    }

    public static ModifiableValueProperty<?, ?> bucketProperty() {
        return string(BUCKET)
            .label("Staging Bucket")
            .description(
                "The S3 bucket inputs and outputs are staged in, under bytechef/. The machine reaches it only " +
                    "through presigned URLs.")
            .required(true);
    }
}

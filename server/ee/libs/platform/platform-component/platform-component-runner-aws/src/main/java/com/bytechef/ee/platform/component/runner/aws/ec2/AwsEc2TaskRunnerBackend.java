/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.ec2;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.ee.platform.component.runner.aws.AbstractAwsTaskRunnerBackend;
import com.bytechef.ee.platform.component.runner.aws.AwsParameters;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineOperations;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Runs each task on an EC2 instance of its own, which is terminated afterwards.
 *
 * @author Ivica Cardic
 * @version ee
 */
@Component
@ConditionalOnEEVersion
public class AwsEc2TaskRunnerBackend extends AbstractAwsTaskRunnerBackend {

    static final String TYPE = "aws-ec2";

    public AwsEc2TaskRunnerBackend() {
        super(Duration.ofSeconds(1));
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTitle() {
        return "AWS EC2";
    }

    @Override
    public List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties) {
        return AwsEc2RunnerSettings.properties();
    }

    @Override
    public void validate(TaskRunnerRequest request, RemoteJobContext context) {
        validateAws(context);

        AwsParameters.bucket(TYPE, request.runnerParameters());
        AwsEc2RunnerSettings.of(request.runnerParameters());
    }

    @Override
    protected String getImageRequirements() {
        return "The AMI needs cloud-init, curl and tar, and the subnet needs outbound access to S3";
    }

    @Override
    protected VirtualMachineOperations operations(RemoteJobContext context) {
        return new SdkAwsEc2Operations(
            connectionSettings(context), AwsParameters.bucket(TYPE, context.runnerParameters()),
            AwsEc2RunnerSettings.of(context.runnerParameters()), maxLifetime(context), null);
    }
}

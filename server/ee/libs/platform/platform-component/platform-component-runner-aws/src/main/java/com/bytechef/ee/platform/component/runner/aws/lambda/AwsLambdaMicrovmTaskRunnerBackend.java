/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.lambda;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.aws.AbstractAwsTaskRunnerBackend;
import com.bytechef.ee.platform.component.runner.aws.AwsParameters;
import com.bytechef.ee.platform.component.runner.vm.MachineCleanup;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineOperations;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Runs each task in an AWS Lambda MicroVM of its own, from an image it builds out of the task's container image.
 *
 * @author Ivica Cardic
 * @version ee
 */
@Component
@ConditionalOnEEVersion
public class AwsLambdaMicrovmTaskRunnerBackend extends AbstractAwsTaskRunnerBackend {

    static final String TYPE = "aws-lambda-microvm";

    private static final Duration MAX_LIFETIME = Duration.ofHours(8);

    public AwsLambdaMicrovmTaskRunnerBackend() {
        super(Duration.ofSeconds(1));
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTitle() {
        return "AWS Lambda MicroVM";
    }

    @Override
    public List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties) {
        return AwsLambdaMicrovmRunnerSettings.properties();
    }

    @Override
    public boolean isContainerized() {
        return true;
    }

    @Override
    public void validate(TaskRunnerRequest request, RemoteJobContext context) {
        validateAws(context);

        if (maxLifetime(context).compareTo(MAX_LIFETIME) > 0) {
            throw new IllegalArgumentException(
                "The %s runner cannot run a task for %s: a MicroVM lives for 8 hours, which leaves a task 7 h 50 min"
                    .formatted(TYPE, context.completionBudget()));
        }

        AwsParameters.bucket(TYPE, request.runnerParameters());
        AwsLambdaMicrovmRunnerSettings.of(request.languageId(), request.runnerParameters());
    }

    @Override
    protected String getImageRequirements() {
        return "The image needs sh, and the MicroVM needs outbound access to S3";
    }

    /**
     * A MicroVM cannot end itself, and nobody can look at one that has done its work.
     */
    @Override
    protected MachineCleanup detachedMachineCleanup(Parameters runnerParameters) {
        return MachineCleanup.DELETE;
    }

    @Override
    protected boolean isPoweredOffByScript() {
        return false;
    }

    @Override
    protected VirtualMachineOperations operations(RemoteJobContext context) {
        return operations(context, null);
    }

    @Override
    protected VirtualMachineOperations operations(RemoteJobSpec spec, RemoteJobContext context) {
        return operations(context, AwsLambdaMicrovmRunnerSettings.of(spec.languageId(), spec.runnerParameters()));
    }

    private VirtualMachineOperations operations(
        RemoteJobContext context, @Nullable AwsLambdaMicrovmRunnerSettings runnerSettings) {

        return new SdkAwsLambdaMicrovmOperations(
            connectionSettings(context), AwsParameters.bucket(TYPE, context.runnerParameters()), runnerSettings,
            maxLifetime(context), null);
    }
}

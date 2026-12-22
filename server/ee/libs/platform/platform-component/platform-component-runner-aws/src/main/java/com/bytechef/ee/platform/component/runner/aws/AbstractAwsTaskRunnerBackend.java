/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws;

import com.bytechef.ee.platform.component.runner.aws.batch.AwsConnectionSettings;
import com.bytechef.ee.platform.component.runner.vm.AbstractVirtualMachineTaskRunnerBackend;
import com.bytechef.platform.component.runner.TaskRunnerConnection;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import java.time.Duration;
import java.util.Optional;
import software.amazon.awssdk.core.exception.AbortedException;

/**
 * @author Ivica Cardic
 * @version ee
 */
public abstract class AbstractAwsTaskRunnerBackend extends AbstractVirtualMachineTaskRunnerBackend {

    protected AbstractAwsTaskRunnerBackend(Duration minimumPollInterval) {
        super(minimumPollInterval);
    }

    @Override
    public Optional<TaskRunnerConnection> getConnection() {
        return Optional.of(new TaskRunnerConnection("aws", 1));
    }

    @Override
    protected String describe(Exception exception) {
        return AwsErrors.describe(exception);
    }

    @Override
    protected boolean isClientInterrupt(Throwable exception) {
        return exception instanceof AbortedException;
    }

    @Override
    protected boolean isTransient(Exception exception) {
        return AwsErrors.isTransient(exception);
    }

    protected AwsConnectionSettings connectionSettings(RemoteJobContext context) {
        return AwsConnectionSettings.of(connection(context));
    }

    protected void validateAws(RemoteJobContext context) {
        AwsConnectionSettings connectionSettings = connectionSettings(context);

        connectionSettings.validate();
        connectionSettings.validateBudget(getType(), context.completionBudget());

        validateCommon(context);
    }
}

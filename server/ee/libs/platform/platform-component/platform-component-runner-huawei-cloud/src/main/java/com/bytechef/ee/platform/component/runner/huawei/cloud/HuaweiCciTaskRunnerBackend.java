/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.huawei.cloud;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.huawei.cloud.exception.HuaweiCloudServiceException;
import com.bytechef.ee.platform.component.runner.vm.AbstractVirtualMachineTaskRunnerBackend;
import com.bytechef.ee.platform.component.runner.vm.ContainerScript;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineOperations;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.runner.TaskRunnerConnection;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.RemoteCallRetry;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.exception.AbortedException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.exception.SdkServiceException;

/**
 * Runs each task as a pod in Huawei Cloud Container Instance.
 *
 * @author Ivica Cardic
 * @version ee
 */
@Component
@ConditionalOnEEVersion
public class HuaweiCciTaskRunnerBackend extends AbstractVirtualMachineTaskRunnerBackend {

    static final String TYPE = "huawei-cci";

    private final OperationsFactory operationsFactory;

    @Autowired
    public HuaweiCciTaskRunnerBackend() {
        this(HuaweiCciOperations::new, Duration.ofSeconds(1));
    }

    HuaweiCciTaskRunnerBackend(OperationsFactory operationsFactory, Duration minimumPollInterval) {
        super(minimumPollInterval);

        this.operationsFactory = operationsFactory;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTitle() {
        return "Huawei Cloud Container Instance";
    }

    @Override
    public String getRemoteWorkingDirectory() {
        return ContainerScript.WORK_DIRECTORY;
    }

    @Override
    public boolean isContainerized() {
        return true;
    }

    @Override
    public Optional<TaskRunnerConnection> getConnection() {
        return Optional.of(new TaskRunnerConnection("huaweiCloud", 1));
    }

    @Override
    public List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties) {
        return HuaweiCciRunnerSettings.properties();
    }

    @Override
    public void validate(TaskRunnerRequest request, RemoteJobContext context) {
        HuaweiCloudConnectionSettings connectionSettings = HuaweiCloudConnectionSettings.of(connection(context));

        connectionSettings.validate();

        validateCommon(context);

        HuaweiCciRunnerSettings.bucket(request.runnerParameters());
        HuaweiCciRunnerSettings.of(request.languageId(), request.runnerParameters());
    }

    @Override
    protected String describe(Exception exception) {
        if (exception instanceof AwsServiceException awsServiceException) {
            AwsErrorDetails awsErrorDetails = awsServiceException.awsErrorDetails();

            return "OBS answered HTTP %d%s".formatted(
                awsServiceException.statusCode(), awsErrorDetails == null ? "" : " " + awsErrorDetails.errorCode());
        }

        return exception instanceof IOException && !(exception instanceof HuaweiCloudServiceException)
            ? "no response from Huawei Cloud" : String.valueOf(exception.getMessage());
    }

    @Override
    protected boolean isTransient(Exception exception) {
        if (exception instanceof SdkServiceException sdkServiceException) {
            return RemoteCallRetry.isTransient(sdkServiceException.statusCode());
        }

        return exception instanceof HuaweiCloudServiceException huaweiCloudServiceException
            ? RemoteCallRetry.isTransient(huaweiCloudServiceException.getStatusCode())
            : exception instanceof IOException || exception instanceof SdkException;
    }

    @Override
    protected String getImageRequirements() {
        return "The namespace needs a network that reaches the image registry and OBS";
    }

    @Override
    protected boolean isClientInterrupt(Throwable exception) {
        return exception instanceof AbortedException;
    }

    @Override
    protected boolean isContainerGroup() {
        return true;
    }

    @Override
    protected VirtualMachineOperations operations(RemoteJobContext context) {
        return operations(context, null);
    }

    @Override
    protected VirtualMachineOperations operations(RemoteJobSpec spec, RemoteJobContext context) {
        return operations(context, HuaweiCciRunnerSettings.of(spec.languageId(), spec.runnerParameters()));
    }

    private VirtualMachineOperations operations(
        RemoteJobContext context, @Nullable HuaweiCciRunnerSettings runnerSettings) {

        Parameters runnerParameters = context.runnerParameters();

        return operationsFactory.create(
            HuaweiCloudConnectionSettings.of(connection(context)), HuaweiCciRunnerSettings.namespace(runnerParameters),
            HuaweiCciRunnerSettings.bucket(runnerParameters), runnerSettings);
    }

    @FunctionalInterface
    interface OperationsFactory {

        VirtualMachineOperations create(
            HuaweiCloudConnectionSettings connectionSettings, String namespace, String bucket,
            @Nullable HuaweiCciRunnerSettings runnerSettings);
    }
}

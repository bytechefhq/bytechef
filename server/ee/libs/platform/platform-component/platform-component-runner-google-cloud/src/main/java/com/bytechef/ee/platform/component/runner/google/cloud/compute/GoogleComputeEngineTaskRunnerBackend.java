/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.compute;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudConnectionSettings;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudErrors;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudOperations;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudOperationsFactory;
import com.bytechef.ee.platform.component.runner.vm.AbstractVirtualMachineTaskRunnerBackend;
import com.bytechef.ee.platform.component.runner.vm.MachineCleanup;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineOperations;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineParameters;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.runner.TaskRunnerConnection;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.google.api.client.http.HttpResponseException;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Runs each task on a Compute Engine instance of its own, which is deleted afterwards.
 *
 * @author Ivica Cardic
 * @version ee
 */
@Component
@ConditionalOnEEVersion
public class GoogleComputeEngineTaskRunnerBackend extends AbstractVirtualMachineTaskRunnerBackend {

    static final String TYPE = "google-compute-engine";

    private final Duration minimumPollInterval;
    private final GoogleCloudOperationsFactory operationsFactory;

    @Autowired
    public GoogleComputeEngineTaskRunnerBackend() {
        this(GoogleCloudOperationsFactory.api(), Duration.ofSeconds(1));
    }

    GoogleComputeEngineTaskRunnerBackend(
        GoogleCloudOperationsFactory operationsFactory, Duration minimumPollInterval) {

        super(minimumPollInterval);

        this.minimumPollInterval = minimumPollInterval;
        this.operationsFactory = operationsFactory;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTitle() {
        return "Google Compute Engine";
    }

    @Override
    public Optional<TaskRunnerConnection> getConnection() {
        return Optional.of(new TaskRunnerConnection("googleCloud", 1));
    }

    @Override
    public List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties) {
        return GoogleComputeEngineRunnerSettings.properties();
    }

    @Override
    public void validate(TaskRunnerRequest request, RemoteJobContext context) {
        GoogleCloudConnectionSettings connectionSettings = GoogleCloudConnectionSettings.of(connection(context));

        connectionSettings.validate();

        validateCommon(context);

        GoogleComputeEngineRunnerSettings.of(request.runnerParameters());
    }

    @Override
    protected String describe(Exception exception) {
        if (exception instanceof HttpResponseException httpResponseException) {
            return GoogleCloudErrors.describe(httpResponseException);
        }

        return exception instanceof IOException
            ? "no response from Google Cloud" : String.valueOf(exception.getMessage());
    }

    @Override
    protected boolean isTransient(Exception exception) {
        return GoogleCloudErrors.isTransient(exception);
    }

    @Override
    protected String getImageRequirements() {
        return "The image needs Google's guest agent, curl and tar, and the machine needs outbound access to Cloud " +
            "Storage";
    }

    @Override
    protected VirtualMachineOperations operations(RemoteJobContext context) {
        GoogleCloudConnectionSettings connectionSettings = GoogleCloudConnectionSettings.of(connection(context));
        GoogleComputeEngineRunnerSettings runnerSettings = GoogleComputeEngineRunnerSettings.of(
            context.runnerParameters());

        GoogleCloudOperations operations = operationsFactory.create(connectionSettings, runnerSettings.region());

        return runnerSettings.instanceName() == null
            ? new GoogleComputeEngineOperations(
                operations, connectionSettings.projectId(), runnerSettings, minimumPollInterval)
            : new GoogleExistingInstanceOperations(
                operations, connectionSettings.projectId(), runnerSettings, minimumPollInterval);
    }

    @Override
    protected boolean isMachineReused(Parameters runnerParameters) {
        return VirtualMachineParameters.text(
            runnerParameters, GoogleComputeEngineRunnerSettings.INSTANCE_NAME) != null;
    }

    @Override
    protected MachineCleanup machineCleanup(Parameters runnerParameters) {
        return VirtualMachineParameters.machineCleanup(TYPE, runnerParameters);
    }
}

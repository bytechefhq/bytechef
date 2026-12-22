/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.vm;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureConnectionSettings;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureHttpClient;
import com.bytechef.ee.platform.component.runner.azure.batch.exception.AzureServiceException;
import com.bytechef.ee.platform.component.runner.vm.AbstractVirtualMachineTaskRunnerBackend;
import com.bytechef.ee.platform.component.runner.vm.MachineCleanup;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineOperations;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineParameters;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.runner.TaskRunnerConnection;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Runs each task on an Azure virtual machine of its own, which is deleted afterwards.
 *
 * @author Ivica Cardic
 * @version ee
 */
@Component
@ConditionalOnEEVersion
public class AzureVirtualMachineTaskRunnerBackend extends AbstractVirtualMachineTaskRunnerBackend {

    static final String TYPE = "azure-virtual-machine";

    private final OperationsFactory operationsFactory;

    @Autowired
    public AzureVirtualMachineTaskRunnerBackend() {
        this(
            (connectionSettings, runnerSettings) -> runnerSettings.machineName() == null
                ? new RestAzureVirtualMachineOperations(connectionSettings, runnerSettings)
                : new RestAzureRunCommandOperations(connectionSettings, runnerSettings),
            Duration.ofSeconds(1));
    }

    AzureVirtualMachineTaskRunnerBackend(
        OperationsFactory operationsFactory, Duration minimumPollInterval) {

        super(minimumPollInterval);

        this.operationsFactory = operationsFactory;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public String getTitle() {
        return "Azure Virtual Machine";
    }

    @Override
    public Optional<TaskRunnerConnection> getConnection() {
        return Optional.of(new TaskRunnerConnection("azure", 1));
    }

    @Override
    public List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties) {
        return AzureVirtualMachineRunnerSettings.properties();
    }

    @Override
    public void validate(TaskRunnerRequest request, RemoteJobContext context) {
        AzureConnectionSettings connectionSettings = AzureConnectionSettings.of(connection(context));

        connectionSettings.validateManagement();

        validateCommon(context);

        AzureVirtualMachineRunnerSettings.of(request.runnerParameters());
    }

    @Override
    protected String describe(Exception exception) {
        return exception instanceof IOException && !(exception instanceof AzureServiceException)
            ? "no response from Azure" : String.valueOf(exception.getMessage());
    }

    @Override
    protected boolean isTransient(Exception exception) {
        return AzureHttpClient.isTransient(exception);
    }

    /**
     * Azure bills a machine that has only switched itself off.
     */
    @Override
    protected MachineCleanup detachedMachineCleanup(Parameters runnerParameters) {
        if (isMachineReused(runnerParameters)) {
            return super.detachedMachineCleanup(runnerParameters);
        }

        return machineCleanup(runnerParameters) == MachineCleanup.KEEP ? MachineCleanup.KEEP : MachineCleanup.STOP;
    }

    @Override
    protected String getImageRequirements() {
        return "The image needs cloud-init, curl and tar, and the machine needs outbound access to the storage account";
    }

    @Override
    protected VirtualMachineOperations operations(RemoteJobContext context) {
        return operationsFactory.create(
            AzureConnectionSettings.of(connection(context)),
            AzureVirtualMachineRunnerSettings.of(context.runnerParameters()));
    }

    @Override
    protected boolean isMachineReused(Parameters runnerParameters) {
        return VirtualMachineParameters.text(
            runnerParameters, AzureVirtualMachineRunnerSettings.MACHINE_NAME) != null;
    }

    @Override
    protected MachineCleanup machineCleanup(Parameters runnerParameters) {
        return VirtualMachineParameters.machineCleanup(TYPE, runnerParameters);
    }

    @FunctionalInterface
    interface OperationsFactory {

        VirtualMachineOperations create(
            AzureConnectionSettings connectionSettings, AzureVirtualMachineRunnerSettings runnerSettings);
    }
}

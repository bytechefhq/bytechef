/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.component.domain;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.platform.component.definition.PropertyFactory;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.util.SchemaUtils;
import com.fasterxml.jackson.annotation.JsonCreator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public final class TriggerDefinition {

    protected boolean batch;
    protected String description;
    protected String componentName;
    protected int componentVersion;
    protected Help help;
    protected String name;
    protected boolean outputFunctionDefined;
    protected boolean outputDefined;
    private boolean outputFileEntry;
    private OutputResponse outputResponse;
    private boolean outputSchemaDefined;
    private List<? extends Property> properties;
    protected String title;
    protected TriggerType type;
    private WebhookDeliveryId webhookDeliveryId;
    private boolean webhookRawBody;
    private boolean webhookResponse;
    private boolean workflowNodeDescriptionDefined;
    private boolean workflowSyncExecution;
    private boolean workflowSyncValidation;
    private boolean workflowSyncOnEnableValidation;

    @JsonCreator
    private TriggerDefinition() {
    }

    public TriggerDefinition(
        com.bytechef.component.definition.TriggerDefinition triggerDefinition, String componentName,
        Integer componentVersion) {

        this.batch = triggerDefinition.getBatch();
        this.componentName = Objects.requireNonNull(componentName, "componentName is required");
        this.componentVersion = Objects.requireNonNull(componentVersion, "componentVersion is required");
        this.description = getDescription(triggerDefinition);
        this.help = triggerDefinition.getHelp()
            .map(Help::new)
            .orElse(null);
        this.name = Objects.requireNonNull(triggerDefinition.getName(), "name is required");
        this.outputDefined = triggerDefinition.getOutputDefinition()
            .isPresent();
        this.outputFunctionDefined = triggerDefinition.getOutputDefinition()
            .map(outputDefinition -> outputDefinition.getOutput()
                .isPresent())
            .orElse(false);
        this.outputResponse = triggerDefinition.getOutputDefinition()
            .map(TriggerDefinition::toOutputResponse)
            .orElse(null);
        this.outputFileEntry = outputResponse != null && outputResponse.outputSchema() instanceof FileEntryProperty;
        this.outputSchemaDefined = outputResponse != null && outputResponse.outputSchema() != null;
        this.properties = CollectionUtils.map(triggerDefinition.getProperties(), Property::toProperty);
        this.title = getTitle(triggerDefinition);
        this.type = Objects.requireNonNull(triggerDefinition.getType(), "type is required");
        this.webhookDeliveryId = triggerDefinition.getWebhookDeliveryId()
            .orElse(null);
        this.webhookRawBody = triggerDefinition.getWebhookRawBody();
        this.webhookResponse = triggerDefinition.getWebhookResponse()
            .isPresent();
        this.workflowNodeDescriptionDefined = triggerDefinition.getWorkflowNodeDescription()
            .isPresent();
        this.workflowSyncExecution = triggerDefinition.getWorkflowSyncExecution();
        this.workflowSyncValidation = triggerDefinition.getWebhookValidate()
            .isPresent();
        this.workflowSyncOnEnableValidation = triggerDefinition.getWebhookValidateOnEnable()
            .isPresent();
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof TriggerDefinition that)) {
            return false;
        }

        return batch == that.batch && componentVersion == that.componentVersion &&
            outputFunctionDefined == that.outputFunctionDefined && outputDefined == that.outputDefined &&
            webhookRawBody == that.webhookRawBody && webhookResponse == that.webhookResponse &&
            workflowNodeDescriptionDefined == that.workflowNodeDescriptionDefined &&
            workflowSyncExecution == that.workflowSyncExecution &&
            workflowSyncValidation == that.workflowSyncValidation &&
            workflowSyncOnEnableValidation == that.workflowSyncOnEnableValidation &&
            Objects.equals(description, that.description) && Objects.equals(componentName, that.componentName) &&
            Objects.equals(help, that.help) && Objects.equals(name, that.name) &&
            Objects.equals(outputResponse, that.outputResponse) &&
            Objects.equals(outputSchemaDefined, that.outputSchemaDefined) &&
            Objects.equals(properties, that.properties) && Objects.equals(title, that.title) && type == that.type &&
            Objects.equals(webhookDeliveryId, that.webhookDeliveryId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
            batch, description, componentName, componentVersion, help, name, outputFunctionDefined, outputDefined,
            outputResponse, outputSchemaDefined, properties, title, type, webhookRawBody, webhookResponse,
            workflowNodeDescriptionDefined, workflowSyncExecution, workflowSyncValidation,
            workflowSyncOnEnableValidation, webhookDeliveryId);
    }

    public String getComponentName() {
        return componentName;
    }

    public int getComponentVersion() {
        return componentVersion;
    }

    public String getDescription() {
        return description;
    }

    public Help getHelp() {
        return help;
    }

    public String getName() {
        return name;
    }

    @Nullable
    public OutputResponse getOutputResponse() {
        return outputResponse;
    }

    public List<? extends Property> getProperties() {
        return properties;
    }

    public String getTitle() {
        return title;
    }

    public TriggerType getType() {
        return type;
    }

    @Nullable
    public WebhookDeliveryId getWebhookDeliveryId() {
        return webhookDeliveryId;
    }

    public boolean isBatch() {
        return batch;
    }

    public boolean isOutputDefined() {
        return outputDefined;
    }

    public boolean isOutputFileEntry() {
        return outputFileEntry;
    }

    public boolean isOutputFunctionDefined() {
        return outputFunctionDefined;
    }

    public boolean isOutputSchemaDefined() {
        return outputSchemaDefined;
    }

    public boolean isWebhookRawBody() {
        return webhookRawBody;
    }

    public boolean isWorkflowNodeDescriptionDefined() {
        return workflowNodeDescriptionDefined;
    }

    public boolean isWorkflowSyncExecution() {
        return workflowSyncExecution;
    }

    public boolean isWebhookResponse() {
        return webhookResponse;
    }

    public boolean isWorkflowSyncValidation() {
        return workflowSyncValidation;
    }

    public boolean isWorkflowSyncOnEnableValidation() {
        return workflowSyncOnEnableValidation;
    }

    @Override
    public String toString() {
        return "TriggerDefinition{" +
            "name='" + name + '\'' +
            ", componentName='" + componentName + '\'' +
            ", componentVersion=" + componentVersion +
            ", type=" + type +
            ", title='" + title + '\'' +
            ", description='" + description + '\'' +
            ", properties=" + properties +
            ", batch=" + batch +
            ", outputDefined=" + outputDefined +
            ", outputFunctionDefined=" + outputFunctionDefined +
            ", outputResponse=" + outputResponse +
            ", outputResponseDefined=" + outputSchemaDefined +
            ", webhookDeliveryId=" + webhookDeliveryId +
            ", webhookRawBody=" + webhookRawBody +
            ", webhookResponse=" + webhookResponse +
            ", workflowSyncExecution=" + workflowSyncExecution +
            ", workflowSyncValidation=" + workflowSyncValidation +
            ", workflowSyncOnEnableValidation=" + workflowSyncOnEnableValidation +
            ", workflowNodeDescriptionDefined=" + workflowNodeDescriptionDefined +
            ", help=" + help +
            '}';
    }

    private static String getDescription(com.bytechef.component.definition.TriggerDefinition triggerDefinition) {
        return triggerDefinition.getDescription()
            .orElse(getTitle(triggerDefinition));
    }

    private static String getTitle(com.bytechef.component.definition.TriggerDefinition triggerDefinition) {
        return triggerDefinition.getTitle()
            .orElse(triggerDefinition.getName());
    }

    private static OutputResponse toOutputResponse(
        com.bytechef.component.definition.OutputDefinition outputDefinition) {

        return outputDefinition.getOutputResponse()
            .map(
                outputResponse -> SchemaUtils.toOutput(
                    outputResponse, PropertyFactory.OUTPUT_FACTORY_FUNCTION, PropertyFactory.PROPERTY_FACTORY))
            .orElse(null);
    }
}

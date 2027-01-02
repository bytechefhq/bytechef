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

package com.bytechef.component.definition;

import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;

import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.OptionsDataSource.BaseOptionsFunction;
import com.bytechef.component.definition.Property.ObjectProperty;
import com.bytechef.component.definition.Property.ValueProperty;
import com.bytechef.component.definition.TriggerDefinition.PropertiesFunction;
import com.bytechef.component.definition.ai.agent.ActionToolFunction;
import com.bytechef.component.definition.ai.agent.ToolFunction;
import com.bytechef.component.definition.unified.base.adapter.ProviderModelAdapter;
import com.bytechef.component.definition.unified.base.mapper.ProviderModelMapper;
import com.bytechef.definition.BaseOutputDefinition.OutputResponse;
import com.bytechef.definition.BaseOutputDefinition.OutputSchema;
import com.bytechef.definition.BaseOutputDefinition.Placeholder;
import com.bytechef.definition.BaseOutputDefinition.SampleOutput;
import com.bytechef.definition.BaseOutputFunction;
import com.bytechef.definition.BaseProperty;
import com.bytechef.definition.BaseProperty.BaseObjectProperty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.lang.reflect.Constructor;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * @author Ivica Cardic
 */
public final class ComponentDsl {

    private static final String UNVERIFIED_PATHS_HINT =
        "; declare agentRequest().unverifiedPaths(reason) if the declared output schema is known to contradict the "
            + "real payload";

    public static ModifiableActionDefinition action(String name) {
        return new ModifiableActionDefinition(name);
    }

    public static ModifiableAgentChannelDefinition agentChannel(String name, TriggerDefinition trigger) {
        return new ModifiableAgentChannelDefinition(name, trigger, null);
    }

    public static ModifiableAgentChannelDefinition agentChannel(
        String name, TriggerDefinition trigger, ActionDefinition replyAction) {

        return new ModifiableAgentChannelDefinition(
            name, trigger, Objects.requireNonNull(replyAction, "'replyAction' must not be null"));
    }

    public static ModifiableObjectProperty agentChannelRequest(ValueProperty<?>... additionalProperties) {
        List<ValueProperty<?>> properties = new ArrayList<>(
            List.of(
                string(AgentChannelDefinition.CONVERSATION_ID)
                    .description("Identifier of the conversation the message was posted to.")
                    .required(true),
                string(AgentChannelDefinition.MESSAGE)
                    .description("Text of the message."),
                array(AgentChannelDefinition.ATTACHMENTS)
                    .description("Files that arrived with the message.")
                    .items(fileEntry())));

        properties.addAll(List.of(additionalProperties));

        return object()
            .properties(properties);
    }

    public static ModifiableAgentReplyDefinition agentReply() {
        return new ModifiableAgentReplyDefinition();
    }

    public static ModifiableAgentRequestDefinition agentRequest() {
        return new ModifiableAgentRequestDefinition();
    }

    public static ModifiableArrayProperty array() {
        return new ModifiableArrayProperty();
    }

    public static ModifiableArrayProperty array(String name) {
        return new ModifiableArrayProperty(name);
    }

    public static ModifiableAuthorization authorization(AuthorizationType authorizationType) {
        return new ModifiableAuthorization(authorizationType);
    }

    public static ModifiableBooleanProperty bool() {
        return new ModifiableBooleanProperty();
    }

    public static ModifiableBooleanProperty bool(String name) {
        return new ModifiableBooleanProperty(name);
    }

    public static ModifiableComponentDefinition component(String name) {
        return new ModifiableComponentDefinition(name);
    }

    public static ModifiablePropertyGroup propertyGroup(String name) {
        return new ModifiablePropertyGroup(name);
    }

    public static ModifiableConnectionDefinition connection() {
        return new ModifiableConnectionDefinition();
    }

    public static <T> ModifiableClusterElementDefinition<T> clusterElement(String name) {
        return new ModifiableClusterElementDefinition<>(name);
    }

    public static ModifiableDateProperty date() {
        return new ModifiableDateProperty();
    }

    public static ModifiableDateProperty date(String name) {
        return new ModifiableDateProperty(name);
    }

    public static ModifiableDateTimeProperty dateTime() {
        return new ModifiableDateTimeProperty();
    }

    public static ModifiableDateTimeProperty dateTime(String name) {
        return new ModifiableDateTimeProperty(name);
    }

    /**
     * Creates a dynamic properties property without its properties function.
     *
     * @deprecated a dynamic properties property requires a properties function; use
     *             {@link #dynamicProperties(String, ActionDefinition.PropertiesFunction)},
     *             {@link #dynamicProperties(String, PropertiesFunction)} or
     *             {@link #dynamicProperties(String, ClusterElementDefinition.PropertiesFunction)} instead
     */
    @Deprecated
    public static ModifiableDynamicPropertiesProperty dynamicProperties(String name) {
        return new ModifiableDynamicPropertiesProperty(name);
    }

    public static ModifiableDynamicPropertiesProperty dynamicProperties(
        String name, ActionDefinition.PropertiesFunction propertiesFunction) {

        return new ModifiableDynamicPropertiesProperty(name, propertiesFunction);
    }

    public static ModifiableDynamicPropertiesProperty dynamicProperties(
        String name, PropertiesFunction propertiesFunction) {

        return new ModifiableDynamicPropertiesProperty(name, propertiesFunction);
    }

    public static ModifiableDynamicPropertiesProperty dynamicProperties(
        String name, ClusterElementDefinition.PropertiesFunction propertiesFunction) {

        return new ModifiableDynamicPropertiesProperty(name, propertiesFunction);
    }

    public static ModifiableFileEntryProperty fileEntry() {
        return fileEntry(null);
    }

    public static ModifiableFileEntryProperty fileEntry(String name) {
        return new ModifiableFileEntryProperty(name);
    }

    public static ModifiableIntegerProperty integer() {
        return new ModifiableIntegerProperty();
    }

    public static ModifiableIntegerProperty integer(String name) {
        return new ModifiableIntegerProperty(name);
    }

    public static ModifiableNullProperty nullable() {
        return new ModifiableNullProperty();
    }

    public static ModifiableNullProperty nullable(String name) {
        return new ModifiableNullProperty(name);
    }

    public static ModifiableNumberProperty number() {
        return new ModifiableNumberProperty();
    }

    public static ModifiableNumberProperty number(String name) {
        return new ModifiableNumberProperty(name);
    }

    public static ModifiableObjectProperty object() {
        return new ModifiableObjectProperty();
    }

    public static ModifiableObjectProperty object(String name) {
        return new ModifiableObjectProperty(name);
    }

    public static ModifiableOption<Boolean> option(String label, boolean value) {
        return new ModifiableOption<>(label, value);
    }

    public static ModifiableOption<Boolean> option(String label, boolean value, String description) {
        return new ModifiableOption<>(label, value, description);
    }

    public static ModifiableOption<Double> option(String label, double value) {
        return new ModifiableOption<>(label, value);
    }

    public static ModifiableOption<Double> option(String label, double value, String description) {
        return new ModifiableOption<>(label, value, description);
    }

    public static ModifiableOption<Long> option(String label, int value) {
        return new ModifiableOption<>(label, (long) value);
    }

    public static ModifiableOption<Long> option(String label, int value, String description) {
        return new ModifiableOption<>(label, (long) value, description);
    }

    public static ModifiableOption<Long> option(String label, long value) {
        return new ModifiableOption<>(label, value);
    }

    public static ModifiableOption<Long> option(String label, long value, String description) {
        return new ModifiableOption<>(label, value, description);
    }

    public static ModifiableOption<LocalDate> option(String label, LocalDate value) {
        return new ModifiableOption<>(label, value);
    }

    public static ModifiableOption<LocalDate> option(String label, LocalDate value, String description) {
        return new ModifiableOption<>(label, value, description);
    }

    public static ModifiableOption<LocalDateTime> option(String label, LocalDateTime value) {
        return new ModifiableOption<>(label, value);
    }

    public static ModifiableOption<LocalDateTime> option(String label, LocalDateTime value, String description) {
        return new ModifiableOption<>(label, value, description);
    }

    public static ModifiableOption<Object> option(String label, Object value) {
        return new ModifiableOption<>(label, value);
    }

    public static ModifiableOption<Object> option(String label, Object value, String description) {
        return new ModifiableOption<>(label, value, description);
    }

    public static ModifiableOption<String> option(String label, String value) {
        return new ModifiableOption<>(label, value);
    }

    public static ModifiableOption<String> option(String label, String value, String description) {
        return new ModifiableOption<>(label, value, description);
    }

    public static <P extends ValueProperty<?>> OutputSchema<P> outputSchema(P outputSchema) {
        return new OutputSchema<>(outputSchema);
    }

    public static Placeholder placeholder(Object placeholder) {
        return new Placeholder(placeholder);
    }

    public static SampleOutput sampleOutput(Object sampleOutput) {
        return new SampleOutput(sampleOutput);
    }

    public static ModifiableStringProperty string() {
        return new ModifiableStringProperty();
    }

    public static ModifiableStringProperty string(String name) {
        return new ModifiableStringProperty(name);
    }

    public static ModifiableTimeProperty time() {
        return new ModifiableTimeProperty();
    }

    public static ModifiableTimeProperty time(String name) {
        return new ModifiableTimeProperty(name);
    }

    public static ModifiableClusterElementDefinition<ToolFunction> tool(
        ActionDefinition actionDefinition) {

        Optional<String> title = actionDefinition.getTitle();
        Optional<String> description = actionDefinition.getDescription();
        List<? extends Property> properties = actionDefinition.getProperties();
        Optional<OutputDefinition> outputDefinition = actionDefinition.getOutputDefinition();

        ModifiableClusterElementDefinition<ToolFunction> clusterElementDefinition =
            ComponentDsl.<ToolFunction>clusterElement(actionDefinition.getName())
                .title(title.orElse(null))
                .description(description.orElse(null))
                .type(TOOLS)
                .properties(properties);

        actionDefinition.getRiskLevel()
            .ifPresent(clusterElementDefinition::riskLevel);

        outputDefinition.ifPresent(definition -> {
            Optional<? extends BaseOutputFunction> outputFunction = definition.getOutput();

            if (outputFunction.isPresent() &&
                outputFunction.get() instanceof ActionDefinition.OutputFunction actionOutputFunction) {

                clusterElementDefinition.output(
                    (ClusterElementDefinition.OutputFunction) (
                        inputParameters, connectionParameters, context) -> actionOutputFunction.apply(
                            inputParameters, connectionParameters, new ActionContextAdapater(context)));
            } else {
                clusterElementDefinition.output(definition);
            }
        });

        actionDefinition.getPerform()
            .ifPresent(basePerformFunction -> {
                PerformFunction perform = (PerformFunction) basePerformFunction;

                clusterElementDefinition.object(
                    () -> new PerformActionToolFunction(actionDefinition.getName(), perform));
            });

        return clusterElementDefinition;
    }

    public static ModifiableTriggerDefinition trigger(String name) {
        return new ModifiableTriggerDefinition(name);
    }

    public static ModifiableUnifiedApiDefinition unifiedApi(UnifiedApiDefinition.UnifiedApiCategory category) {
        return new ModifiableUnifiedApiDefinition(category);
    }

    private static String getFirstSegment(String name) {
        int index = name.indexOf('.');

        return index < 0 ? name : name.substring(0, index);
    }

    private static Set<String> getPropertyNames(List<? extends Property> properties) {
        return properties.stream()
            .map(Property::getName)
            .collect(Collectors.toSet());
    }

    private static void validateAgentReplyProperties(
        ActionDefinition actionDefinition, AgentReplyDefinition agentReplyDefinition) {

        Set<String> propertyNames = getPropertyNames(actionDefinition.getProperties());

        validateAgentReplyProperty(actionDefinition, propertyNames, agentReplyDefinition.getMessageProperty());

        agentReplyDefinition.getConversationIdProperty()
            .ifPresent(property -> validateAgentReplyProperty(actionDefinition, propertyNames, property));
        agentReplyDefinition.getAttachmentsProperty()
            .ifPresent(property -> validateAgentReplyProperty(actionDefinition, propertyNames, property));
        agentReplyDefinition.getThreadIdProperty()
            .ifPresent(property -> validateAgentReplyProperty(actionDefinition, propertyNames, property));

        Map<String, String> channelParameters = agentReplyDefinition.getChannelParameters();

        for (String property : channelParameters.values()) {
            validateAgentReplyProperty(actionDefinition, propertyNames, property);
        }

        Map<String, Object> fixedParameters = agentReplyDefinition.getFixedParameters();

        for (String property : fixedParameters.keySet()) {
            validateAgentReplyProperty(actionDefinition, propertyNames, property);
        }
    }

    private static void validateAgentReplyProperty(
        ActionDefinition actionDefinition, Set<String> propertyNames, String property) {

        if (!propertyNames.contains(getFirstSegment(property))) {
            throw new IllegalArgumentException(
                "Agent reply property '%s' is not declared by action '%s'".formatted(
                    property, actionDefinition.getName()));
        }
    }

    private static void validateAgentRequestPaths(
        String channelName, TriggerDefinition trigger, AgentRequestDefinition agentRequestDefinition) {

        BaseObjectProperty<?> outputSchema = trigger.getOutputDefinition()
            .flatMap(OutputDefinition::getOutputResponse)
            .map(OutputResponse::getOutputSchema)
            .filter(BaseObjectProperty.class::isInstance)
            .map(property -> (BaseObjectProperty<?>) property)
            .filter(objectProperty -> !objectProperty.getProperties()
                .isEmpty())
            .orElse(null);

        if (outputSchema == null) {
            return;
        }

        Optional<String> unverifiedPathsReason = agentRequestDefinition.getUnverifiedPathsReason();

        boolean deep = unverifiedPathsReason.isEmpty();

        validateAgentRequestPath(channelName, outputSchema, agentRequestDefinition.getConversationIdPath(), deep);
        validateAgentRequestPath(channelName, outputSchema, agentRequestDefinition.getMessagePath(), deep);

        agentRequestDefinition.getAttachmentsPath()
            .ifPresent(path -> validateAgentRequestPath(channelName, outputSchema, path, deep));
        agentRequestDefinition.getMessageIdPath()
            .ifPresent(path -> validateAgentRequestPath(channelName, outputSchema, path, deep));
        agentRequestDefinition.getPersonIdPath()
            .ifPresent(path -> validateAgentRequestPath(channelName, outputSchema, path, deep));
        agentRequestDefinition.getThreadIdPath()
            .ifPresent(path -> validateAgentRequestPath(channelName, outputSchema, path, deep));
    }

    private static void validateAgentRequestPath(
        String channelName, BaseObjectProperty<?> outputSchema, String path, boolean deep) {

        List<? extends BaseProperty> properties = outputSchema.getProperties();
        String[] segments = path.split("\\.");

        for (int index = 0; index < segments.length; index++) {
            BaseProperty property = findProperty(properties, segments[index]);

            if (property == null) {
                throw new IllegalArgumentException(
                    ("Agent request path '%s' of agent channel '%s' addresses '%s', which the trigger's output schema "
                        + "does not declare%s").formatted(
                            path, channelName, segments[index], deep ? UNVERIFIED_PATHS_HINT : ""));
            }

            if (!deep || index == segments.length - 1) {
                return;
            }

            properties = getObjectProperties(property);

            if (properties == null) {
                throw new IllegalArgumentException(
                    ("Agent request path '%s' of agent channel '%s' descends into '%s', which the trigger's output "
                        + "schema does not declare as an object%s").formatted(
                            path, channelName, segments[index], UNVERIFIED_PATHS_HINT));
            }

            if (properties.isEmpty()) {
                return;
            }
        }
    }

    private static BaseProperty findProperty(List<? extends BaseProperty> properties, String name) {
        for (BaseProperty property : properties) {
            if (Objects.equals(property.getName(), name)) {
                return property;
            }
        }

        return null;
    }

    private static List<? extends BaseProperty> getObjectProperties(BaseProperty property) {
        if (property instanceof BaseObjectProperty<?> objectProperty) {
            return objectProperty.getProperties();
        }

        return null;
    }

    private static void validateChannelParameterKeys(
        String channelName, TriggerDefinition trigger, AgentReplyDefinition agentReplyDefinition) {

        Set<String> triggerPropertyNames = getPropertyNames(trigger.getProperties());

        Map<String, String> channelParameters = agentReplyDefinition.getChannelParameters();

        for (String rowKey : channelParameters.keySet()) {
            if (!triggerPropertyNames.contains(rowKey)) {
                throw new IllegalArgumentException(
                    "Channel parameter '%s' of agent channel '%s' is not a property of trigger '%s'".formatted(
                        rowKey, channelName, trigger.getName()));
            }
        }
    }

    public static final class ModifiableActionDefinition implements ActionDefinition {

        private AgentReplyDefinition agentReplyDefinition;
        private Boolean batch = Boolean.FALSE;
        private BeforeSuspendConsumer beforeSuspendConsumer;
        private BeforeResumeFunction beforeResumeFunction;
        private BeforeTimeoutResumeFunction beforeTimeoutResumeFunction;
        private Boolean deprecated = Boolean.FALSE;
        private String description;
        private Help help;
        private Map<String, Object> metadata = new HashMap<>();
        private String name;
        private OutputDefinition outputDefinition;
        private BasePerformFunction performFunction;
        private ProcessErrorResponseFunction processErrorResponseFunction;
        private List<? extends Property> properties = List.of();
        private BaseResumePerformFunction resumePerformFunction;
        private RiskLevel riskLevel;
        private String title;
        private WorkflowNodeDescriptionFunction workflowNodeDescriptionFunction;

        private ModifiableActionDefinition() {
        }

        private ModifiableActionDefinition(String name) {
            this.name = Objects.requireNonNull(name);
        }

        public ModifiableActionDefinition agentReply(AgentReplyDefinition agentReply) {
            Objects.requireNonNull(agentReply, "'agentReply' must not be null");

            validateAgentReplyProperties(this, agentReply);

            this.agentReplyDefinition = agentReply;

            return this;
        }

        public ModifiableActionDefinition batch(boolean batch) {
            this.batch = batch;

            return this;
        }

        public ModifiableActionDefinition beforeSuspend(BeforeSuspendConsumer beforeSuspend) {
            this.beforeSuspendConsumer = beforeSuspend;

            return this;
        }

        public ModifiableActionDefinition beforeResume(BeforeResumeFunction beforeResume) {
            this.beforeResumeFunction = beforeResume;

            return this;
        }

        public ModifiableActionDefinition beforeTimeoutResume(BeforeTimeoutResumeFunction beforeTimeoutResume) {
            this.beforeTimeoutResumeFunction = beforeTimeoutResume;

            return this;
        }

        public ModifiableActionDefinition deprecated(boolean deprecated) {
            this.deprecated = deprecated;

            return this;
        }

        public ModifiableActionDefinition description(String description) {
            this.description = description;

            return this;
        }

        public ModifiableActionDefinition help(String body) {
            this.help = new HelpImpl(body, null);

            return this;
        }

        public ModifiableActionDefinition help(String body, String learnMoreUrl) {
            this.help = new HelpImpl(body, learnMoreUrl);

            return this;
        }

        public ModifiableActionDefinition metadata(String key, String value) {
            if (metadata == null) {
                metadata = new HashMap<>();
            }

            this.metadata.put(key, value);

            return this;
        }

        @SuppressFBWarnings("EI2")
        public ModifiableActionDefinition metadata(Map<String, Object> metadata) {
            this.metadata = metadata;

            return this;
        }

        public ModifiableActionDefinition output() {
            this.outputDefinition = OutputDefinition.of();

            return this;
        }

        public <P extends ValueProperty<?>> ModifiableActionDefinition output(OutputSchema<P> outputSchema) {
            this.outputDefinition = OutputDefinition.of(outputSchema.outputSchema());

            return this;
        }

        public ModifiableActionDefinition output(SampleOutput sampleOutput) {
            this.outputDefinition = OutputDefinition.of(sampleOutput.sampleOutput());

            return this;
        }

        public ModifiableActionDefinition output(Placeholder placeholder) {
            this.outputDefinition = OutputDefinition.of(null, null, placeholder.placeholder());

            return this;
        }

        public <P extends ValueProperty<?>> ModifiableActionDefinition output(
            OutputSchema<P> outputSchema, SampleOutput sampleOutput) {

            this.outputDefinition = OutputDefinition.of(outputSchema.outputSchema(), sampleOutput.sampleOutput());

            return this;
        }

        public ModifiableActionDefinition output(BaseOutputFunction output) {
            this.outputDefinition = OutputDefinition.of(output);

            return this;
        }

        public ModifiableActionDefinition output(OutputFunction output) {
            this.outputDefinition = OutputDefinition.of(output);

            return this;
        }

        public ModifiableActionDefinition perform(BasePerformFunction perform) {
            this.performFunction = perform;

            return this;
        }

        public ModifiableActionDefinition perform(CallableResponsePerformFunction perform) {
            this.performFunction = perform;

            return this;
        }

        public ModifiableActionDefinition perform(PerformFunction perform) {
            this.performFunction = perform;

            return this;
        }

        public ModifiableActionDefinition perform(WebhookResponsePerformFunction perform) {
            this.performFunction = perform;

            return this;
        }

        public ModifiableActionDefinition perform(StreamPerformFunction perform) {
            this.performFunction = perform;

            return this;
        }

        public ModifiableActionDefinition perform(WebSocketPerformFunction perform) {
            this.performFunction = perform;

            return this;
        }

        public ModifiableActionDefinition processErrorResponse(ProcessErrorResponseFunction processErrorResponse) {
            this.processErrorResponseFunction = processErrorResponse;

            return this;
        }

        @SafeVarargs
        public final <P extends Property> ModifiableActionDefinition properties(P... properties) {
            if (properties != null) {
                this.properties = List.of(properties);
            }

            return this;
        }

        public <P extends Property> ModifiableActionDefinition properties(List<P> properties) {
            if (properties != null) {
                this.properties = Collections.unmodifiableList(properties);
            }

            return this;
        }

        public ModifiableActionDefinition resumePerform(BaseResumePerformFunction resumePerform) {
            this.resumePerformFunction = resumePerform;

            return this;
        }

        public ModifiableActionDefinition resumePerform(ResumePerformFunction resumePerform) {
            this.resumePerformFunction = resumePerform;

            return this;
        }

        public ModifiableActionDefinition riskLevel(RiskLevel riskLevel) {
            this.riskLevel = riskLevel;

            return this;
        }

        public ModifiableActionDefinition title(String title) {
            this.title = title;

            return this;
        }

        public ModifiableActionDefinition workflowNodeDescription(
            WorkflowNodeDescriptionFunction workflowNodeDescription) {

            this.workflowNodeDescriptionFunction = workflowNodeDescription;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableActionDefinition that)) {
                return false;
            }

            return Objects.equals(agentReplyDefinition, that.agentReplyDefinition) &&
                Objects.equals(description, that.description) &&
                Objects.equals(performFunction, that.performFunction) && Objects.equals(help, that.help) &&
                Objects.equals(metadata, that.metadata) && Objects.equals(name, that.name) &&
                Objects.equals(outputDefinition, that.outputDefinition) &&
                Objects.equals(properties, that.properties) && Objects.equals(title, that.title) &&
                Objects.equals(workflowNodeDescriptionFunction, that.workflowNodeDescriptionFunction);
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                agentReplyDefinition, batch, deprecated, description, performFunction, help, metadata, name,
                outputDefinition, properties, title, workflowNodeDescriptionFunction);
        }

        @Override
        public Optional<AgentReplyDefinition> getAgentReplyDefinition() {
            return Optional.ofNullable(agentReplyDefinition);
        }

        @Override
        public boolean getBatch() {
            return batch;
        }

        @Override
        public Optional<BeforeSuspendConsumer> getBeforeSuspend() {
            return Optional.ofNullable(beforeSuspendConsumer);
        }

        @Override
        public Optional<BeforeResumeFunction> getBeforeResume() {
            return Optional.ofNullable(beforeResumeFunction);
        }

        @Override
        public Optional<BeforeTimeoutResumeFunction> getBeforeTimeoutResume() {
            return Optional.ofNullable(beforeTimeoutResumeFunction);
        }

        @Override
        public boolean getDeprecated() {
            return deprecated;
        }

        @Override
        public Optional<String> getDescription() {
            return Optional.ofNullable(description);
        }

        @Override
        public Optional<Help> getHelp() {
            return Optional.ofNullable(help);
        }

        @Override
        public Map<String, Object> getMetadata() {
            return metadata == null ? Map.of() : new HashMap<>(metadata);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Optional<OutputDefinition> getOutputDefinition() {
            return Optional.ofNullable(outputDefinition);
        }

        @Override
        public Optional<? extends BasePerformFunction> getPerform() {
            return Optional.ofNullable(performFunction);
        }

        @Override
        public Optional<ProcessErrorResponseFunction> getProcessErrorResponse() {
            return Optional.ofNullable(processErrorResponseFunction);
        }

        @Override
        public List<? extends Property> getProperties() {
            return properties == null ? List.of() : properties;
        }

        @Override
        public Optional<? extends BaseResumePerformFunction> getResumePerform() {
            return Optional.ofNullable(resumePerformFunction);
        }

        @Override
        public Optional<RiskLevel> getRiskLevel() {
            return Optional.ofNullable(riskLevel);
        }

        @Override
        public Optional<String> getTitle() {
            return Optional.ofNullable(title);
        }

        @Override
        public Optional<WorkflowNodeDescriptionFunction> getWorkflowNodeDescription() {
            return Optional.ofNullable(workflowNodeDescriptionFunction);
        }

        void setOutputDefinition(OutputDefinition outputDefinition) {
            if (outputDefinition != null) {
                this.outputDefinition = outputDefinition;
            }
        }

        @Override
        public String toString() {
            return "ModifiableActionDefinition{" +
                "name='" + name + '\'' +
                ", title='" + title + '\'' +
                ", description='" + description + '\'' +
                ", batch=" + batch +
                ", deprecated=" + deprecated +
                ", help=" + help +
                ", properties=" + properties +
                ", outputDefinition=" + outputDefinition +
                ", metadata=" + metadata +
                ", agentReplyDefinition=" + agentReplyDefinition +
                '}';
        }
    }

    public static final class ModifiableAgentChannelDefinition implements AgentChannelDefinition {

        private static final Pattern NAME_PATTERN = Pattern.compile("[a-zA-Z0-9]+");

        private String approvalChannelName;
        private String description;
        private final String name;
        private final ActionDefinition replyAction;
        private String title;
        private final TriggerDefinition trigger;
        private Map<String, Object> triggerParameters = Map.of();
        private String typingIndicatorName;

        private ModifiableAgentChannelDefinition(
            String name, TriggerDefinition trigger, ActionDefinition replyAction) {

            Objects.requireNonNull(name, "'name' must not be null");
            Objects.requireNonNull(trigger, "'trigger' must not be null");

            Matcher nameMatcher = NAME_PATTERN.matcher(name);

            if (!nameMatcher.matches()) {
                throw new IllegalArgumentException(
                    "Agent channel name '%s' is invalid, the name must match %s".formatted(name, NAME_PATTERN));
            }

            this.name = name;
            this.replyAction = replyAction;
            this.trigger = trigger;

            AgentRequestDefinition agentRequestDefinition = trigger.getAgentRequestDefinition()
                .orElseThrow(() -> new IllegalArgumentException(
                    "Trigger '%s' paired into agent channel '%s' does not declare an agentRequest descriptor"
                        .formatted(trigger.getName(), name)));

            validateAgentRequestPaths(name, trigger, agentRequestDefinition);

            if (replyAction != null) {
                AgentReplyDefinition agentReplyDefinition = replyAction.getAgentReplyDefinition()
                    .orElseThrow(() -> new IllegalArgumentException(
                        "Reply action '%s' paired into agent channel '%s' does not declare an agentReply descriptor"
                            .formatted(replyAction.getName(), name)));

                validateChannelParameterKeys(name, trigger, agentReplyDefinition);
                validateAgentReplyProperties(replyAction, agentReplyDefinition);
            }
        }

        public ModifiableAgentChannelDefinition approvalChannel(String approvalChannelName) {
            this.approvalChannelName = approvalChannelName;

            return this;
        }

        public ModifiableAgentChannelDefinition description(String description) {
            this.description = description;

            return this;
        }

        public ModifiableAgentChannelDefinition title(String title) {
            this.title = title;

            return this;
        }

        public ModifiableAgentChannelDefinition triggerParameter(String key, Object value) {
            Objects.requireNonNull(key, "'key' must not be null");
            Objects.requireNonNull(value, "'value' must not be null");

            Map<String, Object> map = new LinkedHashMap<>(triggerParameters);

            map.put(key, value);

            this.triggerParameters = Collections.unmodifiableMap(map);

            return this;
        }

        public ModifiableAgentChannelDefinition triggerParameters(Map<String, Object> triggerParameters) {
            this.triggerParameters = triggerParameters == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(triggerParameters));

            return this;
        }

        public ModifiableAgentChannelDefinition typingIndicator(String typingIndicatorName) {
            this.typingIndicatorName = typingIndicatorName;

            return this;
        }

        @Override
        public Optional<String> getApprovalChannelName() {
            return Optional.ofNullable(approvalChannelName);
        }

        @Override
        public Optional<String> getDescription() {
            return Optional.ofNullable(description);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Optional<ActionDefinition> getReplyAction() {
            return Optional.ofNullable(replyAction);
        }

        @Override
        public Optional<String> getTitle() {
            return Optional.ofNullable(title);
        }

        @Override
        public TriggerDefinition getTrigger() {
            return trigger;
        }

        @SuppressFBWarnings("EI")
        @Override
        public Map<String, Object> getTriggerParameters() {
            return triggerParameters;
        }

        @Override
        public Optional<String> getTypingIndicatorName() {
            return Optional.ofNullable(typingIndicatorName);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableAgentChannelDefinition that)) {
                return false;
            }

            return Objects.equals(approvalChannelName, that.approvalChannelName) &&
                Objects.equals(description, that.description) && Objects.equals(name, that.name) &&
                Objects.equals(replyAction, that.replyAction) && Objects.equals(title, that.title) &&
                Objects.equals(trigger, that.trigger) && Objects.equals(triggerParameters, that.triggerParameters) &&
                Objects.equals(typingIndicatorName, that.typingIndicatorName);
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                approvalChannelName, description, name, replyAction, title, trigger, triggerParameters,
                typingIndicatorName);
        }

        @Override
        public String toString() {
            return "ModifiableAgentChannelDefinition{" +
                "name='" + name + '\'' +
                ", title='" + title + '\'' +
                ", description='" + description + '\'' +
                ", trigger=" + trigger +
                ", replyAction=" + replyAction +
                ", approvalChannelName='" + approvalChannelName + '\'' +
                ", typingIndicatorName='" + typingIndicatorName + '\'' +
                ", triggerParameters=" + triggerParameters +
                '}';
        }
    }

    public static final class ModifiableAgentReplyDefinition implements AgentReplyDefinition {

        private String attachmentsProperty;
        private Map<String, String> channelParameters = Map.of();
        private String conversationIdProperty;
        private Map<String, Object> fixedParameters = Map.of();
        private String messageProperty = AgentChannelDefinition.MESSAGE;
        private String threadIdProperty;

        private ModifiableAgentReplyDefinition() {
        }

        public ModifiableAgentReplyDefinition attachments(String attachmentsProperty) {
            this.attachmentsProperty = attachmentsProperty;

            return this;
        }

        public ModifiableAgentReplyDefinition channelParameter(String rowKey, String property) {
            Objects.requireNonNull(rowKey, "'rowKey' must not be null");
            Objects.requireNonNull(property, "'property' must not be null");

            Map<String, String> map = new LinkedHashMap<>(channelParameters);

            map.put(rowKey, property);

            this.channelParameters = Collections.unmodifiableMap(map);

            return this;
        }

        public ModifiableAgentReplyDefinition conversationId(String conversationIdProperty) {
            this.conversationIdProperty = conversationIdProperty;

            return this;
        }

        public ModifiableAgentReplyDefinition fixedParameter(String property, Object value) {
            Objects.requireNonNull(property, "'property' must not be null");
            Objects.requireNonNull(value, "'value' must not be null");

            Map<String, Object> map = new LinkedHashMap<>(fixedParameters);

            map.put(property, value);

            this.fixedParameters = Collections.unmodifiableMap(map);

            return this;
        }

        public ModifiableAgentReplyDefinition message(String messageProperty) {
            this.messageProperty = Objects.requireNonNull(messageProperty, "'messageProperty' must not be null");

            return this;
        }

        public ModifiableAgentReplyDefinition threadId(String threadIdProperty) {
            this.threadIdProperty = threadIdProperty;

            return this;
        }

        @Override
        public Optional<String> getAttachmentsProperty() {
            return Optional.ofNullable(attachmentsProperty);
        }

        @Override
        public Map<String, String> getChannelParameters() {
            return channelParameters;
        }

        @Override
        public Optional<String> getConversationIdProperty() {
            return Optional.ofNullable(conversationIdProperty);
        }

        @Override
        public Map<String, Object> getFixedParameters() {
            return fixedParameters;
        }

        @Override
        public String getMessageProperty() {
            return messageProperty;
        }

        @Override
        public Optional<String> getThreadIdProperty() {
            return Optional.ofNullable(threadIdProperty);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableAgentReplyDefinition that)) {
                return false;
            }

            return Objects.equals(attachmentsProperty, that.attachmentsProperty) &&
                Objects.equals(channelParameters, that.channelParameters) &&
                Objects.equals(conversationIdProperty, that.conversationIdProperty) &&
                Objects.equals(fixedParameters, that.fixedParameters) &&
                Objects.equals(messageProperty, that.messageProperty) &&
                Objects.equals(threadIdProperty, that.threadIdProperty);
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                attachmentsProperty, channelParameters, conversationIdProperty, fixedParameters, messageProperty,
                threadIdProperty);
        }

        @Override
        public String toString() {
            return "ModifiableAgentReplyDefinition{" +
                "messageProperty='" + messageProperty + '\'' +
                ", conversationIdProperty='" + conversationIdProperty + '\'' +
                ", attachmentsProperty='" + attachmentsProperty + '\'' +
                ", threadIdProperty='" + threadIdProperty + '\'' +
                ", channelParameters=" + channelParameters +
                ", fixedParameters=" + fixedParameters +
                '}';
        }
    }

    public static final class ModifiableAgentRequestDefinition implements AgentRequestDefinition {

        private String attachmentsPath;
        private String conversationIdPath = AgentChannelDefinition.CONVERSATION_ID;
        private String messageIdPath;
        private String messagePath = AgentChannelDefinition.MESSAGE;
        private String personIdPath;
        private String threadIdPath;
        private String unverifiedPathsReason;

        private ModifiableAgentRequestDefinition() {
        }

        public ModifiableAgentRequestDefinition attachments(String attachmentsPath) {
            this.attachmentsPath = attachmentsPath;

            return this;
        }

        public ModifiableAgentRequestDefinition conversationId(String conversationIdPath) {
            this.conversationIdPath = Objects.requireNonNull(
                conversationIdPath, "'conversationIdPath' must not be null");

            return this;
        }

        public ModifiableAgentRequestDefinition messageId(String messageIdPath) {
            this.messageIdPath = messageIdPath;

            return this;
        }

        public ModifiableAgentRequestDefinition message(String messagePath) {
            this.messagePath = Objects.requireNonNull(messagePath, "'messagePath' must not be null");

            return this;
        }

        public ModifiableAgentRequestDefinition personId(String personIdPath) {
            this.personIdPath = personIdPath;

            return this;
        }

        public ModifiableAgentRequestDefinition threadId(String threadIdPath) {
            this.threadIdPath = threadIdPath;

            return this;
        }

        public ModifiableAgentRequestDefinition unverifiedPaths(String unverifiedPathsReason) {
            this.unverifiedPathsReason = Objects.requireNonNull(
                unverifiedPathsReason, "'unverifiedPathsReason' must not be null");

            return this;
        }

        @Override
        public Optional<String> getAttachmentsPath() {
            return Optional.ofNullable(attachmentsPath);
        }

        @Override
        public String getConversationIdPath() {
            return conversationIdPath;
        }

        @Override
        public Optional<String> getMessageIdPath() {
            return Optional.ofNullable(messageIdPath);
        }

        @Override
        public String getMessagePath() {
            return messagePath;
        }

        @Override
        public Optional<String> getPersonIdPath() {
            return Optional.ofNullable(personIdPath);
        }

        @Override
        public Optional<String> getThreadIdPath() {
            return Optional.ofNullable(threadIdPath);
        }

        @Override
        public Optional<String> getUnverifiedPathsReason() {
            return Optional.ofNullable(unverifiedPathsReason);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableAgentRequestDefinition that)) {
                return false;
            }

            return Objects.equals(attachmentsPath, that.attachmentsPath) &&
                Objects.equals(conversationIdPath, that.conversationIdPath) &&
                Objects.equals(messageIdPath, that.messageIdPath) && Objects.equals(messagePath, that.messagePath) &&
                Objects.equals(personIdPath, that.personIdPath) && Objects.equals(threadIdPath, that.threadIdPath) &&
                Objects.equals(unverifiedPathsReason, that.unverifiedPathsReason);
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                attachmentsPath, conversationIdPath, messageIdPath, messagePath, personIdPath, threadIdPath,
                unverifiedPathsReason);
        }

        @Override
        public String toString() {
            return "ModifiableAgentRequestDefinition{" +
                "conversationIdPath='" + conversationIdPath + '\'' +
                ", messagePath='" + messagePath + '\'' +
                ", messageIdPath='" + messageIdPath + '\'' +
                ", personIdPath='" + personIdPath + '\'' +
                ", threadIdPath='" + threadIdPath + '\'' +
                ", attachmentsPath='" + attachmentsPath + '\'' +
                ", unverifiedPathsReason='" + unverifiedPathsReason + '\'' +
                '}';
        }
    }

    public static final class ModifiableArrayProperty
        extends ModifiableValueProperty<List<?>, ModifiableArrayProperty> implements Property.ArrayProperty {

        private List<? extends ValueProperty<?>> items = List.of();
        private List<String> optionsLookupDependsOn = List.of();
        private Long maxItems;
        private Long minItems;
        private Boolean multipleValues = Boolean.TRUE;
        private List<? extends Option<Object>> options = List.of();
        private BaseOptionsFunction optionsFunction;

        private ModifiableArrayProperty() {
            this(null);
        }

        private ModifiableArrayProperty(String name) {
            super(name, Type.ARRAY);
        }

        public ModifiableArrayProperty defaultValue(Boolean... defaultValue) {
            this.defaultValue = defaultValue == null ? List.of() : List.of((Object[]) defaultValue);

            return this;
        }

        public ModifiableArrayProperty defaultValue(Integer... defaultValue) {
            this.defaultValue = defaultValue == null ? List.of() : List.of((Object[]) defaultValue);

            return this;
        }

        public ModifiableArrayProperty defaultValue(Long... defaultValue) {
            this.defaultValue = defaultValue == null ? List.of() : List.of((Object[]) defaultValue);

            return this;
        }

        public ModifiableArrayProperty defaultValue(Float... defaultValue) {
            this.defaultValue = defaultValue == null ? List.of() : List.of((Object[]) defaultValue);

            return this;
        }

        public ModifiableArrayProperty defaultValue(Double... defaultValue) {
            this.defaultValue = defaultValue == null ? List.of() : List.of((Object[]) defaultValue);

            return this;
        }

        public ModifiableArrayProperty defaultValue(String... defaultValue) {
            this.defaultValue = defaultValue == null ? List.of() : List.of((Object[]) defaultValue);

            return this;
        }

        @SafeVarargs
        public final ModifiableArrayProperty defaultValue(Map<String, ?>... defaultValue) {
            this.defaultValue = defaultValue == null ? List.of() : List.of((Object[]) defaultValue);

            return this;
        }

        public ModifiableArrayProperty exampleValue(Boolean... exampleValue) {
            this.exampleValue = exampleValue == null ? List.of() : List.of((Object[]) exampleValue);

            return this;
        }

        public ModifiableArrayProperty exampleValue(Integer... exampleValue) {
            this.exampleValue = exampleValue == null ? List.of() : List.of((Object[]) exampleValue);

            return this;
        }

        public ModifiableArrayProperty exampleValue(Long... exampleValue) {
            this.exampleValue = exampleValue == null ? List.of() : List.of((Object[]) exampleValue);

            return this;
        }

        public ModifiableArrayProperty exampleValue(Float... exampleValue) {
            this.exampleValue = exampleValue == null ? List.of() : List.of((Object[]) exampleValue);

            return this;
        }

        public ModifiableArrayProperty exampleValue(Double... exampleValue) {
            this.exampleValue = exampleValue == null ? List.of() : List.of((Object[]) exampleValue);

            return this;
        }

        public ModifiableArrayProperty exampleValue(String... exampleValue) {
            this.exampleValue = exampleValue == null ? List.of() : List.of((Object[]) exampleValue);

            return this;
        }

        @SafeVarargs
        public final ModifiableArrayProperty exampleValue(Map<String, ?>... exampleValue) {
            this.exampleValue = exampleValue == null ? List.of() : List.of((Object[]) exampleValue);

            return this;
        }

        @SafeVarargs
        public final <P extends ValueProperty<?>> ModifiableArrayProperty items(P... properties) {
            return items(properties == null ? List.of() : List.of(properties));
        }

        public <P extends ValueProperty<?>> ModifiableArrayProperty items(List<P> properties) {
            if (properties != null) {
                this.items = new ArrayList<>(properties);
            }

            return this;
        }

        public ModifiableArrayProperty optionsLookupDependsOn(String... optionsLookupDependsOn) {
            if (optionsLookupDependsOn != null) {
                this.optionsLookupDependsOn = List.of(optionsLookupDependsOn);
            }

            return this;
        }

        public ModifiableArrayProperty maxItems(long maxItems) {
            this.maxItems = maxItems;

            return this;
        }

        public ModifiableArrayProperty minItems(long minItems) {
            this.minItems = minItems;

            return this;
        }

        public ModifiableArrayProperty multipleValues(boolean multipleValues) {
            this.multipleValues = multipleValues;

            return this;
        }

        @SafeVarargs
        public final ModifiableArrayProperty options(Option<Object>... options) {
            if (options != null) {
                this.options = List.of(options);
            }

            return this;
        }

        @SuppressWarnings("unchecked")
        public ModifiableArrayProperty options(List<? extends Option<?>> options) {
            this.options = new ArrayList<>((List<? extends Option<Object>>) options);

            return this;
        }

        public ModifiableArrayProperty options(BaseOptionsFunction optionsFunction) {
            this.optionsFunction = optionsFunction;

            return this;
        }

        @Override
        public ControlType getControlType() {
            if ((options == null || options.isEmpty()) && optionsFunction == null) {
                return ControlType.ARRAY_BUILDER;
            } else {
                return ControlType.MULTI_SELECT;
            }
        }

        @Override
        public List<? extends ValueProperty<?>> getItems() {
            return List.copyOf(items);
        }

        @Override
        public Optional<Long> getMaxItems() {
            return Optional.ofNullable(maxItems);
        }

        @Override
        public Optional<Long> getMinItems() {
            return Optional.ofNullable(minItems);
        }

        @Override
        public boolean getMultipleValues() {
            return multipleValues;
        }

        @Override
        public List<? extends Option<Object>> getOptions() {
            return List.copyOf(options);
        }

        void setOptions(List<ModifiableOption<Object>> options) {
            this.options = options;
        }

        @Override
        public Optional<OptionsDataSource<?>> getOptionsDataSource() {
            return Optional.ofNullable(
                optionsFunction == null
                    ? null
                    : new OptionsDataSourceImpl(optionsLookupDependsOn, optionsFunction));
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableArrayProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return Objects.equals(items, that.items)
                && Objects.equals(optionsLookupDependsOn, that.optionsLookupDependsOn)
                && Objects.equals(maxItems, that.maxItems) && Objects.equals(minItems, that.minItems)
                && Objects.equals(multipleValues, that.multipleValues) && Objects.equals(options, that.options)
                && Objects.equals(optionsFunction, that.optionsFunction);
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                super.hashCode(), items, optionsLookupDependsOn, multipleValues, options, optionsFunction);
        }

        @Override
        public String toString() {
            return "ModifiableArrayProperty{" +
                "items=" + items +
                ", optionsLookupDependsOn=" + optionsLookupDependsOn +
                ", maxItems=" + maxItems +
                ", minItems=" + minItems +
                ", multipleValues=" + multipleValues +
                ", options=" + options +
                ", optionsFunction=" + optionsFunction +
                "} " + super.toString();
        }
    }

    public static final class ModifiableAuthorization implements Authorization {

        private AcquireFunction acquireFunction;
        private ApplyFunction applyFunction;
        private AuthorizationCallbackFunction authorizationCallbackFunction;
        private AuthorizationUrlFunction authorizationUrlFunction;
        private ClientIdFunction clientIdFunction;
        private ClientSecretFunction clientSecretFunction;
        private RefreshTokenFunction refreshTokenFunction;
        private List<String> detectOn = List.of();
        private String description;
        private String name;
        private OAuth2AuthorizationExtraQueryParametersFunction oAuth2AuthorizationExtraQueryParametersFunction;
        private PkceFunction pkceFunction;
        private ProtectedResourceUrlFunction protectedResourceUrlFunction;
        private List<? extends Property> properties = List.of();
        private RefreshFunction refreshFunction;
        private List<Object> refreshOn = DEFAULT_REFRESH_ON;
        private RefreshUrlFunction refreshUrlFunction;
        private ScopesFunction scopesFunction;
        private String title;
        private TokenUrlFunction tokenUrlFunction;
        private AuthorizationType type;

        private ModifiableAuthorization() {
        }

        private ModifiableAuthorization(AuthorizationType type) {
            this.type = Objects.requireNonNull(type);

            this.name = type.getName();
        }

        public ModifiableAuthorization acquire(AcquireFunction acquire) {
            this.acquireFunction = Objects.requireNonNull(acquire);

            return this;
        }

        public ModifiableAuthorization apply(ApplyFunction apply) {
            this.applyFunction = Objects.requireNonNull(apply);

            return this;
        }

        public ModifiableAuthorization authorizationCallback(AuthorizationCallbackFunction authorizationCallback) {
            this.authorizationCallbackFunction = authorizationCallback;

            return this;
        }

        public ModifiableAuthorization authorizationUrl(AuthorizationUrlFunction authorizationUrl) {
            this.authorizationUrlFunction = Objects.requireNonNull(authorizationUrl);

            return this;
        }

        public ModifiableAuthorization clientId(ClientIdFunction clientId) {
            this.clientIdFunction = Objects.requireNonNull(clientId);

            return this;
        }

        public ModifiableAuthorization clientSecret(ClientSecretFunction clientSecret) {
            this.clientSecretFunction = Objects.requireNonNull(clientSecret);

            return this;
        }

        public ModifiableAuthorization detectOn(String... detectOn) {
            if (detectOn != null) {
                this.detectOn = List.of(detectOn);
            }

            return this;
        }

        public ModifiableAuthorization description(String description) {
            this.description = description;

            return this;
        }

        public ModifiableAuthorization oAuth2AuthorizationExtraQueryParameters(
            Map<String, String> oAuth2AuthorizationExtraQueryParameters) {

            this.oAuth2AuthorizationExtraQueryParametersFunction =
                (connectionParameters, context) -> Objects.requireNonNull(oAuth2AuthorizationExtraQueryParameters);

            return this;
        }

        public ModifiableAuthorization oAuth2AuthorizationExtraQueryParameters(
            OAuth2AuthorizationExtraQueryParametersFunction oAuth2AuthorizationExtraQueryParameters) {

            this.oAuth2AuthorizationExtraQueryParametersFunction = Objects.requireNonNull(
                oAuth2AuthorizationExtraQueryParameters);

            return this;
        }

        public ModifiableAuthorization pkce(PkceFunction pkce) {
            this.pkceFunction = Objects.requireNonNull(pkce);

            return this;
        }

        public ModifiableAuthorization protectedResourceUrl(ProtectedResourceUrlFunction protectedResourceUrl) {
            this.protectedResourceUrlFunction = Objects.requireNonNull(protectedResourceUrl);

            return this;
        }

        public ModifiableAuthorization refreshOn(Object... refreshOn) {
            if (refreshOn != null) {
                this.refreshOn = List.of(refreshOn);
            }

            return this;
        }

        public ModifiableAuthorization refreshToken(RefreshTokenFunction refreshTokenFunction) {
            if (refreshTokenFunction != null) {
                this.refreshTokenFunction = refreshTokenFunction;
            }

            return this;
        }

        @SafeVarargs
        public final <P extends Property> ModifiableAuthorization properties(P... properties) {
            if (properties != null) {
                this.properties = List.of(properties);
            }

            return this;
        }

        public <P extends Property> ModifiableAuthorization properties(List<P> properties) {
            if (properties != null) {
                this.properties = Collections.unmodifiableList(properties);
            }

            return this;
        }

        public ModifiableAuthorization refresh(RefreshFunction refresh) {
            this.refreshFunction = refresh;

            return this;
        }

        public ModifiableAuthorization refreshUrl(RefreshUrlFunction refreshUrl) {
            this.refreshUrlFunction = Objects.requireNonNull(refreshUrl);

            return this;
        }

        public ModifiableAuthorization scopes(ScopesFunction scopes) {
            this.scopesFunction = Objects.requireNonNull(scopes);

            return this;
        }

        public ModifiableAuthorization title(String title) {
            this.title = title;

            return this;
        }

        public ModifiableAuthorization tokenUrl(TokenUrlFunction tokenUrl) {
            this.tokenUrlFunction = Objects.requireNonNull(tokenUrl);

            return this;
        }

        @Override
        public Optional<AcquireFunction> getAcquire() {
            return Optional.ofNullable(acquireFunction);
        }

        @Override
        public Optional<ApplyFunction> getApply() {
            return Optional.ofNullable(applyFunction);
        }

        @Override
        public Optional<AuthorizationCallbackFunction> getAuthorizationCallback() {
            return Optional.ofNullable(authorizationCallbackFunction);
        }

        @Override
        public Optional<AuthorizationUrlFunction> getAuthorizationUrl() {
            return Optional.ofNullable(authorizationUrlFunction);
        }

        @Override
        public Optional<ClientIdFunction> getClientId() {
            return Optional.ofNullable(clientIdFunction);
        }

        @Override
        public Optional<ClientSecretFunction> getClientSecret() {
            return Optional.ofNullable(clientSecretFunction);
        }

        @Override
        public List<String> getDetectOn() {
            return detectOn;
        }

        @Override
        public Optional<String> getDescription() {
            return Optional.ofNullable(description);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Optional<OAuth2AuthorizationExtraQueryParametersFunction> getOauth2AuthorizationExtraQueryParameters() {
            return Optional.ofNullable(oAuth2AuthorizationExtraQueryParametersFunction);
        }

        @Override
        public Optional<PkceFunction> getPkce() {
            return Optional.ofNullable(pkceFunction);
        }

        @Override
        public Optional<ProtectedResourceUrlFunction> getProtectedResourceUrl() {
            return Optional.ofNullable(protectedResourceUrlFunction);
        }

        @Override
        public List<? extends Property> getProperties() {
            return properties;
        }

        @Override
        public Optional<RefreshFunction> getRefresh() {
            return Optional.ofNullable(refreshFunction);
        }

        @Override
        public List<Object> getRefreshOn() {
            return List.copyOf(refreshOn);
        }

        @Override
        public Optional<RefreshUrlFunction> getRefreshUrl() {
            return Optional.ofNullable(refreshUrlFunction);
        }

        @Override
        public Optional<ScopesFunction> getScopes() {
            return Optional.ofNullable(scopesFunction);
        }

        @Override
        public Optional<String> getTitle() {
            return Optional.ofNullable(title);
        }

        @Override
        public Optional<RefreshTokenFunction> getRefreshToken() {
            return Optional.ofNullable(refreshTokenFunction);
        }

        @Override
        public Optional<TokenUrlFunction> getTokenUrl() {
            return Optional.ofNullable(tokenUrlFunction);
        }

        @Override
        public AuthorizationType getType() {
            return type;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableAuthorization that)) {
                return false;
            }

            return Objects.equals(acquireFunction, that.acquireFunction)
                && Objects.equals(applyFunction, that.applyFunction)
                && Objects.equals(authorizationCallbackFunction, that.authorizationCallbackFunction)
                && Objects.equals(authorizationUrlFunction, that.authorizationUrlFunction)
                && Objects.equals(clientIdFunction, that.clientIdFunction)
                && Objects.equals(clientSecretFunction, that.clientSecretFunction)
                && Objects.equals(detectOn, that.detectOn) && Objects.equals(description, that.description)
                && Objects.equals(name, that.name) && Objects.equals(properties, that.properties)
                && Objects.equals(refreshFunction, that.refreshFunction) && Objects.equals(refreshOn, that.refreshOn)
                && Objects.equals(refreshUrlFunction, that.refreshUrlFunction)
                && Objects.equals(scopesFunction, that.scopesFunction)
                && Objects.equals(pkceFunction, that.pkceFunction) && Objects.equals(title, that.title)
                && Objects.equals(tokenUrlFunction, that.tokenUrlFunction) && type == that.type;
        }

        @Override
        public int hashCode() {
            return Objects.hash(acquireFunction, applyFunction, authorizationCallbackFunction, authorizationUrlFunction,
                clientIdFunction, clientSecretFunction, detectOn, description, name, properties, refreshFunction,
                refreshOn, refreshUrlFunction, scopesFunction, pkceFunction, title, tokenUrlFunction, type);
        }

        @Override
        public String toString() {
            return "ModifiableAuthorization{" +
                "acquireFunction=" + acquireFunction +
                ", applyFunction=" + applyFunction +
                ", authorizationCallbackFunction=" + authorizationCallbackFunction +
                ", authorizationUrlFunction=" + authorizationUrlFunction +
                ", clientIdFunction=" + clientIdFunction +
                ", clientSecretFunction=" + clientSecretFunction +
                ", refreshTokenFunction=" + refreshTokenFunction +
                ", detectOn=" + detectOn +
                ", description='" + description + '\'' +
                ", name='" + name + '\'' +
                ", oAuth2AuthorizationExtraQueryParametersFunction=" + oAuth2AuthorizationExtraQueryParametersFunction +
                ", pkceFunction=" + pkceFunction +
                ", properties=" + properties +
                ", refreshFunction=" + refreshFunction +
                ", refreshOn=" + refreshOn +
                ", refreshUrlFunction=" + refreshUrlFunction +
                ", scopesFunction=" + scopesFunction +
                ", title='" + title + '\'' +
                ", tokenUrlFunction=" + tokenUrlFunction +
                ", type=" + type +
                '}';
        }
    }

    public static final class ModifiableBooleanProperty
        extends ModifiableValueProperty<Boolean, ModifiableBooleanProperty>
        implements Property.BooleanProperty {

        private List<? extends Option<Boolean>> options = List.of(
            option("True", true),
            option("False", false));

        private ModifiableBooleanProperty() {
            this(null);
        }

        private ModifiableBooleanProperty(String name) {
            super(name, Type.BOOLEAN);
        }

        public ModifiableBooleanProperty defaultValue(boolean defaultValue) {
            this.defaultValue = defaultValue;

            return this;
        }

        public ModifiableBooleanProperty exampleValue(boolean exampleValue) {
            this.exampleValue = exampleValue;

            return this;
        }

        @Override
        public ControlType getControlType() {
            return ControlType.SELECT;
        }

        @Override
        public List<? extends Option<Boolean>> getOptions() {
            return List.copyOf(options);
        }

        void setOptions(List<ModifiableOption<Boolean>> options) {
            this.options = options;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableBooleanProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return Objects.equals(options, that.options);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), options);
        }

        @Override
        public String toString() {
            return "ModifiableBooleanProperty{" +
                "options=" + options +
                "} " + super.toString();
        }
    }

    public static final class ModifiableComponentDefinition implements ComponentDefinition {

        private List<ActionDefinition> actions = List.of();
        private List<AgentChannelDefinition> agentChannels = List.of();
        private List<ComponentCategory> componentCategories = List.of();
        private ConnectionDefinition connection;
        private Boolean customAction = Boolean.FALSE;
        private Help customActionHelp;
        private List<ClusterElementDefinition<?>> clusterElements = List.of();
        private String description;
        private String icon;
        private List<String> tags = List.of();
        private Map<String, Object> metadata = new HashMap<>();
        private String name;
        private List<ModifiablePropertyGroup> inputs = List.of();
        private Resources resources;
        private int version = VERSION_1;
        private String title;
        private List<TriggerDefinition> triggers = List.of();
        private UnifiedApiDefinition unifiedApi;

        private ModifiableComponentDefinition() {
        }

        private ModifiableComponentDefinition(String name) {
            this.name = Objects.requireNonNull(name);
        }

        @SafeVarargs
        public final <A extends ActionDefinition> ModifiableComponentDefinition actions(A... actionDefinitions) {
            return actions(List.of(Objects.requireNonNull(actionDefinitions)));
        }

        public <A extends ActionDefinition> ModifiableComponentDefinition actions(List<A> actionDefinitions) {
            this.actions = Collections.unmodifiableList(Objects.requireNonNull(actionDefinitions));

            return this;
        }

        public ModifiableComponentDefinition agentChannels(AgentChannelDefinition... agentChannelDefinitions) {
            return agentChannels(List.of(Objects.requireNonNull(agentChannelDefinitions)));
        }

        public <C extends AgentChannelDefinition> ModifiableComponentDefinition agentChannels(
            List<C> agentChannelDefinitions) {

            this.agentChannels = List.copyOf(Objects.requireNonNull(agentChannelDefinitions));

            return this;
        }

        @SafeVarargs
        public final <P extends Property.ValueProperty<?>> ModifiableComponentDefinition inputs(P... inputs) {
            if (inputs != null) {
                this.inputs = Arrays.stream(inputs)
                    .map(property -> new ModifiablePropertyGroup(property.getName()).properties(property))
                    .collect(Collectors.toList());
            }

            return this;
        }

        public ModifiableComponentDefinition inputs(ModifiablePropertyGroup... inputs) {
            if (inputs != null) {
                this.inputs = List.of(inputs);
            }

            return this;
        }

        public ModifiableComponentDefinition categories(List<ComponentCategory> categories) {
            this.componentCategories = new ArrayList<>(categories);

            return this;
        }

        public ModifiableComponentDefinition categories(ComponentCategory... category) {
            this.componentCategories = List.of(category);

            return this;
        }

        public ModifiableComponentDefinition clusterElements(ClusterElementDefinition<?>... clusterElements) {
            return clusterElements(List.of(Objects.requireNonNull(clusterElements)));
        }

        public <C extends ClusterElementDefinition<?>> ModifiableComponentDefinition clusterElements(
            List<C> clusterElements) {

            this.clusterElements = Collections.unmodifiableList(clusterElements);

            return this;
        }

        public ModifiableComponentDefinition connection(ConnectionDefinition connectionDefinition) {
            this.connection = connectionDefinition;

            return this;
        }

        public ModifiableComponentDefinition customAction(boolean customAction) {
            this.customAction = customAction;

            return this;
        }

        public ModifiableComponentDefinition customActionHelp(Help customActionHelp) {
            this.customActionHelp = customActionHelp;

            return this;
        }

        public ModifiableComponentDefinition customActionHelp(String body, String learnMoreUrl) {
            this.customActionHelp = new HelpImpl(body, learnMoreUrl);

            return this;
        }

        public ModifiableComponentDefinition description(String description) {
            this.description = description;

            return this;
        }

        public ModifiableComponentDefinition icon(String icon) {
            this.icon = icon;

            return this;
        }

        public ModifiableComponentDefinition metadata(String key, String value) {
            if (metadata == null) {
                metadata = new HashMap<>();
            }

            this.metadata.put(key, value);

            return this;
        }

        @SuppressFBWarnings("EI2")
        public ModifiableComponentDefinition metadata(Map<String, Object> metadata) {
            this.metadata = metadata;

            return this;
        }

        public ModifiableComponentDefinition resources(String documentationUrl) {
            this.resources = new ResourcesImpl(documentationUrl, null);

            return this;
        }

        public ModifiableComponentDefinition resources(String documentationUrl, Map<String, String> additionalUrls) {
            this.resources = new ResourcesImpl(documentationUrl, additionalUrls);

            return this;
        }

        public ModifiableComponentDefinition tags(String... tags) {
            if (tags != null) {
                this.tags = List.of(tags);
            }

            return this;
        }

        public ModifiableComponentDefinition title(String title) {
            this.title = title;

            return this;
        }

        @SafeVarargs
        public final <T extends TriggerDefinition> ModifiableComponentDefinition triggers(T... triggerDefinitions) {
            return triggers(List.of(Objects.requireNonNull(triggerDefinitions)));
        }

        public <T extends TriggerDefinition> ModifiableComponentDefinition triggers(List<T> triggerDefinitions) {
            this.triggers = Collections.unmodifiableList(Objects.requireNonNull(triggerDefinitions));

            return this;
        }

        public ModifiableComponentDefinition unifiedApi(UnifiedApiDefinition unifiedApi) {
            this.unifiedApi = unifiedApi;

            return this;
        }

        public ModifiableComponentDefinition version(int version) {
            this.version = version;

            return this;
        }

        @Override
        public List<ActionDefinition> getActions() {
            return actions == null ? List.of() : actions;
        }

        @Override
        public List<AgentChannelDefinition> getAgentChannels() {
            return agentChannels == null ? List.of() : agentChannels;
        }

        @Override
        public List<? extends PropertyGroup> getInputs() {
            return inputs == null ? List.of() : inputs;
        }

        @Override
        public List<ComponentCategory> getComponentCategories() {
            return componentCategories == null ? List.of() : componentCategories;
        }

        @Override
        public Optional<ConnectionDefinition> getConnection() {
            return Optional.ofNullable(connection);
        }

        @Override
        public boolean getCustomAction() {
            return customAction;
        }

        @Override
        public Optional<Help> getCustomActionHelp() {
            return Optional.ofNullable(customActionHelp);
        }

        @Override
        public List<ClusterElementDefinition<?>> getClusterElements() {
            return clusterElements == null ? List.of() : clusterElements;
        }

        @Override
        public Optional<String> getDescription() {
            return Optional.ofNullable(description);
        }

        @Override
        public Optional<String> getIcon() {
            return Optional.ofNullable(icon);
        }

        @Override
        public Map<String, Object> getMetadata() {
            return metadata == null ? Map.of() : new HashMap<>(metadata);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Optional<Resources> getResources() {
            return Optional.ofNullable(resources);
        }

        @Override
        public List<String> getTags() {
            return tags == null ? List.of() : Collections.unmodifiableList(tags);
        }

        @Override
        public Optional<String> getTitle() {
            return Optional.ofNullable(title);
        }

        @Override
        public List<TriggerDefinition> getTriggers() {
            return triggers == null ? List.of() : triggers;
        }

        @Override
        public Optional<UnifiedApiDefinition> getUnifiedApi() {
            return Optional.ofNullable(unifiedApi);
        }

        @Override
        public int getVersion() {
            return version;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableComponentDefinition that)) {
                return false;
            }

            return Objects.equals(actions, that.actions) && Objects.equals(agentChannels, that.agentChannels) &&
                Objects.equals(componentCategories, that.componentCategories) &&
                Objects.equals(connection, that.connection) &&
                Objects.equals(customAction, that.customAction) &&
                Objects.equals(customActionHelp, that.customActionHelp) &&
                Objects.equals(clusterElements, that.clusterElements) &&
                Objects.equals(description, that.description) && Objects.equals(icon, that.icon) &&
                Objects.equals(tags, that.tags) && Objects.equals(metadata, that.metadata) &&
                Objects.equals(name, that.name) && Objects.equals(resources, that.resources) &&
                Objects.equals(title, that.title) && Objects.equals(triggers, that.triggers) &&
                Objects.equals(inputs, that.inputs);
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                actions, agentChannels, componentCategories, connection, customAction, customActionHelp, description,
                icon, tags, metadata, name, resources, version, title, triggers, inputs);
        }

        @Override
        public String toString() {
            return "ModifiableComponentDefinition{" +
                "name='" + name + '\'' +
                ", version=" + version +
                ", title='" + title + '\'' +
                ", description='" + description + '\'' +
                ", connectionDefinition=" + connection +
                ", categories='" + componentCategories + '\'' +
                ", customAction=" + customAction +
                ", customActionHelp=" + customActionHelp +
                ", clusterElementDefinitions=" + clusterElements +
                ", metadata=" + metadata +
                ", resources=" + resources +
                ", tags=" + tags +
                ", actionDefinitions=" + actions +
                ", triggerDefinitions=" + triggers +
                ", inputs=" + inputs +
                ", icon='" + icon + '\'' +
                ", agentChannels=" + agentChannels +
                '}';
        }
    }

    public static final class ModifiablePropertyGroup implements PropertyGroup {

        private String label;
        private final String name;
        private List<? extends Property.ValueProperty<?>> properties = List.of();

        private ModifiablePropertyGroup(String name) {
            this.name = Objects.requireNonNull(name);
        }

        public ModifiablePropertyGroup label(String label) {
            this.label = label;

            return this;
        }

        @SafeVarargs
        public final <P extends Property.ValueProperty<?>> ModifiablePropertyGroup properties(P... properties) {
            if (properties != null) {
                this.properties = List.of(properties);
            }

            return this;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Optional<String> getLabel() {
            return Optional.ofNullable(label);
        }

        @Override
        public List<? extends Property.ValueProperty<?>> getProperties() {
            return properties;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiablePropertyGroup that)) {
                return false;
            }

            return Objects.equals(name, that.name) && Objects.equals(label, that.label) &&
                Objects.equals(properties, that.properties);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, label, properties);
        }
    }

    public static final class ModifiableConnectionDefinition implements ConnectionDefinition {

        private List<? extends ModifiableAuthorization> authorizations = List.of();
        private BaseUriFunction baseUriFunction;
        private Help help;
        private List<? extends Property> properties = new ArrayList<>();
        private TestConsumer testConsumer;
        private int version = VERSION_1;
        private Boolean authorizationRequired = Boolean.TRUE;
        private ProcessErrorResponseFunction processErrorResponseFunction;

        private ModifiableConnectionDefinition() {
        }

        @SuppressWarnings({
            "rawtypes", "unchecked"
        })
        public <P extends Property> ModifiableConnectionDefinition append(P property) {
            if (this.properties == null) {
                this.properties = new ArrayList<>();
            }

            ((List) this.properties).add(property);

            return this;
        }

        public ModifiableConnectionDefinition authorizationRequired(boolean authorizationRequired) {
            this.authorizationRequired = authorizationRequired;

            return this;
        }

        public ModifiableConnectionDefinition authorizations(ModifiableAuthorization... authorizations) {
            if (authorizations != null) {
                this.authorizations = List.of(authorizations);
            }

            return this;
        }

        public ModifiableConnectionDefinition baseUri(BaseUriFunction baseUri) {
            this.baseUriFunction = Objects.requireNonNull(baseUri);

            return this;
        }

        public ModifiableConnectionDefinition help(String body) {
            this.help = new HelpImpl(body, null);

            return this;
        }

        public ModifiableConnectionDefinition help(String body, String learnMoreUrl) {
            this.help = new HelpImpl(body, learnMoreUrl);

            return this;
        }

        public ModifiableConnectionDefinition version(int version) {
            this.version = version;

            return this;
        }

        public ModifiableConnectionDefinition processErrorResponse(ProcessErrorResponseFunction processErrorResponse) {
            this.processErrorResponseFunction = processErrorResponse;

            return this;
        }

        @SafeVarargs
        public final <P extends Property> ModifiableConnectionDefinition properties(P... properties) {
            if (properties != null) {
                this.properties = List.of(properties);
            }

            return this;
        }

        public ModifiableConnectionDefinition test(TestConsumer test) {
            this.testConsumer = test;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableConnectionDefinition that)) {
                return false;
            }

            return Objects.equals(authorizationRequired, that.authorizationRequired)
                && Objects.equals(authorizations, that.authorizations)
                && Objects.equals(baseUriFunction, that.baseUriFunction) && Objects.equals(properties, that.properties)
                && Objects.equals(testConsumer, that.testConsumer) && version == that.version;
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                authorizationRequired, authorizations, baseUriFunction, help, properties, testConsumer, version);
        }

        @Override
        public boolean getAuthorizationRequired() {
            return authorizationRequired;
        }

        @Override
        public List<? extends Authorization> getAuthorizations() {
            return authorizations == null ? List.of() : new ArrayList<>(authorizations);
        }

        @Override
        public Optional<BaseUriFunction> getBaseUri() {
            return Optional.ofNullable(baseUriFunction);
        }

        @Override
        public Optional<Help> getHelp() {
            return Optional.ofNullable(help);
        }

        @Override
        public Optional<ProcessErrorResponseFunction> getProcessErrorResponse() {
            return Optional.ofNullable(processErrorResponseFunction);
        }

        @Override
        public List<? extends Property> getProperties() {
            return properties == null ? List.of() : List.copyOf(properties);
        }

        @Override
        public Optional<TestConsumer> getTest() {
            return Optional.ofNullable(testConsumer);
        }

        @Override
        public int getVersion() {
            return version;
        }

        @Override
        public String toString() {
            return "ModifiableConnectionDefinition{" +
                "version=" + version +
                ", authorizationRequired=" + authorizationRequired +
                ", authorizations=" + authorizations +
                ", help=" + help +
                ", properties=" + properties +
                '}';
        }
    }

    public static final class ModifiableClusterElementDefinition<T> implements ClusterElementDefinition<T> {

        private Supplier<T> objectSupplier;
        private String description;
        private ClusterElementType clusterElementType;
        private Help help;
        private final String name;
        private OutputDefinition outputDefinition;
        private ProcessErrorResponseFunction processErrorResponseFunction;
        private List<? extends Property> properties = List.of();
        private RiskLevel riskLevel;
        private String title;
        private WorkflowNodeDescriptionFunction workflowNodeDescriptionFunction;

        public ModifiableClusterElementDefinition(String name) {
            this.name = name;
        }

        public ModifiableClusterElementDefinition<T> description(String description) {
            this.description = description;

            return this;
        }

        public ModifiableClusterElementDefinition<T> help(String body) {
            this.help = new HelpImpl(body, null);

            return this;
        }

        public ModifiableClusterElementDefinition<T> help(String body, String learnMoreUrl) {
            this.help = new HelpImpl(body, learnMoreUrl);

            return this;
        }

        public ModifiableClusterElementDefinition<T> object(Supplier<T> supplier) {
            this.objectSupplier = supplier;

            return this;
        }

        public ModifiableClusterElementDefinition<T> object(Class<T> element) {
            this.objectSupplier = () -> {
                try {
                    Constructor<T> declaredConstructor = element.getDeclaredConstructor();

                    return declaredConstructor.newInstance();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            };

            return this;
        }

        public ModifiableClusterElementDefinition<T> output() {
            this.outputDefinition = OutputDefinition.of();

            return this;
        }

        public <P extends ValueProperty<?>> ModifiableClusterElementDefinition<T> output(
            OutputSchema<P> outputSchema) {

            this.outputDefinition = OutputDefinition.of(outputSchema.outputSchema());

            return this;
        }

        public ModifiableClusterElementDefinition<T> output(SampleOutput sampleOutput) {
            this.outputDefinition = OutputDefinition.of(sampleOutput.sampleOutput());

            return this;
        }

        public ModifiableClusterElementDefinition<T> output(Placeholder placeholder) {
            this.outputDefinition = OutputDefinition.of(null, null, placeholder.placeholder());

            return this;
        }

        public <P extends ValueProperty<?>> ModifiableClusterElementDefinition<T> output(
            OutputSchema<P> outputSchema, SampleOutput sampleOutput) {

            this.outputDefinition = OutputDefinition.of(outputSchema.outputSchema(), sampleOutput.sampleOutput());

            return this;
        }

        public ModifiableClusterElementDefinition<T> output(BaseOutputFunction output) {
            this.outputDefinition = OutputDefinition.of(output);

            return this;
        }

        public ModifiableClusterElementDefinition<T> output(ClusterElementDefinition.OutputFunction output) {
            this.outputDefinition = OutputDefinition.of(output);

            return this;
        }

        public ModifiableClusterElementDefinition<T> processErrorResponse(
            ProcessErrorResponseFunction processErrorResponse) {

            this.processErrorResponseFunction = processErrorResponse;

            return this;
        }

        @SafeVarargs
        public final <P extends Property> ModifiableClusterElementDefinition<T> properties(P... properties) {
            if (properties != null) {
                this.properties = List.of(properties);
            }

            return this;
        }

        public <P extends Property> ModifiableClusterElementDefinition<T> properties(List<P> properties) {
            if (properties != null) {
                this.properties = Collections.unmodifiableList(properties);
            }

            return this;
        }

        public ModifiableClusterElementDefinition<T> riskLevel(RiskLevel riskLevel) {
            this.riskLevel = riskLevel;

            return this;
        }

        public ModifiableClusterElementDefinition<T> title(String title) {
            this.title = title;

            return this;
        }

        public ModifiableClusterElementDefinition<T> type(ClusterElementType type) {
            this.clusterElementType = type;

            return this;
        }

        public ModifiableClusterElementDefinition<?> workflowNodeDescription(
            WorkflowNodeDescriptionFunction workflowNodeDescription) {

            this.workflowNodeDescriptionFunction = workflowNodeDescription;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof ModifiableClusterElementDefinition<?> that)) {
                return false;
            }

            return Objects.equals(objectSupplier, that.objectSupplier) &&
                Objects.equals(description, that.description) && Objects.equals(name, that.name) &&
                Objects.equals(outputDefinition, that.outputDefinition) &&
                Objects.equals(processErrorResponseFunction, that.processErrorResponseFunction) &&
                Objects.equals(properties, that.properties) && Objects.equals(title, that.title) &&
                Objects.equals(clusterElementType, that.clusterElementType) &&
                Objects.equals(workflowNodeDescriptionFunction, that.workflowNodeDescriptionFunction);
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                objectSupplier, description, name, outputDefinition, processErrorResponseFunction, properties, title,
                clusterElementType, workflowNodeDescriptionFunction);
        }

        @Override
        public Optional<String> getDescription() {
            return Optional.ofNullable(description);
        }

        @Override
        public T getElement() {
            return objectSupplier != null ? objectSupplier.get() : null;
        }

        @Override
        public Optional<Help> getHelp() {
            return Optional.ofNullable(help);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Optional<OutputDefinition> getOutputDefinition() {
            return Optional.ofNullable(outputDefinition);
        }

        @Override
        public Optional<ProcessErrorResponseFunction> getProcessErrorResponse() {
            return Optional.ofNullable(processErrorResponseFunction);
        }

        @Override
        public List<? extends Property> getProperties() {
            return properties == null ? List.of() : properties;
        }

        @Override
        public Optional<RiskLevel> getRiskLevel() {
            return Optional.ofNullable(riskLevel);
        }

        @Override
        public Optional<String> getTitle() {
            return Optional.ofNullable(title);
        }

        @Override
        public ClusterElementType getType() {
            return clusterElementType;
        }

        @Override
        public Optional<WorkflowNodeDescriptionFunction> getWorkflowNodeDescription() {
            return Optional.ofNullable(workflowNodeDescriptionFunction);
        }

        @Override
        public String toString() {
            return "ModifiableClusterElementDefinition{" +
                "name='" + name + '\'' +
                ", title='" + title + '\'' +
                ", type=" + clusterElementType +
                ", description='" + description + '\'' +
                ", object=" + objectSupplier +
                ", outputDefinition=" + outputDefinition +
                ", properties=" + properties +
                '}';
        }

        private ModifiableClusterElementDefinition<T> output(
            OutputDefinition outputDefinition) {

            this.outputDefinition = outputDefinition;

            return this;
        }
    }

    public static final class ModifiableDateProperty
        extends ModifiableValueProperty<LocalDate, ModifiableDateProperty>
        implements Property.DateProperty {

        private List<String> optionsLookupDependsOn = List.of();
        private List<? extends Option<LocalDate>> options = List.of();
        private BaseOptionsFunction optionsFunction;

        private ModifiableDateProperty() {
            this(null);
        }

        private ModifiableDateProperty(String name) {
            super(name, Type.DATE);
        }

        public ModifiableDateProperty defaultValue(LocalDate defaultValue) {
            this.defaultValue = defaultValue;

            return this;
        }

        public ModifiableDateProperty exampleValue(LocalDate exampleValue) {
            this.exampleValue = exampleValue;

            return this;
        }

        public ModifiableDateProperty optionsLookupDependsOn(String... optionsLookupDependsOn) {
            if (optionsLookupDependsOn != null) {
                this.optionsLookupDependsOn = List.of(optionsLookupDependsOn);
            }

            return this;
        }

        @SafeVarargs
        public final ModifiableDateProperty options(Option<LocalDate>... options) {
            if (options != null) {
                this.options = List.of(options);
            }

            return this;
        }

        public ModifiableDateProperty options(BaseOptionsFunction optionsFunction) {
            this.optionsFunction = optionsFunction;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableDateProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return Objects.equals(optionsLookupDependsOn, that.optionsLookupDependsOn)
                && Objects.equals(options, that.options) && Objects.equals(optionsFunction, that.optionsFunction);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), optionsLookupDependsOn, options, optionsFunction);
        }

        @Override
        public ControlType getControlType() {
            if ((options == null || options.isEmpty()) && optionsFunction == null) {
                return ControlType.DATE;
            } else {
                return ControlType.SELECT;
            }
        }

        @Override
        public List<? extends Option<LocalDate>> getOptions() {
            return List.copyOf(options);
        }

        void setOptions(List<ModifiableOption<LocalDate>> options) {
            this.options = options;
        }

        @Override
        public Optional<OptionsDataSource<?>> getOptionsDataSource() {
            return Optional.ofNullable(
                optionsFunction == null
                    ? null
                    : new OptionsDataSourceImpl(optionsLookupDependsOn, optionsFunction));
        }

        @Override
        public String toString() {
            return "ModifiableDateProperty{" +
                "optionsLookupDependsOn=" + optionsLookupDependsOn +
                ", options=" + options +
                ", optionsFunction=" + optionsFunction +
                "} " + super.toString();
        }
    }

    public static final class ModifiableDateTimeProperty
        extends ModifiableValueProperty<LocalDateTime, ModifiableDateTimeProperty>
        implements Property.DateTimeProperty {

        private List<String> optionsLookupDependsOn = List.of();
        private List<? extends Option<LocalDateTime>> options = List.of();
        private BaseOptionsFunction optionsFunction;

        private ModifiableDateTimeProperty() {
            this(null);
        }

        private ModifiableDateTimeProperty(String name) {
            super(name, Type.DATE_TIME);
        }

        public ModifiableDateTimeProperty defaultValue(LocalDateTime defaultValue) {
            this.defaultValue = defaultValue;

            return this;
        }

        public ModifiableDateTimeProperty exampleValue(LocalDateTime exampleValue) {
            this.exampleValue = exampleValue;

            return this;
        }

        public ModifiableDateTimeProperty optionsLookupDependsOn(String... optionsLookupDependsOn) {
            if (optionsLookupDependsOn != null) {
                this.optionsLookupDependsOn = List.of(optionsLookupDependsOn);
            }

            return this;
        }

        @SafeVarargs
        public final ModifiableDateTimeProperty options(Option<LocalDateTime>... options) {
            if (options != null) {
                this.options = List.of(options);
            }

            return this;
        }

        public ModifiableDateTimeProperty options(BaseOptionsFunction optionsFunction) {
            this.optionsFunction = optionsFunction;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableDateTimeProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return Objects.equals(optionsLookupDependsOn, that.optionsLookupDependsOn)
                && Objects.equals(options, that.options) && Objects.equals(optionsFunction, that.optionsFunction);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), optionsLookupDependsOn, options, optionsFunction);
        }

        @Override
        public ControlType getControlType() {
            if ((options == null || options.isEmpty()) && optionsFunction == null) {
                return ControlType.DATE_TIME;
            } else {
                return ControlType.SELECT;
            }
        }

        @Override
        public List<? extends Option<LocalDateTime>> getOptions() {
            return List.copyOf(options);
        }

        void setOptions(List<ModifiableOption<LocalDateTime>> options) {
            this.options = options;
        }

        @Override
        public Optional<OptionsDataSource<?>> getOptionsDataSource() {
            return Optional.ofNullable(
                optionsFunction == null
                    ? null
                    : new OptionsDataSourceImpl(optionsLookupDependsOn, optionsFunction));
        }

        @Override
        public String toString() {
            return "ModifiableDateTimeProperty{" +
                "optionsLookupDependsOn=" + optionsLookupDependsOn +
                ", options=" + options +
                ", optionsFunction=" + optionsFunction +
                "} " + super.toString();
        }
    }

    public static final class ModifiableDynamicPropertiesProperty
        extends ModifiableProperty<ModifiableDynamicPropertiesProperty>
        implements Property.DynamicPropertiesProperty {

        private String header;
        private List<String> propertiesLookupDependsOn = List.of();
        private PropertiesDataSource.BasePropertiesFunction propertiesFunction;

        /**
         * @deprecated use {@code ComponentDsl.dynamicProperties(String, ...)} with a properties function instead
         */
        @Deprecated
        public ModifiableDynamicPropertiesProperty(String name) {
            super(name, Type.DYNAMIC_PROPERTIES);
        }

        private ModifiableDynamicPropertiesProperty(
            String name, PropertiesDataSource.BasePropertiesFunction propertiesFunction) {

            super(name, Type.DYNAMIC_PROPERTIES);

            this.propertiesFunction = Objects.requireNonNull(propertiesFunction, "propertiesFunction");
        }

        public ModifiableDynamicPropertiesProperty propertiesLookupDependsOn(String... propertiesLookupDependsOn) {
            if (propertiesLookupDependsOn != null) {
                this.propertiesLookupDependsOn = List.of(propertiesLookupDependsOn);
            }

            return this;
        }

        public ModifiableDynamicPropertiesProperty header(String header) {
            this.header = header;

            return this;
        }

        /**
         * @deprecated pass the properties function to {@code ComponentDsl.dynamicProperties(String, ...)} instead
         */
        @Deprecated
        public ModifiableDynamicPropertiesProperty properties(ActionDefinition.PropertiesFunction propertiesFunction) {
            this.propertiesFunction = propertiesFunction;

            return this;
        }

        /**
         * @deprecated pass the properties function to {@code ComponentDsl.dynamicProperties(String, ...)} instead
         */
        @Deprecated
        public ModifiableDynamicPropertiesProperty properties(PropertiesFunction propertiesFunction) {
            this.propertiesFunction = propertiesFunction;

            return this;
        }

        /**
         * @deprecated pass the properties function to {@code ComponentDsl.dynamicProperties(String, ...)} instead
         */
        @Deprecated
        public ModifiableDynamicPropertiesProperty properties(
            ClusterElementDefinition.PropertiesFunction propertiesFunction) {

            this.propertiesFunction = propertiesFunction;

            return this;
        }

        @Override
        public Optional<String> getHeader() {
            return Optional.ofNullable(header);
        }

        @Override
        public PropertiesDataSource<?> getDynamicPropertiesDataSource() {
            if (propertiesFunction == null) {
                throw new IllegalStateException(
                    "Dynamic properties property '%s' does not define a properties function".formatted(getName()));
            }

            return new PropertiesDataSourceImpl(propertiesLookupDependsOn, propertiesFunction);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (o == null || getClass() != o.getClass()) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            ModifiableDynamicPropertiesProperty that = (ModifiableDynamicPropertiesProperty) o;

            return Objects.equals(propertiesLookupDependsOn, that.propertiesLookupDependsOn)
                && Objects.equals(propertiesFunction, that.propertiesFunction);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), propertiesLookupDependsOn, propertiesFunction);
        }

        @Override
        public String toString() {
            return "ModifiableDynamicPropertiesProperty{" +
                "header='" + header + '\'' +
                ", propertiesLookupDependsOn=" + propertiesLookupDependsOn +
                ", propertiesFunction=" + propertiesFunction +
                "} " + super.toString();
        }
    }

    public static final class ModifiableFileEntryProperty
        extends ModifiableValueProperty<Map<String, ?>, ModifiableFileEntryProperty>
        implements Property.FileEntryProperty {

        private final List<? extends ValueProperty<?>> properties = List.of(
            string("extension").exampleValue("xlsx")
                .required(true),
            string("mimeType").exampleValue("application/vnd.openxmlformats-officedocument")
                .required(true),
            string("name").exampleValue("deposit-20261101.xlsx")
                .required(true),
            string("url").exampleValue("file:/editor/temp/5f0b3d46-548b-42d3-8c30-b1bf5e0d1de2.xlsx")
                .required(true));

        private ModifiableFileEntryProperty() {
            this(null);
        }

        private ModifiableFileEntryProperty(String name) {
            super(name, Type.FILE_ENTRY);
        }

        @Override
        public ControlType getControlType() {
            return ControlType.FILE_ENTRY;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableFileEntryProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return Objects.equals(properties, that.properties);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), properties);
        }

        @Override
        public List<? extends ValueProperty<?>> getProperties() {
            return new ArrayList<>(properties);
        }

        @Override
        public String toString() {
            return "ModifiableFileEntryProperty{" +
                "properties=" + properties +
                "} " + super.toString();
        }
    }

    public static class ModifiableIntegerProperty
        extends ModifiableValueProperty<Long, ModifiableIntegerProperty>
        implements Property.IntegerProperty {

        private List<String> optionsLookupDependsOn = List.of();
        private Long maxValue;
        private Long minValue;
        private List<? extends Option<Long>> options = List.of();
        private BaseOptionsFunction optionsFunction;

        private ModifiableIntegerProperty() {
            this(null);
        }

        private ModifiableIntegerProperty(String name) {
            super(name, Type.INTEGER);
        }

        public ModifiableIntegerProperty defaultValue(long value) {
            this.defaultValue = value;

            return this;
        }

        public ModifiableIntegerProperty exampleValue(long exampleValue) {
            this.exampleValue = exampleValue;

            return this;
        }

        public ModifiableIntegerProperty optionsLookupDependsOn(String... optionsLookupDependsOn) {
            if (optionsLookupDependsOn != null) {
                this.optionsLookupDependsOn = List.of(optionsLookupDependsOn);
            }

            return this;
        }

        public ModifiableIntegerProperty maxValue(long maxValue) {
            this.maxValue = maxValue;

            return this;
        }

        public ModifiableIntegerProperty minValue(long minValue) {
            this.minValue = minValue;

            return this;
        }

        @SafeVarargs
        public final ModifiableIntegerProperty options(Option<Long>... options) {
            if (options != null) {
                this.options = List.of(options);
            }

            return this;
        }

        public ModifiableIntegerProperty options(List<Option<Long>> options) {
            if (options != null) {
                this.options = Collections.unmodifiableList(options);
            }

            return this;
        }

        public ModifiableIntegerProperty options(BaseOptionsFunction optionsFunction) {
            this.optionsFunction = optionsFunction;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableIntegerProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return Objects.equals(optionsLookupDependsOn, that.optionsLookupDependsOn)
                && Objects.equals(maxValue, that.maxValue) && Objects.equals(minValue, that.minValue)
                && Objects.equals(options, that.options) && Objects.equals(optionsFunction, that.optionsFunction);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), optionsLookupDependsOn, maxValue, minValue, options, optionsFunction);
        }

        @Override
        public ControlType getControlType() {
            if ((options == null || options.isEmpty()) && optionsFunction == null) {
                return ControlType.INTEGER;
            } else {
                return ControlType.SELECT;
            }
        }

        @Override
        public Optional<Long> getMaxValue() {
            return Optional.ofNullable(maxValue);
        }

        @Override
        public Optional<Long> getMinValue() {
            return Optional.ofNullable(minValue);
        }

        @Override
        public List<? extends Option<Long>> getOptions() {
            return List.copyOf(options);
        }

        void setOptions(List<ModifiableOption<Long>> options) {
            this.options = options;
        }

        @Override
        public Optional<OptionsDataSource<?>> getOptionsDataSource() {
            return Optional.ofNullable(
                optionsFunction == null
                    ? null
                    : new OptionsDataSourceImpl(optionsLookupDependsOn, optionsFunction));
        }

        @Override
        public String toString() {
            return "ModifiableIntegerProperty{" +
                "optionsLookupDependsOn=" + optionsLookupDependsOn +
                ", maxValue=" + maxValue +
                ", minValue=" + minValue +
                ", options=" + options +
                ", optionsFunction=" + optionsFunction +
                "} " + super.toString();
        }
    }

    public static final class ModifiableNullProperty
        extends ModifiableValueProperty<Void, ModifiableNullProperty>
        implements Property.NullProperty {

        private ModifiableNullProperty() {
            this(null);
        }

        public ModifiableNullProperty(String name) {
            super(name, Type.NULL);
        }

        @Override
        public ControlType getControlType() {
            return ControlType.NULL;
        }

        @Override
        public String toString() {
            return "ModifiableNullProperty{} " + super.toString();
        }
    }

    public static final class ModifiableNumberProperty
        extends ModifiableValueProperty<Double, ModifiableNumberProperty>
        implements Property.NumberProperty {

        private List<String> optionsLookupDependsOn = List.of();
        private Integer maxNumberPrecision;
        private Double maxValue;
        private Integer minNumberPrecision;
        private Double minValue;
        private Integer numberPrecision;
        private List<? extends Option<Double>> options = List.of();
        private BaseOptionsFunction optionsFunction;

        private ModifiableNumberProperty() {
            this(null);
        }

        private ModifiableNumberProperty(String name) {
            super(name, Type.NUMBER);
        }

        public ModifiableNumberProperty defaultValue(int value) {
            this.defaultValue = (double) value;

            return this;
        }

        public ModifiableNumberProperty defaultValue(long value) {
            this.defaultValue = (double) value;

            return this;
        }

        public ModifiableNumberProperty defaultValue(float value) {
            this.defaultValue = (double) value;

            return this;
        }

        public ModifiableNumberProperty defaultValue(double value) {
            this.defaultValue = value;

            return this;
        }

        public ModifiableNumberProperty exampleValue(int exampleValue) {
            this.exampleValue = (double) exampleValue;

            return this;
        }

        public ModifiableNumberProperty exampleValue(long exampleValue) {
            this.exampleValue = (double) exampleValue;

            return this;
        }

        public ModifiableNumberProperty exampleValue(float exampleValue) {
            this.exampleValue = (double) exampleValue;

            return this;
        }

        public ModifiableNumberProperty exampleValue(double exampleValue) {
            this.exampleValue = exampleValue;

            return this;
        }

        public ModifiableNumberProperty optionsLookupDependsOn(String... optionsLookupDependsOn) {
            if (optionsLookupDependsOn != null) {
                this.optionsLookupDependsOn = List.of(optionsLookupDependsOn);
            }

            return this;
        }

        public ModifiableNumberProperty maxNumberPrecision(Integer maxNumberPrecision) {
            this.maxNumberPrecision = maxNumberPrecision;

            return this;
        }

        public ModifiableNumberProperty maxValue(double maxValue) {
            this.maxValue = maxValue;

            return this;
        }

        public ModifiableNumberProperty minNumberPrecision(Integer minNumberPrecision) {
            this.minNumberPrecision = minNumberPrecision;

            return this;
        }

        public ModifiableNumberProperty minValue(double minValue) {
            this.minValue = minValue;

            return this;
        }

        public ModifiableNumberProperty numberPrecision(Integer numberPrecision) {
            this.numberPrecision = numberPrecision;

            return this;
        }

        @SafeVarargs
        public final ModifiableNumberProperty options(Option<Double>... options) {
            if (options != null) {
                this.options = List.of(options);
            }

            return this;
        }

        public ModifiableNumberProperty options(BaseOptionsFunction optionsFunction) {
            this.optionsFunction = optionsFunction;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableNumberProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return Objects.equals(optionsLookupDependsOn, that.optionsLookupDependsOn)
                && Objects.equals(maxNumberPrecision, that.maxNumberPrecision)
                && Objects.equals(maxValue, that.maxValue)
                && Objects.equals(minNumberPrecision, that.minNumberPrecision)
                && Objects.equals(minValue, that.minValue) && Objects.equals(numberPrecision, that.numberPrecision)
                && Objects.equals(options, that.options) && Objects.equals(optionsFunction, that.optionsFunction);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), optionsLookupDependsOn, maxNumberPrecision, maxValue,
                minNumberPrecision, minValue, numberPrecision, options, optionsFunction);
        }

        @Override
        public ControlType getControlType() {
            if ((options == null || options.isEmpty()) && optionsFunction == null) {
                return ControlType.NUMBER;
            } else {
                return ControlType.SELECT;
            }
        }

        @Override
        public Optional<Integer> getMaxNumberPrecision() {
            return Optional.ofNullable(maxNumberPrecision);
        }

        @Override
        public Optional<Double> getMaxValue() {
            return Optional.ofNullable(maxValue);
        }

        @Override
        public Optional<Double> getMinValue() {
            return Optional.ofNullable(minValue);
        }

        @Override
        public Optional<Integer> getMinNumberPrecision() {
            return Optional.ofNullable(minNumberPrecision);
        }

        @Override
        public Optional<Integer> getNumberPrecision() {
            return Optional.ofNullable(numberPrecision);
        }

        @Override
        public List<? extends Option<Double>> getOptions() {
            return List.copyOf(options);
        }

        void setOptions(List<ModifiableOption<Double>> options) {
            this.options = options;
        }

        @Override
        public Optional<OptionsDataSource<?>> getOptionsDataSource() {
            return Optional.ofNullable(
                optionsFunction == null
                    ? null
                    : new OptionsDataSourceImpl(optionsLookupDependsOn, optionsFunction));
        }

        @Override
        public String toString() {
            return "ModifiableNumberProperty{" +
                "optionsLookupDependsOn=" + optionsLookupDependsOn +
                ", maxNumberPrecision=" + maxNumberPrecision +
                ", maxValue=" + maxValue +
                ", minNumberPrecision=" + minNumberPrecision +
                ", minValue=" + minValue +
                ", numberPrecision=" + numberPrecision +
                ", options=" + options +
                ", optionsFunction=" + optionsFunction +
                "} " + super.toString();
        }
    }

    public static final class ModifiableObjectProperty
        extends ModifiableValueProperty<Map<String, ?>, ModifiableObjectProperty>
        implements ObjectProperty {

        private List<? extends ValueProperty<?>> additionalProperties = List.of();
        private List<String> optionsLookupDependsOn = List.of();
        private Boolean multipleValues = Boolean.TRUE;
        private List<? extends Option<Object>> options = List.of();
        private BaseOptionsFunction optionsFunction;
        private List<? extends ValueProperty<?>> properties = List.of();

        private ModifiableObjectProperty() {
            this(null);
        }

        private ModifiableObjectProperty(String name) {
            super(name, Type.OBJECT);
        }

        public ModifiableObjectProperty defaultValue(Map<String, Object> defaultValue) {
            this.defaultValue = defaultValue;

            return this;
        }

        public ModifiableObjectProperty exampleValue(Map<String, Object> exampleValue) {
            this.exampleValue = exampleValue;

            return this;
        }

        @SafeVarargs
        public final <P extends ValueProperty<?>> ModifiableObjectProperty additionalProperties(
            P... properties) {

            return additionalProperties(properties == null ? List.of() : List.of(properties));
        }

        public <P extends ValueProperty<?>> ModifiableObjectProperty additionalProperties(
            List<? extends P> properties) {

            if (properties != null) {
                this.additionalProperties = new ArrayList<>(properties);
            }

            return this;
        }

        public ModifiableObjectProperty optionsLookupDependsOn(String... optionsLookupDependsOn) {
            if (optionsLookupDependsOn != null) {
                this.optionsLookupDependsOn = List.of(optionsLookupDependsOn);
            }

            return this;
        }

        public ModifiableObjectProperty multipleValues(boolean multipleValues) {
            this.multipleValues = multipleValues;

            return this;
        }

        @SafeVarargs
        public final ModifiableObjectProperty options(Option<Object>... options) {
            if (options != null) {
                this.options = List.of(options);
            }

            return this;
        }

        public ModifiableObjectProperty options(List<? extends Option<Object>> options) {
            this.options = new ArrayList<>(options);

            return this;
        }

        public ModifiableObjectProperty options(BaseOptionsFunction optionsFunction) {
            this.optionsFunction = optionsFunction;

            return this;
        }

        @SafeVarargs
        public final <P extends ValueProperty<?>> ModifiableObjectProperty properties(
            P... properties) {

            return properties(List.of(properties));
        }

        public <P extends ValueProperty<?>> ModifiableObjectProperty properties(List<P> properties) {
            if (properties != null) {
                this.properties = Collections.unmodifiableList(properties);
            }

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableObjectProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return Objects.equals(additionalProperties, that.additionalProperties)
                && Objects.equals(optionsLookupDependsOn, that.optionsLookupDependsOn)
                && Objects.equals(multipleValues, that.multipleValues) && Objects.equals(options, that.options)
                && Objects.equals(optionsFunction, that.optionsFunction) && Objects.equals(properties, that.properties);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), additionalProperties, optionsLookupDependsOn, multipleValues, options,
                optionsFunction, properties);
        }

        @Override
        public List<? extends ValueProperty<?>> getAdditionalProperties() {
            return List.copyOf(additionalProperties);
        }

        @Override
        public ControlType getControlType() {
            if ((options == null || options.isEmpty()) && optionsFunction == null) {
                return ControlType.OBJECT_BUILDER;
            } else {
                return ControlType.SELECT;
            }
        }

        public boolean getMultipleValues() {
            return multipleValues;
        }

        @Override
        public List<? extends Option<Object>> getOptions() {
            return List.copyOf(options);
        }

        void setOptions(List<ModifiableOption<Object>> options) {
            this.options = options;
        }

        @Override
        public Optional<OptionsDataSource<?>> getOptionsDataSource() {
            return Optional.ofNullable(
                optionsFunction == null
                    ? null
                    : new OptionsDataSourceImpl(optionsLookupDependsOn, optionsFunction));
        }

        @Override
        public List<? extends ValueProperty<?>> getProperties() {
            return properties;
        }

        @Override
        public String toString() {
            return "ModifiableObjectProperty{" +
                "additionalProperties=" + additionalProperties +
                ", optionsLookupDependsOn=" + optionsLookupDependsOn +
                ", multipleValues=" + multipleValues +
                ", options=" + options +
                ", optionsFunction=" + optionsFunction +
                ", properties=" + properties +
                "} " + super.toString();
        }
    }

    public static final class ModifiableOption<T> implements Option<T> {

        private String description;
        private String label;
        private T value;

        public ModifiableOption() {
        }

        private ModifiableOption(String label, T value) {
            this.label = label;
            this.value = value;
        }

        private ModifiableOption(String label, T value, String description) {
            this.label = label;
            this.value = value;
            this.description = description;
        }

        public ModifiableOption<?> description(String description) {
            this.description = description;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableOption<?> that)) {
                return false;
            }

            return Objects.equals(description, that.description) && Objects.equals(label, that.label)
                && Objects.equals(value, that.value);
        }

        @Override
        public int hashCode() {
            return Objects.hash(description, label, value);
        }

        @Override
        public Optional<String> getDescription() {
            return Optional.ofNullable(description);
        }

        @Override
        public String getLabel() {
            return label;
        }

        @Override
        public T getValue() {
            return value;
        }

        @Override
        public String toString() {
            return "ModifiableOption{" +
                "description='" + description + '\'' +
                ", label='" + label + '\'' +
                ", value=" + value +
                '}';
        }
    }

    public abstract static class ModifiableProperty<M extends ModifiableProperty<M>> implements Property {

        private Boolean advancedOption = Boolean.FALSE;
        private String description;
        private String displayCondition;
        private Boolean expressionEnabled = Boolean.TRUE;
        private Boolean hidden = Boolean.FALSE;
        private Map<String, Object> metadata = new HashMap<>();
        private Boolean required = Boolean.FALSE;
        private final String name;
        private final Property.Type type;

        protected ModifiableProperty(String name, Property.Type type) {
            this.name = name;
            this.type = type;
        }

        @SuppressWarnings("unchecked")
        public M advancedOption(boolean advancedOption) {
            this.advancedOption = advancedOption;

            return (M) this;
        }

        @SuppressWarnings("unchecked")
        public M description(String description) {
            this.description = description;

            return (M) this;
        }

        @SuppressWarnings("unchecked")
        public M displayCondition(String displayCondition) {
            this.displayCondition = displayCondition;

            return (M) this;
        }

        @SuppressWarnings("unchecked")
        public M expressionEnabled(boolean expressionEnabled) {
            this.expressionEnabled = expressionEnabled;

            return (M) this;
        }

        public M resourceReference(ResourceType resourceType) {
            return metadata(RESOURCE_REFERENCE_METADATA_KEY, resourceType.name());
        }

        @SuppressWarnings("unchecked")
        public M hidden(boolean hidden) {
            this.hidden = hidden;

            return (M) this;
        }

        @SuppressWarnings("unchecked")
        public M metadata(String key, String value) {
            if (metadata == null) {
                metadata = new HashMap<>();
            }

            this.metadata.put(key, value);

            return (M) this;
        }

        @SuppressWarnings("unchecked")
        @SuppressFBWarnings("EI2")
        public M metadata(Map<String, Object> metadata) {
            if (metadata != null) {
                this.metadata = metadata;
            }

            return (M) this;
        }

        @SuppressWarnings("unchecked")
        public M required(boolean required) {
            this.required = required;

            return (M) this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableProperty<?> that)) {
                return false;
            }

            return Objects.equals(advancedOption, that.advancedOption) && Objects.equals(description, that.description)
                && Objects.equals(displayCondition, that.displayCondition)
                && Objects.equals(expressionEnabled, that.expressionEnabled) && Objects.equals(hidden, that.hidden)
                && Objects.equals(metadata, that.metadata) && Objects.equals(required, that.required)
                && Objects.equals(name, that.name) && type == that.type;
        }

        @Override
        public int hashCode() {
            return Objects.hash(advancedOption, description, displayCondition, expressionEnabled, hidden, metadata,
                required, name, type);
        }

        @Override
        public boolean getAdvancedOption() {
            return advancedOption;
        }

        @Override
        public Optional<String> getDescription() {
            return Optional.ofNullable(description);
        }

        @Override
        public Optional<String> getDisplayCondition() {
            return Optional.ofNullable(displayCondition);
        }

        @Override
        public boolean getExpressionEnabled() {
            return expressionEnabled;
        }

        @Override
        public boolean getHidden() {
            return hidden;
        }

        @Override
        public boolean getRequired() {
            return required;
        }

        @Override
        public Map<String, Object> getMetadata() {
            return new HashMap<>(metadata);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Property.Type getType() {
            return type;
        }

        @Override
        public String toString() {
            return "ModifiableProperty{" +
                "advancedOption=" + advancedOption +
                ", description='" + description + '\'' +
                ", displayCondition='" + displayCondition + '\'' +
                ", expressionEnabled=" + expressionEnabled +
                ", hidden=" + hidden +
                ", metadata=" + metadata +
                ", required=" + required +
                ", name='" + name + '\'' +
                ", type=" + type +
                '}';
        }
    }

    public static final class ModifiableStringProperty
        extends ModifiableValueProperty<String, ModifiableStringProperty>
        implements Property.StringProperty {

        private ControlType controlType;
        private String languageId;
        private List<String> optionsLookupDependsOn = List.of();
        private Integer maxLength;
        private Integer minLength;
        private String regex;
        private List<? extends Option<String>> options = List.of();
        private BaseOptionsFunction optionsFunction;
        private Boolean optionsLoadedDynamically = Boolean.FALSE;

        private ModifiableStringProperty() {
            this(null);
        }

        private ModifiableStringProperty(String name) {
            super(name, Type.STRING);
        }

        public ModifiableStringProperty controlType(ControlType controlType) {
            this.controlType = controlType;

            return this;
        }

        public ModifiableStringProperty defaultValue(String value) {
            this.defaultValue = value;

            return this;
        }

        public ModifiableStringProperty exampleValue(String exampleValue) {
            this.exampleValue = exampleValue;

            return this;
        }

        public ModifiableStringProperty languageId(String languageId) {
            this.languageId = languageId;

            return this;
        }

        public ModifiableStringProperty optionsLookupDependsOn(String... optionsLookupDependsOn) {
            if (optionsLookupDependsOn != null) {
                this.optionsLookupDependsOn = List.of(optionsLookupDependsOn);
            }

            return this;
        }

        public ModifiableStringProperty maxLength(int maxLength) {
            this.maxLength = maxLength;

            return this;
        }

        public ModifiableStringProperty minLength(int minLength) {
            this.minLength = minLength;

            return this;
        }

        public ModifiableStringProperty regex(String regex) {
            this.regex = regex;

            return this;
        }

        @SafeVarargs
        public final ModifiableStringProperty options(Option<String>... options) {
            if (options != null) {
                this.options = List.of(options);
            }

            return this;
        }

        public ModifiableStringProperty options(List<? extends Option<String>> options) {
            this.options = new ArrayList<>(options);

            return this;
        }

        public ModifiableStringProperty options(BaseOptionsFunction optionsFunction) {
            this.optionsFunction = optionsFunction;

            return this;
        }

        public ModifiableStringProperty optionsLoadedDynamically(boolean optionsLoadedDynamically) {
            this.optionsLoadedDynamically = optionsLoadedDynamically;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableStringProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return controlType == that.controlType
                && Objects.equals(optionsLookupDependsOn, that.optionsLookupDependsOn)
                && Objects.equals(maxLength, that.maxLength) && Objects.equals(minLength, that.minLength)
                && Objects.equals(regex, that.regex)
                && Objects.equals(options, that.options) && Objects.equals(optionsFunction, that.optionsFunction)
                && Objects.equals(optionsLoadedDynamically, that.optionsLoadedDynamically);
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                super.hashCode(), controlType, optionsLookupDependsOn, maxLength, minLength, regex,
                options, optionsFunction, optionsLoadedDynamically);
        }

        @Override
        public ControlType getControlType() {
            if (this.controlType == null) {
                if ((options == null || options.isEmpty()) && optionsFunction == null) {
                    return ControlType.TEXT;
                } else {
                    return ControlType.SELECT;
                }
            } else {
                return controlType;
            }
        }

        @Override
        public Optional<String> getLanguageId() {
            return Optional.ofNullable(languageId);
        }

        @Override
        public Optional<Integer> getMaxLength() {
            return Optional.ofNullable(maxLength);
        }

        @Override
        public Optional<Integer> getMinLength() {
            return Optional.ofNullable(minLength);
        }

        @Override
        public Optional<String> getRegex() {
            return Optional.ofNullable(regex);
        }

        @Override
        public List<? extends Option<String>> getOptions() {
            return options == null ? List.of() : List.copyOf(options);
        }

        void setOptions(List<ModifiableOption<String>> options) {
            this.options = options;
        }

        @Override
        public Optional<OptionsDataSource<?>> getOptionsDataSource() {
            return Optional.ofNullable(
                optionsFunction == null
                    ? null
                    : new OptionsDataSourceImpl(optionsLookupDependsOn, optionsFunction));
        }

        @Override
        public boolean getOptionsLoadedDynamically() {
            return optionsLoadedDynamically;
        }

        @Override
        public String toString() {
            return "ModifiableStringProperty{" +
                "controlType=" + controlType +
                ", languageId='" + languageId + '\'' +
                ", optionsLookupDependsOn=" + optionsLookupDependsOn +
                ", maxLength=" + maxLength +
                ", minLength=" + minLength +
                ", regex='" + regex + '\'' +
                ", options=" + options +
                ", optionsFunction=" + optionsFunction +
                ", dynamicOptionsLoad=" + optionsLoadedDynamically +
                "} " + super.toString();
        }
    }

    public static final class ModifiableTimeProperty
        extends ModifiableValueProperty<LocalTime, ModifiableTimeProperty>
        implements Property.TimeProperty {

        private List<String> optionsLookupDependsOn = List.of();
        private List<? extends Option<LocalTime>> options = List.of();
        private BaseOptionsFunction optionsFunction;

        private ModifiableTimeProperty() {
            this(null);
        }

        private ModifiableTimeProperty(String name) {
            super(name, Type.TIME);
        }

        public ModifiableTimeProperty defaultValue(LocalTime defaultValue) {
            this.defaultValue = defaultValue;

            return this;
        }

        public ModifiableTimeProperty exampleValue(LocalTime exampleValue) {
            this.exampleValue = exampleValue;

            return this;
        }

        public ModifiableTimeProperty optionsLookupDependsOn(String... optionsLookupDependsOn) {
            if (optionsLookupDependsOn != null) {
                this.optionsLookupDependsOn = List.of(optionsLookupDependsOn);
            }

            return this;
        }

        @SafeVarargs
        public final ModifiableTimeProperty options(Option<LocalTime>... options) {
            if (options != null) {
                this.options = List.of(options);
            }

            return this;
        }

        public ModifiableTimeProperty options(BaseOptionsFunction optionsFunction) {
            this.optionsFunction = optionsFunction;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableTimeProperty that)) {
                return false;
            }

            if (!super.equals(o)) {
                return false;
            }

            return Objects.equals(optionsLookupDependsOn, that.optionsLookupDependsOn)
                && Objects.equals(options, that.options) && Objects.equals(optionsFunction, that.optionsFunction);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), optionsLookupDependsOn, options, optionsFunction);
        }

        @Override
        public ControlType getControlType() {
            return ControlType.TIME;
        }

        @Override
        public List<? extends Option<LocalTime>> getOptions() {
            return List.copyOf(options);
        }

        void setOptions(List<ModifiableOption<LocalTime>> options) {
            this.options = options;
        }

        @Override
        public Optional<OptionsDataSource<?>> getOptionsDataSource() {
            return Optional.ofNullable(
                optionsFunction == null
                    ? null
                    : new OptionsDataSourceImpl(optionsLookupDependsOn, optionsFunction));
        }

        @Override
        public String toString() {
            return "ModifiableTimeProperty{" +
                "optionsLookupDependsOn=" + optionsLookupDependsOn +
                ", options=" + options +
                ", optionsFunction=" + optionsFunction +
                "} " + super.toString();
        }
    }

    public static final class ModifiableTriggerDefinition implements TriggerDefinition {

        private AgentRequestDefinition agentRequestDefinition;
        private Boolean batch = Boolean.FALSE;
        private DeduplicateFunction deduplicateFunction;
        private Boolean deprecated = Boolean.FALSE;
        private String description;
        private WebhookDisableConsumer webhookDisableConsumer;
        private WebhookEnableFunction webhookEnableFunction;
        private DynamicWebhookRefreshFunction dynamicWebhookRefreshFunction;
        private WebhookRequestFunction webhookRequestFunction;
        private Help help;
        private ProcessErrorResponseFunction processErrorResponseFunction;
        private ListenerDisableConsumer listenerDisableConsumer;
        private ListenerEnableConsumer listenerEnableConsumer;
        private String name;
        private OutputDefinition outputDefinition;
        private PollFunction pollFunction;
        private List<Property> properties = List.of();
        private String title;
        private TriggerType type;
        private Boolean webhookRawBody = Boolean.FALSE;
        private WebhookResponseFunction webhookResponseFunction;
        private WebhookValidateFunction webhookValidateFunction;
        private WebhookValidateOnEnableFunction webhookValidateOnEnableFunction;
        private WorkflowNodeDescriptionFunction workflowNodeDescriptionFunction;
        private Boolean workflowSyncExecution = Boolean.FALSE;

        public ModifiableTriggerDefinition() {
        }

        private ModifiableTriggerDefinition(String name) {
            this.name = Objects.requireNonNull(name);
        }

        public ModifiableTriggerDefinition agentRequest(AgentRequestDefinition agentRequest) {
            this.agentRequestDefinition = Objects.requireNonNull(agentRequest, "'agentRequest' must not be null");

            return this;
        }

        public ModifiableTriggerDefinition batch(boolean batch) {
            this.batch = batch;

            return this;
        }

        public ModifiableTriggerDefinition deduplicate(DeduplicateFunction deduplicate) {
            this.deduplicateFunction = deduplicate;

            return this;
        }

        public ModifiableTriggerDefinition deprecated(boolean deprecated) {
            this.deprecated = deprecated;

            return this;
        }

        public ModifiableTriggerDefinition description(String description) {
            this.description = description;

            return this;
        }

        public ModifiableTriggerDefinition dynamicWebhookRefresh(DynamicWebhookRefreshFunction dynamicWebhookRefresh) {
            this.dynamicWebhookRefreshFunction = dynamicWebhookRefresh;

            return this;
        }

        public ModifiableTriggerDefinition help(String body) {
            this.help = new HelpImpl(body, null);

            return this;
        }

        public ModifiableTriggerDefinition help(String body, String learnMoreUrl) {
            this.help = new HelpImpl(body, learnMoreUrl);

            return this;
        }

        public ModifiableTriggerDefinition listenerDisable(ListenerDisableConsumer listenerDisable) {
            this.listenerDisableConsumer = listenerDisable;

            return this;
        }

        public ModifiableTriggerDefinition listenerEnable(ListenerEnableConsumer listenerEnable) {
            this.listenerEnableConsumer = listenerEnable;

            return this;
        }

        public ModifiableTriggerDefinition name(String name) {
            this.name = name;

            return this;
        }

        public ModifiableTriggerDefinition output() {
            this.outputDefinition = OutputDefinition.of();

            return this;
        }

        public <P extends ModifiableValueProperty<?, ?>> ModifiableTriggerDefinition output(
            OutputSchema<P> outputSchema) {

            this.outputDefinition = OutputDefinition.of(outputSchema.outputSchema());

            return this;
        }

        public ModifiableTriggerDefinition output(SampleOutput sampleOutput) {
            this.outputDefinition = OutputDefinition.of(sampleOutput.sampleOutput());

            return this;
        }

        public ModifiableTriggerDefinition output(Placeholder placeholder) {
            this.outputDefinition = OutputDefinition.of(null, null, placeholder.placeholder());

            return this;
        }

        public <P extends ModifiableValueProperty<?, ?>> ModifiableTriggerDefinition output(
            OutputSchema<P> outputSchema, SampleOutput sampleOutput) {

            this.outputDefinition = OutputDefinition.of(outputSchema.outputSchema(), sampleOutput.sampleOutput());

            return this;
        }

        public ModifiableTriggerDefinition output(OutputFunction output) {
            this.outputDefinition = OutputDefinition.of(output);

            return this;
        }

        public ModifiableTriggerDefinition poll(PollFunction poll) {
            this.pollFunction = poll;

            return this;
        }

        @SafeVarargs
        public final <P extends Property> ModifiableTriggerDefinition properties(P... properties) {
            if (properties != null) {
                this.properties = List.of(properties);
            }

            return this;
        }

        public ModifiableTriggerDefinition processErrorResponse(ProcessErrorResponseFunction processErrorResponse) {
            this.processErrorResponseFunction = processErrorResponse;

            return this;
        }

        public ModifiableTriggerDefinition title(String title) {
            this.title = title;

            return this;
        }

        public ModifiableTriggerDefinition type(TriggerType type) {
            this.type = type;

            return this;
        }

        public ModifiableTriggerDefinition webhookDisable(WebhookDisableConsumer webhookDisable) {
            this.webhookDisableConsumer = webhookDisable;

            return this;
        }

        public ModifiableTriggerDefinition webhookEnable(WebhookEnableFunction webhookEnable) {
            this.webhookEnableFunction = webhookEnable;

            return this;
        }

        public ModifiableTriggerDefinition webhookRawBody(boolean webhookRawBody) {
            this.webhookRawBody = webhookRawBody;

            return this;
        }

        public ModifiableTriggerDefinition webhookRequest(WebhookRequestFunction dynamicWebhookRequest) {
            this.webhookRequestFunction = dynamicWebhookRequest;

            return this;
        }

        public ModifiableTriggerDefinition webhookValidate(WebhookValidateFunction webhookValidate) {
            this.webhookValidateFunction = webhookValidate;

            return this;
        }

        public ModifiableTriggerDefinition webhookValidateWithConnection(
            WebhookValidateWithConnectionFunction webhookValidate) {

            this.webhookValidateFunction = webhookValidate;

            return this;
        }

        public ModifiableTriggerDefinition webhookResponse(WebhookResponseFunction webhookResponse) {
            this.webhookResponseFunction = webhookResponse;

            return this;
        }

        public ModifiableTriggerDefinition webhookValidateOnEnable(
            WebhookValidateOnEnableFunction webhookValidateEnable) {

            this.webhookValidateOnEnableFunction = webhookValidateEnable;

            return this;
        }

        public ModifiableTriggerDefinition webhookValidateOnEnableWithConnection(
            WebhookValidateOnEnableWithConnectionFunction webhookValidateEnable) {

            this.webhookValidateOnEnableFunction = webhookValidateEnable;

            return this;
        }

        public ModifiableTriggerDefinition workflowNodeDescription(
            WorkflowNodeDescriptionFunction workflowNodeDescription) {

            this.workflowNodeDescriptionFunction = workflowNodeDescription;

            return this;
        }

        public ModifiableTriggerDefinition workflowSyncExecution(boolean workflowSyncExecution) {
            this.workflowSyncExecution = workflowSyncExecution;

            return this;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (!(o instanceof ModifiableTriggerDefinition that)) {
                return false;
            }

            return Objects.equals(agentRequestDefinition, that.agentRequestDefinition) &&
                Objects.equals(batch, that.batch) &&
                Objects.equals(deduplicateFunction, that.deduplicateFunction) &&
                Objects.equals(deprecated, that.deprecated) && Objects.equals(description, that.description) &&
                Objects.equals(webhookDisableConsumer, that.webhookDisableConsumer) &&
                Objects.equals(webhookEnableFunction, that.webhookEnableFunction) &&
                Objects.equals(dynamicWebhookRefreshFunction, that.dynamicWebhookRefreshFunction) &&
                Objects.equals(webhookRequestFunction, that.webhookRequestFunction) &&
                Objects.equals(help, that.help) &&
                Objects.equals(listenerDisableConsumer, that.listenerDisableConsumer) &&
                Objects.equals(listenerEnableConsumer, that.listenerEnableConsumer) &&
                Objects.equals(name, that.name) && Objects.equals(outputDefinition, that.outputDefinition) &&
                Objects.equals(pollFunction, that.pollFunction) && Objects.equals(properties, that.properties) &&
                Objects.equals(title, that.title) && type == that.type &&
                Objects.equals(webhookRawBody, that.webhookRawBody) &&
                Objects.equals(webhookResponseFunction, that.webhookResponseFunction) &&
                Objects.equals(webhookValidateFunction, that.webhookValidateFunction) &&
                Objects.equals(webhookValidateOnEnableFunction, that.webhookValidateOnEnableFunction) &&
                Objects.equals(workflowNodeDescriptionFunction, that.workflowNodeDescriptionFunction) &&
                Objects.equals(workflowSyncExecution, that.workflowSyncExecution);
        }

        @Override
        public int hashCode() {
            return Objects.hash(agentRequestDefinition, batch, deduplicateFunction, deprecated, description,
                webhookDisableConsumer,
                webhookEnableFunction, dynamicWebhookRefreshFunction, webhookRequestFunction, help,
                listenerDisableConsumer, listenerEnableConsumer, name, outputDefinition, pollFunction, properties,
                title, type, webhookRawBody, webhookResponseFunction, webhookValidateFunction,
                webhookValidateOnEnableFunction, workflowNodeDescriptionFunction,
                workflowSyncExecution);
        }

        @Override
        public Optional<AgentRequestDefinition> getAgentRequestDefinition() {
            return Optional.ofNullable(agentRequestDefinition);
        }

        @Override
        public boolean getBatch() {
            return batch;
        }

        @Override
        public boolean getDeprecated() {
            return deprecated;
        }

        @Override
        public Optional<String> getDescription() {
            return Optional.ofNullable(description);
        }

        @Override
        public Optional<DeduplicateFunction> getDeduplicate() {
            return Optional.ofNullable(deduplicateFunction);
        }

        @Override
        public Optional<WebhookDisableConsumer> getWebhookDisable() {
            return Optional.ofNullable(webhookDisableConsumer);
        }

        @Override
        public Optional<WebhookEnableFunction> getWebhookEnable() {
            return Optional.ofNullable(webhookEnableFunction);
        }

        @Override
        public Optional<DynamicWebhookRefreshFunction> getDynamicWebhookRefresh() {
            return Optional.ofNullable(dynamicWebhookRefreshFunction);
        }

        @Override
        public Optional<Help> getHelp() {
            return Optional.ofNullable(help);
        }

        @Override
        public Optional<ListenerDisableConsumer> getListenerDisable() {
            return Optional.ofNullable(listenerDisableConsumer);
        }

        @Override
        public Optional<ListenerEnableConsumer> getListenerEnable() {
            return Optional.ofNullable(listenerEnableConsumer);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Optional<OutputDefinition> getOutputDefinition() {
            return Optional.ofNullable(outputDefinition);
        }

        @Override
        public Optional<PollFunction> getPoll() {
            return Optional.ofNullable(pollFunction);
        }

        @Override
        public Optional<ProcessErrorResponseFunction> getProcessErrorResponse() {
            return Optional.ofNullable(processErrorResponseFunction);
        }

        @Override
        public List<? extends Property> getProperties() {
            return properties == null ? List.of() : properties;
        }

        @Override
        public Optional<String> getTitle() {
            return Optional.ofNullable(title);
        }

        @Override
        public TriggerType getType() {
            return type;
        }

        @Override
        public boolean getWebhookRawBody() {
            return webhookRawBody;
        }

        @Override
        public Optional<WebhookRequestFunction> getWebhookRequest() {
            return Optional.ofNullable(webhookRequestFunction);
        }

        @Override
        public Optional<WebhookResponseFunction> getWebhookResponse() {
            return Optional.ofNullable(webhookResponseFunction);
        }

        @Override
        public Optional<WebhookValidateFunction> getWebhookValidate() {
            return Optional.ofNullable(webhookValidateFunction);
        }

        @Override
        public Optional<WebhookValidateOnEnableFunction> getWebhookValidateOnEnable() {
            return Optional.ofNullable(webhookValidateOnEnableFunction);
        }

        @Override
        public Optional<WorkflowNodeDescriptionFunction> getWorkflowNodeDescription() {
            return Optional.ofNullable(workflowNodeDescriptionFunction);
        }

        @Override
        public boolean getWorkflowSyncExecution() {
            return workflowSyncExecution;
        }

        @Override
        public String toString() {
            return "ModifiableTriggerDefinition{" +
                "name='" + name + '\'' +
                ", type=" + type +
                ", description='" + description + '\'' +
                ", title='" + title + '\'' +
                ", batch=" + batch +
                ", deprecated=" + deprecated +
                ", help=" + help +
                ", properties=" + properties +
                ", outputDefinition=" + outputDefinition +
                ", webhookRawBody=" + webhookRawBody +
                ", workflowSyncExecution=" + workflowSyncExecution +
                ", agentRequestDefinition=" + agentRequestDefinition +
                '}';
        }
    }

    public static class ModifiableUnifiedApiDefinition implements UnifiedApiDefinition {

        private final UnifiedApiCategory category;

        private List<? extends ProviderModelAdapter<?, ?>> providerAdapters = List.of();
        private List<? extends ProviderModelMapper<?, ?, ?, ?>> providerMappers = List.of();

        public ModifiableUnifiedApiDefinition(UnifiedApiCategory category) {
            this.category = category;
        }

        public final ModifiableUnifiedApiDefinition providerAdapters(ProviderModelAdapter<?, ?>... providerAdapters) {

            if (providerAdapters != null) {
                this.providerAdapters = List.of(providerAdapters);
            }

            return this;
        }

        public final ModifiableUnifiedApiDefinition providerMappers(
            ProviderModelMapper<?, ?, ?, ?>... providerMappers) {

            if (providerMappers != null) {
                this.providerMappers = List.of(providerMappers);
            }

            return this;
        }

        @Override
        public UnifiedApiCategory getCategory() {
            return category;
        }

        @Override
        public List<? extends ProviderModelAdapter<?, ?>> getProviderAdapters() {
            return providerAdapters;
        }

        @Override
        public List<? extends ProviderModelMapper<?, ?, ?, ?>> getProviderMappers() {
            return providerMappers;
        }
    }

    public abstract static class ModifiableValueProperty<V, P extends ModifiableValueProperty<V, P>>
        extends ModifiableProperty<P> implements ValueProperty<V> {

        protected V defaultValue;
        protected V exampleValue;
        private String label;
        private String placeholder;

        protected ModifiableValueProperty(String name, Type type) {
            super(name, type);
        }

        @SuppressWarnings("unchecked")
        public P label(String label) {
            this.label = label;

            return (P) this;
        }

        @SuppressWarnings("unchecked")
        public P placeholder(String placeholder) {
            this.placeholder = placeholder;

            return (P) this;
        }

        @Override
        public Optional<V> getDefaultValue() {
            return Optional.ofNullable(defaultValue);
        }

        @Override
        public Optional<V> getExampleValue() {
            return Optional.ofNullable(exampleValue);
        }

        @Override
        public Optional<String> getLabel() {
            return Optional.ofNullable(label);
        }

        @Override
        public Optional<String> getPlaceholder() {
            return Optional.ofNullable(placeholder);
        }
    }

    private static final class OptionsDataSourceImpl implements OptionsDataSource<BaseOptionsFunction> {

        private final List<String> optionsLookupDependsOn;
        private final BaseOptionsFunction options;

        private OptionsDataSourceImpl(List<String> loadOptionsDependOnPropertyNames, BaseOptionsFunction options) {
            this.optionsLookupDependsOn = loadOptionsDependOnPropertyNames;
            this.options = Objects.requireNonNull(options);
        }

        @Override
        public Optional<List<String>> getOptionsLookupDependsOn() {
            return Optional
                .ofNullable(
                    optionsLookupDependsOn == null ? null : Collections.unmodifiableList(optionsLookupDependsOn));
        }

        @Override
        public BaseOptionsFunction getOptions() {
            return options;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (o == null || getClass() != o.getClass()) {
                return false;
            }

            OptionsDataSourceImpl that = (OptionsDataSourceImpl) o;

            return Objects.equals(optionsLookupDependsOn, that.optionsLookupDependsOn)
                && Objects.equals(options, that.options);
        }

        @Override
        public int hashCode() {
            return Objects.hash(optionsLookupDependsOn, options);
        }
    }

    private record HelpImpl(String body, String learnMoreUrl) implements Help {

        @Override
        public String getBody() {
            return body;
        }

        @Override
        public Optional<String> getLearnMoreUrl() {
            return Optional.ofNullable(learnMoreUrl);
        }
    }

    private static class PropertiesDataSourceImpl
        implements PropertiesDataSource<PropertiesDataSource.BasePropertiesFunction> {

        private final List<String> propertiesLookupDependsOn;
        private final BasePropertiesFunction propertiesFunction;

        @SuppressFBWarnings("CT_CONSTRUCTOR_THROW")
        private PropertiesDataSourceImpl(
            List<String> loadPropertiesDependOn, BasePropertiesFunction propertiesFunction) {

            if (propertiesFunction == null) {
                throw new IllegalArgumentException("propertiesFunction is not defined.");
            }

            this.propertiesLookupDependsOn = loadPropertiesDependOn == null ? List.of() : loadPropertiesDependOn;
            this.propertiesFunction = propertiesFunction;
        }

        @Override
        public List<String> getPropertiesLookupDependsOn() {
            return Collections.unmodifiableList(propertiesLookupDependsOn);
        }

        @Override
        public BasePropertiesFunction getProperties() {
            return propertiesFunction;
        }
    }

    private record ResourcesImpl(String getDocumentationUrl, Map<String, String> additionalUrls) implements Resources {

        private ResourcesImpl {
            additionalUrls = additionalUrls == null ? Map.of() : additionalUrls;
        }

        @Override
        public Map<String, String> getAdditionalUrls() {
            return new HashMap<>(additionalUrls);
        }
    }

    private static final class PerformActionToolFunction implements ActionToolFunction {

        private final String actionName;
        private final PerformFunction performFunction;

        private PerformActionToolFunction(String actionName, PerformFunction performFunction) {
            this.actionName = actionName;
            this.performFunction = performFunction;
        }

        @Override
        public Object apply(Parameters inputParameters, Parameters connectionParameters, ClusterElementContext context)
            throws Exception {

            return performFunction.apply(inputParameters, connectionParameters, new ActionContextAdapater(context));
        }

        @Override
        public String actionName() {
            return actionName;
        }

        @Override
        public Object perform(Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext)
            throws Exception {

            return performFunction.apply(inputParameters, connectionParameters, actionContext);
        }
    }

    private static class ActionContextAdapater implements ActionContext {

        private final ClusterElementContext context;
        private final String idempotencyKey = createIdempotencyKey();
        private final Map<String, String> operationIdempotencyKeys = new ConcurrentHashMap<>();

        private ActionContextAdapater(ClusterElementContext context) {
            this.context = context;
        }

        @Override
        public Approval.Links approval(ContextFunction<Approval, Approval.Links> approvalFunction) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <R> R data(ContextFunction<Data, R> dataFunction) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <R> R converter(ContextFunction<Converter, R> converterFunction) {
            return context.converter(converterFunction);
        }

        @Override
        public void event(Consumer<Event> eventConsumer) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <R> R encoder(ContextFunction<Encoder, R> encoderFunction) {
            return context.encoder(encoderFunction);
        }

        @Override
        public <R> R escaper(ContextFunction<Escaper, R> escaperFunction) {
            return context.escaper(escaperFunction);
        }

        @Override
        public <R> R file(ContextFunction<File, R> fileFunction) {
            return context.file(fileFunction);
        }

        @Override
        public <R> R http(ContextFunction<Http, R> httpFunction) {
            return context.http(httpFunction);
        }

        @Override
        public boolean isEditorEnvironment() {
            return context.isEditorEnvironment();
        }

        @Override
        public <R> R json(ContextFunction<Json, R> jsonFunction) {
            return context.json(jsonFunction);
        }

        @Override
        public void log(ContextConsumer<Log> logConsumer) {
            context.log(logConsumer);
        }

        @Override
        public <R> R mimeType(ContextFunction<MimeType, R> mimeTypeFunction) {
            return context.mimeType(mimeTypeFunction);
        }

        @Override
        public <R> R outputSchema(ContextFunction<OutputSchema, R> outputSchemaFunction) {
            return context.outputSchema(outputSchemaFunction);
        }

        @Override
        public void suspend(Suspend suspend) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getIdempotencyKey() {
            return idempotencyKey;
        }

        @Override
        public String getIdempotencyKey(String operation) {
            if (operation.isBlank()) {
                throw new IllegalArgumentException("Operation must not be blank");
            }

            return operationIdempotencyKeys.computeIfAbsent(operation, key -> createIdempotencyKey());
        }

        @Override
        public String getTraceId() {
            throw new UnsupportedOperationException();
        }

        @Override
        public <R> R xml(ContextFunction<Xml, R> xmlFunction) {
            return context.xml(xmlFunction);
        }

        private static String createIdempotencyKey() {
            UUID uuid = UUID.randomUUID();

            String uuidString = uuid.toString();

            return uuidString.replace("-", "");
        }
    }
}

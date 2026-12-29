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

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class AgentChannelDefinition {

    private @Nullable String approvalChannelName;
    private @Nullable String attachmentsPath;
    private String componentName;
    private int componentVersion;
    private String conversationIdPath;
    private @Nullable String description;
    private @Nullable String messageIdPath;
    private String messagePath;
    private String name;
    private @Nullable String personIdPath;
    private @Nullable String replyActionName;
    private @Nullable String replyAttachmentsProperty;
    private @Nullable String replyConversationIdProperty;
    private @Nullable String replyMessageProperty;
    private Map<String, String> replyChannelParameters;
    private Map<String, Object> replyFixedParameters;
    private @Nullable String replyThreadIdProperty;
    private @Nullable String threadIdPath;
    private @Nullable String title;
    private String triggerName;
    private Map<String, Object> triggerParameters;
    private @Nullable String typingIndicatorName;

    @JsonCreator
    private AgentChannelDefinition() {
    }

    public AgentChannelDefinition(
        com.bytechef.component.definition.AgentChannelDefinition agentChannelDefinition, String componentName,
        int componentVersion) {

        this.approvalChannelName = agentChannelDefinition.getApprovalChannelName()
            .orElse(null);
        this.componentName = componentName;
        this.componentVersion = componentVersion;
        this.description = agentChannelDefinition.getDescription()
            .orElse(null);
        this.name = agentChannelDefinition.getName();
        this.replyActionName = agentChannelDefinition.getReplyActionName();
        this.title = agentChannelDefinition.getTitle()
            .orElse(null);
        this.triggerName = agentChannelDefinition.getTriggerName();
        this.triggerParameters = Collections.unmodifiableMap(
            new LinkedHashMap<>(agentChannelDefinition.getTriggerParameters()));
        this.typingIndicatorName = agentChannelDefinition.getTypingIndicatorName()
            .orElse(null);

        com.bytechef.component.definition.AgentRequestDefinition agentRequestDefinition = agentChannelDefinition
            .getTrigger()
            .getAgentRequestDefinition()
            .orElseThrow();

        this.attachmentsPath = agentRequestDefinition.getAttachmentsPath()
            .orElse(null);
        this.conversationIdPath = agentRequestDefinition.getConversationIdPath();
        this.messageIdPath = agentRequestDefinition.getMessageIdPath()
            .orElse(null);
        this.messagePath = agentRequestDefinition.getMessagePath();
        this.personIdPath = agentRequestDefinition.getPersonIdPath()
            .orElse(null);
        this.threadIdPath = agentRequestDefinition.getThreadIdPath()
            .orElse(null);

        Optional<com.bytechef.component.definition.AgentReplyDefinition> agentReplyDefinition =
            agentChannelDefinition.getReplyAction()
                .flatMap(com.bytechef.component.definition.ActionDefinition::getAgentReplyDefinition);

        this.replyAttachmentsProperty = agentReplyDefinition
            .flatMap(com.bytechef.component.definition.AgentReplyDefinition::getAttachmentsProperty)
            .orElse(null);
        this.replyConversationIdProperty = agentReplyDefinition
            .flatMap(com.bytechef.component.definition.AgentReplyDefinition::getConversationIdProperty)
            .orElse(null);
        this.replyMessageProperty = agentReplyDefinition
            .map(com.bytechef.component.definition.AgentReplyDefinition::getMessageProperty)
            .orElse(null);
        this.replyThreadIdProperty = agentReplyDefinition
            .flatMap(com.bytechef.component.definition.AgentReplyDefinition::getThreadIdProperty)
            .orElse(null);

        Map<String, String> channelParameters = agentReplyDefinition
            .map(com.bytechef.component.definition.AgentReplyDefinition::getChannelParameters)
            .orElseGet(Map::of);
        Map<String, Object> fixedParameters = agentReplyDefinition
            .map(com.bytechef.component.definition.AgentReplyDefinition::getFixedParameters)
            .orElseGet(Map::of);

        this.replyChannelParameters = Collections.unmodifiableMap(new LinkedHashMap<>(channelParameters));
        this.replyFixedParameters = Collections.unmodifiableMap(new LinkedHashMap<>(fixedParameters));
    }

    @Nullable
    public String getApprovalChannelName() {
        return approvalChannelName;
    }

    @Nullable
    public String getAttachmentsPath() {
        return attachmentsPath;
    }

    public String getComponentName() {
        return componentName;
    }

    public int getComponentVersion() {
        return componentVersion;
    }

    public String getConversationIdPath() {
        return conversationIdPath;
    }

    @Nullable
    public String getDescription() {
        return description;
    }

    @Nullable
    public String getMessageIdPath() {
        return messageIdPath;
    }

    public String getMessagePath() {
        return messagePath;
    }

    public String getName() {
        return name;
    }

    @Nullable
    public String getPersonIdPath() {
        return personIdPath;
    }

    @Nullable
    public String getReplyActionName() {
        return replyActionName;
    }

    @Nullable
    public String getReplyAttachmentsProperty() {
        return replyAttachmentsProperty;
    }

    @Nullable
    public String getReplyConversationIdProperty() {
        return replyConversationIdProperty;
    }

    @Nullable
    public String getReplyMessageProperty() {
        return replyMessageProperty;
    }

    public Map<String, String> getReplyChannelParameters() {
        return replyChannelParameters;
    }

    public Map<String, Object> getReplyFixedParameters() {
        return replyFixedParameters;
    }

    @Nullable
    public String getReplyThreadIdProperty() {
        return replyThreadIdProperty;
    }

    @Nullable
    public String getThreadIdPath() {
        return threadIdPath;
    }

    @Nullable
    public String getTitle() {
        return title;
    }

    public String getTriggerName() {
        return triggerName;
    }

    public Map<String, Object> getTriggerParameters() {
        return triggerParameters;
    }

    @Nullable
    public String getTypingIndicatorName() {
        return typingIndicatorName;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }

        if (!(o instanceof AgentChannelDefinition that)) {
            return false;
        }

        return componentVersion == that.componentVersion
            && Objects.equals(approvalChannelName, that.approvalChannelName) &&
            Objects.equals(attachmentsPath, that.attachmentsPath) && Objects.equals(componentName, that.componentName)
            &&
            Objects.equals(conversationIdPath, that.conversationIdPath) &&
            Objects.equals(description, that.description) && Objects.equals(messageIdPath, that.messageIdPath) &&
            Objects.equals(messagePath, that.messagePath) &&
            Objects.equals(name, that.name) && Objects.equals(personIdPath, that.personIdPath) &&
            Objects.equals(replyActionName, that.replyActionName) &&
            Objects.equals(replyAttachmentsProperty, that.replyAttachmentsProperty) &&
            Objects.equals(replyConversationIdProperty, that.replyConversationIdProperty) &&
            Objects.equals(replyMessageProperty, that.replyMessageProperty) &&
            Objects.equals(replyChannelParameters, that.replyChannelParameters) &&
            Objects.equals(replyFixedParameters, that.replyFixedParameters) && Objects.equals(title, that.title) &&
            Objects.equals(replyThreadIdProperty, that.replyThreadIdProperty) &&
            Objects.equals(threadIdPath, that.threadIdPath) && Objects.equals(triggerName, that.triggerName) &&
            Objects.equals(triggerParameters, that.triggerParameters) &&
            Objects.equals(typingIndicatorName, that.typingIndicatorName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
            approvalChannelName, attachmentsPath, componentName, componentVersion, conversationIdPath, description,
            messageIdPath, messagePath, name, personIdPath, replyActionName, replyAttachmentsProperty,
            replyConversationIdProperty, replyMessageProperty, replyChannelParameters, replyFixedParameters,
            replyThreadIdProperty, threadIdPath,
            title,
            triggerName, triggerParameters, typingIndicatorName);
    }

    @Override
    public String toString() {
        return "AgentChannelDefinition{" +
            "name='" + name + '\'' +
            ", title='" + title + '\'' +
            ", description='" + description + '\'' +
            ", componentName='" + componentName + '\'' +
            ", componentVersion=" + componentVersion +
            ", triggerName='" + triggerName + '\'' +
            ", replyActionName='" + replyActionName + '\'' +
            ", approvalChannelName='" + approvalChannelName + '\'' +
            ", conversationIdPath='" + conversationIdPath + '\'' +
            ", typingIndicatorName='" + typingIndicatorName + '\'' +
            ", messageIdPath='" + messageIdPath + '\'' +
            ", messagePath='" + messagePath + '\'' +
            ", personIdPath='" + personIdPath + '\'' +
            ", attachmentsPath='" + attachmentsPath + '\'' +
            ", replyMessageProperty='" + replyMessageProperty + '\'' +
            ", replyConversationIdProperty='" + replyConversationIdProperty + '\'' +
            ", replyAttachmentsProperty='" + replyAttachmentsProperty + '\'' +
            ", replyThreadIdProperty='" + replyThreadIdProperty + '\'' +
            ", threadIdPath='" + threadIdPath + '\'' +
            ", replyChannelParameters=" + replyChannelParameters +
            ", replyFixedParameters=" + replyFixedParameters +
            ", triggerParameters=" + triggerParameters +
            '}';
    }
}

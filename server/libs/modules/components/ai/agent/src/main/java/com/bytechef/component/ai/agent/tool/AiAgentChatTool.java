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

package com.bytechef.component.ai.agent.tool;

import static com.bytechef.component.ai.llm.constant.LLMConstants.ATTACHMENTS_PROPERTY;
import static com.bytechef.component.ai.llm.constant.LLMConstants.FORMAT_PROPERTY;
import static com.bytechef.component.ai.llm.constant.LLMConstants.MESSAGES_PROPERTY;
import static com.bytechef.component.ai.llm.constant.LLMConstants.PROMPT_PROPERTY;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_PROPERTY;
import static com.bytechef.component.ai.llm.constant.LLMConstants.SYSTEM_PROMPT_PROPERTY;
import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;

import com.bytechef.commons.util.IdempotencyKeys;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public class AiAgentChatTool {

    public static ClusterElementDefinition<MultipleConnectionsToolFunction> of(ActionDefinition actionDefinition) {
        MultipleConnectionsPerformFunction performFn = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        return ComponentDsl.<MultipleConnectionsToolFunction>clusterElement("aiAgent")
            .title("AI Agent")
            .description("AI Agent tool")
            .properties(
                List.of(
                    FORMAT_PROPERTY,
                    PROMPT_PROPERTY,
                    SYSTEM_PROMPT_PROPERTY,
                    ATTACHMENTS_PROPERTY,
                    MESSAGES_PROPERTY,
                    RESPONSE_PROPERTY))
            .type(TOOLS)
            .object(
                () -> new ChatToolFunction(actionDefinition.getName(), performFn));
    }

    private AiAgentChatTool() {
    }

    private static ActionContext toActionContext(ClusterElementContext context) {
        if (context instanceof ClusterElementContextAware clusterElementContextAware) {
            return new JobAwareActionContextAdapter(clusterElementContextAware);
        }

        return new ActionContextAdapter(context);
    }

    private static final class ChatToolFunction implements MultipleConnectionsToolFunction {

        private final String actionName;
        private final MultipleConnectionsPerformFunction performFunction;

        private ChatToolFunction(String actionName, MultipleConnectionsPerformFunction performFunction) {
            this.actionName = actionName;
            this.performFunction = performFunction;
        }

        @Override
        public String actionName() {
            return actionName;
        }

        @Override
        public Object apply(
            Parameters inputParameters, Parameters connectionParameters, Parameters extensions,
            Map<String, ComponentConnection> componentConnections, ClusterElementContext context) throws Exception {

            return performFunction.apply(
                inputParameters, componentConnections, extensions, toActionContext(context));
        }
    }

    private static class ActionContextAdapter implements ActionContext {

        private final ClusterElementContext context;
        private final String idempotencyKey = IdempotencyKeys.random();

        public ActionContextAdapter(ClusterElementContext context) {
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
        public void event(java.util.function.Consumer<Event> eventConsumer) {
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
            return IdempotencyKeys.operation(idempotencyKey, operation);
        }

        @Override
        public String getTraceId() {
            throw new UnsupportedOperationException();
        }

        @Override
        public <R> R xml(ContextFunction<Xml, R> xmlFunction) {
            return context.xml(xmlFunction);
        }
    }

    private static final class JobAwareActionContextAdapter extends ActionContextAdapter implements JobContextAware {

        private final ClusterElementContextAware context;

        private JobAwareActionContextAdapter(ClusterElementContextAware context) {
            super(context);

            this.context = context;
        }

        @Override
        public ActionContext toActionContext(
            String componentName, int componentVersion, String actionName,
            @Nullable ComponentConnection componentConnection) {

            ActionContext actionContext = context.toActionContext(
                componentName, componentVersion, actionName, componentConnection);

            return actionContext instanceof ActionContextAware actionContextAware
                ? actionContextAware.withoutRunControl() : actionContext;
        }

        @Override
        public @Nullable Long getEnvironmentId() {
            return context.getEnvironmentId();
        }

        @Override
        public @Nullable Long getJobId() {
            return context.getJobId();
        }
    }
}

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

package com.bytechef.component.script.cluster.tool.definition;

import static com.bytechef.platform.component.definition.ScriptComponentDefinition.SCRIPT;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.AbstractClusterElementDefinitionWrapper;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.polyglot.ScriptSandboxMode;
import com.bytechef.platform.component.runner.DeclaredComponentConnections;
import com.bytechef.platform.component.runner.PolyglotEngine;
import com.bytechef.platform.component.runner.ScriptCaller;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

/**
 * @author Ivica Cardic
 */
public class ScriptToolDefinition
    extends AbstractClusterElementDefinitionWrapper<ScriptToolDefinition>
    implements MultipleConnectionsToolFunction {

    private final String languageId;
    private final PolyglotEngine polyglotEngine;

    public ScriptToolDefinition(
        ClusterElementDefinition<?> clusterElementDefinition, String languageId, PolyglotEngine polyglotEngine) {

        super(clusterElementDefinition);

        this.languageId = languageId;
        this.polyglotEngine = polyglotEngine;
    }

    @Override
    public Object apply(
        Parameters inputParameters, Parameters connectionParameters, Parameters extensions,
        Map<String, ComponentConnection> componentConnections, ClusterElementContext context) {

        if (StringUtils.isBlank(inputParameters.getString(SCRIPT))) {
            throw new IllegalArgumentException(
                "The Script tool %s has no script. Add one in the code editor of the tool.".formatted(getName()));
        }

        return polyglotEngine.execute(
            ScriptSandboxMode.STRICT, null, languageId, inputParameters,
            DeclaredComponentConnections.of(extensions, componentConnections), ScriptCaller.AGENT_TOOL,
            (ClusterElementContextAware) context);
    }

    @Override
    public String actionName() {
        return "js".equals(languageId) ? "javascript" : languageId;
    }

    @JsonIgnore
    @Override
    public ScriptToolDefinition getElement() {
        return this;
    }
}

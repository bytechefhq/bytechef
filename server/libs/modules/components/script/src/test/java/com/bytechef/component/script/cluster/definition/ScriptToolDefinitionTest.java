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

package com.bytechef.component.script.cluster.definition;

import static com.bytechef.component.definition.ComponentDsl.clusterElement;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.script.cluster.tool.ScriptJavaScriptTool;
import com.bytechef.component.script.cluster.tool.ScriptPythonTool;
import com.bytechef.component.script.cluster.tool.definition.ScriptToolDefinition;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.runner.PolyglotEngine;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ScriptToolDefinitionTest {

    @Test
    void testGetElementReturnsDefinitionAsToolFunction() {
        ScriptToolDefinition scriptToolDefinition = new ScriptToolDefinition(
            clusterElement("test"), "js", mock(PolyglotEngine.class));

        Object element = scriptToolDefinition.getElement();

        assertThat(element).isInstanceOf(MultipleConnectionsToolFunction.class);
        assertThat(element).isSameAs(scriptToolDefinition);
    }

    @Test
    void testActionNameIsTheNameOfTheActionInTheSameLanguage() {
        PolyglotEngine polyglotEngine = mock(PolyglotEngine.class);

        ScriptToolDefinition javaScriptToolDefinition = ScriptJavaScriptTool.of(polyglotEngine);
        ScriptToolDefinition pythonToolDefinition = ScriptPythonTool.of(polyglotEngine);

        assertThat(javaScriptToolDefinition.actionName()).isEqualTo("javascript");
        assertThat(pythonToolDefinition.actionName()).isEqualTo("python");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", " "
    })
    void testApplyWithoutAScriptFailsWithAClearError(String script) {
        PolyglotEngine polyglotEngine = mock(PolyglotEngine.class);

        ScriptToolDefinition scriptToolDefinition = new ScriptToolDefinition(
            clusterElement("test"), "js", polyglotEngine);

        Parameters inputParameters = ParametersFactory.create(
            script == null ? Map.of() : Map.of("script", script));
        Parameters emptyParameters = ParametersFactory.create(Map.of());

        assertThatThrownBy(
            () -> scriptToolDefinition.apply(
                inputParameters, emptyParameters, emptyParameters, Map.of(), mock(ClusterElementContext.class)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("has no script");

        verifyNoInteractions(polyglotEngine);
    }

    @Test
    void testDefaultScriptsUseAConnectionOnlyByItsName() {
        PolyglotEngine polyglotEngine = mock(PolyglotEngine.class);

        for (ScriptToolDefinition scriptToolDefinition : List.of(
            ScriptJavaScriptTool.of(polyglotEngine), ScriptPythonTool.of(polyglotEngine))) {

            String defaultScript = scriptToolDefinition.getProperties()
                .stream()
                .filter(property -> "script".equals(property.getName()))
                .map(property -> (String) ((Property.StringProperty) property).getDefaultValue()
                    .orElseThrow())
                .findFirst()
                .orElseThrow();

            assertThat(defaultScript).contains("perform(input, context)", "\"my_connection\")")
                .doesNotContain("connection[", ".token");
        }
    }
}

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

package com.bytechef.component.ai.vectorstore.knowledgebase;

import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.IS_MULTIPLE;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_NAME;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.TAG_NAMES;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.DynamicOptionsProperty;
import com.bytechef.component.definition.OptionsDataSource;
import com.bytechef.component.definition.Property;
import com.bytechef.definition.BaseProperty.ResourceType;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class KnowledgeBasePropertiesTest {

    private static final Evaluator EVALUATOR = SpelEvaluator.create();

    @ParameterizedTest(name = "{0}")
    @MethodSource("entryPoints")
    void testANewStepRequiresTheKnowledgeBaseName(String entryPoint, List<? extends Property> properties) {
        Map<String, Object> parameters = Map.of();

        Property nameProperty = getVisibleProperty(properties, KNOWLEDGE_BASE_NAME, parameters).orElseThrow();

        assertThat(nameProperty.getRequired()).isTrue();
        assertThat(getVisibleProperty(properties, KNOWLEDGE_BASE_ID, parameters)).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("entryPoints")
    void testAnOldStepShowsTheStoredIdInsteadOfTheName(String entryPoint, List<? extends Property> properties) {
        Map<String, Object> parameters = Map.of(KNOWLEDGE_BASE_ID, 10L);

        assertThat(getVisibleProperty(properties, KNOWLEDGE_BASE_NAME, parameters)).isEmpty();

        Property storedIdProperty = getVisibleProperty(properties, KNOWLEDGE_BASE_ID, parameters).orElseThrow();

        assertThat(storedIdProperty.getHidden()).isFalse();
        assertThat(storedIdProperty.getMetadata())
            .containsEntry("resourceReference", ResourceType.KNOWLEDGE_BASE_ID.name());
        assertThat(((DynamicOptionsProperty<?>) storedIdProperty).getOptionsDataSource()).isPresent();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("entryPoints")
    void testAClearedStoredIdShowsTheNameAgain(String entryPoint, List<? extends Property> properties) {
        Map<String, Object> parameters = Map.of(KNOWLEDGE_BASE_ID, "");

        assertThat(getVisibleProperty(properties, KNOWLEDGE_BASE_NAME, parameters)).isPresent();
        assertThat(getVisibleProperty(properties, KNOWLEDGE_BASE_ID, parameters)).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("entryPoints")
    void testTheNameIsShownWhenBothAreStored(String entryPoint, List<? extends Property> properties) {
        Map<String, Object> parameters = Map.of(KNOWLEDGE_BASE_ID, 10L, KNOWLEDGE_BASE_NAME, "Docs");

        assertThat(getVisibleProperty(properties, KNOWLEDGE_BASE_NAME, parameters)).isPresent();
        assertThat(getVisibleProperty(properties, KNOWLEDGE_BASE_ID, parameters)).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("entryPoints")
    void testPickersDependOnTheVisibleKnowledgeBaseProperty(
        String entryPoint, List<? extends Property> properties) {

        assertPickersDependOn(properties, Map.of(KNOWLEDGE_BASE_NAME, "Docs"), KNOWLEDGE_BASE_NAME);
        assertPickersDependOn(properties, Map.of(KNOWLEDGE_BASE_ID, 10L), KNOWLEDGE_BASE_ID);
    }

    private static void assertPickersDependOn(
        List<? extends Property> properties, Map<String, Object> knowledgeBaseParameters, String dependsOn) {

        Map<String, Object> parameters = new HashMap<>(knowledgeBaseParameters);

        parameters.put(IS_MULTIPLE, false);

        for (String pickerName : List.of(KNOWLEDGE_BASE_DOCUMENT_ID, TAG_NAMES)) {
            boolean pickerDefined = properties.stream()
                .filter(property -> pickerName.equals(property.getName()))
                .map(property -> ((DynamicOptionsProperty<?>) property).getOptionsDataSource())
                .flatMap(Optional::stream)
                .map(OptionsDataSource::getOptionsLookupDependsOn)
                .flatMap(Optional::stream)
                .anyMatch(dependsOnNames -> !dependsOnNames.isEmpty());

            if (!pickerDefined) {
                continue;
            }

            DynamicOptionsProperty<?> pickerProperty = (DynamicOptionsProperty<?>) getVisibleProperty(
                properties, pickerName, parameters).orElseThrow();

            OptionsDataSource<?> optionsDataSource = pickerProperty.getOptionsDataSource()
                .orElseThrow();

            assertThat(optionsDataSource.getOptionsLookupDependsOn()).contains(List.of(dependsOn));
        }
    }

    private static Stream<Arguments> entryPoints() {
        ComponentDefinition componentDefinition = new KnowledgeBaseComponentHandler(
            null, null, null, null, null, null, null, null, null, null).getDefinition();

        List<? extends ActionDefinition> actionDefinitions = componentDefinition.getActions();
        List<? extends ClusterElementDefinition<?>> clusterElementDefinitions =
            componentDefinition.getClusterElements();

        Stream<Arguments> actionArguments = actionDefinitions.stream()
            .map(actionDefinition -> Arguments.of(
                "action " + actionDefinition.getName(), actionDefinition.getProperties()));
        Stream<Arguments> clusterElementArguments = clusterElementDefinitions.stream()
            .map(clusterElementDefinition -> Arguments.of(
                "cluster element " + clusterElementDefinition.getName(), clusterElementDefinition.getProperties()));

        return Stream.concat(actionArguments, clusterElementArguments);
    }

    private static Optional<? extends Property> getVisibleProperty(
        List<? extends Property> properties, String name, Map<String, Object> parameters) {

        List<? extends Property> visibleProperties = properties.stream()
            .filter(property -> name.equals(property.getName()))
            .filter(property -> isVisible(property, parameters))
            .toList();

        assertThat(visibleProperties).hasSizeLessThanOrEqualTo(1);

        return visibleProperties.stream()
            .findFirst();
    }

    private static boolean isVisible(Property property, Map<String, Object> parameters) {
        Optional<String> displayCondition = property.getDisplayCondition();

        if (displayCondition.isEmpty()) {
            return true;
        }

        Map<String, Object> evaluated = EVALUATOR.evaluate(
            Map.of("displayCondition", "=" + displayCondition.get()), parameters);

        return Boolean.TRUE.equals(evaluated.get("displayCondition"));
    }
}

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

package com.bytechef.task.dispatcher.each;

import static com.bytechef.task.dispatcher.each.constant.EachTaskDispatcherConstants.INDEX;
import static com.bytechef.task.dispatcher.each.constant.EachTaskDispatcherConstants.ITEM;
import static com.bytechef.task.dispatcher.each.constant.EachTaskDispatcherConstants.ITEMS;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.definition.BaseOutputDefinition.OutputResponse;
import com.bytechef.definition.BaseProperty;
import com.bytechef.platform.workflow.task.dispatcher.definition.TaskDispatcherDsl.ModifiableObjectProperty;
import com.bytechef.platform.workflow.task.dispatcher.definition.TaskDispatcherDsl.ModifiableStringProperty;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EachTaskDispatcherDefinitionFactoryVariablePropertiesTest {

    @Test
    void testVariablePropertiesReturnsItemAndIndexWhenItemsNotPresent() {
        assertDefaultItemAndIndex(EachTaskDispatcherDefinitionFactory.variableProperties(Map.of()));
    }

    @Test
    void testVariablePropertiesReturnsItemAndIndexWhenItemsIsEmpty() {
        assertDefaultItemAndIndex(EachTaskDispatcherDefinitionFactory.variableProperties(Map.of(ITEMS, List.of())));
    }

    @Test
    void testVariablePropertiesReturnsItemAndIndexWhenItemsHasOnlyNullValues() {
        assertDefaultItemAndIndex(
            EachTaskDispatcherDefinitionFactory.variableProperties(Map.of(ITEMS, Arrays.asList(null, null))));
    }

    @Test
    void testVariablePropertiesReturnsItemAndIndexWhenItemsIsAnUnresolvedExpression() {
        assertDefaultItemAndIndex(
            EachTaskDispatcherDefinitionFactory.variableProperties(Map.of(ITEMS, "${action1.items}")));
    }

    @Test
    void testVariablePropertiesUsesTheFirstItemWhenItemsHasValues() {
        OutputResponse outputResponse = EachTaskDispatcherDefinitionFactory.variableProperties(
            Map.of(ITEMS, List.of(Map.of("name", "first"), Map.of("name", "second"))));

        BaseProperty itemProperty = assertItemAndIndexProperties(outputResponse);

        assertThat(itemProperty).isInstanceOfSatisfying(
            ModifiableObjectProperty.class,
            objectProperty -> assertThat(objectProperty.getProperties()).extracting(BaseProperty::getName)
                .containsExactly("name"));
        assertThat(outputResponse.getSampleOutput()).isEqualTo(Map.of(ITEM, Map.of("name", "first"), INDEX, 0));
    }

    @Test
    void testVariablePropertiesSkipsLeadingNullItems() {
        OutputResponse outputResponse = EachTaskDispatcherDefinitionFactory.variableProperties(
            Map.of(ITEMS, Arrays.asList(null, "second")));

        BaseProperty itemProperty = assertItemAndIndexProperties(outputResponse);

        assertThat(itemProperty).isInstanceOf(ModifiableStringProperty.class);
        assertThat(outputResponse.getSampleOutput()).isEqualTo(Map.of(ITEM, "second", INDEX, 0));
    }

    private static void assertDefaultItemAndIndex(OutputResponse outputResponse) {
        assertItemAndIndexProperties(outputResponse);
        assertThat(outputResponse.getSampleOutput()).isEqualTo(Map.of(ITEM, Map.of(), INDEX, 0));
    }

    private static BaseProperty assertItemAndIndexProperties(OutputResponse outputResponse) {
        ModifiableObjectProperty outputSchema = (ModifiableObjectProperty) outputResponse.getOutputSchema();

        List<? extends BaseProperty> properties = outputSchema.getProperties();

        assertThat(properties).extracting(BaseProperty::getName)
            .containsExactly(ITEM, INDEX);

        return properties.getFirst();
    }
}

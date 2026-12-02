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

package com.bytechef.platform.component.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AllowedComponentUtilsTest {

    private static final String DEFINITION = """
        {"tasks": [
          {"name": "a", "type": "hubspot/v1/createContact"},
          {"name": "b", "type": "salesforce/1/createRecord"},
          {"name": "c", "type": "slack/v1/sendMessage"},
          {"name": "d", "type": "logger/v1/info"},
          {"name": "e", "type": "unknownComponent/v1/doIt"},
          {"name": "f", "parameters": {"contentType": {"type": "application/json"}}}
        ]}
        """;

    @Test
    void testGetDisallowedComponentNamesReturnsConnectionRequiredComponentsOutsideTheAllowList() {
        List<String> disallowedComponentNames = AllowedComponentUtils.getDisallowedComponentNames(
            DEFINITION, Set.of("slack"), componentDefinitionFunction());

        assertThat(disallowedComponentNames).containsExactly("hubspot", "salesforce");
    }

    @Test
    void testGetDisallowedComponentNamesTreatsAnEmptyAllowListAsNothingAllowed() {
        List<String> disallowedComponentNames = AllowedComponentUtils.getDisallowedComponentNames(
            DEFINITION, Set.of(), componentDefinitionFunction());

        assertThat(disallowedComponentNames).containsExactly("hubspot", "salesforce", "slack");
    }

    @Test
    void testGetDisallowedComponentNamesIgnoresBlankAndInvalidDefinitions() {
        assertThat(AllowedComponentUtils.getDisallowedComponentNames(null, Set.of(), componentDefinitionFunction()))
            .isEmpty();
        assertThat(AllowedComponentUtils.getDisallowedComponentNames(" ", Set.of(), componentDefinitionFunction()))
            .isEmpty();
        assertThat(
            AllowedComponentUtils.getDisallowedComponentNames("{not json", Set.of(), componentDefinitionFunction()))
                .isEmpty();
    }

    @Test
    void testGetNotAllowedMessage() {
        assertThat(AllowedComponentUtils.getNotAllowedMessage(List.of("hubspot")))
            .isEqualTo("This chat can't use hubspot: it isn't one of the integrations available to this user.");
        assertThat(AllowedComponentUtils.getNotAllowedMessage(List.of("hubspot", "salesforce")))
            .isEqualTo(
                "This chat can't use hubspot, salesforce: they aren't among the integrations available to this user.");
    }

    private static Function<String, Optional<ComponentDefinition>> componentDefinitionFunction() {
        Map<String, ComponentDefinition> componentDefinitions = Map.of(
            "hubspot", mockComponentDefinition(true), "salesforce", mockComponentDefinition(true),
            "slack", mockComponentDefinition(true), "logger", mockComponentDefinition(false));

        return componentName -> Optional.ofNullable(componentDefinitions.get(componentName));
    }

    private static ComponentDefinition mockComponentDefinition(boolean connectionRequired) {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.isConnectionRequired()).thenReturn(connectionRequired);

        return componentDefinition;
    }
}

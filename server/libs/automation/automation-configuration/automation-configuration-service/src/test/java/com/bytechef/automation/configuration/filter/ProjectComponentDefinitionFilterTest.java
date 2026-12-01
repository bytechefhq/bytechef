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

package com.bytechef.automation.configuration.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.constant.PlatformType;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ProjectComponentDefinitionFilterTest {

    private final ProjectComponentDefinitionFilter projectComponentDefinitionFilter =
        new ProjectComponentDefinitionFilter();

    @Test
    void testFilterHidesTheEmbeddedOnlyAppEventAndRequestComponents() {
        assertThat(projectComponentDefinitionFilter.filter(new ComponentDefinition("appEvent"))).isFalse();
        assertThat(projectComponentDefinitionFilter.filter(new ComponentDefinition("request"))).isFalse();
    }

    @Test
    void testFilterHidesTheCodeWorkflowComponent() {
        assertThat(projectComponentDefinitionFilter.filter(new ComponentDefinition("codeWorkflow"))).isFalse();
    }

    @Test
    void testFilterKeepsOtherComponents() {
        assertThat(projectComponentDefinitionFilter.filter(new ComponentDefinition("webhook"))).isTrue();
    }

    @Test
    void testSupportsOnlyTheAutomationPlatform() {
        assertThat(projectComponentDefinitionFilter.supports(PlatformType.AUTOMATION)).isTrue();
        assertThat(projectComponentDefinitionFilter.supports(PlatformType.EMBEDDED)).isFalse();
    }
}

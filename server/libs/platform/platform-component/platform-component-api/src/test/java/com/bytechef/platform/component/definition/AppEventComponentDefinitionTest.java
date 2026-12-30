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

package com.bytechef.platform.component.definition;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.definition.WorkflowNodeType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class AppEventComponentDefinitionTest {

    @ParameterizedTest
    @CsvSource({
        "appEvent/v1/newEvent, true", "appEvent/v2/newEvent, true", "appEvent/v1/otherEvent, false",
        "appEvent/v1, false", "webhook/v1/newEvent, false"
    })
    void testIsAppEventTrigger(String type, boolean expected) {
        assertThat(AppEventComponentDefinition.isAppEventTrigger(WorkflowNodeType.ofType(type))).isEqualTo(expected);
    }
}

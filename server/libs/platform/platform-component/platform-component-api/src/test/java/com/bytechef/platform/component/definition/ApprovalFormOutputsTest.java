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

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Property;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ApprovalFormOutputsTest {

    @Test
    void testFieldTypeAndNameAreReadAsAskAndWaitReadsThem() {
        List<ModifiableValueProperty<?, ?>> properties = ApprovalFormOutputs.fieldProperties(
            List.of(
                Map.of("fieldName", "amount", "fieldType", "9"),
                Map.of("fieldName", 42, "fieldType", 1L),
                Map.of("fieldName", "unknown", "fieldType", 99),
                Map.of("fieldType", 6)));

        assertThat(properties)
            .extracting(Property::getName)
            .containsExactly("amount", "42", "unknown");
        assertThat(properties.get(0)).isInstanceOf(Property.NumberProperty.class);
        assertThat(properties.get(1)).isInstanceOf(Property.BooleanProperty.class);
        assertThat(properties.get(2)).isInstanceOf(Property.StringProperty.class);
    }

    @Test
    void testFieldType() {
        assertThat(ApprovalFormOutputs.getFieldType(Map.of())).isEqualTo(FieldType.INPUT);
        assertThat(ApprovalFormOutputs.getFieldType(Map.of("fieldType", 5))).isEqualTo(FieldType.TEXTAREA);
        assertThat(ApprovalFormOutputs.getFieldType(Map.of("fieldType", " 4 "))).isEqualTo(FieldType.FILE_INPUT);
        assertThat(ApprovalFormOutputs.getFieldType(Map.of("fieldType", 99))).isNull();
        assertThat(ApprovalFormOutputs.getFieldType(Map.of("fieldType", "abc"))).isNull();
    }
}

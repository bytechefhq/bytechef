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

package com.bytechef.platform.workflow.task.dispatcher.definition;

import com.bytechef.definition.BaseControlType;
import com.bytechef.definition.BaseProperty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("NM_SAME_SIMPLE_NAME_AS_INTERFACE")
public interface Property extends BaseProperty {

    /**
     *
     */
    enum ControlType implements BaseControlType {
        ARRAY_BUILDER,
        DATE,
        DATE_TIME,
        EMAIL,
        FILE_ENTRY,
        FORMULA_MODE,
        INTEGER,
        MULTI_SELECT,
        NULL,
        NUMBER,
        OBJECT_BUILDER,
        PASSWORD,
        PHONE,
        SELECT,
        TEXT,
        TEXT_AREA,
        TIME,
        URL
    }

    /**
     *
     */
    enum Type {
        ARRAY,
        BOOLEAN,
        DATE,
        DATE_TIME,
        DYNAMIC_PROPERTIES,
        FILE_ENTRY,
        INTEGER,
        NULL,
        NUMBER,
        OBJECT,
        STRING,
        TASK,
        TIME,
    }

    /**
     *
     */
    Type getType();

    /**
     *
     */
    interface ArrayProperty extends BaseArrayProperty<Property>, OptionsProperty<Object>, ValueProperty<List<?>> {

        /**
         * Returns the property definitions describing the allowed types of the array's elements.
         *
         * @return the list of item properties, or an empty list if the element type is unconstrained
         */
        @Override
        default List<? extends Property> getItems() {
            return List.of();
        }
    }

    /**
     *
     */
    interface BooleanProperty extends BaseBooleanProperty, OptionsProperty<Boolean>, ValueProperty<Boolean> {
    }

    /**
     *
     */
    interface DateProperty extends BaseDateProperty, OptionsProperty<LocalDate>, ValueProperty<LocalDate> {
    }

    /**
     *
     */
    interface DynamicPropertiesProperty extends Property {

        /**
         * Returns the header text displayed above the dynamically resolved properties, when set.
         *
         * @return an {@link Optional} containing the header text, or an empty {@link Optional} if none is set
         */
        default Optional<String> getHeader() {
            return Optional.empty();
        }

        /**
         * Returns the data source that resolves this property's nested properties at runtime. A dynamic properties
         * property exists only to resolve its nested properties, so the data source is required.
         *
         * @return the dynamic properties data source, never {@code null}
         */
        PropertiesDataSource getDynamicPropertiesDataSource();
    }

    /**
     *
     */
    interface DateTimeProperty
        extends BaseDateTimeProperty, OptionsProperty<LocalDateTime>, ValueProperty<LocalDateTime> {
    }

    /**
     *
     */
    interface FileEntryProperty extends BaseFileEntryProperty<ValueProperty<?>>, ValueProperty<Map<String, ?>> {

        /**
         * Returns the property definitions describing the fields of the file entry.
         *
         * @return the list of properties that make up the file entry
         */
        @Override
        List<? extends ValueProperty<?>> getProperties();
    }

    /**
     *
     */
    interface IntegerProperty extends BaseIntegerProperty, OptionsProperty<Long>, ValueProperty<Long> {
    }

    /**
     *
     */
    interface NullProperty extends BaseNullProperty, ValueProperty<Void> {
    }

    /**
     *
     */
    interface NumberProperty extends BaseNumberProperty, OptionsProperty<Double>, ValueProperty<Double> {
    }

    /**
     *
     */
    interface ObjectProperty
        extends BaseObjectProperty<Property>, OptionsProperty<Object>, ValueProperty<Map<String, ?>> {

        /**
         * Returns the property definitions describing values allowed for keys beyond the explicitly declared ones.
         *
         * @return the additional-property definitions, or an empty list if additional properties are not permitted
         */
        @Override
        default List<? extends Property> getAdditionalProperties() {
            return List.of();
        }

        /**
         * Returns the property definitions describing the object's explicitly declared fields.
         *
         * @return the list of properties, or an empty list if none are declared
         */
        @Override
        default List<? extends Property> getProperties() {
            return List.of();
        }
    }

    /**
     *
     */
    interface StringProperty extends BaseStringProperty, OptionsProperty<String>, ValueProperty<String> {

        /**
         * Returns the function that loads the property's options at runtime, for example based on a search term.
         *
         * @return an {@link Optional} containing the options function, or an empty {@link Optional} if the options are
         *         static
         */
        default Optional<TaskDispatcherDefinition.OptionsFunction> getOptionsFunction() {
            return Optional.empty();
        }
    }

    /**
     *
     */
    interface TaskProperty extends Property {
    }

    /**
     *
     */
    interface TimeProperty extends BaseTimeProperty, OptionsProperty<LocalTime>, ValueProperty<LocalTime> {
    }

    /**
     *
     * @param <V>
     */
    interface ValueProperty<V> extends BaseValueProperty<V>, Property {

        /**
         *
         */
        ControlType getControlType();
    }
}

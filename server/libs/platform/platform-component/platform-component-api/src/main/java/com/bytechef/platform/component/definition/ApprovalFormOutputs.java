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

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.date;
import static com.bytechef.component.definition.ComponentDsl.dateTime;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.number;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Property.ControlType.TEXT_AREA;
import static com.bytechef.platform.component.definition.FieldType.CHECKBOX;
import static com.bytechef.platform.component.definition.FieldType.CUSTOM_HTML;
import static com.bytechef.platform.component.definition.FieldType.DATETIME_PICKER;
import static com.bytechef.platform.component.definition.FieldType.DATE_PICKER;
import static com.bytechef.platform.component.definition.FieldType.EMAIL_INPUT;
import static com.bytechef.platform.component.definition.FieldType.FILE_INPUT;
import static com.bytechef.platform.component.definition.FieldType.HIDDEN_FIELD;
import static com.bytechef.platform.component.definition.FieldType.INPUT;
import static com.bytechef.platform.component.definition.FieldType.NUMBER_INPUT;
import static com.bytechef.platform.component.definition.FieldType.PASSWORD_INPUT;
import static com.bytechef.platform.component.definition.FieldType.RADIO;
import static com.bytechef.platform.component.definition.FieldType.SELECT;
import static com.bytechef.platform.component.definition.FieldType.TEXTAREA;

import com.bytechef.component.definition.ComponentDsl.ModifiableArrayProperty;
import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Option;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class ApprovalFormOutputs {

    public static final String DEFAULT_VALUE = "defaultValue";
    public static final String FIELD_DESCRIPTION = "fieldDescription";
    public static final String FIELD_LABEL = "fieldLabel";
    public static final String FIELD_NAME = "fieldName";
    public static final String FIELD_OPTIONS = "fieldOptions";
    public static final String FIELD_TYPE = "fieldType";
    public static final String MAX_SELECTION = "maxSelection";
    public static final String MIN_SELECTION = "minSelection";
    public static final String MULTIPLE_CHOICE = "multipleChoice";
    public static final String PLACEHOLDER = "placeholder";
    public static final String REQUIRED = "required";

    private ApprovalFormOutputs() {
    }

    public static ModifiableArrayProperty inputsProperty(boolean fileInput) {
        List<Option<Long>> fieldTypeOptions = new ArrayList<>();

        fieldTypeOptions.add(option("Checkbox", CHECKBOX.getValue()));
        fieldTypeOptions.add(option("Custom HTML", CUSTOM_HTML.getValue()));
        fieldTypeOptions.add(option("Date Picker", DATE_PICKER.getValue()));
        fieldTypeOptions.add(option("Datetime Picker", DATETIME_PICKER.getValue()));
        fieldTypeOptions.add(option("Email", EMAIL_INPUT.getValue()));

        if (fileInput) {
            fieldTypeOptions.add(option("File", FILE_INPUT.getValue()));
        }

        fieldTypeOptions.add(option("Hidden Field", HIDDEN_FIELD.getValue()));
        fieldTypeOptions.add(option("Input", INPUT.getValue()));
        fieldTypeOptions.add(option("Number", NUMBER_INPUT.getValue()));
        fieldTypeOptions.add(option("Password", PASSWORD_INPUT.getValue()));
        fieldTypeOptions.add(option("Radio Button", RADIO.getValue()));
        fieldTypeOptions.add(option("Select", SELECT.getValue()));
        fieldTypeOptions.add(option("Textarea", TEXTAREA.getValue()));

        return array(ApprovalFormInputs.INPUTS)
            .label("Form Inputs")
            .description("Define the form input fields for the approval request.")
            .items(
                object()
                    .properties(
                        integer(FIELD_TYPE)
                            .label("Field Type")
                            .description("The type of the form field.")
                            .options(fieldTypeOptions)
                            .required(true),
                        string(FIELD_LABEL)
                            .label("Field Label")
                            .description("The label of the form field."),
                        string(FIELD_NAME)
                            .label("Field Name")
                            .description("The name of the form field.")
                            .displayCondition(
                                "inputs[index].fieldType != %s".formatted(CUSTOM_HTML.getValue()))
                            .required(true),
                        string(FIELD_DESCRIPTION)
                            .label("Field Description")
                            .description("Description of the form field.")
                            .required(false),
                        string(PLACEHOLDER)
                            .label("Placeholder")
                            .description("The placeholder text.")
                            .required(false)
                            .displayCondition(
                                "contains({%s,%s,%s,%s,%s}, inputs[index].fieldType)".formatted(
                                    EMAIL_INPUT.getValue(), INPUT.getValue(), NUMBER_INPUT.getValue(),
                                    PASSWORD_INPUT.getValue(), TEXTAREA.getValue())),
                        string(DEFAULT_VALUE)
                            .label("Default value")
                            .description("Pre-filled or pre-selected value for compatible fields.")
                            .displayCondition(
                                "inputs[index].fieldType != %s".formatted(CUSTOM_HTML.getValue()))
                            .required(false),
                        string(DEFAULT_VALUE)
                            .label("Default value")
                            .description("Pre-filled or pre-selected value for compatible fields.")
                            .controlType(TEXT_AREA)
                            .displayCondition(
                                "inputs[index].fieldType == %s".formatted(CUSTOM_HTML.getValue()))
                            .required(false),
                        array(FIELD_OPTIONS)
                            .label("Field Options")
                            .description("The field label/value options.")
                            .items(
                                object()
                                    .properties(
                                        string("label")
                                            .label("Label")
                                            .required(true),
                                        string("value")
                                            .label("Value")
                                            .required(true)))
                            .required(false)
                            .displayCondition(
                                "contains({%s,%s}, inputs[index].fieldType)".formatted(
                                    RADIO.getValue(), SELECT.getValue())),
                        bool(MULTIPLE_CHOICE)
                            .label("Multiple Choice")
                            .description("Allow multiple selections.")
                            .defaultValue(false)
                            .required(false)
                            .displayCondition(
                                "inputs[index].fieldType == %s".formatted(SELECT.getValue())),
                        integer(MIN_SELECTION)
                            .label("Min selection")
                            .description("Minimum selections required.")
                            .required(false)
                            .displayCondition(
                                "inputs[index].fieldType == %s and inputs[index].multipleChoice == true"
                                    .formatted(SELECT.getValue())),
                        integer(MAX_SELECTION)
                            .label("Max selection")
                            .description("Maximum selections allowed.")
                            .required(false)
                            .displayCondition(
                                "inputs[index].fieldType == %s and inputs[index].multipleChoice == true"
                                    .formatted(SELECT.getValue())),
                        bool(REQUIRED)
                            .label("Required")
                            .description("Whether this field is required.")
                            .defaultValue(false)
                            .required(false)))
            .required(false);
    }

    public static List<ModifiableValueProperty<?, ?>> fieldProperties(List<Map<String, ?>> inputs) {
        List<ModifiableValueProperty<?, ?>> properties = new ArrayList<>();

        for (Map<String, ?> input : inputs) {
            String fieldName = getFieldName(input);

            if (fieldName == null) {
                continue;
            }

            FieldType fieldType = getFieldType(input);

            ModifiableValueProperty<?, ?> property = switch (fieldType == null ? INPUT : fieldType) {
                case CHECKBOX -> bool(fieldName);
                case DATE_PICKER -> date(fieldName);
                case DATETIME_PICKER -> dateTime(fieldName);
                case FILE_INPUT -> fileEntry(fieldName);
                case NUMBER_INPUT -> number(fieldName);
                case SELECT -> isMultipleChoice(input) ? array(fieldName).items(string()) : string(fieldName);
                default -> string(fieldName);
            };

            properties.add(property);
        }

        return properties;
    }

    public static @Nullable String getFieldName(Map<String, ?> input) {
        Object fieldName = input.get(FIELD_NAME);

        return fieldName == null ? null : String.valueOf(fieldName);
    }

    public static @Nullable FieldType getFieldType(Map<String, ?> input) {
        Object value = input.get(FIELD_TYPE);

        if (value == null) {
            return INPUT;
        }

        try {
            int fieldType = value instanceof Number number
                ? number.intValue() : Integer.parseInt(StringUtils.trim(String.valueOf(value)));

            return FieldType.fromValue(fieldType);
        } catch (IllegalArgumentException illegalArgumentException) {
            return null;
        }
    }

    private static boolean isMultipleChoice(Map<String, ?> input) {
        String multipleChoice = String.valueOf(input.get(MULTIPLE_CHOICE));

        return Boolean.parseBoolean(multipleChoice.trim());
    }
}

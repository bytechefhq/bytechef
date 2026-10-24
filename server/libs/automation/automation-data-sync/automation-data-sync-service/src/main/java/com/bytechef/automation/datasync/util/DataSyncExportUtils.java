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

package com.bytechef.automation.datasync.util;

import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class DataSyncExportUtils {

    private static final String COMPONENT_NAME = "componentName";
    private static final String COMPONENT_VERSION = "componentVersion";
    private static final String DESCRIPTION = "description";
    private static final String ELEMENTS = "elements";
    private static final String EXPORT_VERSION = "exportVersion";
    private static final int EXPORT_VERSION_VALUE = 1;
    private static final String KIND = "kind";
    private static final String NAME = "name";
    private static final String OPERATION_NAME = "operationName";
    private static final String PARAMETERS = "parameters";
    private static final String TITLE = "title";
    private static final String TRIGGER_PARAMETERS = "triggerParameters";
    private static final String TRIGGER_TYPE = "triggerType";

    private DataSyncExportUtils() {
    }

    public static ExportedDataSync read(String json) {
        Map<String, ?> exportedDataSync;

        try {
            exportedDataSync = JsonUtils.readMap(json);
        } catch (RuntimeException runtimeException) {
            throw new IllegalArgumentException("Data Sync import is not valid JSON", runtimeException);
        }

        if (exportedDataSync == null) {
            throw new IllegalArgumentException("Data Sync import is empty");
        }

        Object exportVersion = exportedDataSync.get(EXPORT_VERSION);

        if (!(exportVersion instanceof Number number) || number.intValue() != EXPORT_VERSION_VALUE) {
            throw new IllegalArgumentException(
                "Data Sync import has unsupported " + EXPORT_VERSION + " " + exportVersion + "; expected " +
                    EXPORT_VERSION_VALUE);
        }

        String title = readString(exportedDataSync, TITLE);

        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Data Sync import carries no title");
        }

        String triggerTypeName = readString(exportedDataSync, TRIGGER_TYPE);

        if (triggerTypeName == null) {
            throw new IllegalArgumentException("Data Sync import carries no " + TRIGGER_TYPE);
        }

        TriggerType triggerType = readEnum(TriggerType.class, triggerTypeName, TRIGGER_TYPE);

        if (!(exportedDataSync.get(ELEMENTS) instanceof List<?> exportedElements)) {
            throw new IllegalArgumentException("Data Sync import carries no " + ELEMENTS + " list");
        }

        return new ExportedDataSync(
            readString(exportedDataSync, NAME), title, readString(exportedDataSync, DESCRIPTION), triggerType,
            readMap(exportedDataSync, TRIGGER_PARAMETERS), readElements(exportedElements));
    }

    public static String write(DataSync dataSync, List<DataSyncElement> elements) {
        TriggerType triggerType = dataSync.getTriggerType();

        List<Map<String, Object>> exportedElements = elements.stream()
            .sorted(Comparator.comparing(DataSyncElement::getKind))
            .map(DataSyncExportUtils::toExportedElement)
            .toList();

        Map<String, Object> exportedDataSync = new LinkedHashMap<>();

        exportedDataSync.put(EXPORT_VERSION, EXPORT_VERSION_VALUE);
        exportedDataSync.put(NAME, dataSync.getName());
        exportedDataSync.put(TITLE, dataSync.getTitle());
        exportedDataSync.put(DESCRIPTION, dataSync.getDescription());
        exportedDataSync.put(TRIGGER_TYPE, triggerType.name());
        exportedDataSync.put(TRIGGER_PARAMETERS, dataSync.getTriggerParameters());
        exportedDataSync.put(ELEMENTS, exportedElements);

        return JsonUtils.writeWithDefaultPrettyPrinter(exportedDataSync);
    }

    private static ExportedElement readElement(Map<?, ?> exportedElement) {
        String kindName = readString(exportedElement, KIND);
        String componentName = readString(exportedElement, COMPONENT_NAME);
        String operationName = readString(exportedElement, OPERATION_NAME);

        if (kindName == null || componentName == null || componentName.isBlank() || operationName == null ||
            operationName.isBlank() || !(exportedElement.get(COMPONENT_VERSION) instanceof Number number)) {

            throw new IllegalArgumentException(
                "Data Sync import carries an element without kind, componentName, componentVersion or operationName");
        }

        Kind kind = readEnum(Kind.class, kindName, KIND);
        int componentVersion = number.intValue();

        if (kind == Kind.PROCESSOR &&
            !DataSyncWorkflowUtils.isFieldMapper(componentName, componentVersion, operationName)) {

            throw new ConfigurationException(
                "The processor of a Data Sync must be dataStreamProcessor/v1/fieldMapper",
                DataSyncErrorType.PROCESSOR_NOT_FIELD_MAPPER);
        }

        return new ExportedElement(
            kind, componentName, componentVersion, operationName, readMap(exportedElement, PARAMETERS));
    }

    private static List<ExportedElement> readElements(List<?> exportedElements) {
        List<ExportedElement> elements = new ArrayList<>();
        Set<Kind> kinds = EnumSet.noneOf(Kind.class);

        for (Object exportedElement : exportedElements) {
            if (!(exportedElement instanceof Map<?, ?> exportedElementMap)) {
                throw new IllegalArgumentException(
                    "Data Sync import carries an " + ELEMENTS + " entry that is not an object");
            }

            ExportedElement element = readElement(exportedElementMap);

            if (!kinds.add(element.kind())) {
                throw new IllegalArgumentException("Data Sync import carries more than one " + element.kind());
            }

            elements.add(element);
        }

        return elements;
    }

    private static <E extends Enum<E>> E readEnum(Class<E> enumClass, String name, String key) {
        try {
            return Enum.valueOf(enumClass, name);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw new IllegalArgumentException(
                "Data Sync import carries an unknown " + key + " '" + name + "'", illegalArgumentException);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> readMap(Map<?, ?> exported, String key) {
        Object value = exported.get(key);

        if (value == null) {
            return Map.of();
        }

        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("Data Sync import carries a " + key + " that is not an object");
        }

        return (Map<String, Object>) map;
    }

    private static @Nullable String readString(Map<?, ?> exported, String key) {
        Object value = exported.get(key);

        if (value == null) {
            return null;
        }

        if (!(value instanceof String string)) {
            throw new IllegalArgumentException("Data Sync import carries a " + key + " that is not a string");
        }

        return string;
    }

    private static Map<String, Object> toExportedElement(DataSyncElement element) {
        Kind kind = element.getKind();

        Map<String, Object> exportedElement = new LinkedHashMap<>();

        exportedElement.put(KIND, kind.name());
        exportedElement.put(COMPONENT_NAME, element.getComponentName());
        exportedElement.put(COMPONENT_VERSION, element.getComponentVersion());
        exportedElement.put(OPERATION_NAME, element.getOperationName());
        exportedElement.put(PARAMETERS, element.getParameters());

        return exportedElement;
    }

    @SuppressFBWarnings("EI")
    public record ExportedDataSync(
        @Nullable String name, String title, @Nullable String description, TriggerType triggerType,
        Map<String, Object> triggerParameters, List<ExportedElement> elements) {
    }

    @SuppressFBWarnings("EI")
    public record ExportedElement(
        Kind kind, String componentName, int componentVersion, String operationName, Map<String, Object> parameters) {
    }
}

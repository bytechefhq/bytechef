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

package com.bytechef.automation.datasync.tool;

import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.MAPPINGS;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.fetchElement;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireDataSyncId;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireInput;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireText;

import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.dto.DataSyncFieldDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class SetDataSyncMappingToolCallback
    extends AbstractDataSyncToolCallback<SetDataSyncMappingToolCallback.SetDataSyncMappingInput> {

    static final String TOOL_NAME = "setDataSyncMapping";

    private static final String DESCRIPTION = """
        Set the field mapping of a Data Sync: which source field fills which destination field. The whole mapping
        is replaced, so send every pair that should stay. The source and the destination must be set first. Use
        the field names listDataSyncFields returns, or the names the user gave when the fields cannot be detected;
        a dot addresses a nested field. Only mapped fields reach the destination. An empty mappings array passes
        every source record on unchanged. Changing the operation of the source or the destination later deletes
        this mapping. When the result has unknownSourceFields or unknownDestinationFields, the mapping is saved but
        that side does not list those names: correct a misspelled name, or confirm it with the user.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "dataSyncId": {"type": "integer", "description": "Data Sync id from listDataSyncs"},
                "mappings": {
                    "type": "array",
                    "items": {
                        "type": "object",
                        "properties": {
                            "sourceField": {"type": "string"},
                            "destinationField": {"type": "string"},
                            "defaultValue": {"type": "string", "description": "Value when the source field is missing"}
                        },
                        "required": ["sourceField", "destinationField"]
                    }
                }
            },
            "required": ["dataSyncId", "mappings"]
        }""";

    private static final String DESTINATION_FIELD = "destinationField";
    private static final String SOURCE_FIELD = "sourceField";

    private static final Logger log = LoggerFactory.getLogger(SetDataSyncMappingToolCallback.class);

    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    SetDataSyncMappingToolCallback(DataSyncFacade dataSyncFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, SetDataSyncMappingInput.class);

        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(SetDataSyncMappingInput input, @Nullable ToolContext toolContext) {
        long dataSyncId = requireDataSyncId(input.dataSyncId(), dataSyncFacade, toolContext);
        List<FieldMapping> fieldMappings = requireInput(input.mappings(), MAPPINGS);

        List<Map<String, String>> mappings = toMappings(fieldMappings);

        DataSyncDTO dataSyncDTO = dataSyncFacade.getDataSync(dataSyncId);

        for (Kind kind : List.of(Kind.SOURCE, Kind.DESTINATION)) {
            Optional<DataSyncElement> element = fetchElement(dataSyncDTO, kind);

            if (element.isEmpty()) {
                throw new IllegalArgumentException(
                    "Data Sync " + dataSyncId + " has no " + kind + "; set it with setDataSyncElement first");
            }
        }

        dataSyncFacade.setDataSyncElement(
            dataSyncId, Kind.PROCESSOR, DataSyncElement.PROCESSOR_COMPONENT_NAME,
            DataSyncElement.PROCESSOR_COMPONENT_VERSION, DataSyncElement.PROCESSOR_OPERATION_NAME,
            Map.of(MAPPINGS, mappings), null);

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("dataSyncId", dataSyncId);
        result.put(MAPPINGS, mappings);

        putUnknownFields(result, "unknownSourceFields", dataSyncId, Kind.SOURCE, SOURCE_FIELD, mappings);
        putUnknownFields(result, "unknownDestinationFields", dataSyncId, Kind.DESTINATION, DESTINATION_FIELD, mappings);

        return result;
    }

    private void putUnknownFields(
        Map<String, Object> result, String resultKey, long dataSyncId, Kind kind, String fieldKey,
        List<Map<String, String>> mappings) {

        if (mappings.isEmpty()) {
            return;
        }

        Set<String> knownFields = getKnownFields(dataSyncId, kind);

        if (knownFields.isEmpty()) {
            return;
        }

        List<String> unknownFields = mappings.stream()
            .map(mapping -> mapping.get(fieldKey))
            .filter(field -> !knownFields.contains(field) &&
                !knownFields.contains(StringUtils.substringBefore(field, ".")))
            .toList();

        if (!unknownFields.isEmpty()) {
            result.put(resultKey, unknownFields);
        }
    }

    private Set<String> getKnownFields(long dataSyncId, Kind kind) {
        try {
            return dataSyncFacade.getDataSyncElementFields(dataSyncId, kind)
                .stream()
                .map(DataSyncFieldDTO::name)
                .collect(Collectors.toSet());
        } catch (RuntimeException exception) {
            log.debug("The {} fields of Data Sync {} could not be checked", kind, dataSyncId, exception);

            return Set.of();
        }
    }

    private static List<Map<String, String>> toMappings(List<FieldMapping> fieldMappings) {
        Set<String> destinationFields = new HashSet<>();
        List<Map<String, String>> mappings = new ArrayList<>();

        for (FieldMapping fieldMapping : fieldMappings) {
            FieldMapping requiredFieldMapping = requireInput(fieldMapping, "every mapping");

            String sourceField = requireText(requiredFieldMapping.sourceField(), "sourceField of every mapping");
            String destinationField = requireText(
                requiredFieldMapping.destinationField(), "destinationField of every mapping");

            if (!destinationFields.add(destinationField)) {
                throw new IllegalArgumentException(
                    "destinationField '" + destinationField + "' is mapped more than once");
            }

            String defaultValue = requiredFieldMapping.defaultValue();

            mappings.add(
                defaultValue == null
                    ? Map.of(SOURCE_FIELD, sourceField, DESTINATION_FIELD, destinationField)
                    : Map.of(
                        SOURCE_FIELD, sourceField, DESTINATION_FIELD, destinationField, "defaultValue",
                        defaultValue));
        }

        return mappings;
    }

    record FieldMapping(
        @Nullable String sourceField, @Nullable String destinationField, @Nullable String defaultValue) {
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    record SetDataSyncMappingInput(@Nullable Long dataSyncId, @Nullable List<FieldMapping> mappings) {
    }
}

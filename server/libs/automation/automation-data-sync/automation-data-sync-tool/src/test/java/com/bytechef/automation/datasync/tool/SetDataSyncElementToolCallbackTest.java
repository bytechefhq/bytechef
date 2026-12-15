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

import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.DATA_SYNC_ID;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.dataSyncDTO;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.destination;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.mapping;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.operation;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.source;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class SetDataSyncElementToolCallbackTest {

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final SetDataSyncElementToolCallback toolCallback = new SetDataSyncElementToolCallback(
        clusterElementDefinitionService, dataSyncFacade);

    @BeforeEach
    void beforeEach() {
        List<ClusterElementDefinition> sources = List.of(
            operation("csvFile", "reader", null, null), operation("postgresql", "reader", null, null));

        when(clusterElementDefinitionService.getRootClusterElementDefinitions("dataStream", 1, "SOURCE"))
            .thenReturn(sources);
    }

    @Test
    void testCallSetsTheSourceAndKeepsTheMappingOfTheSameOperation() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination(), mapping()));
        when(dataSyncFacade.setDataSyncElement(
            DATA_SYNC_ID, Kind.SOURCE, "postgresql", 1, "reader", Map.of("table", "orders"), 5L)).thenReturn(source());

        assertThat(toolCallback.call(input("SOURCE", "postgresql", "reader")))
            .contains("\"operationName\":\"reader\"", "\"connectionId\":5", "\"mappingDeleted\":false");
    }

    @Test
    void testCallRefusesAnOperationChangeThatWouldDeleteTheMapping() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination(), mapping()));

        assertThat(toolCallback.call(input("SOURCE", "csvFile", "reader")))
            .contains("error", "1 mapped field", "deleteMapping", "updateDataSyncElement");

        verify(dataSyncFacade, never()).setDataSyncElement(
            anyLong(), any(), anyString(), anyInt(), anyString(), any(), any());
    }

    @ParameterizedTest
    @CsvSource({
        "SOURCE, postgresql, 2, reader", "SOURCE, postgresql, 1, query", "DESTINATION, jsonFile, 1, writer",
        "DESTINATION, csvFile, 2, writer", "DESTINATION, csvFile, 1, appender"
    })
    void testCallRefusesEveryKindOfOperationChangeOnBothSides(
        String kind, String componentName, int componentVersion, String operationName) {

        ClusterElementDefinition operation = operation(componentName, operationName, null, null);

        when(operation.getComponentVersion()).thenReturn(componentVersion);
        when(clusterElementDefinitionService.getRootClusterElementDefinitions("dataStream", 1, kind))
            .thenReturn(List.of(operation));
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination(), mapping()));

        String input = input(kind, componentName, operationName);

        assertThat(
            toolCallback.call(
                input.replace("\"componentVersion\": 1", "\"componentVersion\": " + componentVersion)))
                    .contains("error", "1 mapped field", "deleteMapping");

        verify(dataSyncFacade, never()).setDataSyncElement(
            anyLong(), any(), anyString(), anyInt(), anyString(), any(), any());
    }

    @Test
    void testCallDeletesTheMappingWhenAllowed() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination(), mapping()));
        when(dataSyncFacade.setDataSyncElement(
            DATA_SYNC_ID, Kind.SOURCE, "csvFile", 1, "reader", Map.of("table", "orders"), 5L)).thenReturn(source());

        String input = input("SOURCE", "csvFile", "reader");

        assertThat(toolCallback.call(input.replace("\"dataSyncId\"", "\"deleteMapping\": true, \"dataSyncId\"")))
            .contains("\"mappingDeleted\":true");
    }

    @Test
    void testCallChangesTheOperationWithoutAskingWhenTheMappingIsEmpty() {
        DataSyncElement emptyMapping = mapping();

        emptyMapping.setParameters(Map.of("mappings", List.of()));

        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination(), emptyMapping));
        when(dataSyncFacade.setDataSyncElement(
            DATA_SYNC_ID, Kind.SOURCE, "csvFile", 1, "reader", Map.of("table", "orders"), 5L)).thenReturn(source());

        assertThat(toolCallback.call(input("SOURCE", "csvFile", "reader"))).contains("\"mappingDeleted\":false");
    }

    @Test
    void testCallRefusesAnUnknownOperation() {
        assertThat(toolCallback.call(input("SOURCE", "postgresql", "query")))
            .contains("postgresql/v1/query is not a SOURCE operation", "searchDataSyncOperations");

        verifyNoInteractions(dataSyncFacade);
    }

    @Test
    void testCallPointsToTheMappingToolForTheProcessor() {
        assertThat(toolCallback.call(input("PROCESSOR", "dataStreamProcessor", "fieldMapper")))
            .contains("setDataSyncMapping");

        verifyNoInteractions(dataSyncFacade);
    }

    private static String input(String kind, String componentName, String operationName) {
        return ("{\"dataSyncId\": 42, \"kind\": \"%s\", \"componentName\": \"%s\", \"componentVersion\": 1, " +
            "\"operationName\": \"%s\", \"parameters\": {\"table\": \"orders\"}, \"connectionId\": 5}")
                .formatted(kind, componentName, operationName);
    }
}

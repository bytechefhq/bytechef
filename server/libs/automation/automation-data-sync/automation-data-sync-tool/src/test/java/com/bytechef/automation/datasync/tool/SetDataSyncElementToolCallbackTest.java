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
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.operation;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.source;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncElementChangeDTO;
import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
    void testCallSetsTheSourceWithoutPermissionToDeleteTheMapping() {
        when(dataSyncFacade.setDataSyncElement(
            DATA_SYNC_ID, Kind.SOURCE, "postgresql", 1, "reader", Map.of("table", "orders"), 5L, false))
                .thenReturn(new DataSyncElementChangeDTO(source(), false));

        assertThat(toolCallback.call(input("SOURCE", "postgresql", "reader")))
            .contains("\"operationName\":\"reader\"", "\"connectionId\":5", "\"mappingDeleted\":false");
    }

    @Test
    void testCallExplainsHowToAllowADeletedMapping() {
        when(dataSyncFacade.setDataSyncElement(
            DATA_SYNC_ID, Kind.SOURCE, "csvFile", 1, "reader", Map.of("table", "orders"), 5L, false))
                .thenThrow(
                    new ConfigurationException(
                        "Changing the SOURCE operation deletes the field mapping of Data Sync 42 (1 mapped field(s))",
                        DataSyncErrorType.MAPPING_DELETION_NOT_ALLOWED));

        assertThat(toolCallback.call(input("SOURCE", "csvFile", "reader")))
            .contains("error", "1 mapped field", "deleteMapping", "updateDataSyncElement");
    }

    @Test
    void testCallPassesOtherConfigurationErrorsOn() {
        when(dataSyncFacade.setDataSyncElement(
            DATA_SYNC_ID, Kind.SOURCE, "csvFile", 1, "reader", Map.of("table", "orders"), 5L, false))
                .thenThrow(
                    new ConfigurationException(
                        "The connection belongs to another component",
                        DataSyncErrorType.CONNECTION_COMPONENT_MISMATCH));

        assertThat(toolCallback.call(input("SOURCE", "csvFile", "reader")))
            .contains("error", "The connection belongs to another component")
            .doesNotContain("deleteMapping");
    }

    @Test
    void testCallDeletesTheMappingWhenAllowed() {
        when(dataSyncFacade.setDataSyncElement(
            DATA_SYNC_ID, Kind.SOURCE, "csvFile", 1, "reader", Map.of("table", "orders"), 5L, true))
                .thenReturn(new DataSyncElementChangeDTO(source(), true));

        String input = input("SOURCE", "csvFile", "reader");

        assertThat(toolCallback.call(input.replace("\"dataSyncId\"", "\"deleteMapping\": true, \"dataSyncId\"")))
            .contains("\"mappingDeleted\":true");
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

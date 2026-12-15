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
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.PROJECT_ID;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.dataSyncDTO;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.destination;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.mapping;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.source;
import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.toolContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class GetDataSyncToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final GetDataSyncToolCallback toolCallback = new GetDataSyncToolCallback(dataSyncFacade);

    @Test
    void testCallReturnsTheElementsAndTheMapping() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination(), mapping()));

        JsonNode result = new JsonMapper().readTree(toolCallback.call("{\"dataSyncId\": 42}", toolContext()));

        JsonNode elements = result.get("elements");
        JsonNode source = elements.get(0);

        assertThat(source.get("kind")
            .asString()).isEqualTo("SOURCE");
        assertThat(source.get("connectionId")
            .asLong()).isEqualTo(5L);
        assertThat(source.at("/parameters/table")
            .asString()).isEqualTo("orders");
        assertThat(elements.get(2)
            .at("/parameters/mappings/0/destinationField")
            .asString()).isEqualTo("orderId");
        assertThat(result.get("projectId")
            .asLong()).isEqualTo(PROJECT_ID);
    }

    @Test
    void testCallRefusesADataSyncOfAnotherWorkspace() {
        DataSyncDTO dataSyncDTO = dataSyncDTO(source());

        DataSync dataSync = dataSyncDTO.dataSync();

        dataSync.setWorkspaceId(2L);

        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO);

        assertThat(toolCallback.call("{\"dataSyncId\": 42}", toolContext()))
            .contains("Data Sync 42 was not found in this workspace")
            .doesNotContain("orders");
    }

    @Test
    void testCallNeedsAWorkspace() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42}")).contains("Workspace context unavailable");
    }

    @Test
    void testCallRequiresTheId() {
        assertThat(toolCallback.call("{}", toolContext())).contains("dataSyncId is required");
    }

    @Test
    void testCallReportsMalformedInputAndHidesUnexpectedFailures() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenThrow(new IllegalStateException("jdbc:secret"));

        assertThat(toolCallback.call("not json")).contains("Invalid input");
        assertThat(toolCallback.call("null")).contains("expected a JSON object");
        assertThat(toolCallback.call("{\"dataSyncId\": 42}", toolContext()))
            .contains("getDataSync failed")
            .doesNotContain("secret");
    }
}

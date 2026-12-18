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

import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncFieldDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.component.exception.ProviderException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SetDataSyncMappingToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final SetDataSyncMappingToolCallback toolCallback = new SetDataSyncMappingToolCallback(dataSyncFacade);

    @Test
    void testCallSavesTheMappingAsTheFieldMapper() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination()));

        assertThat(toolCallback.call(input("{\"sourceField\": \"id\", \"destinationField\": \"orderId\"}")))
            .contains("orderId")
            .doesNotContain("error");

        verify(dataSyncFacade).setDataSyncElement(
            DATA_SYNC_ID, Kind.PROCESSOR, "dataStreamProcessor", 1, "fieldMapper",
            Map.of("mappings", List.of(Map.of("sourceField", "id", "destinationField", "orderId"))), null);
    }

    @Test
    void testCallKeepsADefaultValue() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination()));

        toolCallback.call(
            input("{\"sourceField\": \"id\", \"destinationField\": \"orderId\", \"defaultValue\": \"none\"}"));

        verify(dataSyncFacade).setDataSyncElement(
            DATA_SYNC_ID, Kind.PROCESSOR, "dataStreamProcessor", 1, "fieldMapper",
            Map.of(
                "mappings",
                List.of(Map.of("sourceField", "id", "destinationField", "orderId", "defaultValue", "none"))),
            null);
    }

    @Test
    void testCallWarnsAboutFieldsThatDoNotExist() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination()));
        when(dataSyncFacade.getDataSyncElementFields(DATA_SYNC_ID, Kind.SOURCE))
            .thenReturn(List.of(new DataSyncFieldDTO("email", null), new DataSyncFieldDTO("address", null)));
        when(dataSyncFacade.getDataSyncElementFields(DATA_SYNC_ID, Kind.DESTINATION))
            .thenReturn(List.of(new DataSyncFieldDTO("mail", null), new DataSyncFieldDTO("city", null)));

        assertThat(
            toolCallback.call(
                input(
                    "{\"sourceField\": \"Emial\", \"destinationField\": \"mail\"}, " +
                        "{\"sourceField\": \"address.city\", \"destinationField\": \"town\"}")))
                            .contains(
                                "\"unknownSourceFields\":[\"Emial\"]", "\"unknownDestinationFields\":[\"town\"]");
    }

    @Test
    void testCallDoesNotWarnWhenTheFieldsAreKnownOrCannotBeListed() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination()));
        when(dataSyncFacade.getDataSyncElementFields(DATA_SYNC_ID, Kind.SOURCE))
            .thenThrow(new ProviderException(503, "down"));
        when(dataSyncFacade.getDataSyncElementFields(DATA_SYNC_ID, Kind.DESTINATION)).thenReturn(List.of());

        assertThat(toolCallback.call(input("{\"sourceField\": \"id\", \"destinationField\": \"orderId\"}")))
            .contains("orderId")
            .doesNotContain("unknown", "error");
    }

    @Test
    void testCallAcceptsAnEmptyMapping() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source(), destination()));

        toolCallback.call(input(""));

        verify(dataSyncFacade).setDataSyncElement(
            DATA_SYNC_ID, Kind.PROCESSOR, "dataStreamProcessor", 1, "fieldMapper", Map.of("mappings", List.of()),
            null);
    }

    @Test
    void testCallRequiresBothSidesFirst() {
        when(dataSyncFacade.getDataSync(DATA_SYNC_ID)).thenReturn(dataSyncDTO(source()));

        assertThat(toolCallback.call(input("{\"sourceField\": \"id\", \"destinationField\": \"orderId\"}")))
            .contains("has no DESTINATION");

        verify(dataSyncFacade, never()).setDataSyncElement(
            anyLong(), any(), anyString(), anyInt(), anyString(), any(), any());
    }

    @Test
    void testCallRefusesAnIncompletePairAndADuplicateDestination() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42}")).contains("mappings is required");
        assertThat(toolCallback.call(input("{\"sourceField\": \"id\"}")))
            .contains("destinationField of every mapping is required");
        assertThat(toolCallback.call(input("null"))).contains("every mapping is required");
        assertThat(
            toolCallback.call(
                input(
                    "{\"sourceField\": \"id\", \"destinationField\": \"a\"}, " +
                        "{\"sourceField\": \"no\", \"destinationField\": \"a\"}")))
                            .contains("'a' is mapped more than once");

        verifyNoInteractions(dataSyncFacade);
    }

    private static String input(String mappings) {
        return "{\"dataSyncId\": 42, \"mappings\": [" + mappings + "]}";
    }
}

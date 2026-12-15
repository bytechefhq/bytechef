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
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncFieldDTO;
import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ConfigurationException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class ListDataSyncFieldsToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final ListDataSyncFieldsToolCallback toolCallback = new ListDataSyncFieldsToolCallback(dataSyncFacade);

    @Test
    void testCallReturnsTheFieldsOfTheRequestedSide() {
        when(dataSyncFacade.getDataSyncElementFields(DATA_SYNC_ID, Kind.DESTINATION))
            .thenReturn(List.of(new DataSyncFieldDTO("order_id", "Order id")));

        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"kind\": \"DESTINATION\"}"))
            .isEqualTo("[{\"name\":\"order_id\",\"label\":\"Order id\"}]");
    }

    @Test
    void testCallReportsAMissingSide() {
        when(dataSyncFacade.getDataSyncElementFields(DATA_SYNC_ID, Kind.SOURCE)).thenThrow(
            new ConfigurationException("Data Sync 'Orders' has no source.", DataSyncErrorType.SOURCE_MISSING));

        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"kind\": \"SOURCE\"}")).contains("has no source.");
    }

    @Test
    void testCallExplainsWhatToDoWhenTheSystemCannotBeRead() {
        when(dataSyncFacade.getDataSyncElementFields(DATA_SYNC_ID, Kind.SOURCE))
            .thenThrow(
                new ConfigurationException(
                    new IllegalStateException("password=secret"), DataSyncErrorType.SOURCE_MISSING))
            .thenThrow(new ProviderException(500, "token=secret"));

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThat(toolCallback.call("{\"dataSyncId\": 42, \"kind\": \"SOURCE\"}"))
                .contains("The SOURCE fields could not be read", "ask the user for the field names")
                .doesNotContain("secret");
        }
    }

    @ParameterizedTest
    @CsvSource({
        "401, reconnect", "403, reconnect", "404, does not exist", "429, try again later", "503, try again later"
    })
    void testCallGivesTheAdviceThatFitsTheFailure(int statusCode, String advice) {
        when(dataSyncFacade.getDataSyncElementFields(DATA_SYNC_ID, Kind.SOURCE))
            .thenThrow(new ProviderException(statusCode, "token=secret"))
            .thenThrow(
                new ConfigurationException(
                    new ProviderException(statusCode, "token=secret"), DataSyncErrorType.SOURCE_MISSING));

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThat(toolCallback.call("{\"dataSyncId\": 42, \"kind\": \"SOURCE\"}"))
                .contains("The SOURCE fields could not be read", advice)
                .doesNotContain("secret");
        }
    }

    @Test
    void testCallRefusesTheProcessor() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"kind\": \"PROCESSOR\"}"))
            .contains("kind must be SOURCE or DESTINATION");

        verifyNoInteractions(dataSyncFacade);
    }
}

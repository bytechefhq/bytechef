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

package com.bytechef.platform.data.table.file.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileColumn;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
class DataTableFileServiceTest {

    @Test
    void testCheckUploadReadsNoFilesWhenSpaceIsUnlimited() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.DataTable dataTableProperties = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File fileProperties = dataTableProperties.getFile();

        fileProperties.setMaxSizeBytes(1);
        fileProperties.setMaxTotalSizeBytes(0);

        DataTableFileColumnRepository dataTableFileColumnRepository = mock(DataTableFileColumnRepository.class);
        DataTableFileRepository dataTableFileRepository = mock(DataTableFileRepository.class);

        when(dataTableFileColumnRepository.findByDataTableIdAndEnvironmentIdAndColumnName(1, 0, "photo"))
            .thenReturn(Optional.of(mock(DataTableFileColumn.class)));

        DataTableFileService dataTableFileService = new DataTableFileServiceImpl(
            mock(ApplicationEventPublisher.class), applicationProperties, dataTableFileColumnRepository,
            dataTableFileRepository, mock(DataTableRepository.class));

        dataTableFileService.checkUpload(new DataTableFileUploadRequest(1, 0, "photo", "cat.png", 7, 9));

        verifyNoInteractions(dataTableFileRepository);
    }
}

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

package com.bytechef.platform.data.table.configuration.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileColumn;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileState;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class DataTableFileMigrationIntTest {

    private static final long ENVIRONMENT_ID = 0;
    private static final long WORKSPACE_ID = 1;

    @Autowired
    private DataTableFileColumnRepository dataTableFileColumnRepository;

    @Autowired
    private DataTableFileRepository dataTableFileRepository;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long dataTableId;

    @BeforeEach
    void beforeEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);

        dataTableId = dataTableService.createTable(
            WORKSPACE_ID, "products", null, List.of(new ColumnSpec("title", ColumnType.STRING)), ENVIRONMENT_ID);
    }

    @AfterEach
    void afterEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);
    }

    @Test
    void testDeletingATableRemovesItsFileColumnsAndKeepsItsFiles() {
        dataTableService.addColumn(dataTableId, new ColumnSpec("photo", ColumnType.FILE), ENVIRONMENT_ID);

        DataTableFile dataTableFile = dataTableFileRepository.save(createDataTableFile("upload-1", "storage-1"));

        assertThat(dataTableFileColumnRepository.findAllByDataTableIdAndEnvironmentId(dataTableId, ENVIRONMENT_ID))
            .extracting(DataTableFileColumn::getColumnName)
            .containsExactly("photo");

        jdbcTemplate.update("DELETE FROM data_table WHERE id = ?", dataTableId);

        assertThat(dataTableFileColumnRepository.findAll()).isEmpty();
        assertThat(dataTableFileRepository.findAll()).containsExactly(dataTableFile);
    }

    @Test
    void testASecondEqualUploadIdIsRefused() {
        dataTableFileRepository.save(createDataTableFile("upload-1", "storage-1"));

        assertThatThrownBy(() -> dataTableFileRepository.save(createDataTableFile("upload-1", "storage-2")))
            .isInstanceOf(DuplicateKeyException.class)
            .hasMessageContaining("uk_data_table_file_upload_id");
    }

    @Test
    void testASecondEqualStorageNameIsRefused() {
        dataTableFileRepository.save(createDataTableFile("upload-1", "storage-1"));

        assertThatThrownBy(() -> dataTableFileRepository.save(createDataTableFile("upload-2", "storage-1")))
            .isInstanceOf(DuplicateKeyException.class)
            .hasMessageContaining("uk_data_table_file_storage_name");
    }

    @Test
    void testASavedFileIsReadBack() {
        DataTableFile dataTableFile = createDataTableFile("upload-1", "storage-1");

        dataTableFile.setState(DataTableFileState.ATTACHED);

        dataTableFile = dataTableFileRepository.save(dataTableFile);

        DataTableFile savedDataTableFile = dataTableFileRepository.findById(dataTableFile.getId())
            .orElseThrow();

        assertThat(savedDataTableFile.getDataTableId()).isEqualTo(dataTableId);
        assertThat(savedDataTableFile.getEnvironmentId()).isEqualTo(ENVIRONMENT_ID);
        assertThat(savedDataTableFile.getColumnName()).isEqualTo("photo");
        assertThat(savedDataTableFile.getName()).isEqualTo("cat.png");
        assertThat(savedDataTableFile.getMimeType()).isEqualTo("image/png");
        assertThat(savedDataTableFile.getSizeBytes()).isEqualTo(5_000_000_000L);
        assertThat(savedDataTableFile.isPicture()).isTrue();
        assertThat(savedDataTableFile.getState()).isEqualTo(DataTableFileState.ATTACHED);
        assertThat(savedDataTableFile.getUploadId()).isEqualTo("upload-1");
        assertThat(savedDataTableFile.getStorageName()).isEqualTo("storage-1");
        assertThat(savedDataTableFile.getUploadedBy()).isEqualTo(7);
        assertThat(savedDataTableFile.getAppInstanceId()).isEqualTo(9);
        assertThat(savedDataTableFile.getCreatedDate()).isNotNull();
        assertThat(savedDataTableFile.getCreatedBy()).isNotBlank();
        assertThat(savedDataTableFile.toString())
            .contains("cat.png")
            .doesNotContain("upload-1", "storage-1");
        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT state FROM data_table_file WHERE id = ?", Integer.class, dataTableFile.getId()))
                    .isEqualTo(1);
    }

    private DataTableFile createDataTableFile(String uploadId, String storageName) {
        DataTableFile dataTableFile = new DataTableFile();

        dataTableFile.setAppInstanceId(9);
        dataTableFile.setColumnName("photo");
        dataTableFile.setDataTableId(dataTableId);
        dataTableFile.setEnvironmentId(ENVIRONMENT_ID);
        dataTableFile.setMimeType("image/png");
        dataTableFile.setName("cat.png");
        dataTableFile.setPicture(true);
        dataTableFile.setSizeBytes(5_000_000_000L);
        dataTableFile.setState(DataTableFileState.WAITING);
        dataTableFile.setStorageName(storageName);
        dataTableFile.setUploadId(uploadId);
        dataTableFile.setUploadedBy(7);

        return dataTableFile;
    }
}

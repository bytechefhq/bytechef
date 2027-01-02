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

package com.bytechef.platform.data.table.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.exception.DataTableColumnException;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
abstract class AbstractDataTableFileCsvIntTest {

    private static final long APP_INSTANCE_ID = 9;
    private static final byte[] CONTENT = "content".getBytes(StandardCharsets.UTF_8);
    private static final long ENVIRONMENT_ID = 0;
    private static final long UPLOADED_BY = 7;
    private static final long WORKSPACE_ID = 1;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long productsId;

    @BeforeEach
    void beforeEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);

        productsId = dataTableService.createTable(
            WORKSPACE_ID, "products", null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)),
            ENVIRONMENT_ID);
    }

    @AfterEach
    void afterEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);
    }

    @Test
    void testExportWritesFileNames() {
        insertRow("Plum", "photo.jpg");
        dataTableRowService.insertRow(productsId, Map.of("title", "Pear"), ENVIRONMENT_ID);
        insertRow("6\", red", "a, \"b\".jpg");
        insertRow("=1+1", "=1+1.jpg");
        insertRow("Fig", "first\nsecond.jpg");

        assertThat(dataTableRowService.exportCsv(productsId, ENVIRONMENT_ID)).isEqualToNormalizingNewlines(
            """
                external_id,title,photo
                ,Plum,photo.jpg
                ,Pear,
                ,"6"", red","a, ""b"".jpg"
                ,=1+1,=1+1.jpg
                ,Fig,"first
                second.jpg"
                """);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "title,photo\nFig,photo.jpg\n", "title,photo\nFig,\n", "title,PHOTO\n", "photo\nphoto.jpg\n",
        "title, photo \nFig,photo.jpg\n", "\"title\",\"photo\"\nFig,photo.jpg\n"
    })
    void testImportRefusesFileColumn(String csv) {
        insertRow("Plum", "photo.jpg");

        List<DataTableRow> dataTableRows = listRows();

        assertThatThrownBy(() -> dataTableRowService.importCsv(productsId, csv, ENVIRONMENT_ID))
            .isInstanceOfSatisfying(
                DataTableColumnException.class,
                dataTableColumnException -> assertThat(dataTableColumnException.getColumnName()).isEqualTo("photo"))
            .hasMessage("Column 'photo' holds files and cannot be imported. Remove it from the CSV");

        assertThat(listRows()).isEqualTo(dataTableRows);
    }

    @Test
    void testImportWithoutFileColumn() {
        assertThat(dataTableRowService.importCsv(productsId, "title\nFig\nPlum\n", ENVIRONMENT_ID)).isEqualTo(2);

        assertThat(listRows()).hasSize(2)
            .allSatisfy(dataTableRow -> assertThat(dataTableRow.values()).containsEntry("photo", null))
            .extracting(dataTableRow -> dataTableRow.values()
                .get("title"))
            .containsExactly("Fig", "Plum");
    }

    private void insertRow(String title, String fileName) {
        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                productsId, ENVIRONMENT_ID, "photo", fileName, "image/jpeg", true, UPLOADED_BY, APP_INSTANCE_ID),
            CONTENT);

        dataTableRowService.insertRow(
            productsId,
            Map.of(
                "title", title, "photo",
                new DataTableFileUpload(dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID)),
            ENVIRONMENT_ID);
    }

    private List<DataTableRow> listRows() {
        return dataTableRowService.listRows(productsId, 10, 0, ENVIRONMENT_ID);
    }
}

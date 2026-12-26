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
import static org.awaitility.Awaitility.await;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTableIntTestConfiguration.class, properties = "bytechef.file-storage.provider=JDBC")
abstract class AbstractDataTableFileDatabaseStorageIntTest {

    private static final long APP_INSTANCE_ID = 9;
    private static final long ENVIRONMENT_ID = 0;
    private static final int MAX_SIZE_BYTES = 10 * 1024 * 1024;
    private static final long UPLOADED_BY = 7;
    private static final String URL_PREFIX = "base64://";

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileRepository dataTableFileRepository;

    @Autowired
    private DataTableFileService dataTableFileService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @BeforeEach
    void beforeEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);
    }

    @AfterEach
    void afterEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);
    }

    @Test
    void testAFileOfTheDefaultLimitIsStoredClaimedAndRemoved() {
        long dataTableId = dataTableService.createTable(
            1L, "products", null, List.of(new ColumnSpec("title", ColumnType.STRING)), ENVIRONMENT_ID);

        dataTableService.addColumn(dataTableId, new ColumnSpec("photo", ColumnType.FILE), ENVIRONMENT_ID);

        byte[] content = new byte[MAX_SIZE_BYTES];

        Arrays.fill(content, (byte) 'x');

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                dataTableId, ENVIRONMENT_ID, "photo", "cat.png", "image/png", true, UPLOADED_BY, APP_INSTANCE_ID),
            content);

        String storageUrl = jdbcTemplate.queryForObject("SELECT storage_url FROM data_table_file", String.class);

        assertThat(storageUrl).startsWith(URL_PREFIX);

        Base64.Decoder decoder = Base64.getDecoder();

        assertThat(Arrays.equals(decoder.decode(storageUrl.substring(URL_PREFIX.length())), content)).isTrue();

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        Long fileId = transactionTemplate.execute(status -> dataTableFileService.claimUpload(
            new DataTableFileUpload(dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID), dataTableId,
            ENVIRONMENT_ID, "photo"));

        dataTableFileService.markFilesDeleted(dataTableId, ENVIRONMENT_ID, List.of(fileId));

        await().untilAsserted(() -> assertThat(dataTableFileRepository.count()).isZero());
    }
}

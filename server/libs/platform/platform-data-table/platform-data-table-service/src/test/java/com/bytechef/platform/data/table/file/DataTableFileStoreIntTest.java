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

import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileState;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * @author Ivica Cardic
 */
@Import(PostgreSQLContainerConfiguration.class)
class DataTableFileStoreIntTest extends AbstractDataTableFileStoreIntTest {

    @Test
    void testExpiryWhileTwoUploadsAreSaved() {
        String lowerUploadId = storeExpiredUpload();
        String higherUploadId = storeExpiredUpload();

        assertThat(getIdByUploadId(lowerUploadId)).isLessThan(getIdByUploadId(higherUploadId));

        Instant now = Instant.now();

        Instant createdBefore = now.minus(Duration.ofHours(24));

        assertRefused(
            () -> transactionTemplate.executeWithoutResult(status -> {
                claimUpload(higherUploadId, "photo");

                assertThat(
                    CompletableFuture.runAsync(() -> dataTableFileService.markExpiredUploadsDeleted(createdBefore)))
                        .succeedsWithin(Duration.ofSeconds(10));

                claimUpload(lowerUploadId, "photo");
            }),
            DataTableErrorType.FILE_UPLOAD_NOT_FOUND, "The file is no longer there. Please choose it again.");

        assertThat(getState(lowerUploadId)).isEqualTo(DataTableFileState.DELETED);
        assertThat(getState(higherUploadId)).isEqualTo(DataTableFileState.WAITING);
    }

    @Test
    void testUploadDoesNotWaitForASave() {
        List<String> uploadIds = storeUploads(10);

        transactionTemplate.executeWithoutResult(status -> {
            claimUpload(uploadIds.getFirst(), "photo");

            assertThat(CompletableFuture.supplyAsync(() -> storeUpload("photo")))
                .succeedsWithin(Duration.ofSeconds(10));
        });

        assertThat(getState(uploadIds.getFirst())).isEqualTo(DataTableFileState.ATTACHED);
        assertThat(getState(uploadIds.get(1))).isEqualTo(DataTableFileState.WAITING);
        assertThat(readContent(getFile(getIdByUploadId(uploadIds.getFirst())))).isEqualTo(CONTENT);
    }

    @Test
    void testExpiryAndSaveWhileAnUploadRemovesTheOldest() {
        List<String> uploadIds = storeUploads(10);

        Instant now = Instant.now();

        for (String uploadId : uploadIds.subList(0, 2)) {
            setCreatedDate(getIdByUploadId(uploadId), now.minus(Duration.ofHours(25)));
        }

        CompletableFuture<Long> claimCompletableFuture = new CompletableFuture<>();

        transactionTemplate.executeWithoutResult(status -> {
            dataTableFileService.addWaitingFile(createNewFile(), CONTENT.length);

            claimCompletableFuture.completeAsync(() -> claimUpload(uploadIds.getFirst(), "photo"));

            assertThat(
                CompletableFuture.runAsync(
                    () -> dataTableFileService.markExpiredUploadsDeleted(now.minus(Duration.ofHours(24)))))
                        .succeedsWithin(Duration.ofSeconds(10));
            assertThat(getState(uploadIds.get(1))).isEqualTo(DataTableFileState.DELETED);
        });

        assertThat(claimCompletableFuture)
            .failsWithin(Duration.ofSeconds(10))
            .withThrowableOfType(ExecutionException.class)
            .withMessageContaining("The file is no longer there. Please choose it again.");
        assertThat(getState(uploadIds.get(2))).isEqualTo(DataTableFileState.WAITING);
    }

    private DataTableFileState getState(String uploadId) {
        DataTableFile dataTableFile = getFile(getIdByUploadId(uploadId));

        return dataTableFile.getState();
    }

    private String storeExpiredUpload() {
        DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

        String uploadId = dataTableStoredUpload.uploadId();
        Instant now = Instant.now();

        setCreatedDate(getIdByUploadId(uploadId), now.minus(Duration.ofHours(25)));

        return uploadId;
    }
}

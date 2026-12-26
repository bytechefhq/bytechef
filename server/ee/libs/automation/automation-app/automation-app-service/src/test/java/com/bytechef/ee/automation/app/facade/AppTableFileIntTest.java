/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.assertRefused;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.assertRefusedWithExactMessage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.dto.AppFileUploadDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableRows;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import javax.imageio.ImageIO;
import javax.sql.DataSource;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.Mockito;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Timeout(120)
class AppTableFileIntTest extends AppTableIntTestSupport {

    private static final byte[] CONTENT = "some text".getBytes(StandardCharsets.UTF_8);
    private static final String KEY = "photos";
    private static final String UPLOAD_NOT_FOUND_MESSAGE = "The file is no longer there. Please choose it again.";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private FilesystemFileStorageService filesystemFileStorageService;

    private long photosTableId;

    @BeforeEach
    void beforeEach() {
        appInstanceId = insertAppInstance("photos-app", AppHostingTarget.BYTECHEF);
        photosTableId = createPhotosTable();

        confirmPhotos(appInstanceId, KEY, photosTableId, AppDataTableOperation.values());
        authenticateAs(appInstanceId, USER_A_ID);
    }

    @AfterEach
    void afterEach() {
        Mockito.reset(filesystemFileStorageService);

        setMaxFileSizeBytes(AppIntTestConfiguration.MAX_DATA_TABLE_FILE_SIZE_BYTES);

        jdbcTemplate.update("DELETE FROM data_table_file");
    }

    @Test
    void testUploadIsSavedWithANewRow() throws IOException {
        byte[] picture = newPicture();

        AppFileUploadDTO appFileUpload = upload("photo", "my photo.png", picture);

        assertThat(appFileUpload.name()).isEqualTo("my photo.png");
        assertThat(appFileUpload.size()).isEqualTo(picture.length);
        assertThat(appFileUpload.type()).isEqualTo("image/png");
        assertThat(appFileUpload.isPicture()).isTrue();

        Map<String, Object> row = insert(appFileUpload);

        Map<String, Object> photo = getPhoto(row);

        assertThat(photo).containsOnlyKeys("id", "name", "size", "type", "isPicture")
            .containsEntry("name", "my photo.png")
            .containsEntry("size", (long) picture.length)
            .containsEntry("type", "image/png")
            .containsEntry("isPicture", true);
        assertThat(listRows()).containsExactly(row);
        assertThat(readContent(photo)).isEqualTo(picture);
    }

    @Test
    void testUploadIsSavedWithAChangedRow() {
        long rowId = getId(insert(upload()));

        Map<String, Object> row = appTableExecutionFacade.update(
            KEY, null, rowId, Map.of("photo", toValue(upload("photo", "other.txt", CONTENT))));

        Map<String, Object> photo = getPhoto(row);

        assertThat(photo).containsEntry("name", "other.txt")
            .containsEntry("size", (long) CONTENT.length)
            .containsEntry("type", "text/plain")
            .containsEntry("isPicture", false);
        assertThat(listRows()).containsExactly(row);

        assertThat(appTableExecutionFacade.update(KEY, null, rowId, Map.of("photo", photo, "title", "Kept")))
            .containsEntry("photo", photo)
            .containsEntry("title", "Kept");
        assertThat(readContent(photo)).isEqualTo(CONTENT);

        Map<String, Object> emptyValues = new HashMap<>();

        emptyValues.put("photo", null);

        assertThat(appTableExecutionFacade.update(KEY, null, rowId, emptyValues)).containsEntry("photo", null);
        assertThat(listRows()).singleElement()
            .satisfies(listedRow -> assertThat(listedRow).containsEntry("photo", null));
        assertThat(fetchContent(photo)).isNull();
    }

    @Test
    void testOnlyAnUploadOrNothingIsAcceptedForANewRow() {
        Map<String, Object> photo = getPhoto(insert(upload()));

        for (Object value : List.of(photo, "photo.png", 5, Map.of("uploadId", 5))) {
            assertRefusedWithExactMessage(
                () -> appTableExecutionFacade.insert(KEY, null, Map.of("photo", value)),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
                "Column 'photo' accepts only an uploaded file or nothing");
        }

        assertThat(listRows()).hasSize(1);
    }

    @Test
    void testUploadIsUsedOnlyOnce() {
        AppFileUploadDTO appFileUpload = upload();

        long rowId = getId(insert(appFileUpload));

        assertUploadNotFound(appFileUpload);
        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.update(KEY, null, rowId, Map.of("photo", toValue(appFileUpload))),
            AppErrorType.APP_FILE_UPLOAD_NOT_FOUND, UPLOAD_NOT_FOUND_MESSAGE);
        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.insert(
                KEY, null, Map.of("photo", Map.of("uploadId", "8a4f3f0e-0000-0000-0000-000000000000"))),
            AppErrorType.APP_FILE_UPLOAD_NOT_FOUND, UPLOAD_NOT_FOUND_MESSAGE);

        assertThat(listRows()).hasSize(1);
    }

    @Test
    void testUploadOfAnotherPersonIsRefused() {
        AppFileUploadDTO appFileUpload = upload();

        authenticateAs(appInstanceId, USER_B_ID);

        assertUploadNotFound(appFileUpload);

        authenticateAs(appInstanceId, USER_A_ID);

        assertThat(getPhoto(insert(appFileUpload))).isNotEmpty();
    }

    @Test
    void testAVisitorOfAStandaloneAppHasNoUpload() {
        appInstanceId = insertAppInstance("standalone-app", AppHostingTarget.SELF_HOSTED);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        jdbcTemplate.update(
            "UPDATE app SET kind = ? WHERE id = ?", AppKind.STANDALONE.ordinal(), appInstance.getAppId());

        confirmPhotos(appInstanceId, KEY, photosTableId, AppDataTableOperation.values());
        authenticateAs(appInstanceId, USER_A_ID);

        AppFileUploadDTO appFileUpload = appTableExecutionFacade.uploadFile(
            KEY, AppTableRows.ALL, "photo", "photo.txt", OptionalLong.empty(), new ByteArrayInputStream(CONTENT));

        authenticateAs(appInstanceId, null);

        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.uploadFile(
                KEY, AppTableRows.ALL, "photo", "photo.txt", OptionalLong.empty(), newUnreadableStream()),
            AppErrorType.APP_USER_REQUIRED, "The data table 'photos' needs a signed-in person.");

        Map<String, Object> values = Map.of("photo", toValue(appFileUpload));

        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.insert(KEY, AppTableRows.ALL, values),
            AppErrorType.APP_FILE_UPLOAD_NOT_FOUND, UPLOAD_NOT_FOUND_MESSAGE);

        assertThat(countFiles()).isEqualTo(1);

        authenticateAs(appInstanceId, USER_A_ID);

        assertThat(getPhoto(appTableExecutionFacade.insert(KEY, AppTableRows.ALL, values))).isNotEmpty();
    }

    @Test
    void testUploadOfAnotherInstanceIsRefused() {
        AppFileUploadDTO appFileUpload = upload();

        long otherAppInstanceId = insertAppInstance("other-app", AppHostingTarget.BYTECHEF);

        confirmPhotos(otherAppInstanceId, KEY, photosTableId, AppDataTableOperation.values());
        authenticateAs(otherAppInstanceId, USER_A_ID);

        assertUploadNotFound(appFileUpload);
    }

    @Test
    void testUploadForAnotherTableOrColumnIsRefused() {
        AppFileUploadDTO appFileUpload = upload();

        confirmPhotos(appInstanceId, "receipts", createPhotosTable(), AppDataTableOperation.values());

        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.insert("receipts", null, Map.of("photo", toValue(appFileUpload))),
            AppErrorType.APP_FILE_UPLOAD_NOT_FOUND, UPLOAD_NOT_FOUND_MESSAGE);
        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("receipt", toValue(appFileUpload))),
            AppErrorType.APP_FILE_UPLOAD_NOT_FOUND, UPLOAD_NOT_FOUND_MESSAGE);

        assertThat(listRows()).isEmpty();
        assertThat(getPhoto(insert(appFileUpload))).isNotEmpty();
    }

    @Test
    void testUploadOfDevelopmentIsRefusedInProduction() {
        DataTable dataTable = dataTableService.getDataTable(photosTableId);

        dataTableService.createTable(
            WORKSPACE_ID, dataTable.getName(), null, List.of(getPhotoColumns()), OTHER_ENVIRONMENT_ID);

        try {
            AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

            AppInstance developmentAppInstance = newAppTestFixture().insertAppInstance(
                appInstance.getAppId(), Environment.DEVELOPMENT, AppHostingTarget.BYTECHEF);

            long developmentAppInstanceId = Objects.requireNonNull(developmentAppInstance.getId());

            confirmPhotos(developmentAppInstanceId, KEY, photosTableId, AppDataTableOperation.values());
            authenticateInDevelopmentAs(developmentAppInstance);

            AppFileUploadDTO appFileUpload = upload();

            assertThat(getPhoto(insert(upload()))).isNotEmpty();

            authenticateAs(appInstanceId, USER_A_ID);

            assertUploadNotFound(appFileUpload);

            jdbcTemplate.update("UPDATE data_table_file SET app_instance_id = ?", appInstanceId);

            assertUploadNotFound(appFileUpload);

            jdbcTemplate.update("UPDATE data_table_file SET environment_id = ?", ENVIRONMENT_ID);

            assertThat(getPhoto(insert(appFileUpload))).isNotEmpty();
        } finally {
            dataTableService.dropTable(photosTableId, OTHER_ENVIRONMENT_ID);
        }
    }

    @Test
    void testExpiredUploadIsRefused() {
        AppFileUploadDTO appFileUpload = upload();

        assertThat(cleanUpEveryUpload()).isEqualTo(1);

        assertUploadNotFound(appFileUpload);
    }

    @Test
    void testTheOldestOfElevenUploadsIsRefused() {
        List<AppFileUploadDTO> appFileUploads = new ArrayList<>();

        for (int index = 0; index < 11; index++) {
            appFileUploads.add(upload());
        }

        assertUploadNotFound(appFileUploads.getFirst());
        assertThat(getPhoto(insert(appFileUploads.get(1)))).isNotEmpty();
        assertThat(getPhoto(insert(appFileUploads.getLast()))).isNotEmpty();
    }

    @Test
    void testTwoTabsSaveTheSameUpload() throws Exception {
        AppFileUploadDTO appFileUpload = upload();

        CountDownLatch savedLatch = new CountDownLatch(1);
        CountDownLatch commitLatch = new CountDownLatch(1);

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<?> firstSave = executorService.submit(() -> {
                authenticateAs(appInstanceId, USER_A_ID);

                inTransaction(() -> {
                    insert(appFileUpload, "First");

                    savedLatch.countDown();

                    await(commitLatch);
                });
            });

            try {
                await(savedLatch);

                Future<Throwable> secondSave = executorService.submit(() -> {
                    authenticateAs(appInstanceId, USER_A_ID);

                    return catchThrowable(() -> insert(appFileUpload, "Second"));
                });

                waitUntilASessionWaitsForALock();

                assertThat(secondSave.isDone()).isFalse();

                commitLatch.countDown();

                firstSave.get(30, TimeUnit.SECONDS);

                Throwable throwable = secondSave.get(30, TimeUnit.SECONDS);

                assertRefusedWithExactMessage(() -> {
                    throw throwable;
                }, AppErrorType.APP_FILE_UPLOAD_NOT_FOUND, UPLOAD_NOT_FOUND_MESSAGE);
            } finally {
                commitLatch.countDown();
            }
        }

        assertThat(listRows()).extracting(row -> row.get("title"))
            .containsExactly("First");
    }

    @Test
    void testFailedSaveGivesTheUploadBack() {
        AppFileUploadDTO appFileUpload = upload();

        Map<String, Object> values = Map.of("photo", toValue(appFileUpload), "title", "a\u0000b");

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, values), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        Map<String, Object> row = appTableExecutionFacade.insert(KEY, null, Map.of("title", "Empty"));

        assertRefused(
            () -> appTableExecutionFacade.update(KEY, null, getId(row), values),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        assertThat(listRows()).containsExactly(row);

        Map<String, Object> changedRow = appTableExecutionFacade.update(
            KEY, null, getId(row), Map.of("photo", toValue(appFileUpload)));

        assertThat(readContent(getPhoto(changedRow))).isEqualTo(CONTENT);
    }

    @Test
    void testExpiryDuringASave() throws Exception {
        AppFileUploadDTO appFileUpload = upload();

        CountDownLatch savedLatch = new CountDownLatch(1);
        CountDownLatch commitLatch = new CountDownLatch(1);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<?> save = executorService.submit(() -> {
                authenticateAs(appInstanceId, USER_A_ID);

                inTransaction(() -> {
                    insert(appFileUpload);

                    savedLatch.countDown();

                    await(commitLatch);
                });
            });

            try {
                await(savedLatch);

                assertThat(cleanUpEveryUpload()).isZero();
            } finally {
                commitLatch.countDown();
            }

            save.get(30, TimeUnit.SECONDS);
        }

        assertThat(cleanUpEveryUpload()).isZero();
        assertThat(listRows()).singleElement()
            .satisfies(row -> assertThat(readContent(getPhoto(row))).isEqualTo(CONTENT));
    }

    @Test
    void testUploadHoldsNoConnection() throws Exception {
        CountDownLatch readingLatch = new CountDownLatch(1);
        CountDownLatch readLatch = new CountDownLatch(1);
        CountDownLatch storingLatch = new CountDownLatch(1);
        CountDownLatch storeLatch = new CountDownLatch(1);

        doAnswer(invocation -> {
            storingLatch.countDown();

            await(storeLatch);

            return invocation.callRealMethod();
        }).when(filesystemFileStorageService)
            .storeFileContent(anyString(), anyString(), any(byte[].class), anyBoolean());

        InputStream inputStream = new ByteArrayInputStream(CONTENT) {

            @Override
            public synchronized int read(byte[] bytes, int offset, int length) {
                readingLatch.countDown();

                await(readLatch);

                return super.read(bytes, offset, length);
            }
        };

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<AppFileUploadDTO> upload = executorService.submit(() -> {
                authenticateAs(appInstanceId, USER_A_ID);

                return appTableExecutionFacade.uploadFile(KEY, null, "photo", "photo.txt", OptionalLong.empty(),
                    inputStream);
            });

            try {
                await(readingLatch);

                assertThat(getActiveConnectionCount()).isZero();

                readLatch.countDown();

                await(storingLatch);

                assertThat(getActiveConnectionCount()).isZero();
            } finally {
                readLatch.countDown();
                storeLatch.countDown();
            }

            AppFileUploadDTO appFileUpload = upload.get(30, TimeUnit.SECONDS);

            assertThat(appFileUpload.size()).isEqualTo(CONTENT.length);
        }
    }

    @Test
    void testUploadIsRefusedForAColumnThatHoldsNoFilesOrIsNotListed() {
        confirmTable(
            appInstanceId, newBinding(KEY, photosTableId, AppDataTableOperation.values()),
            Map.of("title", ColumnType.STRING, "photo", ColumnType.FILE));

        assertUploadRefused(
            "title", AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'title' does not hold files");
        assertUploadRefused(
            "receipt", AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'receipt' is not a column of the data table");
        assertUploadRefused(
            "missing", AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'missing' is not a column of the data table");

        assertThat(countFiles()).isZero();
    }

    @Test
    void testUploadIsRefusedWithoutAnOperationThatWritesTheColumn() {
        for (AppDataTableOperation operation : List.of(AppDataTableOperation.READ, AppDataTableOperation.DELETE)) {
            confirmPhotos(appInstanceId, KEY, photosTableId, operation);

            assertUploadRefused(
                "photo", AppErrorType.APP_OPERATION_NOT_ALLOWED, "The app may not upload files for 'photo'");
        }

        confirmTable(
            appInstanceId,
            new AppDataTableBindingDTO(
                KEY, photosTableId, Set.of(AppDataTableOperation.values()), null, List.of("title"), Map.of()));

        assertUploadRefused(
            "photo", AppErrorType.APP_OPERATION_NOT_ALLOWED, "The app may not upload files for 'photo'");

        for (AppDataTableOperation operation : List.of(AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE)) {
            confirmPhotos(appInstanceId, KEY, photosTableId, operation);

            assertThat(upload()).isNotNull();
        }
    }

    @Test
    void testUploadIsRefusedAsAnInsertIs() {
        assertUploadAndInsertRefusedAlike("missing");

        appDataTableService.getConfirmedRows(appInstanceId)
            .forEach(
                appDataTable -> appDataTableService.withdraw(appInstanceId, KEY, appDataTable.getNeedHash()));

        assertUploadAndInsertRefusedAlike(KEY);

        confirmPhotos(appInstanceId, KEY, photosTableId, AppDataTableOperation.values());

        dataTableService.removeColumn(photosTableId, "amount", ENVIRONMENT_ID);

        assertUploadAndInsertRefusedAlike(KEY);

        dataTableService.dropTable(photosTableId, ENVIRONMENT_ID);
        createdDataTableIds.clear();

        assertUploadAndInsertRefusedAlike(KEY);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        appInstanceService.updateEnabled(appInstanceId, false);

        assertUploadAndInsertRefusedAlike(KEY);

        appInstanceService.updateEnabled(appInstanceId, true);
        jdbcTemplate.update(
            "UPDATE app SET status = ? WHERE id = ?", AppStatus.SUSPENDED.ordinal(), appInstance.getAppId());

        assertUploadAndInsertRefusedAlike(KEY);
    }

    @Test
    void testTheLimitCountsTheBytesThatCome() {
        setMaxFileSizeBytes(CONTENT.length);

        for (OptionalLong announcedLength : List.of(
            OptionalLong.empty(), OptionalLong.of(-1), OptionalLong.of(1), OptionalLong.of(CONTENT.length))) {

            assertThat(uploadAnnouncedAs(announcedLength, CONTENT)).isNotNull();
        }

        byte[] longContent = new byte[CONTENT.length + 1];

        for (OptionalLong announcedLength : List.of(
            OptionalLong.empty(), OptionalLong.of(-1), OptionalLong.of(1), OptionalLong.of(longContent.length))) {

            assertRefusedWithExactMessage(
                () -> uploadAnnouncedAs(announcedLength, longContent), AppErrorType.APP_FILE_TOO_LARGE,
                "The file is larger than 9 bytes");
        }

        assertRefusedWithExactMessage(
            () -> uploadAnnouncedAs(OptionalLong.empty(), new byte[0]), AppErrorType.APP_FILE_EMPTY,
            "The file is empty");
        assertRefusedWithExactMessage(
            () -> upload("photo", "n".repeat(256), CONTENT), AppErrorType.APP_FILE_NAME_INVALID,
            "The name of the file is longer than 255 characters");

        setMaxFileSizeBytes(0);

        assertUploadRefused("photo", AppErrorType.APP_FILE_TOO_LARGE, "Files cannot be uploaded on this server");

        assertThat(countFiles()).isEqualTo(4);
    }

    @Test
    void testUploadIsRefusedWhenTheStorageFails() {
        doThrow(new IllegalStateException("secret of the storage")).when(filesystemFileStorageService)
            .storeFileContent(anyString(), anyString(), any(byte[].class), anyBoolean());

        List<ILoggingEvent> loggingEvents = captureLog(
            () -> assertThatExceptionOfType(ConfigurationException.class).isThrownBy(this::upload)
                .withMessage("The file could not be stored")
                .withNoCause()
                .extracting(ConfigurationException::getErrorKey)
                .isEqualTo(AppErrorType.APP_FILE_NOT_STORED.getErrorKey()));

        assertThat(toTexts(loggingEvents)).isNotEmpty()
            .noneMatch(text -> text.contains("secret of the storage"));
        assertThat(captureRecordedEvents()).singleElement()
            .satisfies(event -> assertThat(event.errorMessage()).isEqualTo("The file could not be stored"));
    }

    @Test
    void testEveryUploadIsRecordedOnceWithoutItsId() {
        List<String> uploadIds = new ArrayList<>();

        List<ILoggingEvent> loggingEvents = captureLog(() -> {
            AppFileUploadDTO savedAppFileUpload = upload();
            AppFileUploadDTO otherAppFileUpload = upload();

            assertRefused(() -> upload("title", "photo.txt", CONTENT), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

            insert(savedAppFileUpload);

            assertUploadNotFound(savedAppFileUpload);
            assertRefused(
                () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", toValue(otherAppFileUpload))),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
            assertRefused(
                () -> appTableExecutionFacade.insert(
                    KEY, null, Map.of("photo", toValue(otherAppFileUpload), "title", "a\u0000b")),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
            assertRefused(
                () -> appTableExecutionFacade.insert(
                    KEY, null, Map.of("photo", Map.of("uploadId", otherAppFileUpload.uploadId(), "name", "a"))),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

            authenticateAs(appInstanceId, USER_B_ID);

            assertUploadNotFound(otherAppFileUpload);

            uploadIds.add(savedAppFileUpload.uploadId());
            uploadIds.add(otherAppFileUpload.uploadId());
        });

        List<ExternalInvocationEvent> events = captureRecordedEvents();

        assertThat(events).filteredOn(event -> "UPLOAD".equals(event.operationName()))
            .extracting(ExternalInvocationEvent::status, ExternalInvocationEvent::errorMessage)
            .containsExactly(
                tuple(ExternalInvocationStatus.SUCCESS, null),
                tuple(ExternalInvocationStatus.SUCCESS, null),
                tuple(ExternalInvocationStatus.ERROR, "'title' does not hold files"));

        List<String> texts = new ArrayList<>(toTexts(loggingEvents));

        assertThat(texts).isNotEmpty();

        for (ExternalInvocationEvent event : events) {
            texts.add(String.valueOf(event));
        }

        assertThat(texts).noneMatch(text -> uploadIds.stream()
            .anyMatch(text::contains));
    }

    private void assertUploadAndInsertRefusedAlike(String key) {
        Throwable insertThrowable = catchThrowable(
            () -> appTableExecutionFacade.insert(key, null, Map.of("title", "Desk")));
        Throwable uploadThrowable = catchThrowable(
            () -> appTableExecutionFacade.uploadFile(key, null, "photo", "photo.txt", OptionalLong.of(9),
                newUnreadableStream()));

        assertThat(insertThrowable).isNotNull();
        assertThat(uploadThrowable).hasSameClassAs(insertThrowable)
            .hasMessage(insertThrowable.getMessage());

        if (insertThrowable instanceof ConfigurationException insertException) {
            assertThat(((ConfigurationException) uploadThrowable).getErrorKey())
                .isEqualTo(insertException.getErrorKey());
        }
    }

    private void assertUploadNotFound(AppFileUploadDTO appFileUpload) {
        assertRefusedWithExactMessage(
            () -> insert(appFileUpload), AppErrorType.APP_FILE_UPLOAD_NOT_FOUND, UPLOAD_NOT_FOUND_MESSAGE);
    }

    private void assertUploadRefused(String columnName, AppErrorType appErrorType, String message) {
        ThrowingCallable call = () -> appTableExecutionFacade.uploadFile(
            KEY, null, columnName, "photo.txt", OptionalLong.of(CONTENT.length), newUnreadableStream());

        assertRefusedWithExactMessage(call, appErrorType, message);
    }

    private void authenticateInDevelopmentAs(AppInstance appInstance) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new TestingAuthenticationToken(
                new AppPrincipal(
                    TENANT_ID, appInstance.getAppId(), Objects.requireNonNull(appInstance.getId()), WORKSPACE_ID,
                    Environment.DEVELOPMENT, new AppUser(USER_A_ID, "user")),
                null));
    }

    private static void await(CountDownLatch countDownLatch) {
        try {
            assertThat(countDownLatch.await(30, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }

    private static List<ILoggingEvent> captureLog(Runnable runnable) {
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        Logger rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        Logger logger = (Logger) LoggerFactory.getLogger("com.bytechef");

        Level level = logger.getLevel();

        listAppender.start();
        logger.setLevel(Level.DEBUG);
        rootLogger.addAppender(listAppender);

        try {
            runnable.run();
        } finally {
            rootLogger.detachAppender(listAppender);
            logger.setLevel(level);
        }

        return listAppender.list;
    }

    private int cleanUpEveryUpload() {
        Instant now = Instant.now();

        return dataTableFileFacade.cleanUpFiles(now.plus(Duration.ofDays(1)));
    }

    private void confirmPhotos(
        long targetAppInstanceId, String key, long dataTableId, AppDataTableOperation... operations) {

        confirmTable(targetAppInstanceId, newBinding(key, dataTableId, operations));
    }

    private long countFiles() {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT count(*) FROM data_table_file", Long.class));
    }

    private long createPhotosTable() {
        return createDataTable(WORKSPACE_ID, getPhotoColumns());
    }

    private byte @Nullable [] fetchContent(Map<String, Object> photo) {
        DataTableFileInfo dataTableFileInfo = new DataTableFileInfo(
            (long) photo.get("id"), String.valueOf(photo.get("name")), String.valueOf(photo.get("type")),
            (long) photo.get("size"), (boolean) photo.get("isPicture"));

        return dataTableFileFacade.fetchFileContent(photosTableId, ENVIRONMENT_ID, dataTableFileInfo)
            .map(DataTableFileContent::content)
            .orElse(null);
    }

    private int getActiveConnectionCount() throws SQLException {
        HikariDataSource hikariDataSource = dataSource.unwrap(HikariDataSource.class);

        HikariPoolMXBean hikariPoolMXBean = hikariDataSource.getHikariPoolMXBean();

        return hikariPoolMXBean.getActiveConnections();
    }

    private static long getId(Map<String, Object> row) {
        return (long) row.get("id");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getPhoto(Map<String, Object> row) {
        return (Map<String, Object>) row.get("photo");
    }

    private static ColumnSpec[] getPhotoColumns() {
        return new ColumnSpec[] {
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.NUMBER),
            new ColumnSpec("photo", ColumnType.FILE), new ColumnSpec("receipt", ColumnType.FILE)
        };
    }

    private void inTransaction(Runnable runnable) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(status -> runnable.run());
    }

    private Map<String, Object> insert(AppFileUploadDTO appFileUpload) {
        return insert(appFileUpload, "Desk");
    }

    private Map<String, Object> insert(AppFileUploadDTO appFileUpload, String title) {
        return appTableExecutionFacade.insert(KEY, null, Map.of("title", title, "photo", toValue(appFileUpload)));
    }

    private List<Map<String, Object>> listRows() {
        AppTablePageDTO page = appTableExecutionFacade.list(KEY, null, new AppTableQueryDTO(null, null, 100, 0));

        return page.rows();
    }

    private static AppDataTableBindingDTO newBinding(
        String key, long dataTableId, AppDataTableOperation... operations) {

        return new AppDataTableBindingDTO(
            key, dataTableId, Set.of(operations), null, List.of("title", "photo", "receipt"), Map.of());
    }

    private static byte[] newPicture() throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", byteArrayOutputStream);

        return byteArrayOutputStream.toByteArray();
    }

    private static InputStream newUnreadableStream() {
        return new InputStream() {

            @Override
            public int read() {
                throw new AssertionError("The body was read");
            }
        };
    }

    private byte[] readContent(Map<String, Object> photo) {
        return Objects.requireNonNull(fetchContent(photo));
    }

    private void setMaxFileSizeBytes(long maxFileSizeBytes) {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File file = dataTable.getFile();

        file.setMaxSizeBytes(maxFileSizeBytes);
    }

    private static List<String> toTexts(List<ILoggingEvent> loggingEvents) {
        List<String> texts = new ArrayList<>();

        for (ILoggingEvent loggingEvent : loggingEvents) {
            texts.add(loggingEvent.getFormattedMessage());

            IThrowableProxy throwableProxy = loggingEvent.getThrowableProxy();

            if (throwableProxy != null) {
                texts.add(ThrowableProxyUtil.asString(throwableProxy));
            }
        }

        return texts;
    }

    private static Map<String, Object> toValue(AppFileUploadDTO appFileUpload) {
        return Map.of("uploadId", appFileUpload.uploadId());
    }

    private AppFileUploadDTO upload() {
        return upload("photo", "photo.txt", CONTENT);
    }

    private AppFileUploadDTO upload(String columnName, String name, byte[] content) {
        return appTableExecutionFacade.uploadFile(
            KEY, null, columnName, name, OptionalLong.of(content.length), new ByteArrayInputStream(content));
    }

    private AppFileUploadDTO uploadAnnouncedAs(OptionalLong announcedLength, byte[] content) {
        return appTableExecutionFacade.uploadFile(
            KEY, null, "photo", "photo.txt", announcedLength, new ByteArrayInputStream(content));
    }

    private void waitUntilASessionWaitsForALock() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        long waitingSessionCount = 0;

        while (waitingSessionCount == 0) {
            assertThat(System.nanoTime() - deadline)
                .as("No session waits for a lock")
                .isNegative();

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));

            waitingSessionCount = Objects.requireNonNull(
                jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND " +
                        "wait_event_type = 'Lock' AND cardinality(pg_blocking_pids(pid)) > 0",
                    Long.class));
        }
    }
}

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
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
import com.bytechef.ee.automation.app.table.AppFilePurpose;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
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
import java.util.function.Consumer;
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
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Timeout(120)
class AppTableFileIntTest extends AppTableIntTestSupport {

    private static final byte[] CONTENT = "some text".getBytes(StandardCharsets.UTF_8);
    private static final String FILE_NOT_FOUND_MESSAGE = "The file does not exist";
    private static final String KEY = "photos";
    private static final byte[] OTHER_CONTENT = "another text".getBytes(StandardCharsets.UTF_8);
    private static final String OWN_KEY = "own";
    private static final String UPLOAD_NOT_FOUND_MESSAGE = "The file is no longer there. Please choose it again.";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileService dataTableFileService;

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
        Mockito.reset(
            filesystemFileStorageService, AopTestUtils.<DataTableFileService>getUltimateTargetObject(
                dataTableFileService));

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
        useStandaloneApp();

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
        createDevelopmentPhotosTable();

        try {
            authenticateInDevelopmentAs(insertDevelopmentAppInstance());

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
        whenTheTableCannotBeReached(this::assertUploadAndInsertRefusedAlike);
    }

    @Test
    void testAFileIsRefusedAsTheRowsAre() {
        whenTheTableCannotBeReached(this::assertFileAndRowsRefusedAlike);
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

    @Test
    void testGetFileGivesTheSameAnswerForForeignMissingAndEmpty() {
        createOwnPhotosTable();

        long foreignRowId = insertOwnRowWithFile();

        assertThat(appTableExecutionFacade.getFile(OWN_KEY, null, foreignRowId, "photo", null)
            .content()).isEqualTo(CONTENT);

        authenticateAs(appInstanceId, USER_B_ID);

        long emptyRowId = insertOwnRow(Map.of("title", "Empty"));

        Mockito.reset(externalInvocationRecorder, filesystemFileStorageService);

        doThrow(new IllegalStateException("secret of the storage")).when(filesystemFileStorageService)
            .readFileToBytes(anyString(), any(FileEntry.class));

        List<List<String>> logs = new ArrayList<>();

        for (long rowId : new long[] {
            foreignRowId, emptyRowId, emptyRowId + 1000, 0, -1, Long.MAX_VALUE, Long.MIN_VALUE
        }) {
            logs.add(
                toTexts(
                    captureLog(
                        () -> assertThatExceptionOfType(ConfigurationException.class)
                            .isThrownBy(() -> appTableExecutionFacade.getFile(OWN_KEY, null, rowId, "photo", null))
                            .withMessage(FILE_NOT_FOUND_MESSAGE)
                            .withNoCause()
                            .extracting(ConfigurationException::getErrorKey)
                            .isEqualTo(AppErrorType.APP_FILE_NOT_FOUND.getErrorKey()))));
        }

        assertThat(logs.getFirst()).isNotEmpty();
        assertThat(Set.copyOf(logs)).hasSize(1);
        assertThat(captureRecordedEvents()).hasSize(logs.size())
            .allSatisfy(event -> {
                assertThat(event.operationName()).isEqualTo("READ_FILE");
                assertThat(event.status()).isEqualTo(ExternalInvocationStatus.ERROR);
                assertThat(event.errorMessage()).isEqualTo(FILE_NOT_FOUND_MESSAGE);
            })
            .usingRecursiveFieldByFieldElementComparatorIgnoringFields("durationMs")
            .containsOnly(captureRecordedEvents().getFirst());

        verify(filesystemFileStorageService, never()).readFileToBytes(anyString(), any(FileEntry.class));
    }

    @Test
    void testARefusedUpdateOfAForeignOrMissingRowKeepsTheUpload() {
        createOwnPhotosTable();

        long foreignRowId = insertOwnRowWithFile();

        authenticateAs(appInstanceId, USER_B_ID);

        Map<String, Object> values = Map.of("photo", toValue(uploadOwn(OTHER_CONTENT)));

        for (long rowId : new long[] {
            foreignRowId, foreignRowId + 1000
        }) {
            assertRefusedWithExactMessage(
                () -> appTableExecutionFacade.update(OWN_KEY, null, rowId, values),
                AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND,
                "No row %s in the data table 'own'".formatted(rowId));
        }

        authenticateAs(appInstanceId, USER_A_ID);

        assertThat(getOwnFile(foreignRowId).content()).isEqualTo(CONTENT);

        authenticateAs(appInstanceId, USER_B_ID);

        long rowId = insertOwnRow(Map.of("title", "Empty"));

        appTableExecutionFacade.update(OWN_KEY, null, rowId, values);

        assertThat(getOwnFile(rowId).content()).isEqualTo(OTHER_CONTENT);
    }

    @Test
    void testFileFollowsTheOwnerOfItsRow() {
        long dataTableId = createOwnPhotosTable();

        long rowId = insertOwnRowWithFile();

        dataTableRowService.updateRow(dataTableId, rowId, Map.of("requester", USER_B_ID), ENVIRONMENT_ID);

        assertFileNotFound(OWN_KEY, rowId);

        authenticateAs(appInstanceId, USER_B_ID);

        DataTableFileContent dataTableFileContent = appTableExecutionFacade.getFile(
            OWN_KEY, null, rowId, "photo", null);

        assertThat(dataTableFileContent.content()).isEqualTo(CONTENT);
    }

    @Test
    void testAFileIsRefusedAsTheRowsAreWithoutAUsableOwnerColumn() {
        long dataTableId = createOwnPhotosTable();

        long rowId = insertOwnRowWithFile();

        dataTableService.removeColumn(dataTableId, "requester", ENVIRONMENT_ID);

        assertOwnFileUnavailable(rowId);

        dataTableService.addColumn(dataTableId, new ColumnSpec("requester", ColumnType.BOOLEAN), ENVIRONMENT_ID);

        assertOwnFileUnavailable(rowId);
    }

    @Test
    void testAnOwnerColumnOfAnotherTypeStillDecidesWhoReadsAFile() {
        long dataTableId = createOwnPhotosTable();

        long rowId = insertOwnRowWithFile();

        dataTableService.removeColumn(dataTableId, "requester", ENVIRONMENT_ID);
        dataTableService.addColumn(dataTableId, new ColumnSpec("requester", ColumnType.STRING), ENVIRONMENT_ID);

        assertFileNotFound(OWN_KEY, rowId);

        dataTableRowService.updateRow(
            dataTableId, rowId, Map.of("requester", String.valueOf(USER_B_ID)), ENVIRONMENT_ID);

        assertFileNotFound(OWN_KEY, rowId);

        authenticateAs(appInstanceId, USER_B_ID);

        DataTableFileContent dataTableFileContent = appTableExecutionFacade.getFile(
            OWN_KEY, null, rowId, "photo", null);

        assertThat(dataTableFileContent.content()).isEqualTo(CONTENT);
    }

    @Test
    void testFileReplacedAfterItsRowWasHandedOverIsNotGiven() {
        long dataTableId = createOwnPhotosTable();

        long rowId = insertOwnRowWithFile();

        whenFilesAreRead(() -> handOverWithAnotherFile(dataTableId, rowId));

        assertFileNotFound(OWN_KEY, rowId);

        authenticateAs(appInstanceId, USER_B_ID);

        assertThat(appTableExecutionFacade.getFile(OWN_KEY, null, rowId, "photo", null)
            .content()).isEqualTo(OTHER_CONTENT);
    }

    @Test
    void testListShowsNoFileReplacedAfterItsRowWasHandedOver() {
        long dataTableId = createOwnPhotosTable();

        long rowId = insertOwnRowWithFile();

        whenFilesAreRead(() -> handOverWithAnotherFile(dataTableId, rowId));

        AppTablePageDTO appTablePage = appTableExecutionFacade.list(
            OWN_KEY, null, new AppTableQueryDTO(null, null, 100, 0));

        assertThat(appTablePage.rows()).singleElement()
            .satisfies(row -> assertThat(row).containsEntry("photo", null));
    }

    @Test
    void testVisitorReadsFilesOfATableWithoutOwner() {
        useStandaloneApp();
        createOwnPhotosTable();

        AppFileUploadDTO appFileUpload = appTableExecutionFacade.uploadFile(
            KEY, AppTableRows.ALL, "photo", "photo.txt", OptionalLong.empty(), new ByteArrayInputStream(CONTENT));

        long rowId = getId(
            appTableExecutionFacade.insert(KEY, AppTableRows.ALL, Map.of("photo", toValue(appFileUpload))));

        assertRefusedAlike(
            () -> appTableExecutionFacade.getFile(OWN_KEY, AppTableRows.ALL, rowId, "photo", null),
            () -> appTableExecutionFacade.list(
                OWN_KEY, AppTableRows.ALL, new AppTableQueryDTO(null, null, 100, 0)));

        authenticateAs(appInstanceId, null);

        DataTableFileContent dataTableFileContent = appTableExecutionFacade.getFile(
            KEY, AppTableRows.ALL, rowId, "photo", null);

        DataTableFileInfo dataTableFileInfo = dataTableFileContent.file();

        assertThat(dataTableFileInfo.name()).isEqualTo("photo.txt");
        assertThat(dataTableFileInfo.mimeType()).isEqualTo("text/plain");
        assertThat(dataTableFileInfo.sizeBytes()).isEqualTo(CONTENT.length);
        assertThat(dataTableFileInfo.picture()).isFalse();
        assertThat(dataTableFileContent.content()).isEqualTo(CONTENT);

        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.getFile(OWN_KEY, AppTableRows.OWN, rowId, "photo", null),
            AppErrorType.APP_USER_REQUIRED, "The data table 'own' needs a signed-in person.");
    }

    @Test
    void testAFileIsRefusedForAColumnThatHoldsNoFilesOrIsNotListed() {
        confirmTable(
            appInstanceId, newBinding(KEY, photosTableId, AppDataTableOperation.values()),
            Map.of("title", ColumnType.STRING, "photo", ColumnType.FILE));

        assertFileRefused("title", AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'title' does not hold files");
        assertFileRefused(
            "receipt", AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'receipt' is not a column of the data table");
        assertFileRefused(
            "missing", AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'missing' is not a column of the data table");
    }

    @Test
    void testAFileIsRefusedWithoutTheOperationRead() {
        long rowId = getId(insert(upload()));

        confirmPhotos(
            appInstanceId, KEY, photosTableId, AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE,
            AppDataTableOperation.DELETE);

        assertRefusedWithExactMessage(
            () -> getFile(rowId), AppErrorType.APP_OPERATION_NOT_ALLOWED,
            "The app may not use the operation READ on the data table 'photos'");
    }

    @Test
    void testAFileOfDevelopmentIsNotFoundInProduction() {
        createDevelopmentPhotosTable();

        try {
            authenticateInDevelopmentAs(insertDevelopmentAppInstance());

            long rowId = getId(insert(upload()));

            assertThat(getFile(rowId).content()).isEqualTo(CONTENT);

            authenticateAs(appInstanceId, USER_A_ID);

            assertFileNotFound(KEY, rowId);

            long productionRowId = getId(appTableExecutionFacade.insert(KEY, null, Map.of("title", "Desk")));

            assertThat(productionRowId).isEqualTo(rowId);
            assertFileNotFound(KEY, rowId);
        } finally {
            dataTableService.dropTable(photosTableId, OTHER_ENVIRONMENT_ID);
        }
    }

    @Test
    void testReplacedDuringTheRead() {
        long rowId = getId(insert(upload()));

        doAnswer(invocation -> {
            Object content = invocation.callRealMethod();

            replaceFile(rowId);

            return content;
        }).doCallRealMethod()
            .when(filesystemFileStorageService)
            .readFileToBytes(anyString(), any(FileEntry.class));

        DataTableFileContent dataTableFileContent = getFile(rowId);

        assertThat(dataTableFileContent.content()).isEqualTo(CONTENT);
        assertThat(dataTableFileContent.file()
            .name()).isEqualTo("photo.txt");

        DataTableFileContent newDataTableFileContent = getFile(rowId);

        assertThat(newDataTableFileContent.content()).isEqualTo(OTHER_CONTENT);
        assertThat(newDataTableFileContent.file()
            .name()).isEqualTo("other.txt");
    }

    @Test
    void testReplacedOrDeletedDuringAReadThatFails() {
        long rowId = getId(insert(upload()));

        for (Runnable change : List.<Runnable>of(
            () -> replaceFile(rowId), () -> appTableExecutionFacade.delete(KEY, null, rowId))) {

            doAnswer(invocation -> {
                change.run();

                throw new IllegalStateException("secret of the storage");
            }).when(filesystemFileStorageService)
                .readFileToBytes(anyString(), any(FileEntry.class));

            List<ILoggingEvent> loggingEvents = captureLog(() -> assertFileNotFound(KEY, rowId));

            assertThat(loggingEvents).extracting(ILoggingEvent::getLevel)
                .isNotEmpty()
                .doesNotContain(Level.ERROR);
            assertThat(toTexts(loggingEvents)).noneMatch(text -> text.contains("secret of the storage"));
        }
    }

    @Test
    void testStorageFailure() {
        long rowId = getId(insert(upload()));

        Map<String, Object> storedFile = jdbcTemplate.queryForMap(
            "SELECT storage_name, storage_url FROM data_table_file");

        String storageName = String.valueOf(storedFile.get("storage_name"));
        String storageUrl = String.valueOf(storedFile.get("storage_url"));

        doThrow(new IllegalStateException("secret of the storage " + storageName + " " + storageUrl))
            .when(filesystemFileStorageService)
            .readFileToBytes(anyString(), any(FileEntry.class));

        List<ILoggingEvent> loggingEvents = captureLog(
            () -> assertThatExceptionOfType(ConfigurationException.class).isThrownBy(() -> getFile(rowId))
                .withMessage("The file could not be read")
                .withNoCause()
                .extracting(ConfigurationException::getErrorKey)
                .isEqualTo(AppErrorType.APP_FILE_NOT_READ.getErrorKey()));

        List<ExternalInvocationEvent> events = getFileReadEvents();

        assertThat(events).singleElement()
            .satisfies(event -> assertThat(event.errorMessage()).isEqualTo("The file could not be read"));

        List<String> texts = new ArrayList<>(toTexts(loggingEvents));

        assertThat(texts).isNotEmpty();

        texts.add(String.valueOf(events));

        assertThat(texts).noneMatch(
            text -> text.contains("secret of the storage") || text.contains(storageName) ||
                text.contains(storageUrl));
    }

    @Test
    void testAReadHoldsNoConnection() throws Exception {
        long rowId = getId(insert(upload()));

        CountDownLatch readingLatch = new CountDownLatch(1);
        CountDownLatch readLatch = new CountDownLatch(1);

        doAnswer(invocation -> {
            readingLatch.countDown();

            await(readLatch);

            return invocation.callRealMethod();
        }).when(filesystemFileStorageService)
            .readFileToBytes(anyString(), any(FileEntry.class));

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<DataTableFileContent> read = executorService.submit(() -> {
                authenticateAs(appInstanceId, USER_A_ID);

                return getFile(rowId);
            });

            try {
                await(readingLatch);

                assertThat(getActiveConnectionCount()).isZero();
            } finally {
                readLatch.countDown();
            }

            DataTableFileContent dataTableFileContent = read.get(30, TimeUnit.SECONDS);

            assertThat(dataTableFileContent.content()).isEqualTo(CONTENT);
        }
    }

    @Test
    void testEveryReadIsRecordedUnlessItOnlyShowsTheFile() {
        long rowId = getId(insert(upload()));

        assertThat(appTableExecutionFacade.getFile(KEY, null, rowId, "photo", AppFilePurpose.SHOW)).isNotNull();
        assertThat(getFileReadEvents()).isEmpty();

        assertThat(appTableExecutionFacade.getFile(KEY, null, rowId, "photo", AppFilePurpose.SAVE)).isNotNull();
        assertThat(appTableExecutionFacade.getFile(KEY, null, rowId, "photo", null)).isNotNull();

        assertRefused(
            () -> appTableExecutionFacade.getFile(KEY, null, rowId, "receipt", AppFilePurpose.SHOW),
            AppErrorType.APP_FILE_NOT_FOUND);
        assertRefused(
            () -> appTableExecutionFacade.getFile(KEY, null, rowId, "title", AppFilePurpose.SHOW),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        assertThat(getFileReadEvents())
            .extracting(ExternalInvocationEvent::status, ExternalInvocationEvent::errorMessage)
            .containsExactly(
                tuple(ExternalInvocationStatus.SUCCESS, null), tuple(ExternalInvocationStatus.SUCCESS, null),
                tuple(ExternalInvocationStatus.ERROR, FILE_NOT_FOUND_MESSAGE),
                tuple(ExternalInvocationStatus.ERROR, "'title' does not hold files"));
    }

    private void assertFileAndRowsRefusedAlike(String key) {
        assertRefusedAlike(
            () -> appTableExecutionFacade.getFile(key, null, 1, "photo", null),
            () -> appTableExecutionFacade.list(key, null, new AppTableQueryDTO(null, null, 100, 0)));
    }

    private void assertFileNotFound(String key, long rowId) {
        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.getFile(key, null, rowId, "photo", null), AppErrorType.APP_FILE_NOT_FOUND,
            FILE_NOT_FOUND_MESSAGE);
    }

    private void assertFileRefused(String columnName, AppErrorType appErrorType, String message) {
        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.getFile(KEY, null, 1, columnName, null), appErrorType, message);
    }

    private void assertOwnFileUnavailable(long rowId) {
        assertRefused(
            () -> appTableExecutionFacade.getFile(OWN_KEY, null, rowId, "photo", null),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        assertRefusedAlike(
            () -> appTableExecutionFacade.getFile(OWN_KEY, null, rowId, "photo", null),
            () -> appTableExecutionFacade.list(OWN_KEY, null, new AppTableQueryDTO(null, null, 100, 0)));
    }

    private static void assertRefusedAlike(ThrowingCallable fileCall, ThrowingCallable rowCall) {
        Throwable rowThrowable = catchThrowable(rowCall);
        Throwable fileThrowable = catchThrowable(fileCall);

        assertThat(rowThrowable).isNotNull();
        assertThat(fileThrowable).hasSameClassAs(rowThrowable)
            .hasMessage(rowThrowable.getMessage());

        if (rowThrowable instanceof ConfigurationException rowException) {
            assertThat(((ConfigurationException) fileThrowable).getErrorKey()).isEqualTo(rowException.getErrorKey());
        }
    }

    private void assertUploadAndInsertRefusedAlike(String key) {
        assertRefusedAlike(
            () -> appTableExecutionFacade.uploadFile(key, null, "photo", "photo.txt", OptionalLong.of(9),
                newUnreadableStream()),
            () -> appTableExecutionFacade.insert(key, null, Map.of("title", "Desk")));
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

    private void createDevelopmentPhotosTable() {
        DataTable dataTable = dataTableService.getDataTable(photosTableId);

        dataTableService.createTable(
            WORKSPACE_ID, dataTable.getName(), null, List.of(getPhotoColumns()), OTHER_ENVIRONMENT_ID);
    }

    private long createOwnPhotosTable() {
        long dataTableId = createDataTable(
            WORKSPACE_ID, new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE),
            new ColumnSpec("requester", ColumnType.NUMBER));

        confirmTable(
            appInstanceId,
            new AppDataTableBindingDTO(
                OWN_KEY, dataTableId, Set.of(AppDataTableOperation.values()), "requester", List.of("title", "photo"),
                Map.of()),
            Map.of("title", ColumnType.STRING, "photo", ColumnType.FILE));

        return dataTableId;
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

    private DataTableFileContent getFile(long rowId) {
        return appTableExecutionFacade.getFile(KEY, null, rowId, "photo", AppFilePurpose.SAVE);
    }

    private int getActiveConnectionCount() throws SQLException {
        HikariDataSource hikariDataSource = dataSource.unwrap(HikariDataSource.class);

        HikariPoolMXBean hikariPoolMXBean = hikariDataSource.getHikariPoolMXBean();

        return hikariPoolMXBean.getActiveConnections();
    }

    private List<ExternalInvocationEvent> getFileReadEvents() {
        return captureRecordedEvents().stream()
            .filter(event -> "READ_FILE".equals(event.operationName()))
            .toList();
    }

    private DataTableFileContent getOwnFile(long rowId) {
        return appTableExecutionFacade.getFile(OWN_KEY, null, rowId, "photo", null);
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

    private AppInstance insertDevelopmentAppInstance() {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppInstance developmentAppInstance = newAppTestFixture().insertAppInstance(
            appInstance.getAppId(), Environment.DEVELOPMENT, AppHostingTarget.BYTECHEF);

        confirmPhotos(
            Objects.requireNonNull(developmentAppInstance.getId()), KEY, photosTableId,
            AppDataTableOperation.values());

        return developmentAppInstance;
    }

    private void handOverWithAnotherFile(long dataTableId, long rowId) {
        AppFileUploadDTO appFileUpload = appTableExecutionFacade.uploadFile(
            OWN_KEY, null, "photo", "other.txt", OptionalLong.empty(), new ByteArrayInputStream(OTHER_CONTENT));

        appTableExecutionFacade.update(OWN_KEY, null, rowId, Map.of("photo", toValue(appFileUpload)));
        dataTableRowService.updateRow(dataTableId, rowId, Map.of("requester", USER_B_ID), ENVIRONMENT_ID);
        jdbcTemplate.update("DELETE FROM data_table_file WHERE name = 'photo.txt'");
    }

    private long insertOwnRow(Map<String, Object> values) {
        return getId(appTableExecutionFacade.insert(OWN_KEY, null, values));
    }

    private long insertOwnRowWithFile() {
        return insertOwnRow(Map.of("photo", toValue(uploadOwn(CONTENT))));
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

    private void replaceFile(long rowId) {
        appTableExecutionFacade.update(
            KEY, null, rowId, Map.of("photo", toValue(upload("photo", "other.txt", OTHER_CONTENT))));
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

    private AppFileUploadDTO uploadOwn(byte[] content) {
        return appTableExecutionFacade.uploadFile(
            OWN_KEY, null, "photo", "photo.txt", OptionalLong.empty(), new ByteArrayInputStream(content));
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

    private void useStandaloneApp() {
        appInstanceId = insertAppInstance("standalone-app", AppHostingTarget.SELF_HOSTED);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        jdbcTemplate.update(
            "UPDATE app SET kind = ? WHERE id = ?", AppKind.STANDALONE.ordinal(), appInstance.getAppId());

        confirmPhotos(appInstanceId, KEY, photosTableId, AppDataTableOperation.values());
        authenticateAs(appInstanceId, USER_A_ID);
    }

    private void whenFilesAreRead(Runnable change) {
        DataTableFileService dataTableFileServiceSpy = AopTestUtils.getUltimateTargetObject(dataTableFileService);
        TransactionTemplate newTransactionTemplate = new TransactionTemplate(platformTransactionManager);

        newTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        doAnswer(invocation -> {
            newTransactionTemplate.executeWithoutResult(status -> change.run());

            return invocation.callRealMethod();
        }).doCallRealMethod()
            .when(dataTableFileServiceSpy)
            .getFiles(anyLong(), anyLong(), anyCollection());
    }

    private void whenTheTableCannotBeReached(Consumer<String> refusalAssertion) {
        refusalAssertion.accept("missing");

        appDataTableService.getConfirmedRows(appInstanceId)
            .forEach(
                appDataTable -> appDataTableService.withdraw(appInstanceId, KEY, appDataTable.getNeedHash()));

        refusalAssertion.accept(KEY);

        confirmPhotos(appInstanceId, KEY, photosTableId, AppDataTableOperation.values());

        dataTableService.removeColumn(photosTableId, "amount", ENVIRONMENT_ID);

        refusalAssertion.accept(KEY);

        dataTableService.dropTable(photosTableId, ENVIRONMENT_ID);
        createdDataTableIds.clear();

        refusalAssertion.accept(KEY);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        appInstanceService.updateEnabled(appInstanceId, false);

        refusalAssertion.accept(KEY);

        appInstanceService.updateEnabled(appInstanceId, true);
        jdbcTemplate.update(
            "UPDATE app SET status = ? WHERE id = ?", AppStatus.SUSPENDED.ordinal(), appInstance.getAppId());

        refusalAssertion.accept(KEY);
    }
}

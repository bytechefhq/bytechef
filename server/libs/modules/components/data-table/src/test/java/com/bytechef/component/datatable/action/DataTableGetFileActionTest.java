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

package com.bytechef.component.datatable.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context.File;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DataTableGetFileActionTest extends AbstractDataTableActionTest {

    private static final byte[] CONTENT = {
        0, 1, -1, -128, 127, 10, 13
    };
    private static final DataTableFileInfo FILE_INFO = new DataTableFileInfo(
        5, "photo.jpg", "image/jpeg", CONTENT.length, true);
    private static final long RECORD_ID = 12;

    private final DataTableFileFacade dataTableFileFacade = mock(DataTableFileFacade.class);
    private final File file = mock(File.class);
    private final Map<FileEntry, byte[]> storedFiles = new LinkedHashMap<>();

    @BeforeEach
    void beforeEachFile() throws IOException {
        stubColumns(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE));

        when(file.storeContent(anyString(), any(InputStream.class))).thenAnswer(invocation -> {
            InputStream inputStream = invocation.getArgument(1);
            StoredFileEntry storedFileEntry = new StoredFileEntry(
                invocation.getArgument(0), "temp://" + storedFiles.size());

            storedFiles.put(storedFileEntry, inputStream.readAllBytes());

            return storedFileEntry;
        });
    }

    @Test
    void testPerformStoresACopyOfTheFile() throws Exception {
        stubRow(createFileValue(5L, (long) CONTENT.length));
        stubContent();

        Object output = performGetFile("photo");

        assertThat(output).isEqualTo(new StoredFileEntry("photo.jpg", "temp://0"));
        assertThat(storedFiles).hasSize(1);
        assertThat(storedFiles.get((FileEntry) output)).isEqualTo(CONTENT);

        verify(file).storeContent(anyString(), any(InputStream.class));
        verifyNoMoreInteractions(file);
        verify(dataTableFileFacade).fetchFileContent(DATA_TABLE_ID, ENVIRONMENT_ID, FILE_INFO);
        verifyNoMoreInteractions(dataTableFileFacade);
    }

    @Test
    void testPerformReadsARowWithIntegerNumbers() throws Exception {
        stubRow(createFileValue(5, CONTENT.length));
        stubContent();

        assertThat(performGetFile("photo")).isEqualTo(new StoredFileEntry("photo.jpg", "temp://0"));

        verify(dataTableFileFacade).fetchFileContent(DATA_TABLE_ID, ENVIRONMENT_ID, FILE_INFO);
    }

    @Test
    void testPerformIgnoresTheCaseOfTheColumn() throws Exception {
        stubRow(createFileValue(5L, (long) CONTENT.length));
        stubContent();

        assertThat(performGetFile("PHOTO")).isEqualTo(new StoredFileEntry("photo.jpg", "temp://0"));
    }

    @Test
    void testPerformStoresAnEmptyFile() throws Exception {
        stubRow(createFileValue(5L, 0L));

        when(dataTableFileFacade.fetchFileContent(anyLong(), anyLong(), any()))
            .thenReturn(Optional.of(new DataTableFileContent(FILE_INFO, new byte[0])));

        Object output = performGetFile("photo");

        assertThat(storedFiles.get((FileEntry) output)).isEmpty();
    }

    @Test
    void testPerformReadsTheRowWithoutExpandingLinks() throws Exception {
        stubRow(createFileValue(5L, (long) CONTENT.length));
        stubContent();

        performGetFile("photo");

        verify(dataTableRowService).getRow(DATA_TABLE_ID, RECORD_ID, ENVIRONMENT_ID);
        verifyNoMoreInteractions(dataTableRowService);
    }

    @Test
    void testPerformFailsForAnUnknownColumn() {
        assertFailsBeforeReading(
            "picture", DataTableErrorType.COLUMN_NOT_FOUND,
            "Column 'picture' not found in data table 'conversations'");

        verifyNoInteractions(dataTableRowService);
    }

    @Test
    void testPerformFailsForAColumnThatHoldsNoFiles() {
        assertFailsBeforeReading(
            "title", DataTableErrorType.ROW_VALUE_INVALID, "Column 'title' does not hold files. Choose a File column");

        verifyNoInteractions(dataTableRowService);
    }

    @Test
    void testPerformFailsForAMissingRecord() {
        assertFailsBeforeReading(
            "photo", DataTableErrorType.ROW_NOT_FOUND, "Record 12 not found in data table 'conversations'");
    }

    @Test
    void testPerformFailsForARecordWithoutAFile() {
        stubRow(null);

        assertFailsBeforeReading(
            "PHOTO", DataTableErrorType.ROW_VALUE_INVALID,
            "Record 12 of data table 'conversations' has no file in column 'photo'");
    }

    @Test
    void testPerformFailsWhenTheFileIsGoneWhileItIsRead() {
        stubRow(createFileValue(5L, (long) CONTENT.length));

        when(dataTableFileFacade.fetchFileContent(anyLong(), anyLong(), any())).thenReturn(Optional.empty());

        assertFails(
            "photo", DataTableErrorType.FILE_NOT_READ,
            "The file in column 'photo' of record 12 was removed or replaced while it was read. Run the step again");
    }

    @Test
    void testPerformPassesOnTheErrorOfTheStorage() {
        stubRow(createFileValue(5L, (long) CONTENT.length));

        when(dataTableFileFacade.fetchFileContent(anyLong(), anyLong(), any()))
            .thenThrow(new DataTableException("The file could not be read", DataTableErrorType.FILE_NOT_READ));

        assertFails("photo", DataTableErrorType.FILE_NOT_READ, "The file could not be read");
    }

    @Test
    void testColumnOffersOnlyFileColumns() throws Exception {
        ModifiableActionDefinition actionDefinition = createActionDefinition();

        assertThat(getOptionValues(getProperty(actionDefinition.getProperties(), "column"))).containsExactly("photo");
    }

    @Override
    protected ModifiableActionDefinition createActionDefinition() {
        return DataTableGetFileAction.of(
            dataTableFileFacade, dataTableService, dataTableRowService, dataTableWorkspaceResolver);
    }

    @Override
    protected Map<String, Object> createInputParameters(String tableName) {
        return Map.of("table", tableName, "id", RECORD_ID, "column", "photo");
    }

    private void assertFails(String columnName, DataTableErrorType dataTableErrorType, String message) {
        assertThatThrownBy(() -> performGetFile(columnName))
            .isInstanceOfSatisfying(
                DataTableException.class,
                dataTableException -> assertThat(dataTableException.getErrorType()).isSameAs(dataTableErrorType))
            .hasMessage(message);

        assertThat(storedFiles).isEmpty();

        verifyNoInteractions(file);
    }

    private void assertFailsBeforeReading(
        String columnName, DataTableErrorType dataTableErrorType, String message) {

        assertFails(columnName, dataTableErrorType, message);

        verifyNoInteractions(dataTableFileFacade);
    }

    private static Map<String, Object> createFileValue(Number id, Number size) {
        return Map.of("id", id, "name", "photo.jpg", "size", size, "type", "image/jpeg", "isPicture", true);
    }

    private Object performGetFile(String columnName) throws Exception {
        return perform(
            createActionDefinition(), Map.of("table", TABLE_NAME, "id", RECORD_ID, "column", columnName),
            createActionContext(file));
    }

    private void stubContent() {
        when(dataTableFileFacade.fetchFileContent(DATA_TABLE_ID, ENVIRONMENT_ID, FILE_INFO))
            .thenReturn(Optional.of(new DataTableFileContent(FILE_INFO, CONTENT)));
    }

    private void stubRow(@Nullable Map<String, Object> fileValue) {
        Map<String, Object> values = new HashMap<>();

        values.put("title", "Plum");
        values.put("photo", fileValue);

        when(dataTableRowService.getRow(DATA_TABLE_ID, RECORD_ID, ENVIRONMENT_ID))
            .thenReturn(new DataTableRow(RECORD_ID, values));
    }

    private record StoredFileEntry(String name, String url) implements FileEntry {

        @Override
        public String getExtension() {
            return "jpg";
        }

        @Override
        public String getMimeType() {
            return "image/jpeg";
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getUrl() {
            return url;
        }
    }
}

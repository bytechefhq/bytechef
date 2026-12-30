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

package com.bytechef.component.datastream;

import static com.bytechef.component.definition.datastream.ItemReader.SOURCE;
import static com.bytechef.component.definition.datastream.ItemWriter.DESTINATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.csv.file.CsvFileComponentHandler;
import com.bytechef.component.datastream.action.DataStreamStreamAction;
import com.bytechef.component.datastream.action.definition.DataStreamStreamActionDefinition;
import com.bytechef.component.datastream.batch.InMemoryBatchJobFactory;
import com.bytechef.component.datastream.listener.DataStreamJobExecutionListener;
import com.bytechef.component.definition.ActionDefinition.BasePerformFunction;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.datastream.ItemReader;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.json.file.JsonFileComponentHandler;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.context.ContextFactoryImpl;
import com.bytechef.platform.component.context.jackson.FileEntryDeserializer;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.log.EditorLogFileStorage;
import com.bytechef.platform.component.log.LogFileStorage;
import com.bytechef.platform.component.log.TriggerLogFileStorage;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.file.storage.EditorTempFileStorageImpl;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.tracing.Tracer;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
class DataStreamFileSaveIntTest {

    private static final int ROW_COUNT = 12;

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private String closeFailure;
    private EditorTempFileStorage editorTempFileStorage;
    private EditorTempFileStorage fileStorage;
    private JobExecution jobExecution;
    private String sourceFailure;
    private TestOutputStream testOutputStream;
    private String writeFailure;

    @TempDir
    private Path tempDir;

    @BeforeAll
    static void beforeAll() {
        SimpleModule simpleModule = new SimpleModule();

        simpleModule.addDeserializer(
            com.bytechef.component.definition.FileEntry.class, new FileEntryDeserializer());

        MapUtils.setObjectMapper(
            JsonMapper.builder()
                .addModule(simpleModule)
                .build());
    }

    @BeforeEach
    void beforeEach() {
        Map<String, ComponentDefinition> componentDefinitions = Map.of(
            "csvFile", new CsvFileComponentHandler().getDefinition(),
            "jsonFile", new JsonFileComponentHandler().getDefinition());

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenAnswer(invocation -> {
                String clusterElementName = invocation.getArgument(2);

                if (sourceFailure != null && clusterElementName.equals("reader")) {
                    return createFailingItemReader();
                }

                return getClusterElement(
                    componentDefinitions.get(invocation.<String>getArgument(0)), clusterElementName);
            });

        fileStorage = new EditorTempFileStorageImpl(new FilesystemFileStorageService(tempDir.toString()));

        editorTempFileStorage = spy(fileStorage);

        doAnswer(invocation -> createOutputStream(fileStorage.getOutputStream(invocation.getArgument(0))))
            .when(editorTempFileStorage)
            .getOutputStream(any(FileEntry.class));
        doAnswer(
            invocation -> createOutputStream(
                fileStorage.getOutputStream(invocation.getArgument(0), invocation.getArgument(1))))
                    .when(editorTempFileStorage)
                    .getOutputStream(any(FileEntry.class), anyBoolean());
    }

    @ParameterizedTest
    @CsvSource({
        "csvFile, JSON", "jsonFile, JSON", "jsonFile, JSONL"
    })
    void testStreamFailsWhenTheFileIsNotSaved(
        String componentName, String fileType, CapturedOutput capturedOutput) throws Exception {

        FileEntry destinationFileEntry = createEmptyFile();

        closeFailure = "Upload rejected";

        assertThatThrownBy(() -> stream(createSource(), componentName, fileType, destinationFileEntry))
            .isInstanceOf(ProviderException.class)
            .hasMessage(
                "The destination was not closed correctly, so the last rows may not be saved: Upload rejected");

        assertFailed();

        assertThat(capturedOutput).containsOnlyOnce("The destination was not closed correctly")
            .contains("java.io.IOException: Upload rejected", "TestOutputStream.close");
    }

    @ParameterizedTest
    @CsvSource({
        "csvFile, JSON", "jsonFile, JSON", "jsonFile, JSONL"
    })
    void testStreamFailsWithTheFirstErrorWhenRowsAreNotWritten(String componentName, String fileType)
        throws Exception {

        FileEntry destinationFileEntry = createEmptyFile();

        closeFailure = "Upload rejected";
        writeFailure = "No space left on device";

        assertThatThrownBy(() -> stream(createSource(), componentName, fileType, destinationFileEntry))
            .isInstanceOf(ProviderException.class)
            .hasMessage("No space left on device");

        assertFailed();
    }

    @ParameterizedTest
    @CsvSource({
        "csvFile, JSON", "jsonFile, JSON", "jsonFile, JSONL"
    })
    void testStreamKeepsTheErrorOfTheSourceWhenTheFileIsNotSavedEither(String componentName, String fileType)
        throws Exception {

        FileEntry destinationFileEntry = createEmptyFile();

        closeFailure = "Upload rejected";
        sourceFailure = "The source is gone";

        assertThatThrownBy(() -> stream(createSource(), componentName, fileType, destinationFileEntry))
            .isInstanceOf(ProviderException.class)
            .hasMessage("The source is gone");

        assertFailed();
    }

    @ParameterizedTest
    @CsvSource({
        "csvFile, JSON, id", "jsonFile, JSON, [", "jsonFile, JSONL, ''"
    })
    void testStreamKeepsTheRowsWrittenBeforeAnError(String componentName, String fileType, String firstLine)
        throws Exception {

        FileEntry destinationFileEntry = createEmptyFile();

        sourceFailure = "The source is gone";

        assertThatThrownBy(() -> stream(createSource(), componentName, fileType, destinationFileEntry))
            .isInstanceOf(ProviderException.class)
            .hasMessage("The source is gone");

        String content = switch (fileType + firstLine) {
            case "JSONid" -> createRows("%d", "\n", "id\n", "\n");
            case "JSON[" -> createRows("{\"id\":%d}", ",", "[", "]");
            default -> createRows("{\"id\":%d}", "\n", "", "\n");
        };

        assertThat(fileStorage.readFileToString(destinationFileEntry)).isEqualTo(content);

        assertFailed();
    }

    @ParameterizedTest
    @CsvSource({
        "csvFile, JSON", "jsonFile, JSON", "jsonFile, JSONL"
    })
    void testStreamCompletesWhenTheFileIsSaved(String componentName, String fileType) throws Exception {
        stream(createSource(), componentName, fileType, createEmptyFile());

        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(testOutputStream.closeCount).isEqualTo(1);
    }

    private void assertFailed() {
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(jobExecution.getStepExecutions()).extracting(StepExecution::getStatus)
            .containsExactly(BatchStatus.FAILED);
        assertThat(testOutputStream.closeCount).isEqualTo(1);
    }

    private ItemReader createFailingItemReader() throws Exception {
        AtomicInteger rowCount = new AtomicInteger();
        ItemReader itemReader = mock(ItemReader.class);

        when(itemReader.read()).thenAnswer(invocation -> {
            int row = rowCount.getAndIncrement();

            if (row == ROW_COUNT) {
                throw new IllegalStateException(sourceFailure);
            }

            return Map.of("id", row);
        });

        return itemReader;
    }

    private static String createRows(String format, String delimiter, String prefix, String suffix) {
        return IntStream.range(0, 10)
            .mapToObj(format::formatted)
            .collect(Collectors.joining(delimiter, prefix, suffix));
    }

    private static String createSource() {
        return IntStream.range(0, ROW_COUNT)
            .mapToObj("{\"id\":%d}"::formatted)
            .collect(Collectors.joining("\n"));
    }

    private OutputStream createOutputStream(OutputStream outputStream) {
        testOutputStream = new TestOutputStream(outputStream);

        return testOutputStream;
    }

    private FileEntry createEmptyFile() throws IOException {
        FileEntry fileEntry = fileStorage.storeFileContent("destination.csv", "\n");

        try (OutputStream outputStream = fileStorage.getOutputStream(fileEntry, false)) {
            outputStream.flush();
        }

        return fileEntry;
    }

    @SuppressWarnings("unchecked")
    private ContextFactory createContextFactory() {
        ObjectProvider<ApprovalTokens> approvalTokensProvider = mock(ObjectProvider.class);

        return new ContextFactoryImpl(
            mock(ApplicationContext.class), mock(ApplicationProperties.class), mock(CacheManager.class),
            mock(DataStorage.class), mock(EditorLogFileStorage.class), editorTempFileStorage,
            mock(ApplicationEventPublisher.class), approvalTokensProvider, mock(LogFileStorage.class),
            mock(TempFileStorage.class), mock(Tracer.class), mock(TriggerLogFileStorage.class));
    }

    private static Object getClusterElement(ComponentDefinition componentDefinition, String clusterElementName) {
        List<ClusterElementDefinition<?>> clusterElementDefinitions = componentDefinition.getClusterElements();

        return clusterElementDefinitions.stream()
            .filter(clusterElementDefinition -> clusterElementName.equals(clusterElementDefinition.getName()))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("No cluster element " + clusterElementName))
            .getElement();
    }

    @SuppressWarnings("removal")
    private void stream(
        String sourceContent, String componentName, String fileType, FileEntry destinationFileEntry) throws Exception {

        FileEntry sourceFileEntry = fileStorage.storeFileContent("source.jsonl", sourceContent);

        Map<String, Object> clusterElements = new HashMap<>();

        clusterElements.put(
            SOURCE.key(),
            Map.of(
                "name", "source_1", "type", "jsonFile/v1/reader", "parameters",
                Map.of("fileType", "JSONL", "fileEntry", toMap(sourceFileEntry))));
        clusterElements.put(
            DESTINATION.key(),
            Map.of(
                "name", "destination_1", "type", componentName + "/v1/writer", "parameters",
                Map.of("fileType", fileType, "fileEntry", toMap(destinationFileEntry))));

        InMemoryBatchJobFactory inMemoryBatchJobFactory = spy(
            new InMemoryBatchJobFactory(
                clusterElementDefinitionService, createContextFactory(), new DataStreamJobExecutionListener()));

        doAnswer(invocation -> {
            jobExecution = (JobExecution) invocation.callRealMethod();

            return jobExecution;
        }).when(inMemoryBatchJobFactory)
            .runJob(any());

        DataStreamStreamActionDefinition actionDefinition = DataStreamStreamAction.of(
            mock(Job.class), mock(JobLauncher.class), inMemoryBatchJobFactory);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.isEditorEnvironment()).thenReturn(true);

        BasePerformFunction performFunction = actionDefinition.getPerform()
            .orElseThrow();

        ((MultipleConnectionsPerformFunction) performFunction).apply(
            ParametersFactory.create(Map.of()), Map.of(),
            ParametersFactory.create(Map.of("clusterElements", clusterElements)), actionContext);
    }

    private static Map<String, String> toMap(FileEntry fileEntry) {
        return Map.of("name", fileEntry.getName(), "url", fileEntry.getUrl());
    }

    private class TestOutputStream extends OutputStream {

        private int closeCount;
        private final OutputStream outputStream;

        private TestOutputStream(OutputStream outputStream) {
            this.outputStream = outputStream;
        }

        @Override
        public void close() throws IOException {
            closeCount++;

            outputStream.close();

            if (closeFailure != null) {
                throw new IOException(closeFailure);
            }
        }

        @Override
        public void write(int value) throws IOException {
            if (writeFailure != null) {
                throw new IOException(writeFailure);
            }

            outputStream.write(value);
        }
    }
}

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
import static com.bytechef.platform.component.definition.datastream.ItemProcessor.PROCESSOR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.csv.file.CsvFileComponentHandler;
import com.bytechef.component.datastream.action.DataStreamStreamAction;
import com.bytechef.component.datastream.action.definition.DataStreamStreamActionDefinition;
import com.bytechef.component.datastream.batch.InMemoryBatchJobFactory;
import com.bytechef.component.datastream.listener.DataStreamJobExecutionListener;
import com.bytechef.component.datastream.processor.DataStreamProcessorComponentHandler;
import com.bytechef.component.definition.ActionDefinition.BasePerformFunction;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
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
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CsvFileDataStreamIntTest {

    private static final int ROW_COUNT = 25;

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private EditorTempFileStorage editorTempFileStorage;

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
            "dataStreamProcessor", new DataStreamProcessorComponentHandler().getDefinition(),
            "jsonFile", new JsonFileComponentHandler().getDefinition());

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenAnswer(invocation -> getClusterElement(
                componentDefinitions.get(invocation.<String>getArgument(0)), invocation.getArgument(2)));
        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString(), eq(PROCESSOR)))
            .thenAnswer(invocation -> getClusterElement(
                componentDefinitions.get(invocation.<String>getArgument(0)), invocation.getArgument(2)));

        editorTempFileStorage = new EditorTempFileStorageImpl(new FilesystemFileStorageService(tempDir.toString()));
    }

    @Test
    void testStreamPutsEveryValueUnderItsHeader() throws Exception {
        String sourceContent = "{\"id\":0,\"name\":\"name0\",\"city\":\"city0\"}\n" +
            IntStream.range(1, ROW_COUNT)
                .mapToObj(CsvFileDataStreamIntTest::createSourceRow)
                .collect(Collectors.joining("\n"));

        FileEntry destinationFileEntry = createEmptyFile();

        stream(sourceContent, destinationFileEntry, List.of());

        String expectedContent = "id,name,city\n0,name0,city0\n" +
            IntStream.range(1, ROW_COUNT)
                .mapToObj(CsvFileDataStreamIntTest::createExpectedRow)
                .collect(Collectors.joining("\n", "", "\n"));

        assertThat(editorTempFileStorage.readFileToString(destinationFileEntry)).isEqualTo(expectedContent);
    }

    @Test
    void testStreamWithFieldMapperFollowsTheHeaderOfAnExistingFile() throws Exception {
        FileEntry destinationFileEntry = editorTempFileStorage.storeFileContent(
            "destination.csv", "town,key,label\nSplit,1,Ann\n");

        stream(
            "{\"id\":2,\"name\":\"John\",\"unused\":true}\n{\"city\":\"Zagreb\",\"name\":null,\"id\":3}",
            destinationFileEntry,
            List.of(
                Map.of("sourceField", "id", "destinationField", "key"),
                Map.of("sourceField", "name", "destinationField", "label"),
                Map.of("sourceField", "city", "destinationField", "town")));

        assertThat(editorTempFileStorage.readFileToString(destinationFileEntry))
            .isEqualTo("town,key,label\nSplit,1,Ann\n,2,John\nZagreb,3,\n");
    }

    @Test
    void testStreamFailsWhenTheHeaderHasNoColumnForAField() throws Exception {
        FileEntry destinationFileEntry = createEmptyFile();

        assertThatThrownBy(
            () -> stream("{\"id\":1}\n{\"id\":2,\"name\":\"John\"}", destinationFileEntry, List.of()))
                .isInstanceOf(ProviderException.class)
                .hasMessageContaining("[name]")
                .hasMessageContaining("[id]");

        assertThat(editorTempFileStorage.readFileToString(destinationFileEntry)).isEqualTo("id\n1\n");
    }

    private FileEntry createEmptyFile() throws IOException {
        FileEntry fileEntry = editorTempFileStorage.storeFileContent("destination.csv", "\n");

        try (OutputStream outputStream = editorTempFileStorage.getOutputStream(fileEntry, false)) {
            outputStream.flush();
        }

        return fileEntry;
    }

    private static String createExpectedRow(int index) {
        return switch (index % 3) {
            case 0 -> "%d,name%d,city%d".formatted(index, index, index);
            case 1 -> "%d,,city%d".formatted(index, index);
            default -> "%d,name%d,".formatted(index, index);
        };
    }

    private static String createSourceRow(int index) {
        return switch (index % 3) {
            case 0 -> "{\"city\":\"city%d\",\"name\":\"name%d\",\"id\":%d}".formatted(index, index, index);
            case 1 -> "{\"id\":%d,\"city\":\"city%d\"}".formatted(index, index);
            default -> "{\"id\":%d,\"name\":\"name%d\",\"city\":null}".formatted(index, index);
        };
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
    private void stream(String sourceContent, FileEntry destinationFileEntry, List<Map<String, String>> mappings)
        throws Exception {

        FileEntry sourceFileEntry = editorTempFileStorage.storeFileContent("source.jsonl", sourceContent);

        Map<String, Object> clusterElements = new HashMap<>();

        clusterElements.put(
            SOURCE.key(),
            Map.of(
                "name", "source_1", "type", "jsonFile/v1/reader", "parameters",
                Map.of("fileType", "JSONL", "fileEntry", toMap(sourceFileEntry))));
        clusterElements.put(
            DESTINATION.key(),
            Map.of(
                "name", "destination_1", "type", "csvFile/v1/writer", "parameters",
                Map.of("fileEntry", toMap(destinationFileEntry))));

        if (!mappings.isEmpty()) {
            clusterElements.put(
                PROCESSOR.key(),
                Map.of(
                    "name", "processor_1", "type", "dataStreamProcessor/v1/fieldMapper", "parameters",
                    Map.of("mappings", mappings)));
        }

        InMemoryBatchJobFactory inMemoryBatchJobFactory = new InMemoryBatchJobFactory(
            clusterElementDefinitionService, createContextFactory(), new DataStreamJobExecutionListener());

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
}

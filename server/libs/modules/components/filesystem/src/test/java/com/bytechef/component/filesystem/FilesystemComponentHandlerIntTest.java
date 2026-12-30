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

package com.bytechef.component.filesystem;

import static com.bytechef.component.filesystem.constant.FilesystemConstants.FILE_ENTRY;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.task.handler.ComponentTaskHandler;
import com.bytechef.platform.component.test.ComponentJobTestExecutor;
import com.bytechef.platform.component.test.config.ComponentTestIntConfiguration;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.worker.security.JobPrincipalAuthenticationRunner;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import org.assertj.core.util.Files;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        ComponentTestIntConfiguration.class,
        FilesystemComponentHandlerIntTest.FilesystemComponentHandlerIntTestConfiguration.class
    },
    properties = {
        "bytechef.component.filesystem.enabled=true",
        "bytechef.file-storage.provider=jdbc",
        "bytechef.workflow.repository.classpath.enabled=true"
    })
public class FilesystemComponentHandlerIntTest {

    private static final Base64.Encoder ENCODER = Base64.getEncoder();

    @Autowired
    private ActionDefinitionFacade actionDefinitionFacade;

    @Autowired
    private TempFileStorage tempFileStorage;

    @Autowired
    private ComponentJobTestExecutor componentJobTestExecutor;

    @Autowired
    private JobPrincipalAuthenticationRunner jobPrincipalAuthenticationRunner;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Test
    public void testRead() {
        File sampleFile = getFile();

        Job job = componentJobTestExecutor.execute(
            ENCODER.encodeToString("filesystem_v1_readFile".getBytes(StandardCharsets.UTF_8)),
            Map.of("filename", sampleFile.getAbsolutePath()), getTaskHandlerMap("readFile"));

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(job.getOutputs());

        FileEntry fileEntry = tempFileStorage.storeFileContent(
            "sample.txt", Files.contentOf(getFile(), StandardCharsets.UTF_8));

        assertThat((Map<?, ?>) outputs.get("readLocalFile"))
            .hasFieldOrPropertyWithValue("extension", "txt")
            .hasFieldOrPropertyWithValue("mimeType", "text/plain")
            .hasFieldOrPropertyWithValue("name", "sample.txt")
            .hasFieldOrPropertyWithValue("url", fileEntry.getUrl());
    }

    @Test
    public void testWrite() {
        File sampleFile = getFile();
        File tempFile = Files.newTemporaryFile();

        Job job = componentJobTestExecutor.execute(
            ENCODER.encodeToString("filesystem_v1_writeFile".getBytes(StandardCharsets.UTF_8)),
            Map.of(
                FILE_ENTRY,
                tempFileStorage.storeFileContent(
                    sampleFile.getAbsolutePath(), Files.contentOf(getFile(), StandardCharsets.UTF_8)),
                "filename", tempFile.getAbsolutePath()),
            getTaskHandlerMap("writeFile"));

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(job.getOutputs());

        assertThat((Map<?, ?>) outputs.get("writeLocalFile")).hasFieldOrPropertyWithValue("bytes", 5L);
    }

    private Map<String, TaskHandler<?>> getTaskHandlerMap(String actionName) {
        return Map.of(
            "filesystem/v1/" + actionName,
            new ComponentTaskHandler(
                "filesystem", 1, actionName, actionDefinitionFacade, jobPrincipalAuthenticationRunner));
    }

    private File getFile() {
        return new File(
            FilesystemComponentHandlerIntTest.class
                .getClassLoader()
                .getResource("dependencies/filesystem/sample.txt")
                .getFile());
    }

    @ComponentScan(basePackages = "com.bytechef.component.filesystem")
    @TestConfiguration
    public static class FilesystemComponentHandlerIntTestConfiguration {
    }
}

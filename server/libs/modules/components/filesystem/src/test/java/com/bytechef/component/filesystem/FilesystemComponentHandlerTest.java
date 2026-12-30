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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.ComponentHandler;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @author Ivica Cardic
 */
public class FilesystemComponentHandlerTest {

    @Test
    void testGetComponentDefinition() {
        JsonFileAssert.assertEquals("definition/filesystem_v1.json", new FilesystemComponentHandler().getDefinition());
    }

    @Test
    void testHandlerIsNotRegisteredByDefault() {
        createApplicationContextRunner()
            .run(context -> assertThat(context).doesNotHaveBean(FilesystemComponentHandler.class));
    }

    @Test
    void testHandlerIsRegisteredWhenEnabled() {
        createApplicationContextRunner()
            .withPropertyValues("bytechef.component.filesystem.enabled=true")
            .run(context -> assertThat(context).hasSingleBean(FilesystemComponentHandler.class));
    }

    @Test
    void testHandlerIsNotDiscoveredByServiceLoader() {
        assertThat(ServiceLoader.load(ComponentHandler.class))
            .noneMatch(componentHandler -> componentHandler instanceof FilesystemComponentHandler);
    }

    private static ApplicationContextRunner createApplicationContextRunner() {
        return new ApplicationContextRunner().withUserConfiguration(FilesystemComponentHandler.class);
    }

    @Disabled
    @Test
    void testPerformCreateDir() {
        // TODO
    }

    @Disabled
    @Test
    void testPerformCreateTempDir() {
        // TODO
    }

    @Disabled
    @Test
    void testPerformDelete() {
        // TODO
    }

    @Disabled
    @Test
    void testPerformDownload() {
        // TODO
    }

    @Disabled
    @Test
    void testPerformGetFilePath() {
        // TODO
    }

    @Disabled
    @Test
    void testPerformList() {
        // TODO
    }
}

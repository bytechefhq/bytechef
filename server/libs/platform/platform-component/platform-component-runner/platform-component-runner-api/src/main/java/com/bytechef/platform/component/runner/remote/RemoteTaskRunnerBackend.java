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

package com.bytechef.platform.component.runner.remote;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.runner.TaskRunnerConnection;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public interface RemoteTaskRunnerBackend {

    String getType();

    String getTitle();

    String getRemoteWorkingDirectory();

    /**
     * The working directory of one task, for a backend whose tasks may share a machine.
     */
    default String getRemoteWorkingDirectory(RemoteJobKey key, Parameters runnerParameters) {
        return getRemoteWorkingDirectory();
    }

    /**
     * Whether the code runs in a container image, where a language may be installed in the image's own way, and not
     * directly on a machine.
     */
    default boolean isContainerized() {
        return true;
    }

    List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties);

    Optional<TaskRunnerConnection> getConnection();

    void validate(TaskRunnerRequest request, RemoteJobContext context);

    Optional<RemoteJobHandle> find(RemoteJobKey key, RemoteJobContext context);

    RemoteJobHandle submit(
        RemoteJobSpec spec, InputStream inputArchive, Deadline runningDeadline, RemoteJobContext context)
        throws IOException, InterruptedException;

    RemoteJobExit await(
        RemoteJobHandle handle, Deadline runningDeadline, Deadline completionDeadline, RemoteLogSink logSink,
        RemoteJobContext context) throws IOException, InterruptedException;

    @Nullable
    InputStream collect(RemoteJobHandle handle, Deadline completionDeadline, RemoteJobContext context)
        throws IOException, InterruptedException;

    void cleanup(RemoteJobHandle handle, CleanupMode cleanupMode, RemoteJobContext context);
}

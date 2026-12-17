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

package com.bytechef.platform.component.log.facade;

import com.bytechef.platform.component.log.EditorLogFileStorage;
import com.bytechef.platform.component.log.domain.LogEntry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class EditorLogFileFacadeImpl implements EditorLogFileFacade {

    private final EditorLogFileStorage editorLogFileStorage;

    @SuppressFBWarnings("EI")
    public EditorLogFileFacadeImpl(EditorLogFileStorage editorLogFileStorage) {
        this.editorLogFileStorage = editorLogFileStorage;
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TestJob', 'WORKFLOW_EDIT')")
    public void deleteLogEntries(long jobId) {
        editorLogFileStorage.deleteLogEntries(jobId);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TestJob', 'WORKFLOW_EDIT')")
    public boolean logsExist(long jobId) {
        return editorLogFileStorage.logsExist(jobId);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TestJob', 'WORKFLOW_EDIT')")
    public List<LogEntry> readLogEntries(long jobId, long taskExecutionId) {
        return editorLogFileStorage.readLogEntries(jobId, taskExecutionId);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TestJob', 'WORKFLOW_EDIT')")
    public List<LogEntry> readLogEntries(long jobId, long taskExecutionId, String clusterElementCallId) {
        return editorLogFileStorage.readLogEntries(jobId, taskExecutionId, clusterElementCallId);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TestJob', 'WORKFLOW_EDIT')")
    public List<LogEntry> readLogEntriesByJobId(long jobId) {
        return editorLogFileStorage.readLogEntriesByJobId(jobId);
    }
}

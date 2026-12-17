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

import com.bytechef.platform.component.log.TriggerLogFileStorage;
import com.bytechef.platform.component.log.domain.LogEntry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class TriggerLogFileFacadeImpl implements TriggerLogFileFacade {

    private final TriggerLogFileStorage triggerLogFileStorage;

    @SuppressFBWarnings("EI")
    public TriggerLogFileFacadeImpl(TriggerLogFileStorage triggerLogFileStorage) {
        this.triggerLogFileStorage = triggerLogFileStorage;
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TriggerExecution', 'EXECUTION_DELETE')")
    public void deleteLogEntries(long jobId) {
        triggerLogFileStorage.deleteLogEntries(jobId);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TriggerExecution', 'EXECUTION_VIEW')")
    public boolean logsExist(long jobId) {
        return triggerLogFileStorage.logsExist(jobId);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TriggerExecution', 'EXECUTION_DETAILS_VIEW')")
    public List<LogEntry> readLogEntries(long jobId, long taskExecutionId) {
        return triggerLogFileStorage.readLogEntries(jobId, taskExecutionId);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TriggerExecution', 'EXECUTION_DETAILS_VIEW')")
    public List<LogEntry> readLogEntries(long jobId, long taskExecutionId, String clusterElementCallId) {
        return triggerLogFileStorage.readLogEntries(jobId, taskExecutionId, clusterElementCallId);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TriggerExecution', 'EXECUTION_DETAILS_VIEW')")
    public List<LogEntry> readLogEntriesByJobId(long jobId) {
        return triggerLogFileStorage.readLogEntriesByJobId(jobId);
    }
}

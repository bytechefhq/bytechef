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

package com.bytechef.automation.datasync.tool;

import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
record DataSyncSummary(
    Long id, String name, String title, @Nullable String description, long projectId, TriggerType triggerType,
    int lastPublishedVersion) {

    static DataSyncSummary of(DataSyncDTO dataSyncDTO) {
        DataSync dataSync = dataSyncDTO.dataSync();

        return new DataSyncSummary(
            dataSync.getId(), dataSync.getName(), dataSync.getTitle(), dataSync.getDescription(),
            dataSyncDTO.projectId(), dataSync.getTriggerType(), dataSyncDTO.lastPublishedVersion());
    }
}

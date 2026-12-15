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

package com.bytechef.automation.datasync.facade;

import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.dto.DataSyncDeploymentDTO;
import com.bytechef.automation.datasync.dto.DataSyncElementChangeDTO;
import com.bytechef.automation.datasync.dto.DataSyncFieldDTO;
import com.bytechef.automation.datasync.dto.DataSyncVersionDTO;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface DataSyncFacade {

    DataSyncDTO createDataSync(String title, @Nullable String description, long workspaceId, @Nullable Long projectId);

    DataSyncDTO updateDataSync(long id, @Nullable String title, @Nullable String description);

    void deleteDataSync(long id);

    void deleteProjectDataSyncs(long projectId);

    DataSyncDTO getDataSync(long id);

    List<DataSyncDTO> getDataSyncs(long workspaceId);

    void updateDataSyncTrigger(long id, TriggerType triggerType, @Nullable Map<String, ?> triggerParameters);

    DataSyncElement setDataSyncElement(
        long id, Kind kind, String componentName, int componentVersion, String operationName,
        @Nullable Map<String, ?> parameters, @Nullable Long connectionId);

    DataSyncElementChangeDTO setDataSyncElement(
        long id, Kind kind, String componentName, int componentVersion, String operationName,
        @Nullable Map<String, ?> parameters, @Nullable Long connectionId, boolean deleteMapping);

    void updateDataSyncElement(long elementId, @Nullable Map<String, ?> parameters, @Nullable Long connectionId);

    List<DataSyncFieldDTO> getDataSyncElementFields(long id, Kind kind);

    void prepareProjectPublish(long projectId);

    boolean isProjectPublishable(long projectId);

    List<DataSyncVersionDTO> getDataSyncVersions(long id);

    List<DataSyncDeploymentDTO> getDataSyncDeployments(long workspaceId);

    long runDataSyncDeployment(long id, long projectDeploymentId);

    List<DataSyncDTO> copyProjectDataSyncs(long sourceProjectId, long targetProjectId, long workspaceId);

    String exportDataSync(long id);

    DataSyncDTO importDataSync(long workspaceId, String json, @Nullable Long projectId);

    DataSyncDTO updateDataSyncFromExport(long id, String json);
}

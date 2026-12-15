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

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
final class DataSyncToolUtils {

    static final String DATA_STREAM_COMPONENT_NAME = "dataStream";
    static final int DATA_STREAM_COMPONENT_VERSION = 1;
    static final String MAPPINGS = "mappings";

    private DataSyncToolUtils() {
    }

    static Optional<DataSyncElement> fetchElement(DataSyncDTO dataSyncDTO, Kind kind) {
        List<DataSyncElement> elements = dataSyncDTO.elements();

        return elements.stream()
            .filter(element -> element.getKind() == kind)
            .findFirst();
    }

    static long getWorkspaceId(@Nullable ToolContext toolContext) {
        Long workspaceId = fetchWorkspaceId(toolContext);

        if (workspaceId == null) {
            throw new IllegalArgumentException(
                "Workspace context unavailable - open this chat from the AI Hub of a workspace.");
        }

        return workspaceId;
    }

    static long requireDataSyncId(
        @Nullable Long dataSyncId, DataSyncFacade dataSyncFacade, @Nullable ToolContext toolContext) {

        long requiredDataSyncId = requireInput(dataSyncId, "dataSyncId");

        Long workspaceId = fetchWorkspaceId(toolContext);

        if (workspaceId != null) {
            DataSyncDTO dataSyncDTO = dataSyncFacade.getDataSync(requiredDataSyncId);

            DataSync dataSync = dataSyncDTO.dataSync();

            if (!Objects.equals(workspaceId, dataSync.getWorkspaceId())) {
                throw new NoSuchElementException(
                    "Data Sync " + requiredDataSyncId + " was not found in this workspace");
            }
        }

        return requiredDataSyncId;
    }

    static <T> T requireInput(@Nullable T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " is required");
        }

        return value;
    }

    static Kind requireSideKind(@Nullable Kind kind) {
        Kind requiredKind = requireInput(kind, "kind");

        if (requiredKind == Kind.PROCESSOR) {
            throw new IllegalArgumentException(
                "kind must be SOURCE or DESTINATION; use setDataSyncMapping for the field mapping");
        }

        return requiredKind;
    }

    static String requireText(@Nullable String value, String name) {
        if (StringUtils.isBlank(value)) {
            throw new IllegalArgumentException(name + " is required");
        }

        return value;
    }

    private static @Nullable Long fetchWorkspaceId(@Nullable ToolContext toolContext) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        return invocationContext == null ? null : invocationContext.workspaceId();
    }
}

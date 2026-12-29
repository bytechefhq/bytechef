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

package com.bytechef.automation.datasync.security;

import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.security.ResourceVisibilityProvider;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.repository.DataSyncElementRepository;
import com.bytechef.automation.datasync.repository.DataSyncRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class DataSyncElementVisibilityProvider implements ResourceVisibilityProvider {

    private final DataSyncElementRepository dataSyncElementRepository;
    private final DataSyncRepository dataSyncRepository;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI")
    public DataSyncElementVisibilityProvider(
        DataSyncElementRepository dataSyncElementRepository, DataSyncRepository dataSyncRepository,
        ProjectService projectService) {

        this.dataSyncElementRepository = dataSyncElementRepository;
        this.dataSyncRepository = dataSyncRepository;
        this.projectService = projectService;
    }

    @Override
    public String resourceType() {
        return "DataSyncElement";
    }

    @Override
    public String visibilityResourceType() {
        return ProjectVisibilityFilter.PROJECT;
    }

    @Override
    public Optional<VisibilityRecord> fetchVisibility(long id) {
        return dataSyncElementRepository.findById(id)
            .map(DataSyncElement::getDataSyncId)
            .flatMap(dataSyncRepository::findById)
            .map(DataSync::getProjectWorkflowUuid)
            .flatMap(dataSyncRepository::findProjectIdByProjectWorkflowUuid)
            .flatMap(projectService::fetchProject)
            .map(ProjectVisibilityFilter::toVisibilityRecord);
    }
}

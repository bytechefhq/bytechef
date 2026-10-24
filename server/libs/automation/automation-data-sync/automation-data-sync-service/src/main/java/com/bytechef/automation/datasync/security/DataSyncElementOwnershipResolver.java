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

import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.repository.DataSyncElementRepository;
import com.bytechef.automation.datasync.repository.DataSyncRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class DataSyncElementOwnershipResolver implements ResourceOwnershipResolver {

    private final DataSyncElementRepository dataSyncElementRepository;
    private final DataSyncRepository dataSyncRepository;

    @SuppressFBWarnings("EI")
    public DataSyncElementOwnershipResolver(
        DataSyncElementRepository dataSyncElementRepository, DataSyncRepository dataSyncRepository) {

        this.dataSyncElementRepository = dataSyncElementRepository;
        this.dataSyncRepository = dataSyncRepository;
    }

    @Override
    public String resourceType() {
        return "DataSyncElement";
    }

    @Override
    public ResourceOwner resolveOwner(long id) {
        return dataSyncElementRepository.findById(id)
            .map(DataSyncElement::getDataSyncId)
            .flatMap(dataSyncRepository::findById)
            .map(DataSync::getWorkspaceId)
            .map(ResourceOwner::ofWorkspace)
            .orElseGet(ResourceOwner::unknown);
    }
}

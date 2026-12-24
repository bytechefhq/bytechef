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

package com.bytechef.file.storage.teardown;

import com.bytechef.file.storage.service.FileStorageService;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.teardown.TenantPurgeContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Deletes the files of a tenant from every configured storage, because the storage in use can have changed over time.
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnMultiTenant
public class FileStorageTenantPurgeContributor implements TenantPurgeContributor {

    private final List<FileStorageService> fileStorageServices;

    @SuppressFBWarnings("EI")
    public FileStorageTenantPurgeContributor(List<FileStorageService> fileStorageServices) {
        this.fileStorageServices = fileStorageServices;
    }

    @Override
    public void purge(String tenantId) {
        for (FileStorageService fileStorageService : fileStorageServices) {
            fileStorageService.deleteTenantFiles(tenantId);
        }
    }
}

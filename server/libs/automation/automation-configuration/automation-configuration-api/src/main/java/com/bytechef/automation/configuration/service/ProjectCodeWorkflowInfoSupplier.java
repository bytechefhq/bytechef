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

package com.bytechef.automation.configuration.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public interface ProjectCodeWorkflowInfoSupplier {

    Optional<CodeWorkflowInfo> fetchCodeWorkflowInfo(long projectId);

    boolean containsWorkflowOutsideCodeWorkflowSource(
        long projectId, int projectVersion, Collection<String> workflowUuids);

    List<Long> getCodeWorkflowProjectIds();

    Map<Long, String> getCodeWorkflowLanguages();

    Optional<CodeWorkflowSource> fetchCodeWorkflowSource(long projectId);

    Optional<CodeWorkflowSource> fetchCodeWorkflowSource(long projectId, int projectVersion);

    void deployCodeWorkflowSource(long projectId, String language, String source);

    void renameCodeWorkflowSource(long projectId);

    void restoreCodeWorkflowSource(long projectId, int projectVersion);

    record CodeWorkflowInfo(String language) {
    }

    record CodeWorkflowSource(String language, String source) {
    }
}

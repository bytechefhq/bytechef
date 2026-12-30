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

package com.bytechef.platform.workflow.execution.repository;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * @author Ivica Cardic
 */
public interface CustomPrincipalJobRepository {

    Page<Long> findAllJobIds(
        Integer status, Instant startDate, Instant endDate, List<Long> instanceIds, int type, List<String> workflowIds,
        boolean onlyRootJobs, Pageable pageable);

    boolean hasMoreActiveRunsThan(int count, Instant createdAfter, Instant startedAfter);

    void lockActiveRuns();
}

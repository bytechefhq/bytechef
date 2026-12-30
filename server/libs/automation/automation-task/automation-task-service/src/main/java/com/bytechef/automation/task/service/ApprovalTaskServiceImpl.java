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

package com.bytechef.automation.task.service;

import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.repository.ApprovalTaskRepository;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.OptionalUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class ApprovalTaskServiceImpl implements ApprovalTaskService {

    private static final List<Integer> UNRESOLVED_STATUSES = List.of(
        ApprovalTask.Status.OPEN.ordinal(), ApprovalTask.Status.IN_PROGRESS.ordinal());

    private final ApprovalTaskRepository approvalTaskRepository;

    @SuppressFBWarnings("EI")
    public ApprovalTaskServiceImpl(ApprovalTaskRepository approvalTaskRepository) {
        this.approvalTaskRepository = approvalTaskRepository;
    }

    @Override
    public long countApprovalTasks() {
        return approvalTaskRepository.count();
    }

    @Override
    public ApprovalTask create(ApprovalTask approvalTask) {
        Assert.notNull(approvalTask, "'approvalTask' must not be null");
        Assert.isTrue(approvalTask.getId() == null, "'id' must be null");
        Assert.notNull(approvalTask.getName(), "'name' must not be null");

        return approvalTaskRepository.save(approvalTask);
    }

    @Override
    public void delete(long id) {
        approvalTaskRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ApprovalTask> fetchApprovalTask(String name) {
        return approvalTaskRepository.findByNameIgnoreCase(name);
    }

    @Override
    @Transactional(readOnly = true)
    public ApprovalTask getApprovalTask(long id) {
        return OptionalUtils.get(approvalTaskRepository.findById(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApprovalTask> getApprovalTasks() {
        return CollectionUtils.toList(approvalTaskRepository.findAll());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApprovalTask> getAssignedApprovalTasks(long assigneeId, @Nullable Integer environmentId) {
        if (environmentId == null) {
            return approvalTaskRepository.findAllByAssigneeId(assigneeId);
        }

        return approvalTaskRepository.findAllByAssigneeIdAndEnvironment(assigneeId, environmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApprovalTask> getApprovalTasks(Integer environmentId) {
        if (environmentId == null) {
            return getApprovalTasks();
        }

        return approvalTaskRepository.findAllByEnvironment(environmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApprovalTask> getApprovalTasks(List<Long> ids) {
        return CollectionUtils.toList(approvalTaskRepository.findAllById(ids));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApprovalTask> getUnresolvedApprovalTasks() {
        return approvalTaskRepository.findAllByStatusIn(UNRESOLVED_STATUSES);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApprovalTask> getUnresolvedApprovalTasks(long jobId) {
        return approvalTaskRepository.findAllByStatusInAndPossibleJobId(UNRESOLVED_STATUSES, jobId);
    }

    @Override
    public ApprovalTask resolve(ApprovalTask approvalTask) {
        Assert.notNull(approvalTask, "'approvalTask' must not be null");
        Assert.notNull(approvalTask.getId(), "'id' must not be null");

        ApprovalTask.Status resolvedStatus = approvalTask.getStatus();

        Assert.isTrue(resolvedStatus.isTerminal(), "'status' must be COMPLETED or EXPIRED");

        ApprovalTask curApprovalTask = getApprovalTask(approvalTask.getId());

        if (resolvedStatus == ApprovalTask.Status.COMPLETED) {
            curApprovalTask.complete();
        } else {
            curApprovalTask.expire();
        }

        curApprovalTask.setVersion(approvalTask.getVersion());

        return approvalTaskRepository.save(curApprovalTask);
    }

    @Override
    public void unassignUserApprovalTasks(long userId) {
        List<ApprovalTask> approvalTasks = approvalTaskRepository.findAllByAssigneeId(userId);

        for (ApprovalTask approvalTask : approvalTasks) {
            approvalTask.setAssigneeId(null);
        }

        approvalTaskRepository.saveAll(approvalTasks);
    }

    @Override
    public ApprovalTask update(ApprovalTask approvalTask) {
        Assert.notNull(approvalTask, "'approvalTask' must not be null");
        Assert.notNull(approvalTask.getId(), "'id' must not be null");
        Assert.notNull(approvalTask.getName(), "'name' must not be null");

        ApprovalTask curApprovalTask = getApprovalTask(approvalTask.getId());

        curApprovalTask.setDescription(approvalTask.getDescription());
        curApprovalTask.setName(approvalTask.getName());
        curApprovalTask.changeProgressStatus(approvalTask.getStatus());
        curApprovalTask.setPriority(approvalTask.getPriority());
        curApprovalTask.setAssigneeId(approvalTask.getAssigneeId());
        curApprovalTask.setDueDate(approvalTask.getDueDate());
        curApprovalTask.setVersion(approvalTask.getVersion());

        return approvalTaskRepository.save(curApprovalTask);
    }
}

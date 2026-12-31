/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.git.GitWorkflowRepository;
import com.bytechef.atlas.configuration.repository.git.GitWorkflowRepository.GitWorkflows;
import com.bytechef.atlas.configuration.repository.git.operations.GitWorkflowOperations.GitAuthor;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class ProjectGitService {

    public List<String> getRemoteBranches(String url, String username, String password) {
        GitWorkflowRepository gitWorkflowRepository = new GitWorkflowRepository(url, null, username, password);

        return gitWorkflowRepository.getRemoteBranches();
    }

    public GitWorkflows getWorkflows(
        String url, String branch, String username, String password, List<String> contentDirectories) {

        GitWorkflowRepository gitWorkflowRepository = new GitWorkflowRepository(
            url, branch, username, password, contentDirectories);

        return gitWorkflowRepository.findAllWithGitInfo();
    }

    public String save(
        List<Workflow> workflows, Map<String, byte[]> contentFiles, List<String> contentDirectories,
        String commitMessage, @Nullable GitAuthor author, String url, String branch, String username, String password) {

        GitWorkflowRepository gitWorkflowRepository = new GitWorkflowRepository(
            url, branch, username, password, contentDirectories);

        return gitWorkflowRepository.save(workflows, contentFiles, commitMessage, author);
    }
}

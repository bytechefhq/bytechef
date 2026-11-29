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

package com.bytechef.component.github;

import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.tool;
import static com.bytechef.component.github.connection.GithubConnection.CONNECTION_DEFINITION;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.github.action.GitHubCreatePullRequestAction;
import com.bytechef.component.github.action.GithubAddAssigneesToIssueAction;
import com.bytechef.component.github.action.GithubAddLabelsToIssueAction;
import com.bytechef.component.github.action.GithubCommitFilesToNewBranchAction;
import com.bytechef.component.github.action.GithubCreateCommentOnIssueAction;
import com.bytechef.component.github.action.GithubCreateForkAction;
import com.bytechef.component.github.action.GithubCreateIssueAction;
import com.bytechef.component.github.action.GithubCreateReleaseAction;
import com.bytechef.component.github.action.GithubGetIssueAction;
import com.bytechef.component.github.action.GithubGetPullRequestAction;
import com.bytechef.component.github.action.GithubGetReleaseByTagAction;
import com.bytechef.component.github.action.GithubGetRepositoryContentAction;
import com.bytechef.component.github.action.GithubListIssuesAction;
import com.bytechef.component.github.action.GithubListPullRequestFilesAction;
import com.bytechef.component.github.action.GithubListPullRequestReviewsAction;
import com.bytechef.component.github.action.GithubListPullRequestsAction;
import com.bytechef.component.github.action.GithubListRepositoryIssuesAction;
import com.bytechef.component.github.action.GithubMergePullRequestAction;
import com.bytechef.component.github.action.GithubSearchCodeAction;
import com.bytechef.component.github.action.GithubSearchIssuesAndPullRequestsAction;
import com.bytechef.component.github.action.GithubStarRepositoryAction;
import com.bytechef.component.github.action.GithubTriggerWorkflowDispatchAction;
import com.bytechef.component.github.action.GithubUpdateIssueAction;
import com.bytechef.component.github.trigger.GithubEventsTrigger;
import com.bytechef.component.github.trigger.GithubNewIssueTrigger;
import com.bytechef.component.github.trigger.GithubNewPullRequestTrigger;
import com.google.auto.service.AutoService;

/**
 * @author Luka Ljubić
 */
@AutoService(ComponentHandler.class)
public class GithubComponentHandler implements ComponentHandler {

    private static final ComponentDefinition COMPONENT_DEFINITION = component("github")
        .title("GitHub")
        .description("GitHub is a web-based platform for version control and collaboration using Git.")
        .customAction(true)
        .customActionHelp("Github API documentation", "https://docs.github.com/en")
        .categories(ComponentCategory.DEVELOPER_TOOLS)
        .connection(CONNECTION_DEFINITION)
        .actions(
            GithubAddAssigneesToIssueAction.ACTION_DEFINITION,
            GithubAddLabelsToIssueAction.ACTION_DEFINITION,
            GithubCommitFilesToNewBranchAction.ACTION_DEFINITION,
            GithubCreateCommentOnIssueAction.ACTION_DEFINITION,
            GithubCreateForkAction.ACTION_DEFINITION,
            GithubCreateIssueAction.ACTION_DEFINITION,
            GitHubCreatePullRequestAction.ACTION_DEFINITION,
            GithubCreateReleaseAction.ACTION_DEFINITION,
            GithubGetIssueAction.ACTION_DEFINITION,
            GithubGetPullRequestAction.ACTION_DEFINITION,
            GithubGetReleaseByTagAction.ACTION_DEFINITION,
            GithubGetRepositoryContentAction.ACTION_DEFINITION,
            GithubListIssuesAction.ACTION_DEFINITION,
            GithubListPullRequestFilesAction.ACTION_DEFINITION,
            GithubListPullRequestReviewsAction.ACTION_DEFINITION,
            GithubListPullRequestsAction.ACTION_DEFINITION,
            GithubListRepositoryIssuesAction.ACTION_DEFINITION,
            GithubMergePullRequestAction.ACTION_DEFINITION,
            GithubSearchCodeAction.ACTION_DEFINITION,
            GithubSearchIssuesAndPullRequestsAction.ACTION_DEFINITION,
            GithubStarRepositoryAction.ACTION_DEFINITION,
            GithubTriggerWorkflowDispatchAction.ACTION_DEFINITION,
            GithubUpdateIssueAction.ACTION_DEFINITION)
        .icon("path:assets/github.svg")
        .clusterElements(
            tool(GithubAddAssigneesToIssueAction.ACTION_DEFINITION),
            tool(GithubAddLabelsToIssueAction.ACTION_DEFINITION),
            tool(GithubCommitFilesToNewBranchAction.ACTION_DEFINITION),
            tool(GithubCreateCommentOnIssueAction.ACTION_DEFINITION),
            tool(GithubCreateForkAction.ACTION_DEFINITION),
            tool(GithubCreateIssueAction.ACTION_DEFINITION),
            tool(GitHubCreatePullRequestAction.ACTION_DEFINITION),
            tool(GithubCreateReleaseAction.ACTION_DEFINITION),
            tool(GithubGetIssueAction.ACTION_DEFINITION),
            tool(GithubGetPullRequestAction.ACTION_DEFINITION),
            tool(GithubGetReleaseByTagAction.ACTION_DEFINITION),
            tool(GithubGetRepositoryContentAction.ACTION_DEFINITION),
            tool(GithubListIssuesAction.ACTION_DEFINITION),
            tool(GithubListPullRequestFilesAction.ACTION_DEFINITION),
            tool(GithubListPullRequestReviewsAction.ACTION_DEFINITION),
            tool(GithubListPullRequestsAction.ACTION_DEFINITION),
            tool(GithubListRepositoryIssuesAction.ACTION_DEFINITION),
            tool(GithubMergePullRequestAction.ACTION_DEFINITION),
            tool(GithubSearchCodeAction.ACTION_DEFINITION),
            tool(GithubSearchIssuesAndPullRequestsAction.ACTION_DEFINITION),
            tool(GithubStarRepositoryAction.ACTION_DEFINITION),
            tool(GithubTriggerWorkflowDispatchAction.ACTION_DEFINITION),
            tool(GithubUpdateIssueAction.ACTION_DEFINITION))
        .triggers(
            GithubEventsTrigger.TRIGGER_DEFINITION,
            GithubNewIssueTrigger.TRIGGER_DEFINITION,
            GithubNewPullRequestTrigger.TRIGGER_DEFINITION)
        .version(1);

    @Override
    public ComponentDefinition getDefinition() {
        return COMPONENT_DEFINITION;
    }
}

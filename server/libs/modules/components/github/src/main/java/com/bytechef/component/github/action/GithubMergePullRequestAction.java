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

package com.bytechef.component.github.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.github.constant.GithubConstants.COMMIT_MESSAGE;
import static com.bytechef.component.github.constant.GithubConstants.COMMIT_TITLE;
import static com.bytechef.component.github.constant.GithubConstants.MERGE_METHOD;
import static com.bytechef.component.github.constant.GithubConstants.OWNER;
import static com.bytechef.component.github.constant.GithubConstants.OWNER_PROPERTY;
import static com.bytechef.component.github.constant.GithubConstants.PULL_NUMBER;
import static com.bytechef.component.github.constant.GithubConstants.REPOSITORY;
import static com.bytechef.component.github.constant.GithubConstants.SHA;

import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.ResponseType;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.component.definition.TypeReference;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class GithubMergePullRequestAction {

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("mergePullRequest")
        .title("Merge Pull Request")
        .description("Merges a pull request into its base branch.")
        .help("", "https://docs.bytechef.io/reference/components/github_v1#merge-pull-request")
        .properties(
            OWNER_PROPERTY,
            string(REPOSITORY)
                .label("Repository")
                .description("Repository the pull request belongs to.")
                .required(true),
            integer(PULL_NUMBER)
                .label("Pull Request Number")
                .description("The number that identifies the pull request within the repository.")
                .required(true),
            string(MERGE_METHOD)
                .label("Merge Method")
                .description(
                    "The merge method to use. When not set, the repository's default merge method is used.")
                .options(
                    option("Merge", "merge"),
                    option("Squash", "squash"),
                    option("Rebase", "rebase"))
                .required(false),
            string(COMMIT_TITLE)
                .label("Commit Title")
                .description("Title for the automatic commit message.")
                .required(false),
            string(COMMIT_MESSAGE)
                .label("Commit Message")
                .description("Extra detail to append to the automatic commit message.")
                .controlType(ControlType.TEXT_AREA)
                .required(false),
            string(SHA)
                .label("SHA")
                .description(
                    "SHA that the pull request head must match to allow the merge. When the head has moved on, " +
                        "the merge fails.")
                .required(false))
        .output(
            outputSchema(
                object()
                    .properties(
                        string(SHA)
                            .description("The SHA of the merge commit."),
                        bool("merged")
                            .description("Whether the pull request was merged."),
                        string("message")
                            .description("The message GitHub returned for the merge."))))
        .perform(GithubMergePullRequestAction::perform);

    private GithubMergePullRequestAction() {
    }

    public static Map<String, Object> perform(
        Parameters inputParameters, Parameters connectionParameters, Context context) {

        Map<String, Object> body = new LinkedHashMap<>();

        putIfNotBlank(body, "commit_title", inputParameters.getString(COMMIT_TITLE));
        putIfNotBlank(body, "commit_message", inputParameters.getString(COMMIT_MESSAGE));
        putIfNotBlank(body, "merge_method", inputParameters.getString(MERGE_METHOD));
        putIfNotBlank(body, SHA, inputParameters.getString(SHA));

        return context
            .http(http -> http.put(
                "/repos/%s/%s/pulls/%s/merge".formatted(
                    inputParameters.getRequiredString(OWNER), inputParameters.getRequiredString(REPOSITORY),
                    inputParameters.getRequiredInteger(PULL_NUMBER))))
            .body(Http.Body.of(body))
            .configuration(responseType(ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }

    private static void putIfNotBlank(Map<String, Object> body, String key, String value) {
        if (value != null && !value.isBlank()) {
            body.put(key, value);
        }
    }
}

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

import static com.bytechef.component.github.constant.GithubConstants.COMMIT_MESSAGE;
import static com.bytechef.component.github.constant.GithubConstants.COMMIT_TITLE;
import static com.bytechef.component.github.constant.GithubConstants.MERGE_METHOD;
import static com.bytechef.component.github.constant.GithubConstants.OWNER;
import static com.bytechef.component.github.constant.GithubConstants.PULL_NUMBER;
import static com.bytechef.component.github.constant.GithubConstants.REPOSITORY;
import static com.bytechef.component.github.constant.GithubConstants.SHA;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.Context.Http.ResponseType;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockContextSetupExtension.class)
class GithubMergePullRequestActionTest {

    private final ArgumentCaptor<Body> bodyArgumentCaptor = forClass(Body.class);
    private final Map<String, Object> responseMap = Map.of(
        SHA, "6dcb09b5b57875f334f61aebed695e2e4193db5e", "merged", true, "message",
        "Pull Request successfully merged");
    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);

    @Test
    void testPerform(
        Context mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor) {

        Parameters parameters = MockParametersFactory.create(
            Map.of(
                OWNER, "bytechefhq", REPOSITORY, "bytechef", PULL_NUMBER, 42, MERGE_METHOD, "squash",
                COMMIT_TITLE, "Add feature", COMMIT_MESSAGE, "Details", SHA, "abc123"));

        when(mockedHttp.put(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class)))
            .thenReturn(responseMap);

        Map<String, Object> result = GithubMergePullRequestAction.perform(parameters, null, mockedContext);

        assertEquals(responseMap, result);
        assertEquals("/repos/bytechefhq/bytechef/pulls/42/merge", stringArgumentCaptor.getValue());
        assertEquals(
            Body.of(
                Map.of(
                    "commit_title", "Add feature", "commit_message", "Details", "merge_method", "squash", SHA,
                    "abc123"),
                Http.BodyContentType.JSON),
            bodyArgumentCaptor.getValue());

        ConfigurationBuilder configurationBuilder = configurationBuilderArgumentCaptor.getValue();

        assertEquals(ResponseType.JSON, configurationBuilder.build()
            .getResponseType());
    }

    @Test
    void testPerformOmitsEmptyValues(
        Context mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        Map<String, Object> parameterMap = new HashMap<>();

        parameterMap.put(OWNER, "bytechefhq");
        parameterMap.put(REPOSITORY, "bytechef");
        parameterMap.put(PULL_NUMBER, 42);
        parameterMap.put(COMMIT_TITLE, "");
        parameterMap.put(COMMIT_MESSAGE, " ");

        Parameters parameters = MockParametersFactory.create(parameterMap);

        when(mockedHttp.put(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class)))
            .thenReturn(responseMap);

        GithubMergePullRequestAction.perform(parameters, null, mockedContext);

        assertEquals(Body.of(Map.of(), Http.BodyContentType.JSON), bodyArgumentCaptor.getValue());
    }

    @Test
    void testPerformFailsWhenGithubRejectsMerge(Context mockedContext, Executor mockedExecutor, Http mockedHttp) {
        Parameters parameters = MockParametersFactory.create(
            Map.of(OWNER, "bytechefhq", REPOSITORY, "bytechef", PULL_NUMBER, 42));
        ProviderException providerException = ProviderException.getProviderException(
            405, Map.of("message", "Pull Request is not mergeable"));

        when(mockedHttp.put(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.execute())
            .thenThrow(providerException);

        ProviderException thrownException = assertThrows(
            ProviderException.class, () -> GithubMergePullRequestAction.perform(parameters, null, mockedContext));

        assertEquals(providerException, thrownException);
    }
}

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

package com.bytechef.component.google.chat.util;

import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.google.chat.constant.GoogleChatConstants.DISPLAY_NAME;
import static com.bytechef.component.google.chat.constant.GoogleChatConstants.SPACE_TYPE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Configuration;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.Context.Http.ResponseType;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Nikolina Spehar
 */
@ExtendWith(MockContextSetupExtension.class)
class GoogleChatUtilsTest {

    private final Parameters mockedParameters = mock(Parameters.class);
    private final ArgumentCaptor<Object[]> queryArgumentCaptor = forClass(Object[].class);
    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);

    @Test
    void testPerform(
        Context mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ContextFunction<Http, Executor>> httpFunctionArgumentCaptor,
        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor) {

        when(mockedHttp.get(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(queryArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class)))
            .thenReturn(
                Map.of("spaces", List.of(Map.of("name", "testName", DISPLAY_NAME, "testDisplayName"))));

        List<Option<String>> result = GoogleChatUtils.getSpaceNameOptions(
            mockedParameters, mockedParameters, null, "", mockedContext);

        List<Option<String>> expected = List.of(option("testDisplayName", "testName"));

        assertEquals(expected, result);

        Object[] query = queryArgumentCaptor.getValue();

        List<Object> queryParameters = new ArrayList<>();

        queryParameters.add("pageSize");
        queryParameters.add(1000);
        queryParameters.add("pageToken");
        queryParameters.add(null);

        assertEquals(queryParameters, Arrays.asList(query));

        ContextFunction<Http, Executor> capturedFunction = httpFunctionArgumentCaptor.getValue();

        assertNotNull(capturedFunction);

        ConfigurationBuilder configurationBuilder = configurationBuilderArgumentCaptor.getValue();
        Configuration configuration = configurationBuilder.build();
        ResponseType responseType = configuration.getResponseType();

        assertEquals(ResponseType.JSON, responseType);
        assertEquals("/spaces", stringArgumentCaptor.getValue());
    }

    @Test
    void testGetSpaceNameOptionsUsesNameForDirectMessageWithoutDisplayName(
        Context mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        when(mockedHttp.get(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(queryArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class)))
            .thenReturn(
                Map.of(
                    "spaces",
                    List.of(
                        Map.of("name", "spaces/directMessage", SPACE_TYPE, "DIRECT_MESSAGE"),
                        Map.of("name", "spaces/demo", DISPLAY_NAME, "Demo", SPACE_TYPE, "SPACE"))));

        List<Option<String>> result = GoogleChatUtils.getSpaceNameOptions(
            mockedParameters, mockedParameters, null, "", mockedContext);

        List<Option<String>> expected = List.of(
            option("spaces/directMessage", "spaces/directMessage"), option("Demo", "spaces/demo"));

        assertEquals(expected, result);
    }

    @Test
    void testGetSpaceNameOptionsUsesNameForBlankDisplayName(
        Context mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        when(mockedHttp.get(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(queryArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class)))
            .thenReturn(
                Map.of("spaces", List.of(Map.of("name", "spaces/groupChat", DISPLAY_NAME, " "))));

        List<Option<String>> result = GoogleChatUtils.getSpaceNameOptions(
            mockedParameters, mockedParameters, null, "", mockedContext);

        assertEquals(List.of(option("spaces/groupChat", "spaces/groupChat")), result);
    }

    @Test
    void testGetSpaceNameOptionsReadsEveryPage(
        Context mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        when(mockedHttp.get(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(queryArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class)))
            .thenReturn(
                Map.of(
                    "spaces", List.of(Map.of("name", "spaces/demo", DISPLAY_NAME, "Demo")),
                    "nextPageToken", "secondPage"),
                Map.of("spaces", List.of(Map.of("name", "spaces/directMessage", SPACE_TYPE, "DIRECT_MESSAGE"))));

        List<Option<String>> result = GoogleChatUtils.getSpaceNameOptions(
            mockedParameters, mockedParameters, null, "", mockedContext);

        List<Option<String>> expected = List.of(
            option("Demo", "spaces/demo"), option("spaces/directMessage", "spaces/directMessage"));

        assertEquals(expected, result);

        List<Object[]> queries = queryArgumentCaptor.getAllValues();

        assertEquals(2, queries.size());
        assertEquals(Arrays.asList("pageSize", 1000, "pageToken", null), Arrays.asList(queries.get(0)));
        assertEquals(Arrays.asList("pageSize", 1000, "pageToken", "secondPage"), Arrays.asList(queries.get(1)));
    }
}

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

package com.bytechef.component.devto.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.RequestMethod;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import com.bytechef.platform.component.util.OpenApiClientUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockContextSetupExtension.class, ObjectMapperSetupExtension.class
})
class DevtoUpdateArticleActionTest {

    private final ArgumentCaptor<Body> bodyArgumentCaptor = forClass(Body.class);
    private final ArgumentCaptor<RequestMethod> requestMethodArgumentCaptor = forClass(RequestMethod.class);
    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);

    @BeforeEach
    void beforeEach(Http mockedHttp, Executor mockedExecutor, Response mockedResponse) {
        when(mockedHttp.exchange(stringArgumentCaptor.capture(), requestMethodArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.headers(any()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(any(Map.class)))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getStatusCode())
            .thenReturn(200);
        when(mockedResponse.getBody())
            .thenReturn(Map.of("id", 1));
    }

    @Test
    void testPerformSendsAllArticleFields(ActionContext mockedActionContext) {
        Map<String, Object> article = Map.of(
            "title", "Hello", "body_markdown", "# Hello", "published", true, "description", "Greeting",
            "canonical_url", "https://example.com/hello", "tags", List.of("java", "webdev"),
            "series", "Greetings", "main_image", "https://example.com/cover.png", "organization_id", 42);

        Object result = execute(Map.of("articleId", 123, "article", article), mockedActionContext);

        assertEquals(Map.of("id", 1), result);
        assertEquals("/articles/123", stringArgumentCaptor.getValue());
        assertEquals(RequestMethod.PUT, requestMethodArgumentCaptor.getValue());

        Body body = bodyArgumentCaptor.getValue();

        assertEquals(Map.of("article", article), body.getContent());
    }

    @Test
    void testPerformOmitsUnsetArticleFields(ActionContext mockedActionContext) {
        Map<String, Object> article = Map.of("title", "Hello", "body_markdown", "# Hello");

        execute(Map.of("articleId", 123, "article", article), mockedActionContext);

        Body body = bodyArgumentCaptor.getValue();

        assertEquals(Map.of("article", Map.of("title", "Hello", "body_markdown", "# Hello")), body.getContent());
    }

    private static Object execute(Map<String, Object> inputParameters, ActionContext actionContext) {
        return OpenApiClientUtils.execute(
            inputParameters, DevtoUpdateArticleAction.ACTION_DEFINITION.getProperties(), null,
            DevtoUpdateArticleAction.ACTION_DEFINITION.getMetadata(), null, actionContext);
    }
}

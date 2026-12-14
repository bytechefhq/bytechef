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

package com.bytechef.component.cloudbrowser.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

class CloudbrowserActionsTest {

    private final Context context = mock(Context.class);
    private final Http http = mock(Http.class);
    private final Http.Executor request = mock(Http.Executor.class);
    private final Http.Response response = mock(Http.Response.class);
    private final Parameters empty = MockParametersFactory.create(Map.of());

    @Test
    void testUsageReturnsWorkspaceLimits() {
        Map<String, Object> usage = Map.of(
            "plan", "basic", "remainingSeconds", 3600, "runningBrowsers", 2, "concurrencyLimit", 10,
            "periodEndsAt", "2027-01-01T00:00:00Z");

        mockGet("/usage", usage);

        assertEquals(usage, CloudbrowserGetUsageAction.perform(empty, empty, context));
        verify(http).get("/usage");
    }

    @Test
    void testListBrowsersOmitsCursorOnFirstPage() {
        Map<String, Object> page = Map.of("items", List.of(Map.of("id", "br_example", "status", "paused")),
            "nextCursor", "next/page");

        mockGet("/browsers", page);
        when(request.queryParameters("limit", 20)).thenReturn(request);

        assertEquals(page, CloudbrowserListBrowsersAction.perform(empty, empty, context));
        verify(http).get("/browsers");
        verify(request).queryParameters("limit", 20);
        verify(request, never()).queryParameter(anyString(), anyString());
    }

    @Test
    void testListBrowsersPassesOpaqueCursorAndRequestedLimit() {
        Map<String, Object> lastPage = new HashMap<>();

        lastPage.put("items", List.of());
        lastPage.put("nextCursor", null);

        Parameters inputs = MockParametersFactory.create(Map.of("limit", 1, "cursor", "next/page"));

        mockGet("/browsers", lastPage);
        when(request.queryParameters("limit", 1)).thenReturn(request);

        assertEquals(lastPage, CloudbrowserListBrowsersAction.perform(inputs, empty, context));
        verify(request).queryParameters("limit", 1);
        verify(request).queryParameter("cursor", "next/page");
    }

    private void mockGet(String path, Map<String, Object> body) {
        when(context.http(any()))
            .thenAnswer(invocation -> invocation.<ContextFunction<Http, Http.Executor>>getArgument(0)
                .apply(http));
        when(http.get(path)).thenReturn(request);
        when(request.configuration(any())).thenReturn(request);
        when(request.execute()).thenReturn(response);
        when(response.getBody(ArgumentMatchers.<TypeReference<Map<String, Object>>>any())).thenReturn(body);
    }
}

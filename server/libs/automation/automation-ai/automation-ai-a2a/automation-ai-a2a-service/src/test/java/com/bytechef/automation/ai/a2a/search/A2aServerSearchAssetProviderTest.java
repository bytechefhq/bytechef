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

package com.bytechef.automation.ai.a2a.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.service.A2aServerService;
import com.bytechef.automation.search.SearchAssetType;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class A2aServerSearchAssetProviderTest {

    private final A2aServerService a2aServerService = mock(A2aServerService.class);
    private final A2aServerSearchAssetProvider a2aServerSearchAssetProvider =
        new A2aServerSearchAssetProvider(a2aServerService);

    @BeforeEach
    void beforeEach() {
        List<A2aServer> a2aServers = List.of(
            createA2aServer(1L, "Agent development", Environment.DEVELOPMENT),
            createA2aServer(2L, "Agent production", Environment.PRODUCTION),
            createA2aServer(3L, "Other", Environment.PRODUCTION), createA2aServer(4L, null, Environment.PRODUCTION));

        when(a2aServerService.getWorkspaceA2aServers(10L)).thenReturn(a2aServers);
    }

    @Test
    void testReturnsMatchingServersOfEveryEnvironmentWithoutEnvironment() {
        List<A2aServerSearchResult> results = a2aServerSearchAssetProvider.search("AGENT", 10, Set.of(10L));

        assertThat(results).extracting(A2aServerSearchResult::id)
            .containsExactly(1L, 2L);
        assertThat(results).extracting(A2aServerSearchResult::type)
            .containsOnly(SearchAssetType.A2A_SERVER);
    }

    @Test
    void testReturnsOnlyServersOfTheEnvironment() {
        List<A2aServerSearchResult> results = a2aServerSearchAssetProvider.search("agent", 10, Set.of(10L), 2L);

        assertThat(results).extracting(A2aServerSearchResult::id)
            .containsExactly(2L);
    }

    @Test
    void testStopsAtTheLimit() {
        List<A2aServerSearchResult> results = a2aServerSearchAssetProvider.search("agent", 1, Set.of(10L));

        assertThat(results).extracting(A2aServerSearchResult::id)
            .containsExactly(1L);
    }

    @Test
    void testDeclaresTheA2aServerType() {
        assertThat(a2aServerSearchAssetProvider.getAssetType()).isEqualTo(SearchAssetType.A2A_SERVER);
    }

    private static A2aServer createA2aServer(long id, String name, Environment environment) {
        A2aServer a2aServer = mock(A2aServer.class);

        when(a2aServer.getEnvironment()).thenReturn(environment);
        when(a2aServer.getId()).thenReturn(id);
        when(a2aServer.getName()).thenReturn(name);

        return a2aServer;
    }
}

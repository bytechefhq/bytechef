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

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.service.A2aServerService;
import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
class A2aServerSearchAssetProvider implements SearchAssetProvider {

    private final A2aServerService a2aServerService;

    A2aServerSearchAssetProvider(A2aServerService a2aServerService) {
        this.a2aServerService = a2aServerService;
    }

    @Override
    public List<A2aServerSearchResult> search(String query, int limit, Set<Long> workspaceIds) {
        return search(query, limit, workspaceIds, null);
    }

    @Override
    public List<A2aServerSearchResult> search(
        String query, int limit, Set<Long> workspaceIds, @Nullable Long environmentId) {

        String queryLower = query.toLowerCase(Locale.ROOT);

        return workspaceIds.stream()
            .flatMap(workspaceId -> a2aServerService.getWorkspaceA2aServers(workspaceId)
                .stream())
            .filter(a2aServer -> isInEnvironment(a2aServer, environmentId))
            .filter(a2aServer -> containsIgnoreCase(a2aServer.getName(), queryLower))
            .limit(limit)
            .map(a2aServer -> new A2aServerSearchResult(
                a2aServer.getId(), a2aServer.getName(), a2aServer.getDescription()))
            .toList();
    }

    @Override
    public SearchAssetType getAssetType() {
        return SearchAssetType.A2A_SERVER;
    }

    private static boolean containsIgnoreCase(@Nullable String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }

    private static boolean isInEnvironment(A2aServer a2aServer, @Nullable Long environmentId) {
        if (environmentId == null) {
            return true;
        }

        return a2aServer.getEnvironment()
            .ordinal() == environmentId;
    }
}

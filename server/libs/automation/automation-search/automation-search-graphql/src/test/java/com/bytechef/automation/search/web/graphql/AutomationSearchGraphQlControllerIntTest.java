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

package com.bytechef.automation.search.web.graphql;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.search.SearchAssetType;
import com.bytechef.automation.search.SearchResult;
import com.bytechef.automation.search.facade.AutomationSearchFacade;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = AutomationSearchGraphQlController.class)
@GraphQlTest(
    controllers = AutomationSearchGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "spring.graphql.schema.locations=classpath*:graphql/**/"
    })
class AutomationSearchGraphQlControllerIntTest {

    private static final Set<SearchAssetType> ALL_TYPES = EnumSet.allOf(SearchAssetType.class);

    private static final String SEARCH_QUERY = """
        query {
            automationSearch(query: "invoice", limit: 5) {
                id
                name
                description
                type
            }
        }
        """;

    @MockitoBean
    private AutomationSearchFacade automationSearchFacade;

    @Autowired
    private GraphQlTester graphQlTester;

    @ParameterizedTest
    @EnumSource(SearchAssetType.class)
    void testAutomationSearchReturnsEveryAssetType(SearchAssetType searchAssetType) {
        String resultName = "Invoice " + searchAssetType.name();

        List<SearchResult<?>> searchResults = List.of(
            new ConnectionSearchResult(1L, resultName, "description", searchAssetType));

        when(automationSearchFacade.search("invoice", 5, ALL_TYPES, null, null)).thenReturn(searchResults);

        graphQlTester.document(SEARCH_QUERY)
            .execute()
            .errors()
            .verify()
            .path("automationSearch[0].id")
            .entity(String.class)
            .isEqualTo("1")
            .path("automationSearch[0].name")
            .entity(String.class)
            .isEqualTo(resultName)
            .path("automationSearch[0].type")
            .entity(String.class)
            .isEqualTo(searchAssetType.name());

        verify(automationSearchFacade).search("invoice", 5, ALL_TYPES, null, null);
    }

    @Test
    void testAutomationSearchUsesDefaultLimit() {
        when(automationSearchFacade.search("invoice", 100, ALL_TYPES, null, null)).thenReturn(List.of());

        graphQlTester.document("""
            query {
                automationSearch(query: "invoice") {
                    id
                }
            }
            """)
            .execute()
            .path("automationSearch")
            .entityList(Object.class)
            .hasSize(0);

        verify(automationSearchFacade).search("invoice", 100, ALL_TYPES, null, null);
    }

    @Test
    void testAutomationSearchPassesTheRequestedTypes() {
        when(automationSearchFacade.search("invoice", 100, Set.of(SearchAssetType.WORKFLOW), null, null))
            .thenReturn(List.of());

        graphQlTester.document("""
            query {
                automationSearch(query: "invoice", types: [WORKFLOW]) {
                    id
                }
            }
            """)
            .execute()
            .path("automationSearch")
            .entityList(Object.class)
            .hasSize(0);

        verify(automationSearchFacade).search("invoice", 100, Set.of(SearchAssetType.WORKFLOW), null, null);
    }

    @Test
    void testAutomationSearchTreatsEmptyTypesAsEveryType() {
        when(automationSearchFacade.search("invoice", 100, ALL_TYPES, null, null)).thenReturn(List.of());

        graphQlTester.document("""
            query {
                automationSearch(query: "invoice", types: []) {
                    id
                }
            }
            """)
            .execute()
            .path("automationSearch")
            .entityList(Object.class)
            .hasSize(0);

        verify(automationSearchFacade).search("invoice", 100, ALL_TYPES, null, null);
    }

    @Test
    void testAutomationSearchReturnsTheProjectWorkflowId() {
        List<SearchResult<?>> searchResults = List.of(
            new ProjectSearchResult(1L, "Invoice project", null, 42L),
            new ProjectSearchResult(2L, "Invoice drafts", null, null));

        when(automationSearchFacade.search("invoice", 100, Set.of(SearchAssetType.PROJECT), null, null))
            .thenReturn(searchResults);

        graphQlTester.document("""
            query {
                automationSearch(query: "invoice", types: [PROJECT]) {
                    id
                    ... on ProjectSearchResult {
                        projectWorkflowId
                    }
                }
            }
            """)
            .execute()
            .errors()
            .verify()
            .path("automationSearch[0].projectWorkflowId")
            .entity(String.class)
            .isEqualTo("42")
            .path("automationSearch[1].projectWorkflowId")
            .valueIsNull();
    }

    @Test
    void testAutomationSearchPassesTheWorkspaceAndEnvironment() {
        when(automationSearchFacade.search("invoice", 100, ALL_TYPES, 1049L, 2L)).thenReturn(List.of());

        graphQlTester.document("""
            query {
                automationSearch(query: "invoice", workspaceId: "1049", environmentId: "2") {
                    id
                }
            }
            """)
            .execute()
            .errors()
            .verify();

        verify(automationSearchFacade).search("invoice", 100, ALL_TYPES, 1049L, 2L);
    }

    private record ConnectionSearchResult(Long id, String name, String description, SearchAssetType type)
        implements SearchResult<Long> {
    }

    private record ProjectSearchResult(Long id, String name, String description, Long projectWorkflowId)
        implements SearchResult<Long> {

        @Override
        public SearchAssetType type() {
            return SearchAssetType.PROJECT;
        }
    }
}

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

package com.bytechef.platform.mcp.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.configuration.dto.McpServerCatalogEntryDTO;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class McpServerCatalogUrlMatcherTest {

    @Test
    void testMatchesExactUrl() {
        assertThat(
            McpServerCatalogUrlMatcher.matches(getEntry("https://mcp.notion.com/mcp"), "https://mcp.notion.com/mcp"))
                .isTrue();
    }

    @Test
    void testMatchesIgnoringOneTrailingSlash() {
        assertThat(
            McpServerCatalogUrlMatcher.matches(getEntry("https://mcp.notion.com/mcp"), "https://mcp.notion.com/mcp/"))
                .isTrue();
        assertThat(
            McpServerCatalogUrlMatcher.matches(getEntry("https://mcp.notion.com/mcp/"), "https://mcp.notion.com/mcp"))
                .isTrue();
    }

    @Test
    void testMatchesIgnoringSurroundingWhitespace() {
        assertThat(McpServerCatalogUrlMatcher.matches(getEntry("https://mcp.notion.com/mcp"),
            "  https://mcp.notion.com/mcp \n"))
                .isTrue();
    }

    @Test
    void testMatchesIgnoringSchemeAndHostCase() {
        assertThat(
            McpServerCatalogUrlMatcher.matches(getEntry("https://mcp.notion.com/mcp"), "HTTPS://MCP.Notion.com/mcp"))
                .isTrue();
        assertThat(
            McpServerCatalogUrlMatcher.matches(getEntry("https://mcp.notion.com/mcp"), "https://mcp.notion.com/MCP"))
                .isFalse();
    }

    @Test
    void testMatchesFilledInUrlParameters() {
        McpServerCatalogEntryDTO entry = getEntry("https://{workspace}.example.com/mcp/{region}");

        assertThat(McpServerCatalogUrlMatcher.matches(entry, "https://acme.example.com/mcp/eu")).isTrue();
        assertThat(McpServerCatalogUrlMatcher.matches(entry, "https://acme.example.com/mcp/eu/")).isTrue();
    }

    @Test
    void testDoesNotMatchUrlParametersOnAnotherHost() {
        McpServerCatalogEntryDTO entry = getEntry("https://{workspace}.example.com/mcp");

        assertThat(McpServerCatalogUrlMatcher.matches(entry, "https://acme.example.org/mcp")).isFalse();
        assertThat(McpServerCatalogUrlMatcher.matches(entry, "https://acme.evil.com/.example.com/mcp")).isFalse();
    }

    @Test
    void testDoesNotMatchAnotherUrl() {
        assertThat(
            McpServerCatalogUrlMatcher.matches(getEntry("https://mcp.notion.com/mcp"), "https://mcp.linear.app/mcp"))
                .isFalse();
        assertThat(McpServerCatalogUrlMatcher.matches(getEntry("https://mcp.notion.com/mcp"),
            "https://mcp.notion.com/mcp/sse"))
                .isFalse();
        assertThat(McpServerCatalogUrlMatcher.matches(getEntry("https://mcp.notion.com/mcp"), null)).isFalse();
    }

    private static McpServerCatalogEntryDTO getEntry(String url) {
        return new McpServerCatalogEntryDTO(
            "slug", "Title", null, url, List.of(), "httpStreamable", null, null, null);
    }
}

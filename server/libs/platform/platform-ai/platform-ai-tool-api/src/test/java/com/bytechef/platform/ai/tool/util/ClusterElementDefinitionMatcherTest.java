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

package com.bytechef.platform.ai.tool.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.component.domain.ClusterElementDefinition;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ClusterElementDefinitionMatcherTest {

    @Test
    void testMatchDoesNotMatchAPartOfAWord() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("airtable", "updateRecord", "Update Record", "Updates a record."),
            definition("dateHelper", "getCurrentDate", "Get Current Date", "Returns the current date."));

        assertThat(match(definitions, "current date")).containsExactly("dateHelper.getCurrentDate");
    }

    @Test
    void testMatchReturnsNothingWhenOnlyTheLessTellingWordMatches() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("cryptoHelper", "pgpEncrypt", "PGP Encrypt", "Encrypts text with a public key."),
            definition("facebookPages", "createPost", "Create Post", "Creates a public post."),
            definition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."));

        assertThat(match(definitions, "public holidays")).isEmpty();
    }

    @Test
    void testMatchMatchesOtherFormsOfAWord() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("googleMail", "sendEmail", "Send Email", "Sends an email."),
            definition("googleBigQuery", "query", "Query", "Runs a SQL statement."));

        assertThat(match(definitions, "sending emails")).containsExactly("googleMail.sendEmail");
        assertThat(match(definitions, "queries")).containsExactly("googleBigQuery.query");
    }

    @Test
    void testMatchMatchesTheWordsInsideACamelCaseName() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("microsoftOutlook365", "forwardMail", "Forward", "Forwards it."),
            definition("whatsApp", "sendMessage", "Send Message", "Sends a message."),
            definition("twilio", "sendSMS", "Send", "Sends it."));

        assertThat(match(definitions, "outlook")).containsExactly("microsoftOutlook365.forwardMail");
        assertThat(match(definitions, "whatsapp")).containsExactly("whatsApp.sendMessage");
        assertThat(match(definitions, "sms")).containsExactly("twilio.sendSMS");
    }

    @Test
    void testMatchRanksANameMatchAboveADescriptionMatch() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("amplitude", "createUser", "Create User", "Creates a user to email or send events for."),
            definition("googleMail", "sendEmail", "Send Email", "Sends an email."));

        assertThat(match(definitions, "send email")).startsWith("googleMail.sendEmail");
    }

    @Test
    void testMatchDropsTheElementsFarBelowTheBestMatch() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."),
            definition("vbout", "createPost", "Create Post", "Creates a post to send as a message."));

        assertThat(match(definitions, "send slack message")).containsExactly("slack.sendChannelMessage");
    }

    @Test
    void testMatchKeepsTheElementsOfAComponentTheQueryNames() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("jira", "createIssue", "Create Issue", "Creates an issue."),
            definition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."));

        assertThat(match(definitions, "jira unknownword otherword")).containsExactly("jira.createIssue");
    }

    @Test
    void testMatchKeepsAnElementMatchingThreeWordsOfALongQuery() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("googleCalendar", "getEvents", "Get Events", "Lists the events."),
            definition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."));

        assertThat(match(definitions, "list calendar events for next busy work week"))
            .containsExactly("googleCalendar.getEvents");
    }

    @Test
    void testMatchFindsTheOutlookEmailElements() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("microsoftOutlook365", "sendEmail", "Send Email", "Sends a new email message."),
            definition("microsoftOutlook365", "getEmail", "Get Email", "Gets the specified email message."),
            definition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."));

        assertThat(match(definitions, "outlook email")).containsExactly(
            "microsoftOutlook365.sendEmail", "microsoftOutlook365.getEmail");
        assertThat(match(definitions, "read outlook email")).startsWith("microsoftOutlook365.getEmail");
    }

    @Test
    void testMatchFindsTheElementThatReadsASpreadsheet() {
        List<ClusterElementDefinition> definitions = List.of(
            definition(
                "googleSheets", "createSpreadsheet", "Create Spreadsheet", "Create a new spreadsheet in a folder."),
            definition("googleSheets", "getRows", "Get Rows", "Get all rows from a Google Sheet."),
            definition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."));

        assertThat(match(definitions, "read spreadsheet")).startsWith("googleSheets.getRows");
    }

    @Test
    void testMatchFindsAnElementByASynonym() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("googleMail", "getEmail", "Get Email", "Get an email."),
            definition("mathHelper", "addition", "Addition", "Adds two numbers."),
            definition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."));

        assertThat(match(definitions, "arithmetic")).containsExactly("mathHelper.addition");
        assertThat(match(definitions, "gmail")).containsExactly("googleMail.getEmail");
    }

    @Test
    void testMatchFindsADatabaseByItsShortNameAndBySql() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("csvFile", "reader", "Read CSV file", "Reads rows from a CSV file."),
            definition("mysql", "reader", "Read table rows", "Reads rows from a table."),
            definition("oracleSql", "reader", "Read table rows", "Reads rows from a table."),
            definition("postgresql", "reader", "Read table rows", "Reads rows from a table."));

        assertThat(match(definitions, "postgres")).containsExactly("postgresql.reader");
        assertThat(match(definitions, "sql")).containsExactlyInAnyOrder(
            "mysql.reader", "oracleSql.reader", "postgresql.reader");
    }

    @Test
    void testMatchKeepsAnElementMatchingHalfOfTheQuery() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("csvFile", "reader", "Read CSV file", "Reads rows from a CSV file."),
            definition("oracleSql", "reader", "Read table rows", "Reads rows from a table."));

        assertThat(match(definitions, "oracle database")).containsExactly("oracleSql.reader");
    }

    @Test
    void testMatchSplitsLettersFromDigits() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("microsoft365", "getUser", "Get User", "Gets a user."),
            definition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."));

        assertThat(match(definitions, "microsoft")).containsExactly("microsoft365.getUser");
        assertThat(match(definitions, "365")).containsExactly("microsoft365.getUser");
    }

    @Test
    void testMatchReturnsOnlyTheLatestVersionOfAComponent() {
        ClusterElementDefinition latestDefinition = definition("googleSheets", 10, "getRows", "Get Rows", "Gets rows.");
        ClusterElementDefinition slackDefinition = definition(
            "slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel.");

        List<ClusterElementDefinition> definitions = List.of(
            definition("googleSheets", 2, "getRows", "Get Rows", "Gets rows."), latestDefinition,
            definition("googleSheets", 9, "getRows", "Get Rows", "Gets rows."), slackDefinition);

        assertThat(ClusterElementDefinitionMatcher.match(definitions, "google sheets"))
            .containsExactly(latestDefinition);
        assertThat(ClusterElementDefinitionMatcher.match(definitions, null))
            .containsExactly(latestDefinition, slackDefinition);
    }

    @Test
    void testMatchLeavesOutAnElementThatTheLatestVersionNoLongerHas() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("googleSheets", 1, "clearSheet", "Clear Sheet", "Clears a sheet."),
            definition("googleSheets", 2, "getRows", "Get Rows", "Gets rows."));

        assertThat(match(definitions, "clear sheet")).doesNotContain("googleSheets.clearSheet");
        assertThat(match(definitions, "")).containsExactly("googleSheets.getRows");
    }

    @Test
    void testMatchReturnsEverythingForAQueryWithoutASearchWord() {
        List<ClusterElementDefinition> definitions = List.of(
            definition("jira", "createIssue", "Create Issue", "Creates an issue."),
            definition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."));

        assertThat(match(definitions, "of the")).containsExactly("jira.createIssue", "slack.sendChannelMessage");
    }

    @Test
    void testMatchAcceptsAnElementWithoutTitleAndDescription() {
        List<ClusterElementDefinition> definitions = List.of(definition("airtable", "write", null, null));

        assertThat(match(definitions, "airtable")).containsExactly("airtable.write");
    }

    @Test
    void testHasSearchWord() {
        assertThat(ClusterElementDefinitionMatcher.hasSearchWord("rows of a table")).isTrue();
        assertThat(ClusterElementDefinitionMatcher.hasSearchWord("таблица")).isTrue();
        assertThat(ClusterElementDefinitionMatcher.hasSearchWord("of the")).isFalse();
        assertThat(ClusterElementDefinitionMatcher.hasSearchWord("- x")).isFalse();
        assertThat(ClusterElementDefinitionMatcher.hasSearchWord("")).isFalse();
    }

    private static List<String> match(List<ClusterElementDefinition> definitions, String query) {
        List<ClusterElementDefinition> matchingDefinitions = ClusterElementDefinitionMatcher.match(definitions, query);

        return matchingDefinitions.stream()
            .map(definition -> definition.getComponentName() + "." + definition.getName())
            .toList();
    }

    private static ClusterElementDefinition definition(
        String componentName, String name, @Nullable String title, @Nullable String description) {

        return definition(componentName, 1, name, title, description);
    }

    private static ClusterElementDefinition definition(
        String componentName, int componentVersion, String name, @Nullable String title,
        @Nullable String description) {

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn(componentName);
        when(clusterElementDefinition.getComponentVersion()).thenReturn(componentVersion);
        when(clusterElementDefinition.getName()).thenReturn(name);
        when(clusterElementDefinition.getTitle()).thenReturn(title);
        when(clusterElementDefinition.getDescription()).thenReturn(description);

        return clusterElementDefinition;
    }
}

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

package com.bytechef.automation.ai.agent.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.ai.agent.exception.AiAgentErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class AiAgentSettingsUtilsTest {

    private static final String FORMULA_MESSAGE = "Who Can Answer takes fixed people, not formulas.";
    private static final String NOBODY_MESSAGE = "Who Can Answer lists nobody. Add a person, or remove the list.";
    private static final String UNKNOWN_PERSON_MESSAGE = "without a known place or without an ID";

    @Test
    void testMissingRespondentsAreEmpty() {
        assertThat(AiAgentSettingsUtils.getRespondents(Map.of("streamResponse", true))).isEmpty();
    }

    @Test
    void testRespondentsAreRead() {
        assertThat(
            AiAgentSettingsUtils.getRespondents(
                settings(
                    List.of(
                        Map.of("place", "BYTECHEF", "id", " ana@example.com ", "name", "Ana"),
                        Map.of("place", "SLACK", "id", "U1")))))
                            .contains(
                                List.of(
                                    new Respondent(Place.BYTECHEF, "ana@example.com", "Ana"),
                                    new Respondent(Place.SLACK, "U1", null)));
    }

    @Test
    void testNullRespondentsAreRefused() {
        assertRefused(null, NOBODY_MESSAGE);
    }

    @Test
    void testEmptyRespondentsAreRefused() {
        assertRefused(List.of(), NOBODY_MESSAGE);
    }

    @Test
    void testRespondentsThatAreNoListAreRefused() {
        assertRefused("ana@example.com", "Who Can Answer must be a list of people.");
    }

    @Test
    void testUnknownPlaceIsRefused() {
        assertRefused(List.of(Map.of("place", "FAX", "id", "1")), UNKNOWN_PERSON_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "  ", "=fromAi('person', 'STRING')"
    })
    void testIdWithoutAPersonIsRefused(String id) {
        assertRefused(List.of(Map.of("place", "BYTECHEF", "id", id)), UNKNOWN_PERSON_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "${trigger_1.email}", "ana${x}@example.com", "=x", " =x"
    })
    void testFormulaIsRefused(String id) {
        assertRefused(List.of(Map.of("place", "BYTECHEF", "id", id)), FORMULA_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "ana", "ana@", "@example.com", "ana ana@example.com", "ana@exa mple.com"
    })
    void testAByteChefPersonNeedsAnEmailAnAccountCanHave(String id) {
        assertRefused(List.of(Map.of("place", "BYTECHEF", "id", id)), "needs the email of a ByteChef account");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "ana@corp.local", "ana@corp.internal", "ana@corp.lan", "ana@localhost", "ana@example.com"
    })
    void testAnEmailThatAnAccountTakesIsTaken(String id) {
        assertThat(
            AiAgentSettingsUtils.getRespondents(settings(List.of(Map.of("place", "BYTECHEF", "id", id)))))
                .contains(List.of(new Respondent(Place.BYTECHEF, id, null)));
    }

    @Test
    void testOtherPlacesNeedNoEmail() {
        assertThat(AiAgentSettingsUtils.getRespondents(settings(List.of(Map.of("place", "SLACK", "id", "U1")))))
            .contains(List.of(new Respondent(Place.SLACK, "U1", null)));
    }

    @Test
    void testAtMostFiftyPeopleAreTaken() {
        assertThat(AiAgentSettingsUtils.getRespondents(settings(people(50))))
            .hasValueSatisfying(respondents -> assertThat(respondents).hasSize(50));

        assertRefused(people(51), "Who Can Answer takes at most 50 people.");
    }

    @Test
    void testTheFirstOfTwoEqualPeopleStays() {
        assertThat(
            AiAgentSettingsUtils.getRespondents(
                settings(
                    List.of(
                        Map.of("place", "BYTECHEF", "id", "ana@example.com", "name", "Ana"),
                        Map.of("place", "BYTECHEF", "id", "ANA@example.com", "name", "Other"),
                        Map.of("place", "MICROSOFT_TEAMS_BOT", "id", "ab-1"),
                        Map.of("place", "MICROSOFT_TEAMS_BOT", "id", "AB-1"),
                        Map.of("place", "SLACK", "id", "U1"),
                        Map.of("place", "SLACK", "id", "u1"),
                        Map.of("place", "SLACK", "id", "U1")))))
                            .contains(
                                List.of(
                                    new Respondent(Place.BYTECHEF, "ana@example.com", "Ana"),
                                    new Respondent(Place.MICROSOFT_TEAMS_BOT, "ab-1", null),
                                    new Respondent(Place.SLACK, "U1", null),
                                    new Respondent(Place.SLACK, "u1", null)));
    }

    private static void assertRefused(Object respondents, String message) {
        assertThatThrownBy(() -> AiAgentSettingsUtils.getRespondents(settings(respondents)))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining(message)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.RESPONDENTS_INVALID.getErrorKey()));
    }

    private static List<Map<String, String>> people(int count) {
        return IntStream.range(0, count)
            .mapToObj(index -> Map.of("place", "BYTECHEF", "id", "person" + index + "@example.com"))
            .toList();
    }

    private static Map<String, Object> settings(Object respondents) {
        Map<String, Object> settings = new HashMap<>();

        settings.put("respondents", respondents);

        return settings;
    }
}

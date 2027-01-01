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

package com.bytechef.platform.component.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ComponentDsl.ModifiableArrayProperty;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ObjectProperty;
import com.bytechef.component.definition.Property.StringProperty;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RespondentsTest {

    private static final String MALFORMED_ENTRY_MESSAGE =
        "Who Can Answer has an entry without a known place or without an ID. Choose a place and enter the person's ID.";

    private static final String NOBODY_LISTED_MESSAGE = "Who Can Answer lists nobody, so nobody could answer.";

    private static final String NOBODY_REACHABLE_MESSAGE =
        "Nobody on the Who Can Answer list can answer through the chosen channels. Add a channel for one of them, or " +
            "a ByteChef account, which can answer on the page.";

    @Test
    void testRequestParametersCarryThePlacesAndTheByteChefEmails() {
        List<Respondent> respondents = List.of(
            new Respondent(Place.SLACK, "U1ABC", "Ana"), new Respondent(Place.SLACK, "U2DEF", null),
            new Respondent(Place.BYTECHEF, "ana@example.com", "Ana"));

        assertThat(Respondents.toRequestParameters(respondents)).isEqualTo(
            Map.of(
                "respondentEmails", List.of("ana@example.com"), "respondentPlaces", List.of("SLACK", "BYTECHEF"),
                "respondentsRestricted", true));
        assertThat(Respondents.toRequestParameters(null)).isEmpty();
    }

    @Test
    void testRequestParametersOfAListWithoutAByteChefAccountHaveNoEmails() {
        Map<String, Object> slackParameters = Respondents.toRequestParameters(
            List.of(new Respondent(Place.SLACK, "U1ABC", "Ana")));

        assertThat(slackParameters).containsEntry("respondentEmails", List.of());

        Map<String, Object> repeatedParameters = Respondents.toRequestParameters(
            List.of(
                new Respondent(Place.BYTECHEF, " ana@example.com ", "Ana"),
                new Respondent(Place.BYTECHEF, "ANA@example.com", null),
                new Respondent(Place.BYTECHEF, "bob@example.com", "Bob")));

        assertThat(repeatedParameters)
            .containsEntry("respondentEmails", List.of("ana@example.com", "bob@example.com"));
    }

    @Test
    void testWithoutEmailsLeavesTheOriginalAlone() {
        Map<String, Object> parameters = Map.of("formTitle", "Approve", "respondentEmails", List.of("ana@example.com"));

        assertThat(Respondents.withoutEmails(parameters)).isEqualTo(Map.of("formTitle", "Approve"));
        assertThat(parameters).containsKey("respondentEmails");
    }

    @Test
    void testRemoveFromRemovesEverythingAboutTheList() {
        Map<String, Object> parameters = new HashMap<>(Map.of(
            "formTitle", "Approve", "respondentConnectionIds", List.of(10L), "respondentEmails",
            List.of("ana@example.com"), "respondentPlaces", List.of("SLACK"), "respondents", List.of(),
            "respondentsRestricted", true));

        Respondents.removeFrom(parameters);

        assertThat(parameters).isEqualTo(Map.of("formTitle", "Approve"));
    }

    @Test
    void testProperty() {
        ModifiableArrayProperty property = Respondents.property();

        assertThat(property.getName()).isEqualTo("respondents");
        assertThat(property.getLabel()).contains("Who Can Answer");
        assertThat(property.getDescription()).contains(
            "Only these people can answer. Leave empty to let anyone who gets the message or the link answer. For " +
                "ByteChef, enter the account's email.");
        assertThat(property.getAdvancedOption()).isTrue();
        assertThat(property.getRequired()).isFalse();

        List<? extends Property> items = property.getItems();

        ObjectProperty itemProperty = (ObjectProperty) items.getFirst();

        List<? extends Property> itemProperties = itemProperty.getProperties();

        assertThat(itemProperties)
            .extracting(Property::getName)
            .containsExactly("place", "id", "name");
        assertThat(itemProperties)
            .extracting(Property::getRequired)
            .containsExactly(true, true, false);

        StringProperty placeProperty = (StringProperty) itemProperties.getFirst();

        List<? extends Option<String>> options = placeProperty.getOptions();

        assertThat(options)
            .extracting(Option::getLabel)
            .containsExactly("Slack", "Telegram", "Discord", "WhatsApp", "Microsoft Teams Bot", "ByteChef");
        assertThat(options)
            .extracting(Option::getValue)
            .containsExactly("SLACK", "TELEGRAM", "DISCORD", "WHATSAPP", "MICROSOFT_TEAMS_BOT", "BYTECHEF");
    }

    @Test
    void testMetadataConstantIsTheSameKey() {
        assertThat(MetadataConstants.RESPONDENTS).isEqualTo(Respondents.RESPONDENTS);
    }

    @Test
    void testAbsentMeansNoList() {
        assertThat(Respondents.read(ParametersFactory.create(Map.of("question", "Ready?")))).isEmpty();
        assertThat(Respondents.fromContinueParameters(Map.of("question", "Ready?"))).isEmpty();
    }

    @Test
    void testNullIsAListOfNobody() {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("respondents", null);

        assertThat(Respondents.read(ParametersFactory.create(parameters))).contains(List.of());
        assertThat(Respondents.fromContinueParameters(parameters)).contains(List.of());
    }

    @Test
    void testSetButEmptyStaysEmpty() {
        assertThat(Respondents.read(ParametersFactory.create(Map.of("respondents", List.of()))))
            .contains(List.of());
    }

    @Test
    void testReadTrimsTheIdAndKeepsTheName() {
        assertThat(
            read(
                Map.of("place", "SLACK", "id", " U1ABC ", "name", "Ana"),
                Map.of("place", "TELEGRAM", "id", 42L),
                Map.of("place", "BYTECHEF", "id", "ana@example.com", "name", " ")))
                    .containsExactly(
                        new Respondent(Place.SLACK, "U1ABC", "Ana"), new Respondent(Place.TELEGRAM, "42", null),
                        new Respondent(Place.BYTECHEF, "ana@example.com", null));
    }

    @Test
    void testMalformedEntryFails() {
        Map<String, Object> entryWithoutId = new HashMap<>();

        entryWithoutId.put("place", "SLACK");
        entryWithoutId.put("id", null);

        List<Object> malformedEntries = List.of(
            Map.of("id", "U1ABC"), Map.of("place", "SIGNAL", "id", "1"), Map.of("place", "slack", "id", "1"),
            Map.of("place", "SLACK"), entryWithoutId, Map.of("place", "SLACK", "id", "  "),
            Map.of("place", "SLACK", "id", Map.of("name", "id", "type", "STRING")),
            Map.of("place", "SLACK", "id", "=fromAi('id', 'STRING')"), "U1ABC");

        for (Object malformedEntry : malformedEntries) {
            List<Object> entries = List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com"), malformedEntry);

            assertThatThrownBy(() -> Respondents.read(ParametersFactory.create(Map.of("respondents", entries))))
                .as(malformedEntry.toString())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(MALFORMED_ENTRY_MESSAGE);
        }
    }

    @Test
    void testValueThatIsNotAListFails() {
        for (Object value : List.of("", "U1ABC", Map.of("place", "SLACK", "id", "U1ABC"))) {
            assertThatThrownBy(() -> Respondents.read(ParametersFactory.create(Map.of("respondents", value))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Who Can Answer must be a list of people.");
        }
    }

    @Test
    void testEmptyListFailsBeforeAsking() {
        assertThatThrownBy(() -> Respondents.checkBeforeAsking(List.of(), List.of("slack")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(NOBODY_LISTED_MESSAGE);
    }

    @Test
    void testNobodyReachableFails() {
        List<Respondent> respondents = List.of(new Respondent(Place.TELEGRAM, "42", null));

        assertThatThrownBy(() -> Respondents.checkBeforeAsking(respondents, List.of("slack", "email")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(NOBODY_REACHABLE_MESSAGE);
        assertThatThrownBy(() -> Respondents.checkBeforeAsking(respondents, List.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(NOBODY_REACHABLE_MESSAGE);
    }

    @Test
    void testOneReachableEntryIsEnough() {
        assertThatCode(
            () -> Respondents.checkBeforeAsking(
                List.of(new Respondent(Place.TELEGRAM, "42", null), new Respondent(Place.SLACK, "U1ABC", null)),
                List.of("email", "slack")))
                    .doesNotThrowAnyException();
    }

    @Test
    void testByteChefEntryIsAlwaysReachable() {
        List<Respondent> respondents = List.of(new Respondent(Place.BYTECHEF, "ana@example.com", null));

        assertThatCode(() -> Respondents.checkBeforeAsking(respondents, List.of("email")))
            .doesNotThrowAnyException();
        assertThatCode(() -> Respondents.checkBeforeAsking(respondents, List.of()))
            .doesNotThrowAnyException();
    }

    @Test
    void testListedPersonWhoseChannelFailedCannotAnswerThroughTheOthers() {
        List<Respondent> respondents = List.of(new Respondent(Place.SLACK, "U1", null));

        assertThat(Respondents.canAnswerAfterDelivery(respondents, List.of("email"))).isFalse();
        assertThat(Respondents.canAnswerAfterDelivery(respondents, List.of("email", "slack"))).isTrue();
        assertThat(Respondents.canAnswerAfterDelivery(respondents, List.of())).isFalse();
    }

    @Test
    void testByteChefAccountCanAnswerOnceSomeChannelDelivered() {
        List<Respondent> respondents = List.of(
            new Respondent(Place.SLACK, "U1", null), new Respondent(Place.BYTECHEF, "ana@example.com", null));

        assertThat(Respondents.canAnswerAfterDelivery(respondents, List.of("email"))).isTrue();
        assertThat(Respondents.canAnswerAfterDelivery(respondents, List.of())).isFalse();
    }

    @Test
    void testWithoutAListAnyDeliveredChannelIsEnough() {
        assertThat(Respondents.canAnswerAfterDelivery(null, List.of("email"))).isTrue();
        assertThat(Respondents.canAnswerAfterDelivery(null, List.of())).isFalse();
    }

    @Test
    void testPlaceOfNamesOnlyTheChannelsThatKnowThePerson() {
        assertThat(Respondents.placeOf("slack")).isEqualTo(Place.SLACK);
        assertThat(Respondents.placeOf("telegram")).isEqualTo(Place.TELEGRAM);
        assertThat(Respondents.placeOf("discord")).isEqualTo(Place.DISCORD);
        assertThat(Respondents.placeOf("whatsApp")).isEqualTo(Place.WHATSAPP);
        assertThat(Respondents.placeOf("microsoftTeamsBot")).isEqualTo(Place.MICROSOFT_TEAMS_BOT);

        for (String componentName : List.of(
            "approvalTask", "chat", "email", "googleMail", "infobip", "mattermost", "rocketchat", "twilio")) {

            assertThat(Respondents.placeOf(componentName)).isNull();
        }
    }

    @Test
    void testMatchingIgnoresSpacesAndCaseForEmail() {
        assertThat(matches(Place.BYTECHEF, " Ana@Example.com ", "ana@example.com")).isTrue();
        assertThat(matches(Place.BYTECHEF, "ana@example.com", " ANA@example.com")).isTrue();
        assertThat(matches(Place.BYTECHEF, "ana@example.com", "iva@example.com")).isFalse();
    }

    @Test
    void testMatchingIgnoresCaseForAMicrosoftTeamsId() {
        String id = "0AB1C2D3-0000-4000-8000-00000000ABCD";

        assertThat(matches(Place.MICROSOFT_TEAMS_BOT, id, "0ab1c2d3-0000-4000-8000-00000000abcd")).isTrue();
        assertThat(matches(Place.MICROSOFT_TEAMS_BOT, id, "0ab1c2d3-0000-4000-8000-00000000abce")).isFalse();
    }

    @Test
    void testSlackIdIsCaseSensitive() {
        assertThat(matches(Place.SLACK, "U1ABC", "u1abc")).isFalse();
        assertThat(matches(Place.SLACK, "U1ABC", " U1ABC ")).isTrue();
    }

    @Test
    void testWhatsAppMatchesDigits() {
        assertThat(matches(Place.WHATSAPP, "+385 91 234 5678", "385912345678")).isTrue();
        assertThat(matches(Place.WHATSAPP, "+385 91 234 5678", "385912345679")).isFalse();
        assertThat(matches(Place.WHATSAPP, "ana", "")).isFalse();
    }

    @Test
    void testAWhatsAppUserIdMatchesOnlyItself() {
        assertThat(matches(Place.WHATSAPP, "HR.385912345678", "HR.385912345678")).isTrue();
        assertThat(matches(Place.WHATSAPP, "HR.385912345678", "US.385912345678")).isFalse();
        assertThat(matches(Place.WHATSAPP, "+385 91 234 5678", "HR.385912345678")).isFalse();
        assertThat(matches(Place.WHATSAPP, "HR.385912345678", "385912345678")).isFalse();
    }

    @Test
    void testTheSameIdInAnotherPlaceDoesNotMatch() {
        assertThat(matches(Place.TELEGRAM, "42", "42")).isTrue();
        assertThat(Respondents.matches(List.of(new Respondent(Place.TELEGRAM, "42", null)), Place.DISCORD, "42"))
            .isFalse();
        assertThat(Respondents.matches(List.of(), Place.SLACK, "U1ABC")).isFalse();
    }

    @Test
    void testContinueParametersRoundTrip() {
        List<Respondent> respondents = List.of(
            new Respondent(Place.SLACK, "U1ABC", "Ana"), new Respondent(Place.BYTECHEF, "ana@example.com", null));

        Map<String, Object> continueParameters = Respondents.toContinueParameters(
            respondents, Arrays.asList(connection(10), null, connection(4_294_967_296L), connection(10)));

        Map<String, ?> storedContinueParameters = JsonUtils.readMap(JsonUtils.write(continueParameters));

        assertThat(Respondents.fromContinueParameters(storedContinueParameters)).contains(respondents);
        assertThat(Respondents.connectionIdsFromContinueParameters(continueParameters))
            .containsExactlyInAnyOrder(10L, 4_294_967_296L);
        assertThat(Respondents.connectionIdsFromContinueParameters(storedContinueParameters))
            .containsExactlyInAnyOrder(10L, 4_294_967_296L);

        Map<String, Object> emptyContinueParameters = Respondents.toContinueParameters(List.of(), List.of());

        assertThat(Respondents.fromContinueParameters(emptyContinueParameters)).contains(List.of());
        assertThat(Respondents.connectionIdsFromContinueParameters(emptyContinueParameters)).isEmpty();
        assertThat(Respondents.fromContinueParameters(Map.of("formUrl", "https://example.com"))).isEmpty();
    }

    @Test
    void testStoredListThatCannotBeReadNeverCountsAsNotSet() {
        assertThatThrownBy(
            () -> Respondents.fromContinueParameters(Map.of(MetadataConstants.RESPONDENTS, List.of(Map.of()))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(MALFORMED_ENTRY_MESSAGE);
    }

    @Test
    void testMissingOrUnreadableConnectionIdsCountAsNone() {
        assertThat(Respondents.connectionIdsFromContinueParameters(Map.of())).isEmpty();

        for (Object connectionIds : List.of(10L, "10", Map.of("id", 10L), List.of("10"), List.of(10.5),
            List.of(10L, "11"))) {
            assertThat(
                Respondents.connectionIdsFromContinueParameters(
                    Map.of(MetadataConstants.RESPONDENT_CONNECTION_IDS, connectionIds)))
                        .isEmpty();
        }
    }

    @Test
    void testTheListAndItsConnectionsAreRemovedTogether() {
        Map<String, Object> parameters = new HashMap<>(
            Respondents.toContinueParameters(
                List.of(new Respondent(Place.SLACK, "U1ABC", null)), List.of(connection(10))));

        parameters.put("channel", "C1");

        Respondents.removeFrom(parameters);

        assertThat(parameters).isEqualTo(Map.of("channel", "C1"));
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void testPlacesWithASecretOnTheConnectionNeedTheConnection(Place place) {
        assertThat(Respondents.needsConnection(place)).isEqualTo(place != Place.BYTECHEF && place != Place.DISCORD);
    }

    private static ComponentConnection connection(long id) {
        return new ComponentConnection("slack", 1, id, Map.of(), null);
    }

    private static boolean matches(Place place, String listedId, String id) {
        return Respondents.matches(List.of(new Respondent(place, listedId, null)), place, id);
    }

    @SafeVarargs
    private static List<Respondent> read(Map<String, ?>... entries) {
        return Respondents.read(ParametersFactory.create(Map.of("respondents", List.of(entries))))
            .orElseThrow();
    }
}

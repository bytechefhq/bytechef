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

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESPONDENTS_RESTRICTED;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESPONDENT_PLACES;

import com.bytechef.component.definition.ComponentDsl.ModifiableArrayProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.ComponentConnection;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class Respondents {

    public static final String NOBODY_REACHED_TEXT =
        "The request was sent, but nobody on the Who Can Answer list can answer through the channels that delivered it.";
    public static final String RESPONDENT_CONNECTION_IDS = "respondentConnectionIds";
    public static final String RESPONDENT_EMAILS = "respondentEmails";
    public static final String RESPONDENTS = "respondents";

    private static final Set<String> EMAIL_CHANNEL_COMPONENT_NAMES = Set.of("approvalTask", "chat");
    private static final String FROM_AI_CALL = "fromAi(";
    private static final String ID = "id";
    private static final String NAME = "name";
    private static final String PLACE = "place";
    private static final Pattern WHATSAPP_USER_ID_PATTERN = Pattern.compile("[A-Z]{2}\\.[A-Za-z0-9.]+");

    private Respondents() {
    }

    public static ModifiableArrayProperty property() {
        return array(RESPONDENTS)
            .label("Who Can Answer")
            .description(
                "Only these people can answer. Leave empty to let anyone who gets the message or the link answer. " +
                    "For ByteChef, enter the account's email.")
            .items(
                object()
                    .properties(
                        string(PLACE)
                            .label("Place")
                            .description("Where the person answers.")
                            .options(
                                option("Slack", Place.SLACK.name()),
                                option("Telegram", Place.TELEGRAM.name()),
                                option("Discord", Place.DISCORD.name()),
                                option("WhatsApp", Place.WHATSAPP.name()),
                                option("Microsoft Teams Bot", Place.MICROSOFT_TEAMS_BOT.name()),
                                option("ByteChef", Place.BYTECHEF.name()))
                            .required(true),
                        string(ID)
                            .label("ID")
                            .description(
                                "The person's user ID in that place, the phone number for WhatsApp, or the account's " +
                                    "email for ByteChef.")
                            .required(true),
                        string(NAME)
                            .label("Name")
                            .description("A name that helps you recognize the person.")
                            .required(false)))
            .advancedOption(true)
            .required(false);
    }

    public static Optional<List<Respondent>> read(Parameters inputParameters) {
        if (!inputParameters.containsKey(RESPONDENTS)) {
            return Optional.empty();
        }

        return Optional.of(toRespondents(inputParameters.get(RESPONDENTS)));
    }

    public static void checkBeforeAsking(List<Respondent> respondents, Collection<String> channelComponentNames) {
        if (respondents.isEmpty()) {
            throw new IllegalArgumentException("Who Can Answer lists nobody, so nobody could answer.");
        }

        if (!isReachable(respondents, channelComponentNames)) {
            throw new IllegalArgumentException(
                "Nobody on the Who Can Answer list can answer through the chosen channels. Add a channel for one of " +
                    "them, or a ByteChef account, which can answer on the page.");
        }
    }

    public static boolean canAnswerAfterDelivery(
        @Nullable List<Respondent> respondents, Collection<String> deliveredComponentNames) {

        if (deliveredComponentNames.isEmpty()) {
            return false;
        }

        return respondents == null || isReachable(respondents, deliveredComponentNames);
    }

    public static @Nullable Place placeOf(String componentName) {
        return switch (componentName) {
            case "slack" -> Place.SLACK;
            case "telegram" -> Place.TELEGRAM;
            case "discord" -> Place.DISCORD;
            case "whatsApp" -> Place.WHATSAPP;
            case "microsoftTeamsBot" -> Place.MICROSOFT_TEAMS_BOT;
            default -> null;
        };
    }

    public static Map<String, Object> toContinueParameters(
        List<Respondent> respondents, Collection<@Nullable ComponentConnection> channelConnections) {

        List<Long> connectionIds = channelConnections.stream()
            .filter(Objects::nonNull)
            .map(ComponentConnection::connectionId)
            .distinct()
            .toList();

        return Map.of(
            RESPONDENT_CONNECTION_IDS, connectionIds, RESPONDENTS, toEntries(respondents));
    }

    public static Set<Long> connectionIdsFromContinueParameters(Map<?, ?> continueParameters) {
        if (!(continueParameters.get(RESPONDENT_CONNECTION_IDS) instanceof Collection<?> entries)) {
            return Set.of();
        }

        Set<Long> connectionIds = new HashSet<>();

        for (Object entry : entries) {
            if (!(entry instanceof Integer || entry instanceof Long)) {
                return Set.of();
            }

            connectionIds.add(((Number) entry).longValue());
        }

        return Set.copyOf(connectionIds);
    }

    public static Map<String, Object> toRequestParameters(@Nullable List<Respondent> respondents) {
        if (respondents == null) {
            return Map.of();
        }

        List<String> places = respondents.stream()
            .map(respondent -> respondent.place()
                .name())
            .distinct()
            .toList();

        return Map.of(
            RESPONDENT_EMAILS, toEmails(respondents), RESPONDENT_PLACES, places, RESPONDENTS_RESTRICTED, true);
    }

    public static void removeEmailsUnlessNeeded(Map<String, ?> parameters, String channelComponentName) {
        if (!EMAIL_CHANNEL_COMPONENT_NAMES.contains(channelComponentName)) {
            parameters.remove(RESPONDENT_EMAILS);
        }
    }

    public static Map<String, Object> withoutEmails(Map<String, ?> parameters) {
        Map<String, Object> remainingParameters = new HashMap<>(parameters);

        remainingParameters.remove(RESPONDENT_EMAILS);

        return remainingParameters;
    }

    public static void removeFrom(Map<String, ?> parameters) {
        parameters.remove(RESPONDENT_CONNECTION_IDS);
        parameters.remove(RESPONDENT_EMAILS);
        parameters.remove(RESPONDENT_PLACES);
        parameters.remove(RESPONDENTS);
        parameters.remove(RESPONDENTS_RESTRICTED);
    }

    public static boolean needsConnection(Place place) {
        return switch (place) {
            case BYTECHEF, DISCORD -> false;
            case MICROSOFT_TEAMS_BOT, SLACK, TELEGRAM, WHATSAPP -> true;
        };
    }

    public static Optional<List<Respondent>> fromContinueParameters(Map<?, ?> continueParameters) {
        if (!continueParameters.containsKey(RESPONDENTS)) {
            return Optional.empty();
        }

        return Optional.of(toRespondents(continueParameters.get(RESPONDENTS)));
    }

    public static boolean matches(List<Respondent> respondents, Place place, String id) {
        return respondents.stream()
            .filter(respondent -> respondent.place() == place)
            .anyMatch(respondent -> matchesId(place, respondent.id(), id.trim()));
    }

    private static List<String> toEmails(List<Respondent> respondents) {
        Map<String, String> emails = new LinkedHashMap<>();

        for (Respondent respondent : respondents) {
            if (respondent.place() == Place.BYTECHEF) {
                String email = respondent.id();

                emails.putIfAbsent(email.toLowerCase(Locale.ROOT), email);
            }
        }

        return List.copyOf(emails.values());
    }

    private static boolean isReachable(List<Respondent> respondents, Collection<String> channelComponentNames) {
        List<Place> channelPlaces = channelComponentNames.stream()
            .map(Respondents::placeOf)
            .filter(Objects::nonNull)
            .toList();

        return respondents.stream()
            .map(Respondent::place)
            .anyMatch(place -> place == Place.BYTECHEF || channelPlaces.contains(place));
    }

    private static boolean isWhatsAppUserId(String id) {
        Matcher matcher = WHATSAPP_USER_ID_PATTERN.matcher(id);

        return matcher.matches();
    }

    private static boolean matchesId(Place place, String listedId, String id) {
        return switch (place) {
            case BYTECHEF, MICROSOFT_TEAMS_BOT -> listedId.equalsIgnoreCase(id);
            case WHATSAPP -> {
                if (isWhatsAppUserId(listedId) || isWhatsAppUserId(id)) {
                    yield listedId.equals(id);
                }

                String listedDigits = toDigits(listedId);

                yield !listedDigits.isEmpty() && listedDigits.equals(toDigits(id));
            }
            default -> listedId.equals(id);
        };
    }

    private static Object toEntries(List<Respondent> respondents) {
        List<Map<String, String>> entries = new ArrayList<>();

        for (Respondent respondent : respondents) {
            Map<String, String> entry = new LinkedHashMap<>();

            Place place = respondent.place();

            entry.put(PLACE, place.name());
            entry.put(ID, respondent.id());

            if (respondent.name() != null) {
                entry.put(NAME, respondent.name());
            }

            entries.add(entry);
        }

        return entries;
    }

    private static String toDigits(String phoneNumber) {
        return phoneNumber.replaceAll("[^0-9]", "");
    }

    private static List<Respondent> toRespondents(@Nullable Object value) {
        if (value == null) {
            return List.of();
        }

        if (!(value instanceof Collection<?> entries)) {
            throw new IllegalArgumentException("Who Can Answer must be a list of people.");
        }

        List<Respondent> respondents = new ArrayList<>();

        for (Object entry : entries) {
            respondents.add(toRespondent(entry));
        }

        return List.copyOf(respondents);
    }

    private static Respondent toRespondent(@Nullable Object entry) {
        if (entry instanceof Map<?, ?> entryMap) {
            Place place = toPlace(entryMap.get(PLACE));
            String id = toId(entryMap.get(ID));

            if (place != null && id != null) {
                return new Respondent(place, id, toName(entryMap.get(NAME)));
            }
        }

        throw new IllegalArgumentException(
            "Who Can Answer has an entry without a known place or without an ID. Choose a place and enter the " +
                "person's ID.");
    }

    private static @Nullable Place toPlace(@Nullable Object value) {
        for (Place place : Place.values()) {
            if (Objects.equals(place.name(), value)) {
                return place;
            }
        }

        return null;
    }

    private static @Nullable String toId(@Nullable Object value) {
        if (value instanceof Integer || value instanceof Long || value instanceof BigInteger) {
            return value.toString();
        }

        if (value instanceof String id && !id.isBlank() && !id.contains(FROM_AI_CALL)) {
            return id;
        }

        return null;
    }

    private static @Nullable String toName(@Nullable Object value) {
        return value instanceof String name && !name.isBlank() ? name : null;
    }

    public enum Place {
        SLACK, TELEGRAM, DISCORD, WHATSAPP, MICROSOFT_TEAMS_BOT, BYTECHEF
    }

    public record Respondent(Place place, String id, @Nullable String name) {

        public Respondent {
            id = id.trim();
        }
    }
}

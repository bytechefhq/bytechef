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

package com.bytechef.component.slack.util;

import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.slack.constant.SlackConstants.ERROR;
import static com.bytechef.component.slack.constant.SlackConstants.ID;
import static com.bytechef.component.slack.constant.SlackConstants.NAME;
import static com.bytechef.component.slack.constant.SlackConstants.OK;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * @author Ivica Cardic
 * @author Monika Kušter
 */
public class SlackUtils {

    private static final String REAL_NAME = "real_name";
    private static final String SLACKBOT_ID = "USLACKBOT";

    private SlackUtils() {
    }

    public static List<Option<String>> getChannelIdOptions(
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        String searchText, Context context) {

        List<Object> channels = getAll(
            context, "/conversations.list", "channels",
            "types", "public_channel,private_channel", "exclude_archived", true, "limit", 1000);

        return getOptions(channels);
    }

    public static List<Option<String>> getUserIdOptions(
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        String searchText, Context context) {

        List<Object> users = getAll(context, "/users.list", "members", "limit", 1000);

        return getOptions(users);
    }

    public static List<Option<String>> getPersonIdOptions(
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        String searchText, Context context) {

        List<Option<String>> options = new ArrayList<>();

        for (Object item : getAll(context, "/users.list", "members", "limit", 1000)) {
            if (item instanceof Map<?, ?> user && isPerson(user)) {
                options.add(option(getPersonLabel(user), (String) user.get(ID)));
            }
        }

        return options;
    }

    private static List<Object> getAll(
        Context context, String endpoint, String listKey, Object... baseQueryParameters) {

        String cursor = null;
        List<Object> items = new ArrayList<>();

        do {
            List<Object> queryParameters = new ArrayList<>(Arrays.asList(baseQueryParameters));

            queryParameters.add("cursor");
            queryParameters.add(cursor);

            Map<String, Object> body = context
                .http(http -> http.get(endpoint))
                .queryParameters(queryParameters.toArray())
                .configuration(Http.responseType(Http.ResponseType.JSON))
                .execute()
                .getBody(new TypeReference<>() {});

            if ((boolean) body.get(OK)) {
                if (body.get(listKey) instanceof List<?> list) {
                    items.addAll(list);
                }

                if (body.get("response_metadata") instanceof Map<?, ?> map) {
                    cursor = (String) map.get("next_cursor");
                }
            } else {
                throw new ProviderException((String) body.get(ERROR));
            }
        } while (cursor != null && !cursor.isEmpty());

        return items;
    }

    private static List<Option<String>> getOptions(List<Object> items) {
        List<Option<String>> options = new ArrayList<>(items.size());

        for (Object item : items) {
            if (item instanceof Map<?, ?> map) {
                options.add(option((String) map.get(NAME), (String) map.get(ID)));
            }
        }

        return options;
    }

    private static String getPersonLabel(Map<?, ?> user) {
        Map<?, ?> profile = user.get("profile") instanceof Map<?, ?> map ? map : Map.of();

        String handle = "@" + user.get(NAME);

        return Stream.of(user.get(REAL_NAME), profile.get(REAL_NAME), profile.get("display_name"))
            .filter(String.class::isInstance)
            .map(String.class::cast)
            .filter(name -> !name.isBlank())
            .findFirst()
            .map(name -> name + " (" + handle + ")")
            .orElse(handle);
    }

    private static boolean isPerson(Map<?, ?> user) {
        return !Boolean.TRUE.equals(user.get("deleted")) && !Boolean.TRUE.equals(user.get("is_bot")) &&
            !SLACKBOT_ID.equals(user.get(ID));
    }

    public static String getSlackTimeZone(Context context) {
        String userID = getUserId(context);

        Map<String, Object> body = context.http(http -> http.get("/users.info"))
            .queryParameters("user", userID)
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        Map<String, Object> user = (Map<String, Object>) body.get("user");

        return (String) user.get("tz");
    }

    public static String getUserId(Context context) {
        Map<String, Object> body = context.http(http -> http
            .get("/auth.test"))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        return (String) body.get("user_id");
    }
}

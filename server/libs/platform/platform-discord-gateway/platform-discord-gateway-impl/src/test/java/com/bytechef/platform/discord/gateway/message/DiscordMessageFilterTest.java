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

package com.bytechef.platform.discord.gateway.message;

import static com.bytechef.platform.discord.gateway.message.DiscordMessages.BOT_USER_ID;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.GUILD_ID;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.MENTION;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.NORMAL_CHANNEL;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.THREAD_CHANNEL;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.directMessage;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.guildMessage;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.reply;
import static com.bytechef.platform.discord.gateway.message.DiscordMessages.with;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.discord.gateway.bot.DiscordBotConnection;
import com.bytechef.platform.discord.gateway.bot.DiscordBotMessageListener;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayConnection;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.message.DiscordMessage.Place;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * @author Ivica Cardic
 */
class DiscordMessageFilterTest {

    private static final Map<String, Object> FILE = Map.of(
        "id", "1", "url", "https://cdn.discordapp.com/a.png", "filename", "a.png", "content_type", "image/png",
        "size", 10);

    private final DiscordGatewayConnection discordGatewayConnection = mock(DiscordGatewayConnection.class);

    static Stream<Arguments> testPlaces() {
        return Stream.of(
            arguments("direct message", directMessage("Hi"), true, Place.DIRECT_MESSAGE),
            arguments("direct message without content permission", directMessage("Hi"), false, Place.DIRECT_MESSAGE),
            arguments("channel mention", guildMessage(NORMAL_CHANNEL, MENTION + " Hi"), true, Place.CHANNEL),
            arguments("nickname mention", guildMessage(NORMAL_CHANNEL, "<@!42> Hi"), true, Place.CHANNEL),
            arguments("mention without channel type", guildMessage(null, MENTION + " Hi"), false, Place.CHANNEL),
            arguments("channel without mention", guildMessage(NORMAL_CHANNEL, "Hi"), true, null),
            arguments("thread", guildMessage(THREAD_CHANNEL, "Hi"), true, Place.THREAD),
            arguments("announcement thread", guildMessage(10, "Hi"), true, Place.THREAD),
            arguments("private thread", guildMessage(12, "Hi"), true, Place.THREAD),
            arguments("thread without content permission", guildMessage(THREAD_CHANNEL, "Hi"), false, null),
            arguments("thread mention", guildMessage(THREAD_CHANNEL, MENTION + " Hi"), false, Place.THREAD),
            arguments("reply", with(guildMessage(NORMAL_CHANNEL, MENTION + "Hi"), "type", 19), true, Place.CHANNEL),
            arguments("system message", with(directMessage("Hi"), "type", 7), true, null),
            arguments(
                "bot", with(directMessage("Hi"), "author", Map.of("id", "8", "username", "x", "bot", true)), true,
                null),
            arguments("webhook", with(directMessage("Hi"), "webhook_id", "3"), true, null),
            arguments(
                "everyone", with(guildMessage(NORMAL_CHANNEL, "@everyone Hi"), "mention_everyone", true), true, null),
            arguments(
                "role mention",
                with(guildMessage(NORMAL_CHANNEL, "<@&5> Hi"), "mention_roles", List.of("5")), true, null),
            arguments("only a mention", guildMessage(NORMAL_CHANNEL, MENTION + " "), true, null),
            arguments("empty", directMessage("  "), true, null),
            arguments("only a file", with(directMessage(""), "attachments", List.of(FILE)), true,
                Place.DIRECT_MESSAGE));
    }

    @MethodSource
    @ParameterizedTest(name = "{0}, content permission {2}")
    void testPlaces(String name, Map<String, Object> message, boolean messageContent, @Nullable Place expectedPlace) {
        Optional<Place> place = filter(null, true, messageContent, message).map(DiscordMessage::place);

        assertThat(place).as(name)
            .isEqualTo(Optional.ofNullable(expectedPlace));
    }

    @Test
    void testOnlyMessagesOfTheChosenServerAreWanted() {
        Map<String, Object> message = guildMessage(NORMAL_CHANNEL, MENTION + " Hi");

        assertThat(filter(GUILD_ID, true, true, message)).isPresent();
        assertThat(filter("701", true, true, message)).isEmpty();
        assertThat(filter("701", true, true, directMessage("Hi"))).isPresent();
    }

    @Test
    void testDirectMessagesCanBeSwitchedOff() {
        assertThat(filter(null, false, true, directMessage("Hi"))).isEmpty();
        assertThat(filter(null, false, true, guildMessage(NORMAL_CHANNEL, MENTION + " Hi"))).isPresent();
    }

    @Test
    void testNothingIsWantedBeforeTheBotIsKnown() {
        DiscordBotConnection discordBotConnection = createDiscordBotConnection(null, true);

        assertThat(DiscordMessageFilter.filter(discordBotConnection, directMessage("Hi"))).isEmpty();
    }

    @Test
    void testMessageIsReadWithoutTheMention() {
        Map<String, Object> message = with(
            guildMessage(NORMAL_CHANNEL, MENTION + " Hello <@9>, look"), "attachments", List.of(FILE));

        assertThat(filter(null, true, true, message)).contains(
            new DiscordMessage(
                "900", "500", GUILD_ID, "7", "Ana", "Hello <@9>, look",
                List.of(
                    Map.of(
                        "url", "https://cdn.discordapp.com/a.png", "filename", "a.png", "content_type", "image/png",
                        "size", 10)),
                Place.CHANNEL, true, null, false, false));
    }

    @Test
    void testUsernameIsUsedWithoutAGlobalName() {
        Map<String, Object> message = with(directMessage("Hi"), "author", Map.of("id", "7", "username", "ana"));

        assertThat(filter(null, true, true, message)).map(DiscordMessage::personName)
            .contains("ana");
    }

    @Test
    void testAReplyToTheBotWithoutAPingCanOnlyBeAnAnswer() {
        DiscordMessage discordMessage = filter(null, true, true, reply(NORMAL_CHANNEL, "Graz", BOT_USER_ID))
            .orElseThrow();

        assertThat(discordMessage.answerOnly()).isTrue();
        assertThat(discordMessage.repliesToBot()).isTrue();
        assertThat(discordMessage.repliedMessageId()).isEqualTo("800");
        assertThat(discordMessage.botMentioned()).isFalse();
    }

    @Test
    void testAReplyToTheBotWithAPingCanStartARun() {
        DiscordMessage discordMessage = filter(
            null, true, true, reply(NORMAL_CHANNEL, MENTION + " Graz", BOT_USER_ID)).orElseThrow();

        assertThat(discordMessage.answerOnly()).isFalse();
        assertThat(discordMessage.repliesToBot()).isTrue();
    }

    @Test
    void testAReplyToTheBotInAThreadOrDirectMessageCanStartARun() {
        Map<String, Object> directReply = with(
            with(directMessage("Graz"), "type", 19), "referenced_message",
            Map.of("id", "800", "author", Map.of("id", BOT_USER_ID)));

        for (Map<String, Object> message : List.of(reply(THREAD_CHANNEL, "Graz", BOT_USER_ID), directReply)) {
            DiscordMessage discordMessage = filter(null, true, true, message).orElseThrow();

            assertThat(discordMessage.answerOnly()).isFalse();
            assertThat(discordMessage.repliesToBot()).isTrue();
        }
    }

    @Test
    void testAReplyToTheBotFollowsTheServerSetting() {
        Map<String, Object> message = reply(NORMAL_CHANNEL, "Graz", BOT_USER_ID);

        assertThat(filter(GUILD_ID, true, true, message)).isPresent();
        assertThat(filter("701", true, true, message)).isEmpty();
    }

    @Test
    void testAReplyToAPersonIsNotAReplyToTheBot() {
        assertThat(filter(null, true, true, reply(NORMAL_CHANNEL, "Graz", "9"))).isEmpty();

        DiscordMessage discordMessage = filter(null, true, true, reply(THREAD_CHANNEL, "Graz", "9")).orElseThrow();

        assertThat(discordMessage.repliesToBot()).isFalse();
        assertThat(discordMessage.repliedMessageId()).isEqualTo("800");
    }

    @Test
    void testAForwardedMessageOfTheBotIsNotAReply() {
        Map<String, Object> message = with(reply(NORMAL_CHANNEL, "Graz", BOT_USER_ID), "type", 0);

        assertThat(filter(null, true, true, message)).isEmpty();
    }

    private DiscordBotConnection createDiscordBotConnection(@Nullable String guildId, boolean allowDirectMessages) {
        return new DiscordBotConnection(
            new DiscordBot("public", "bot-1", "workflow", 1, guildId, allowDirectMessages),
            mock(DiscordBotMessageListener.class), () -> "token", listener -> discordGatewayConnection);
    }

    private Optional<DiscordMessage> filter(
        @Nullable String guildId, boolean allowDirectMessages, boolean messageContent, Map<String, Object> message) {

        when(discordGatewayConnection.getBotUserId()).thenReturn(BOT_USER_ID);
        when(discordGatewayConnection.isMessageContent()).thenReturn(messageContent);

        return DiscordMessageFilter.filter(createDiscordBotConnection(guildId, allowDirectMessages), message);
    }
}

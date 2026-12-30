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

package com.bytechef.cli;

import org.jspecify.annotations.Nullable;
import org.springframework.shell.core.command.CommandArgument;
import org.springframework.shell.core.command.CommandOption;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.ParsedInput;

/**
 * @author Ivica Cardic
 */
class QuoteRestoringCommandParser implements CommandParser {

    static final char QUOTE_PLACEHOLDER = '\uE000';

    private final CommandParser commandParser;

    QuoteRestoringCommandParser(CommandParser commandParser) {
        this.commandParser = commandParser;
    }

    static String encodeQuotes(String argument) {
        return argument.replace('"', QUOTE_PLACEHOLDER);
    }

    @Override
    public ParsedInput parse(String input) {
        ParsedInput parsedInput = commandParser.parse(input);

        ParsedInput.Builder builder = ParsedInput.builder()
            .commandName(parsedInput.commandName());

        for (String subCommand : parsedInput.subCommands()) {
            builder.addSubCommand(subCommand);
        }

        for (CommandOption option : parsedInput.options()) {
            builder.addOption(
                new CommandOption(
                    option.shortName(), option.longName(), option.description(), option.required(),
                    option.defaultValue(), decodeQuotes(option.value()), option.type()));
        }

        for (CommandArgument argument : parsedInput.arguments()) {
            builder.addArgument(
                new CommandArgument(
                    argument.index(), argument.description(), argument.defaultValue(),
                    decodeQuotes(argument.value()), argument.type(), argument.variadic()));
        }

        return builder.build();
    }

    private static @Nullable String decodeQuotes(@Nullable String value) {
        return value == null ? null : value.replace(QUOTE_PLACEHOLDER, '"');
    }
}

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

package com.bytechef.cli.core.config;

import com.bytechef.cli.core.error.CliException;

/**
 * @author Ivica Cardic
 */
public enum Environment {

    DEVELOPMENT, STAGING, PRODUCTION;

    public static Environment parse(String name, String source) {
        if (name == null || name.isBlank()) {
            return null;
        }

        try {
            return valueOf(name.strip());
        } catch (IllegalArgumentException exception) {
            throw new CliException(
                4, "Unknown environment '" + name + "' in " + source + ". Use DEVELOPMENT, STAGING or PRODUCTION.");
        }
    }
}

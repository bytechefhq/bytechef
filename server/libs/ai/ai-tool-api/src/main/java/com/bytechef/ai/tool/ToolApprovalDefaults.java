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

package com.bytechef.ai.tool;

import java.util.List;

/**
 * @author Ivica Cardic
 */
public final class ToolApprovalDefaults {

    private static final List<String> GATED_PREFIXES = List.of("delete", "drop", "rollback", "promote");

    private static final List<String> READ_ONLY_PREFIXES = List.of(
        "fetch", "find", "get", "list", "lookup", "query", "read", "search");

    private static final List<String> WRITE_MARKERS = List.of(
        "OrCreate", "OrInsert", "OrReplace", "OrUpdate", "Upsert");

    private ToolApprovalDefaults() {
    }

    public static boolean isGatedByPrefix(String toolName) {
        for (String prefix : GATED_PREFIXES) {
            if (startsWithWord(toolName, prefix)) {
                return true;
            }
        }

        return false;
    }

    public static boolean isReadOnlyByPrefix(String toolName) {
        if (containsWriteMarker(toolName)) {
            return false;
        }

        for (String prefix : READ_ONLY_PREFIXES) {
            if (toolName.equals(prefix) || startsWithWord(toolName, prefix)) {
                return true;
            }
        }

        return false;
    }

    public static boolean isComponentToolGatedByDefault(String clusterElementName) {
        if (clusterElementName.equals("query") || startsWithWord(clusterElementName, "query")) {
            return true;
        }

        return !isReadOnlyByPrefix(clusterElementName);
    }

    private static boolean containsWriteMarker(String toolName) {
        for (String writeMarker : WRITE_MARKERS) {
            if (toolName.contains(writeMarker)) {
                return true;
            }
        }

        return false;
    }

    private static boolean startsWithWord(String toolName, String prefix) {
        return toolName.startsWith(prefix) && toolName.length() > prefix.length() &&
            Character.isUpperCase(toolName.charAt(prefix.length()));
    }
}

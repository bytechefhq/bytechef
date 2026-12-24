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

package com.bytechef.component.ai.agent.spring.graph;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * The outputs of the members that have run so far. Members of a parallel group write at the same time.
 *
 * @author Ivica Cardic
 */
public class MemberOutputs {

    private final Map<String, Object> structuredOutputs = new ConcurrentHashMap<>();
    private final Map<String, Object> outputs = new ConcurrentHashMap<>();

    public Map<String, Object> getOutputs() {
        return new HashMap<>(outputs);
    }

    /**
     * The fields behind a text that an agent with structured output returned, or the text itself.
     */
    public Object getValue(String text) {
        return Objects.requireNonNull(structuredOutputs.getOrDefault(text, text));
    }

    public void clear() {
        outputs.clear();
        structuredOutputs.clear();
    }

    void put(String memberName, String text) {
        outputs.put(memberName, getValue(text));
    }

    void putStructured(String memberName, String text, Object value) {
        structuredOutputs.put(text, value);

        outputs.put(memberName, value);
    }

    void putAll(Map<String, Object> memberOutputs) {
        outputs.putAll(memberOutputs);
    }

    void putValues(String memberName, Map<String, Object> values) {
        outputs.put(memberName, values);
    }

    void remove(Collection<String> memberNames) {
        memberNames.forEach(outputs::remove);
    }

    @Nullable
    Object get(String memberName) {
        return outputs.get(memberName);
    }
}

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

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.agent.spring.graph.AgentRunState.GroupRun;
import com.bytechef.component.ai.agent.spring.graph.AgentRunState.MemberRun;
import com.bytechef.component.ai.agent.tool.ConversationState;
import com.bytechef.component.definition.ActionContext.Data.Scope;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Saves what the members of a Spring Agent have finished in Data Storage while the run goes on, so that a retry of the
 * task or a restart of the failed job continues after them. Every result is saved once, under a hash of its content,
 * and the checkpoint itself lists only these ids. A checkpoint belongs to one task with one input: when the input or
 * the agents have changed, the run starts from the beginning.
 * <p>
 * A checkpoint only saves repeated work, so a run goes on when Data Storage fails. That includes the agents of a tool
 * that waits for another agent to pause first: without a checkpoint they run again when the tool is called again.
 *
 * @author Ivica Cardic
 */
public final class AgentRunCheckpoint {

    private static final Logger log = LoggerFactory.getLogger(AgentRunCheckpoint.class);

    private static final String KEY_PREFIX = "__SPRING_AGENT_CHECKPOINT_";

    // Data Storage refuses values over 400 KB, and a character takes at most 6 bytes in JSON
    private static final int MAX_PART_LENGTH = 64 * 1024;

    private final ActionContextAware context;
    private final List<Long> earlierJobIds;
    private Index index = Index.EMPTY;
    private final String key;
    private final ReentrantLock lock = new ReentrantLock();
    private final boolean singleRound;

    /**
     * Returns {@code null} when the action does not run as a task of a job, so nothing can try it again.
     *
     * @param input    what the results of the members depend on
     * @param toolCall whether another agent calls the members as a tool. It can ask the same again, and must get a new
     *                 answer.
     */
    public static @Nullable AgentRunCheckpoint of(ActionContextAware context, Object input, boolean toolCall) {
        String taskKey = context.getTaskKey();

        if (taskKey == null || context.getJobId() == null || (!context.isEditorEnvironment() &&
            (context.getEnvironmentId() == null || context.getPlatformType() == null))) {

            return null;
        }

        Object sortedInput = sort(JsonUtils.read(JsonUtils.write(input)));

        return new AgentRunCheckpoint(
            context, toolCall ? List.of() : context.getEarlierJobIds(),
            KEY_PREFIX + hash(taskKey + JsonUtils.write(sortedInput)),
            !toolCall && taskKey.startsWith(ActionContextAware.TASK_PATH_PREFIX));
    }

    private AgentRunCheckpoint(
        ActionContextAware context, List<Long> earlierJobIds, String key, boolean singleRound) {

        this.context = context;
        this.earlierJobIds = earlierJobIds;
        this.key = key;
        this.singleRound = singleRound;
    }

    /**
     * Returns what an earlier try has finished, or {@code null} when there is nothing to continue from. After a restart
     * of the parent job, the earlier try of a task in a subflow belongs to another job.
     */
    public @Nullable AgentRunState fetchState() {
        try {
            Index storedIndex = readIndex(this::fetchCurrentJobData);

            if (storedIndex != null) {
                AgentRunState agentRunState = readState(storedIndex, this::fetchCurrentJobData);

                index = storedIndex;

                return agentRunState;
            }

            for (long earlierJobId : earlierJobIds) {
                Function<String, Optional<String>> fetchFunction =
                    dataKey -> context.fetchEarlierJobData(earlierJobId, dataKey);

                storedIndex = readIndex(fetchFunction);

                // the index stays empty, so the first save writes everything for this job

                if (storedIndex != null) {
                    return readState(storedIndex, fetchFunction);
                }
            }
        } catch (RuntimeException exception) {
            log.warn("The checkpoint of the Spring Agent cannot be read, so it starts from the beginning", exception);
        }

        return null;
    }

    /**
     * Forgets the results, because the run has succeeded. The next round of a loop runs the same task again.
     * <p>
     * The results of a run that has a key for its round stay until the job completes: a restart repeats the loop from
     * its first round, and the rounds that succeeded do not ask the models again.
     */
    public void removeAfterSuccess() {
        if (singleRound) {
            return;
        }

        lock.lock();

        try {
            if (index.conversation()
                .isEmpty()) {

                return;
            }

            // without the list nothing can continue from the values, also when removing them fails
            removeKey(key);

            for (String partId : index.getPartIds()) {
                removeKey(getPartKey(partId));
            }

            index = Index.EMPTY;
        } catch (RuntimeException exception) {
            log.warn("The checkpoint of the Spring Agent cannot be removed", exception);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Saves what is not saved yet, including what an earlier call failed to save.
     */
    void save(
        ConversationState conversation, Map<String, ConversationState> deferredConversations,
        Map<String, GroupRun> groupRuns, Map<String, MemberRun> memberRuns, Map<String, String> routes) {

        lock.lock();

        try {
            Set<String> partIds = index.getPartIds();

            Index newIndex = new Index(
                index.conversation()
                    .isEmpty() ? writeValue(conversation, partIds) : index.conversation(),
                // an agent that waits again has a longer conversation
                writeValues(deferredConversations, Map.of(), partIds),
                writeValues(groupRuns, index.groupRuns(), partIds),
                writeValues(memberRuns, index.memberRuns(), partIds), Map.copyOf(routes));

            put(key, JsonUtils.write(newIndex));

            Set<String> unusedPartIds = index.getPartIds();

            unusedPartIds.removeAll(newIndex.getPartIds());

            index = newIndex;

            for (String partId : unusedPartIds) {
                removeKey(getPartKey(partId));
            }
        } catch (RuntimeException exception) {
            log.warn("The finished agents of the Spring Agent cannot be saved, so a retry may run them again",
                exception);
        } finally {
            lock.unlock();
        }
    }

    private Optional<String> fetchCurrentJobData(String dataKey) {
        return context.data(data -> data.<String>fetch(Scope.CURRENT_EXECUTION, dataKey));
    }

    private String getPartKey(String partId) {
        return key + "_" + partId;
    }

    private static String hash(String text) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(messageDigest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void put(String dataKey, String value) {
        context.data(data -> data.put(Scope.CURRENT_EXECUTION, dataKey, value));
    }

    private @Nullable Index readIndex(Function<String, Optional<String>> fetchFunction) {
        return fetchFunction.apply(key)
            .map(json -> JsonUtils.read(json, Index.class))
            .orElse(null);
    }

    private AgentRunState readState(Index storedIndex, Function<String, Optional<String>> fetchFunction) {
        return new AgentRunState(
            readValue(storedIndex.conversation(), ConversationState.class, fetchFunction),
            readValues(storedIndex.deferredConversations(), ConversationState.class, fetchFunction),
            readValues(storedIndex.groupRuns(), GroupRun.class, fetchFunction),
            readValues(storedIndex.memberRuns(), MemberRun.class, fetchFunction), null, storedIndex.routes());
    }

    private <T> T readValue(
        List<String> partIds, Class<T> valueType, Function<String, Optional<String>> fetchFunction) {

        StringBuilder json = new StringBuilder();

        for (String partId : partIds) {
            String part = fetchFunction.apply(getPartKey(partId))
                .orElseThrow(() -> new IllegalStateException("A result of the checkpoint is missing"));

            json.append(part);
        }

        return JsonUtils.read(json.toString(), valueType);
    }

    private <T> Map<String, T> readValues(
        Map<String, List<String>> partIds, Class<T> valueType, Function<String, Optional<String>> fetchFunction) {

        Map<String, T> values = new HashMap<>();

        partIds.forEach((runId, runPartIds) -> values.put(runId, readValue(runPartIds, valueType, fetchFunction)));

        return values;
    }

    private void removeKey(String dataKey) {
        context.data(data -> data.remove(Scope.CURRENT_EXECUTION, dataKey));
    }

    /**
     * Sorts the keys of all maps, because the same input can arrive with another order.
     */
    private static @Nullable Object sort(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, @Nullable Object> sortedMap = new TreeMap<>();

            map.forEach((mapKey, mapValue) -> sortedMap.put(String.valueOf(mapKey), sort(mapValue)));

            return sortedMap;
        }

        if (value instanceof Collection<?> collection) {
            List<@Nullable Object> sortedList = new ArrayList<>();

            collection.forEach(item -> sortedList.add(sort(item)));

            return sortedList;
        }

        return value;
    }

    private static List<String> split(String json) {
        List<String> parts = new ArrayList<>();

        int startIndex = 0;

        while (startIndex < json.length()) {
            int endIndex = Math.min(startIndex + MAX_PART_LENGTH, json.length());

            // half of a surrogate pair cannot be stored
            if (endIndex < json.length() && Character.isHighSurrogate(json.charAt(endIndex - 1))) {
                endIndex--;
            }

            parts.add(json.substring(startIndex, endIndex));

            startIndex = endIndex;
        }

        return parts;
    }

    private List<String> writeValue(Object value, Set<String> storedPartIds) {
        List<String> partIds = new ArrayList<>();

        for (String part : split(JsonUtils.write(value))) {
            String partId = hash(part);

            if (!storedPartIds.contains(partId)) {
                put(getPartKey(partId), part);

                storedPartIds.add(partId);
            }

            partIds.add(partId);
        }

        return partIds;
    }

    private Map<String, List<String>> writeValues(
        Map<String, ?> values, Map<String, List<String>> storedPartIds, Set<String> partIds) {

        Map<String, List<String>> newPartIds = new HashMap<>(storedPartIds);

        values.forEach((runId, value) -> {
            if (!newPartIds.containsKey(runId)) {
                newPartIds.put(runId, writeValue(value, partIds));
            }
        });

        return newPartIds;
    }

    /**
     * What is stored under the key of the checkpoint. A value is split into parts, and the lists hold their ids.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Index(
        List<String> conversation, Map<String, List<String>> deferredConversations,
        Map<String, List<String>> groupRuns, Map<String, List<String>> memberRuns, Map<String, String> routes) {

        private static final Index EMPTY = new Index(List.of(), Map.of(), Map.of(), Map.of(), Map.of());

        private Set<String> getPartIds() {
            Set<String> partIds = new HashSet<>(conversation);

            for (List<String> runPartIds : deferredConversations.values()) {
                partIds.addAll(runPartIds);
            }

            for (List<String> runPartIds : groupRuns.values()) {
                partIds.addAll(runPartIds);
            }

            for (List<String> runPartIds : memberRuns.values()) {
                partIds.addAll(runPartIds);
            }

            return partIds;
        }
    }
}

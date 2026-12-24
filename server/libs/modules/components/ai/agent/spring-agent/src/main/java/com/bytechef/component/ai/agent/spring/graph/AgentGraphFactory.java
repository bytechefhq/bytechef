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

import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.BRANCHES;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.CONDITION;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.CONVERSATION;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.DEFAULT_MAX_ROUNDS;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.FROM;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.MAX_ROUNDS;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.ON_VIOLATION;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.SELECTION;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.START_NODE;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.TIMEOUT_SECONDS;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.TO;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.TRANSITIONS;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.UNTIL;
import static com.bytechef.component.ai.llm.constant.LLMConstants.USER_PROMPT;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.AGENTS;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.ai.agent.spring.cluster.MemberType;
import com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants;
import com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.OnViolation;
import com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.Selection;
import com.bytechef.component.ai.agent.spring.graph.AgentRunState.GroupRun;
import com.bytechef.component.ai.agent.spring.graph.AgentRunState.MemberRun;
import com.bytechef.component.ai.agent.tool.ConversationState;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.ai.util.ToolCallHolder;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.AgentRunResult;
import org.springframework.ai.agent.ExecutionContext;
import org.springframework.ai.agent.ExecutionContextPropagation;
import org.springframework.ai.agent.SelectionPolicy;
import org.springframework.ai.agent.conversation.Conversation;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.content.Media;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.core.ParameterizedTypeReference;

/**
 * Turns the members of a Spring Agent into one graph. Agents and groups are nodes that take a text and return a text,
 * so any of them can be a member of any group. An instance belongs to one walk through the graph. What the journal of
 * the run holds is not run again.
 *
 * @author Ivica Cardic
 */
public class AgentGraphFactory {

    private static final Logger log = LoggerFactory.getLogger(AgentGraphFactory.class);

    private static final String AGENT_RUN = "agent:";
    private static final String CLEANED = "__BYTECHEF_CLEANED__";
    private static final String FAILED_REPLY = "__BYTECHEF_FAILED_%s__".formatted(UUID.randomUUID());
    private static final String FORMULA_PREFIX = "=";
    private static final String GROUP_RUN = "group:";
    private static final String GUARDRAIL_RUN = "guardrail:";
    private static final String PAUSED_REPLY = "__BYTECHEF_PAUSED_%s__".formatted(UUID.randomUUID());
    private static final String ROUTE_RUN = "route:";
    private static final String STOPPED_REPLY = "__BYTECHEF_STOPPED_%s__".formatted(UUID.randomUUID());

    private static final String VIOLATIONS_METADATA_KEY = "guardrail.violations";

    private final AgentRunJournal agentRunJournal;
    private final MemberAgentFactory memberAgentFactory;
    private final MemberExpressionResolver memberExpressionResolver;
    private final MemberOutputs memberOutputs;
    private final MemberRunObserver memberRunObserver;
    private final int maxAgentRuns;
    private final Map<String, String> nextMemberNames = new ConcurrentHashMap<>();
    private final Map<String, Integer> rounds = new ConcurrentHashMap<>();
    private final AtomicReference<@Nullable MemberStoppedException> memberStoppedExceptionReference =
        new AtomicReference<>();
    private final RunFiles runFiles;
    private final Map<String, Integer> runCounts = new ConcurrentHashMap<>();
    private final ThreadBoundContext threadBoundContext = ThreadBoundContext.capture();

    @SuppressFBWarnings("EI")
    public AgentGraphFactory(
        MemberAgentFactory memberAgentFactory, MemberExpressionResolver memberExpressionResolver,
        MemberOutputs memberOutputs, AgentRunJournal agentRunJournal, MemberRunObserver memberRunObserver,
        RunFiles runFiles, int maxAgentRuns) {

        this.agentRunJournal = agentRunJournal;
        this.memberAgentFactory = memberAgentFactory;
        this.memberExpressionResolver = memberExpressionResolver;
        this.memberOutputs = memberOutputs;
        this.memberRunObserver = memberRunObserver;
        this.runFiles = runFiles;
        this.maxAgentRuns = maxAgentRuns;
    }

    /**
     * Creates the graph of the container, which runs its members one after the other.
     *
     * @param suspendable whether a member may pause the run
     */
    public Graph<String, String> createGraph(List<ClusterElement> members, boolean suspendable) {
        if (members.isEmpty()) {
            throw new IllegalStateException("The Spring Agent has no agents. Add an agent and try again.");
        }

        checkNames(members, new HashSet<>());

        return createSequenceGraph(createSequenceNodes(members, new MemberPosition(true, suspendable)));
    }

    private static void checkNames(List<ClusterElement> members, Set<String> names) {
        for (ClusterElement member : members) {
            if (!names.add(member.getWorkflowNodeName())) {
                throw new IllegalStateException(
                    "The Spring Agent has two members named '%s'".formatted(member.getWorkflowNodeName()));
            }

            checkNames(getMembers(member), names);
        }
    }

    private Node<String, String> createAgentNode(ClusterElement member, MemberPosition memberPosition) {
        String name = member.getWorkflowNodeName();

        return createNode(name, (input, context) -> threadBoundContext.call(
            () -> runAgent(member, input, context, memberPosition)));
    }

    private Node<String, String> createConditionalNode(ClusterElement member, MemberPosition memberPosition) {
        String name = member.getWorkflowNodeName();

        Map<String, Node<String, String>> nodes = createNodeMap(member, branchMember -> memberPosition);
        List<Map<String, ?>> branches = getRoutes(member, BRANCHES);

        Node<String, String> choiceNode = createNode(name + "_choice", (input, context) -> {
            setNextMember(name, getRoute(name, () -> findTarget(name, branches, nodes.keySet())));

            return input;
        });

        Graph<String, String> graph = Graph.builder()
            .inputType(String.class)
            .outputType(String.class)
            .build(builder -> {
                builder.edge(builder.start, choiceNode);

                nodes.forEach((nodeName, node) -> {
                    builder.conditionalEdge(choiceNode, node, output -> isNextMember(name, nodeName));
                    builder.edge(node, builder.end);
                });

                builder.edge(choiceNode, builder.end);
            });

        return AgentNodes.subgraph(name, graph);
    }

    private Node<String, String> createGraphNode(ClusterElement member, MemberPosition memberPosition) {
        String name = member.getWorkflowNodeName();

        List<Map<String, ?>> transitions = getRoutes(member, TRANSITIONS);

        Set<String> transitionFromNames = transitions.stream()
            .map(transition -> MapUtils.getString(transition, FROM))
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        Map<String, Node<String, String>> nodes = createNodeMap(
            member,
            graphMember -> memberPosition.withLast(!transitionFromNames.contains(graphMember.getWorkflowNodeName())));

        String startNodeName = MapUtils.getString(member.getParameters(), START_NODE);

        Node<String, String> startNode = startNodeName == null || startNodeName.isBlank()
            ? nodes.values()
                .iterator()
                .next()
            : nodes.get(startNodeName);

        if (startNode == null) {
            throw new IllegalStateException(
                "Graph '%s' starts with '%s', which is not one of its members".formatted(name, startNodeName));
        }

        for (Map<String, ?> transition : transitions) {
            String from = MapUtils.getString(transition, FROM);

            if (from == null || !nodes.containsKey(from)) {
                throw new IllegalStateException(
                    "Graph '%s' has a transition from '%s', which is not one of its members".formatted(name, from));
            }
        }

        Map<String, Node<String, String>> routedNodes = new LinkedHashMap<>();

        nodes.forEach((nodeName, node) -> {
            List<Map<String, ?>> nodeTransitions = transitions.stream()
                .filter(transition -> nodeName.equals(MapUtils.getString(transition, FROM)))
                .toList();

            routedNodes.put(nodeName, createNode(nodeName, (input, context) -> {
                String output = node.execute(input, context);

                setNextMember(
                    nodeName, getRoute(nodeName, () -> findTarget(name, nodeTransitions, nodes.keySet())));

                return output;
            }));
        });

        Graph<String, String> graph = Graph.builder()
            .inputType(String.class)
            .outputType(String.class)
            .build(builder -> {
                builder.edge(builder.start, routedNodes.get(startNode.getName()));

                routedNodes.forEach((fromNodeName, fromNode) -> {
                    routedNodes.forEach((toNodeName, toNode) -> builder.conditionalEdge(
                        fromNode, toNode, output -> isNextMember(fromNodeName, toNodeName)));

                    builder.edge(fromNode, builder.end);
                });
            });

        return AgentNodes.subgraph(name, graph);
    }

    private Node<String, String> createGuardrailNode(ClusterElement member) {
        return createNode(
            member.getWorkflowNodeName(),
            (input, context) -> threadBoundContext.call(() -> runGuardrail(member, input, context)));
    }

    private Node<String, String> createLoopNode(ClusterElement member, MemberPosition memberPosition) {
        String name = member.getWorkflowNodeName();

        int maxRounds = MapUtils.getInteger(member.getParameters(), MAX_ROUNDS, DEFAULT_MAX_ROUNDS);
        Object until = member.getParameters()
            .get(UNTIL);

        Node<String, String> enterNode = createNode(name + "_enter", (input, context) -> {
            rounds.put(name, 0);

            return input;
        });

        Node<String, String> bodyNode = AgentNodes.subgraph(
            name + "_round",
            createSequenceGraph(createSequenceNodes(getMembers(member), memberPosition.withLast(false))));

        Node<String, String> checkNode = createNode(name + "_check", (input, context) -> {
            int finishedRounds = rounds.merge(name, 1, Integer::sum);

            setNextMember(name, getRoute(name, () -> {
                boolean finished = finishedRounds >= maxRounds ||
                    (!isBlankCondition(until) && isTrue(name, until));

                return finished ? null : bodyNode.getName();
            }));

            return input;
        });

        Graph<String, String> graph = Graph.builder()
            .inputType(String.class)
            .outputType(String.class)
            .build(builder -> {
                builder.edge(builder.start, enterNode);
                builder.edge(enterNode, bodyNode);
                builder.edge(bodyNode, checkNode);
                builder.conditionalEdge(checkNode, bodyNode, output -> isNextMember(name, bodyNode.getName()));
                builder.edge(checkNode, builder.end);
            });

        return AgentNodes.subgraph(name, graph);
    }

    private Node<String, String> createParallelNode(ClusterElement member, MemberPosition memberPosition) {
        String name = member.getWorkflowNodeName();

        List<ClusterElement> members = getMembers(member);
        Parameters parameters = ParametersFactory.create(member.getParameters());

        Selection selection = parameters.get(SELECTION, Selection.class, Selection.ALL);

        // the others are stopped when the first one is ready, so none of them can wait for an answer
        MemberPosition membersPosition = new MemberPosition(
            false, memberPosition.suspendable() && selection == Selection.ALL);

        SelectionPolicy<String> selectionPolicy = switch (selection) {
            case ALL -> SelectionPolicy.all();
            case FIRST -> SelectionPolicy.first();
        };

        Integer timeoutSeconds = parameters.getInteger(TIMEOUT_SECONDS);

        if (timeoutSeconds != null) {
            selectionPolicy = selectionPolicy.withTimeout(Duration.ofSeconds(timeoutSeconds));
        }

        AtomicReference<@Nullable RuntimeException> failureReference = new AtomicReference<>();

        List<Node<String, String>> nodes = members.stream()
            .map(parallelMember -> createNode(parallelMember, membersPosition))
            .map(parallelMember -> createPauseAwareNode(
                parallelMember, membersPosition.suspendable() ? failureReference : null))
            .toList();

        Node<String, String> parallelNode = AgentNodes.parallel(
            name, nodes, selectionPolicy, ExecutionContextPropagation.FORKED,
            replies -> joinReplies(name, members, replies, failureReference.get()),
            ParameterizedTypeReference.forType(String.class));

        return selection == Selection.ALL ? parallelNode : createSkippableNode(member, parallelNode);
    }

    /**
     * Lets the other members of a parallel group finish when this one pauses or stops the run, or fails in a group that
     * can wait for an approval. The group does the same after them. When another member has asked for an approval, the
     * run pauses and the failed member runs again after the answer: a failed run would leave a request behind that
     * nobody waits for.
     */
    private Node<String, String> createPauseAwareNode(
        Node<String, String> node, @Nullable AtomicReference<@Nullable RuntimeException> failureReference) {

        return createNode(node.getName(), (input, context) -> {
            try {
                return node.execute(input, context);
            } catch (MemberPausedException memberPausedException) {
                return PAUSED_REPLY;
            } catch (MemberStoppedException memberStoppedException) {
                memberStoppedExceptionReference.compareAndSet(null, memberStoppedException);

                return STOPPED_REPLY;
            } catch (RuntimeException exception) {
                if (failureReference == null) {
                    throw exception;
                }

                failureReference.compareAndSet(null, exception);

                return FAILED_REPLY;
            }
        });
    }

    /**
     * Skips a finished group as a whole when the graph is walked again. It is needed where some members were stopped,
     * so the journal does not hold all of them.
     */
    private Node<String, String> createSkippableNode(ClusterElement member, Node<String, String> node) {
        String name = member.getWorkflowNodeName();

        Set<String> memberNames = new HashSet<>();

        checkNames(List.of(member), memberNames);

        return createNode(name, (input, context) -> {
            String runId = nextRunId(GROUP_RUN, name);

            GroupRun groupRun = agentRunJournal.fetchGroupRun(runId);

            if (groupRun != null) {
                runCounts.putAll(groupRun.runCounts());

                restoreOutput(name, groupRun.output(), groupRun.value());

                memberOutputs.putAll(groupRun.outputs());

                return groupRun.output();
            }

            String output = node.execute(input, context);

            agentRunJournal.finishGroup(runId, createGroupRun(memberNames, output));

            return output;
        });
    }

    private GroupRun createGroupRun(Set<String> memberNames, String output) {
        Map<String, Integer> groupRunCounts = new HashMap<>(runCounts);
        Map<String, Object> groupOutputs = memberOutputs.getOutputs();
        Object value = memberOutputs.getValue(output);

        groupOutputs.keySet()
            .retainAll(memberNames);
        groupRunCounts.keySet()
            .removeIf(key -> !memberNames.contains(key.substring(key.indexOf(':') + 1)));

        return new GroupRun(output, groupOutputs, groupRunCounts, value.equals(output) ? null : value);
    }

    private static Node<String, String> createNode(
        String name, BiFunction<String, ExecutionContext, String> action) {

        return AgentNodes.builder(name)
            .inputType(String.class)
            .outputType(String.class)
            .action(action)
            .build();
    }

    private Node<String, String> createNode(ClusterElement member, MemberPosition memberPosition) {
        MemberType memberType = MemberType.of(member);
        String name = member.getWorkflowNodeName();

        if (memberType == MemberType.AGENT) {
            return createAgentNode(member, memberPosition);
        }

        if (memberType == MemberType.GUARDRAIL) {
            return createGuardrailNode(member);
        }

        if (getMembers(member).isEmpty()) {
            throw new IllegalStateException("'%s' has no members. Add an agent to it or remove it.".formatted(name));
        }

        if (memberType == MemberType.PARALLEL) {
            return createParallelNode(member, memberPosition);
        }

        Node<String, String> groupNode = switch (memberType) {
            case CONDITIONAL -> createConditionalNode(member, memberPosition);
            case GRAPH -> createGraphNode(member, memberPosition);
            case LOOP -> createLoopNode(member, memberPosition);
            default -> AgentNodes.subgraph(
                name, createSequenceGraph(createSequenceNodes(getMembers(member), memberPosition)));
        };

        return createNode(name, (input, context) -> {
            String output = groupNode.execute(input, context);

            memberOutputs.put(name, output);

            return output;
        });
    }

    private Map<String, Node<String, String>> createNodeMap(
        ClusterElement member, Function<ClusterElement, MemberPosition> memberPositionFunction) {

        Map<String, Node<String, String>> nodes = new LinkedHashMap<>();

        for (ClusterElement groupMember : getMembers(member)) {
            Node<String, String> node = createNode(groupMember, memberPositionFunction.apply(groupMember));

            nodes.put(node.getName(), node);
        }

        return nodes;
    }

    /**
     * Only the last member of a sequence gives the output of the sequence.
     */
    private List<Node<String, String>> createSequenceNodes(
        List<ClusterElement> members, MemberPosition memberPosition) {

        ClusterElement lastMember = members.getLast();

        return members.stream()
            .map(member -> createNode(member, memberPosition.withLast(member == lastMember)))
            .toList();
    }

    private static Graph<String, String> createSequenceGraph(List<Node<String, String>> nodes) {
        Graph.SequenceBuilder<String, String> sequenceBuilder = Graph.sequence(nodes.getFirst());

        for (Node<String, String> node : nodes.subList(1, nodes.size())) {
            sequenceBuilder = sequenceBuilder.then(node);
        }

        return sequenceBuilder.build();
    }

    private @Nullable String findTarget(
        String groupName, List<Map<String, ?>> routes, Set<String> memberNames) {

        Map<String, ?> defaultRoute = null;

        for (Map<String, ?> route : routes) {
            Object condition = route.get(CONDITION);

            if (isBlankCondition(condition)) {
                defaultRoute = defaultRoute == null ? route : defaultRoute;
            } else if (isTrue(groupName, condition)) {
                return getTarget(groupName, route, memberNames);
            }
        }

        return defaultRoute == null ? null : getTarget(groupName, defaultRoute, memberNames);
    }

    private static List<ClusterElement> getMembers(ClusterElement member) {
        ClusterElementMap clusterElementMap = ClusterElementMap.of(member.getExtensions());

        return clusterElementMap.getClusterElements(AGENTS);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, ?>> getRoutes(ClusterElement member, String key) {
        List<Map<String, ?>> routes = new ArrayList<>();

        if (member.getParameters()
            .get(key) instanceof List<?> list) {

            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    routes.add((Map<String, ?>) map);
                }
            }
        }

        return routes;
    }

    private String getTarget(String groupName, Map<String, ?> route, Set<String> memberNames) {
        Object target = memberExpressionResolver.resolve(route.get(TO), memberOutputs);

        String targetName = target == null ? "" : String.valueOf(target)
            .trim();

        if (!memberNames.contains(targetName)) {
            throw new IllegalStateException(
                "'%s' leads to '%s', which is not one of its members".formatted(groupName, targetName));
        }

        return targetName;
    }

    private static boolean isBlankCondition(@Nullable Object condition) {
        return condition == null || (condition instanceof String string &&
            (string.isBlank() || FORMULA_PREFIX.equals(string.trim())));
    }

    private boolean isNextMember(String name, String nextMemberName) {
        return Objects.equals(nextMemberNames.get(name), nextMemberName);
    }

    private boolean isTrue(String groupName, @Nullable Object condition) {
        Object value = memberExpressionResolver.resolve(condition, memberOutputs);

        if (value instanceof Boolean booleanValue) {
            return booleanValue;
        }

        throw new IllegalStateException(
            "'%s' has a condition that did not evaluate to true or false: %s".formatted(groupName, value));
    }

    private @Nullable String getRoute(String name, Supplier<@Nullable String> routeSupplier) {
        return agentRunJournal.getRoute(nextRunId(ROUTE_RUN, name), routeSupplier);
    }

    private String joinReplies(
        String groupName, List<ClusterElement> members, List<@Nullable String> replies,
        @Nullable RuntimeException failure) {

        if (replies.contains(PAUSED_REPLY)) {
            if (failure != null) {
                log.warn("An agent of '{}' failed while another one waits for an approval", groupName, failure);

                agentRunJournal.setFailure(failure);
            }

            throw new MemberPausedException(groupName);
        }

        if (failure != null) {
            throw failure;
        }

        if (replies.contains(STOPPED_REPLY)) {
            throw Objects.requireNonNull(memberStoppedExceptionReference.get());
        }

        Set<String> skippedMemberNames = new HashSet<>();
        List<String> texts = new ArrayList<>();
        Map<String, Object> values = new LinkedHashMap<>();
        String lastReply = "";

        for (int i = 0; i < members.size(); i++) {
            ClusterElement member = members.get(i);
            String reply = replies.get(i);

            String name = member.getWorkflowNodeName();

            if (reply == null) {
                checkNames(List.of(member), skippedMemberNames);

                continue;
            }

            texts.add(Optional.ofNullable(member.getLabel())
                .orElse(name) + ":\n" + reply);
            values.put(name, memberOutputs.getValue(reply));

            lastReply = reply;
        }

        memberOutputs.remove(skippedMemberNames);
        memberOutputs.putValues(groupName, values);

        return texts.size() == 1 ? lastReply : String.join("\n\n", texts);
    }

    /**
     * Names a run of a member. The members run in the same order in each walk, so a run has the same name again.
     */
    private String nextRunId(String type, String name) {
        int runCount = Objects.requireNonNull(runCounts.merge(type + name, 1, Integer::sum));

        return name + "#" + runCount;
    }

    private void restoreOutput(String name, String text, @Nullable Object value) {
        if (value == null) {
            memberOutputs.put(name, text);
        } else {
            memberOutputs.putStructured(name, text, value);
        }
    }

    /**
     * Passes on the text after its guardrails have checked it.
     */
    @SuppressWarnings("unchecked")
    private String runGuardrail(ClusterElement member, String input, ExecutionContext context) {
        String name = member.getWorkflowNodeName();

        String runId = nextRunId(GUARDRAIL_RUN, name);

        checkRunCount();

        GuardrailResult guardrailResult;
        MemberRun finishedRun = agentRunJournal.fetchMemberRun(runId);

        if (finishedRun == null) {
            guardrailResult = checkText(member, runId, input);
        } else {
            guardrailResult = GuardrailResult.ofOutput(
                finishedRun.reply(), (Map<String, ?>) Objects.requireNonNull(finishedRun.value()));
        }

        // text that a check has blocked goes on as it is, but not text that could not be cleaned
        boolean violated = guardrailResult.metadata()
            .containsKey(VIOLATIONS_METADATA_KEY);

        String text = violated ? input : guardrailResult.text();

        Map<String, Object> output = guardrailResult.toOutput(text);

        memberOutputs.putValues(name, output);

        if (finishedRun == null) {
            agentRunJournal.finishMember(runId, new MemberRun(text, ConversationState.from(List.of()), output));
        }

        OnViolation onViolation = ParametersFactory.create(member.getParameters())
            .get(ON_VIOLATION, OnViolation.class, OnViolation.STOP);

        if (!guardrailResult.isPassed() && onViolation == OnViolation.STOP) {
            throw new MemberStoppedException(name, guardrailResult);
        }

        if (!text.equals(input)) {
            // the messages so far and the files hold what was removed from the text

            context.getConversation()
                .reset(
                    List.of(
                        UserMessage.builder()
                            .text(text)
                            .metadata(Map.of(CLEANED, true))
                            .build()));
        }

        return text;
    }

    private GuardrailResult checkText(ClusterElement member, String runId, String input) {
        AtomicReference<GuardrailResult> guardrailResultReference = new AtomicReference<>();

        memberRunObserver.observe(member, runId, input, false, () -> {
            GuardrailResult guardrailResult = memberAgentFactory.checkText(
                member, memberExpressionResolver.resolveMap(member.getExtensions(), memberOutputs), input);

            guardrailResultReference.set(guardrailResult);

            return guardrailResult.text();
        });

        return Objects.requireNonNull(guardrailResultReference.get());
    }

    private void checkRunCount() {
        if (getAgentRunCount() > maxAgentRuns) {
            throw new IllegalStateException(
                "The Spring Agent stopped after %d agent runs, the maximum that is set for it".formatted(
                    maxAgentRuns));
        }
    }

    private String runAgent(
        ClusterElement member, String input, ExecutionContext context, MemberPosition memberPosition) {

        String name = member.getWorkflowNodeName();

        String runId = nextRunId(AGENT_RUN, name);

        Conversation conversation = context.getConversation();
        MemberRun finishedRun = agentRunJournal.fetchMemberRun(runId);

        if (finishedRun != null) {
            List<Message> messages = finishedRun.messages()
                .toMessages();

            if (!messages.isEmpty()) {
                conversation.appendMessages(context, messages);
            }

            restoreOutput(name, finishedRun.reply(), finishedRun.value());

            return finishedRun.reply();
        }

        checkRunCount();

        Parameters parameters = ParametersFactory.create(
            memberExpressionResolver.resolveMap(member.getParameters(), memberOutputs));

        String userPrompt = parameters.getString(USER_PROMPT);

        UserMessage promptMessage = createPrompt(
            parameters, userPrompt == null || userPrompt.isBlank() ? input : userPrompt, conversation);

        return memberRunObserver.observe(
            member, runId, promptMessage.getText(), agentRunJournal.isPaused(runId),
            () -> ToolCallHolder.recordAgent(
                getAgentName(member),
                () -> runAgent(member, runId, parameters, promptMessage, context, memberPosition)));
    }

    /**
     * The files of the run belong to its prompt: an agent gets them with the shared conversation, or when it is asked
     * the prompt of the run.
     */
    private UserMessage createPrompt(Parameters parameters, String prompt, Conversation conversation) {
        UserMessage promptMessage = memberAgentFactory.createPrompt(parameters, prompt);

        List<Message> messages = conversation.getMessages();

        if (runFiles.equals(RunFiles.EMPTY) || isCleaned(messages)) {
            return promptMessage;
        }

        boolean shared = getConversation(parameters) == SpringAgentConstants.Conversation.SHARED;

        if (!shared && !prompt.equals(agentRunJournal.getInput())) {
            return promptMessage;
        }

        String text = promptMessage.getText();

        // later agents find the texts in the conversation
        if (messages.size() <= agentRunJournal.getHistorySize() && !text.contains(runFiles.text())) {
            text += runFiles.text();
        }

        List<Media> media = new ArrayList<>(runFiles.media());

        media.addAll(promptMessage.getMedia());

        return promptMessage.mutate()
            .text(text)
            .media(media)
            .build();
    }

    private static boolean isCleaned(List<Message> messages) {
        return messages.stream()
            .map(Message::getMetadata)
            .anyMatch(metadata -> metadata.containsKey(CLEANED));
    }

    private static SpringAgentConstants.Conversation getConversation(Parameters parameters) {
        return parameters.get(
            CONVERSATION, SpringAgentConstants.Conversation.class, SpringAgentConstants.Conversation.SHARED);
    }

    private static String getAgentName(ClusterElement member) {
        String label = member.getLabel();

        return label == null || label.isBlank() ? member.getWorkflowNodeName() : label;
    }

    private String runAgent(
        ClusterElement member, String runId, Parameters parameters, UserMessage promptMessage, ExecutionContext context,
        MemberPosition memberPosition) {

        String name = member.getWorkflowNodeName();
        Conversation conversation = context.getConversation();

        MemberAgent memberAgent = memberAgentFactory.createAgent(
            member, parameters, memberExpressionResolver.resolveMap(member.getExtensions(), memberOutputs), runId,
            memberPosition, promptMessage.getMedia());

        List<Message> previousMessages = conversation.getMessages();

        String reply = getReply(memberAgent, member, parameters, promptMessage.getText(), context);

        addResumedToolRounds(conversation, previousMessages, memberAgent.getResumedToolRounds());

        Object value = memberAgent.toValue(reply);

        if (value.equals(reply)) {
            value = null;
        }

        restoreOutput(name, reply, value);

        List<Message> messages = conversation.getMessages();

        agentRunJournal.finishMember(
            runId,
            new MemberRun(
                reply, ConversationState.from(messages.subList(previousMessages.size(), messages.size())), value));

        return reply;
    }

    /**
     * The agent adds what it was asked and what happened since it resumed. The tool calls from before the pause belong
     * between the two.
     */
    private static void addResumedToolRounds(
        Conversation conversation, List<Message> previousMessages, List<Message> resumedToolRounds) {

        List<Message> messages = conversation.getMessages();

        if (resumedToolRounds.isEmpty() || messages.size() == previousMessages.size()) {
            return;
        }

        int index = previousMessages.size() + 1;

        List<Message> completeMessages = new ArrayList<>(messages.subList(0, index));

        completeMessages.addAll(resumedToolRounds);
        completeMessages.addAll(messages.subList(index, messages.size()));

        conversation.reset(completeMessages);
    }

    private int getAgentRunCount() {
        return runCounts.entrySet()
            .stream()
            .filter(entry -> {
                String key = entry.getKey();

                return key.startsWith(AGENT_RUN) || key.startsWith(GUARDRAIL_RUN);
            })
            .mapToInt(Map.Entry::getValue)
            .sum();
    }

    private static String getReply(
        MemberAgent memberAgent, ClusterElement member, Parameters parameters, String prompt,
        ExecutionContext context) {

        String name = member.getWorkflowNodeName();

        Agent<String, String> agent = memberAgent.getAgent();

        if (agent == null) {
            throw new MemberPausedException(name);
        }

        SpringAgentConstants.Conversation conversation = getConversation(parameters);

        String reply;

        try {
            AgentRunResult<String> agentRunResult = agent.nestedResult(
                prompt, context, name,
                conversation == SpringAgentConstants.Conversation.SHARED
                    ? ExecutionContextPropagation.DELEGATED : ExecutionContextPropagation.ISOLATED);

            reply = agentRunResult.output();
        } catch (RuntimeException exception) {
            // a paused agent has no reply, which the library reports as a failure
            if (memberAgent.isPaused()) {
                throw new MemberPausedException(name);
            }

            throw exception;
        }

        if (memberAgent.isPaused()) {
            throw new MemberPausedException(name);
        }

        return reply;
    }

    private void setNextMember(String name, @Nullable String nextMemberName) {
        if (nextMemberName == null) {
            nextMemberNames.remove(name);
        } else {
            nextMemberNames.put(name, nextMemberName);
        }
    }
}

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
import com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.Conversation;
import com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.Selection;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.ExecutionContext;
import org.springframework.ai.agent.ExecutionContextPropagation;
import org.springframework.ai.agent.SelectionPolicy;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.core.ParameterizedTypeReference;

/**
 * Turns the members of a Spring Agent into one graph. Agents and groups are nodes that take a text and return a text,
 * so any of them can be a member of any group. An instance belongs to one run.
 *
 * @author Ivica Cardic
 */
public class AgentGraphFactory {

    private static final String FORMULA_PREFIX = "=";

    private final AtomicInteger agentRuns = new AtomicInteger();
    private final MemberAgentFactory memberAgentFactory;
    private final MemberExpressionResolver memberExpressionResolver;
    private final MemberOutputs memberOutputs;
    private final int maxAgentRuns;
    private final Map<String, String> nextMemberNames = new ConcurrentHashMap<>();
    private final Map<String, Integer> rounds = new ConcurrentHashMap<>();
    private final ThreadBoundContext threadBoundContext = ThreadBoundContext.capture();

    @SuppressFBWarnings("EI")
    public AgentGraphFactory(
        MemberAgentFactory memberAgentFactory, MemberExpressionResolver memberExpressionResolver,
        MemberOutputs memberOutputs, int maxAgentRuns) {

        this.memberAgentFactory = memberAgentFactory;
        this.memberExpressionResolver = memberExpressionResolver;
        this.memberOutputs = memberOutputs;
        this.maxAgentRuns = maxAgentRuns;
    }

    /**
     * Creates the graph of the container, which runs its members one after the other.
     */
    public Graph<String, String> createGraph(List<ClusterElement> members) {
        if (members.isEmpty()) {
            throw new IllegalStateException("The Spring Agent has no agents. Add an agent and try again.");
        }

        checkNames(members, new HashSet<>());

        return createSequenceGraph(createNodes(members));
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

    private Node<String, String> createAgentNode(ClusterElement member) {
        String name = member.getWorkflowNodeName();

        return createNode(name, (input, context) -> threadBoundContext.call(() -> runAgent(member, input, context)));
    }

    private Node<String, String> createConditionalNode(ClusterElement member) {
        String name = member.getWorkflowNodeName();

        Map<String, Node<String, String>> nodes = createNodeMap(member);
        List<Map<String, ?>> branches = getRoutes(member, BRANCHES);

        Node<String, String> choiceNode = createNode(name + "_choice", (input, context) -> {
            setNextMember(name, findTarget(name, branches, nodes.keySet()));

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

    private Node<String, String> createGraphNode(ClusterElement member) {
        String name = member.getWorkflowNodeName();

        Map<String, Node<String, String>> nodes = createNodeMap(member);
        List<Map<String, ?>> transitions = getRoutes(member, TRANSITIONS);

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

                setNextMember(nodeName, findTarget(name, nodeTransitions, nodes.keySet()));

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

    private Node<String, String> createLoopNode(ClusterElement member) {
        String name = member.getWorkflowNodeName();

        int maxRounds = MapUtils.getInteger(member.getParameters(), MAX_ROUNDS, DEFAULT_MAX_ROUNDS);
        Object until = member.getParameters()
            .get(UNTIL);

        Node<String, String> enterNode = createNode(name + "_enter", (input, context) -> {
            rounds.put(name, 0);

            return input;
        });

        Node<String, String> bodyNode = AgentNodes.subgraph(
            name + "_round", createSequenceGraph(createNodes(getMembers(member))));

        Node<String, String> checkNode = createNode(name + "_check", (input, context) -> {
            int finishedRounds = rounds.merge(name, 1, Integer::sum);

            boolean finished = finishedRounds >= maxRounds ||
                (!isBlankCondition(until) && isTrue(name, until));

            setNextMember(name, finished ? null : bodyNode.getName());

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

    private Node<String, String> createParallelNode(ClusterElement member) {
        String name = member.getWorkflowNodeName();

        List<ClusterElement> members = getMembers(member);
        Parameters parameters = ParametersFactory.create(member.getParameters());

        SelectionPolicy<String> selectionPolicy = switch (parameters.get(SELECTION, Selection.class, Selection.ALL)) {
            case ALL -> SelectionPolicy.all();
            case FIRST -> SelectionPolicy.first();
        };

        Integer timeoutSeconds = parameters.getInteger(TIMEOUT_SECONDS);

        if (timeoutSeconds != null) {
            selectionPolicy = selectionPolicy.withTimeout(Duration.ofSeconds(timeoutSeconds));
        }

        return AgentNodes.parallel(
            name, createNodes(members), selectionPolicy, ExecutionContextPropagation.FORKED,
            replies -> joinReplies(name, members, replies), ParameterizedTypeReference.forType(String.class));
    }

    private static Node<String, String> createNode(
        String name, BiFunction<String, ExecutionContext, String> action) {

        return AgentNodes.builder(name)
            .inputType(String.class)
            .outputType(String.class)
            .action(action)
            .build();
    }

    private Node<String, String> createNode(ClusterElement member) {
        MemberType memberType = MemberType.of(member);
        String name = member.getWorkflowNodeName();

        if (memberType == MemberType.AGENT) {
            return createAgentNode(member);
        }

        if (getMembers(member).isEmpty()) {
            throw new IllegalStateException("'%s' has no members. Add an agent to it or remove it.".formatted(name));
        }

        if (memberType == MemberType.PARALLEL) {
            return createParallelNode(member);
        }

        Node<String, String> groupNode = switch (memberType) {
            case CONDITIONAL -> createConditionalNode(member);
            case GRAPH -> createGraphNode(member);
            case LOOP -> createLoopNode(member);
            default -> AgentNodes.subgraph(name, createSequenceGraph(createNodes(getMembers(member))));
        };

        return createNode(name, (input, context) -> {
            String output = groupNode.execute(input, context);

            memberOutputs.put(name, output);

            return output;
        });
    }

    private Map<String, Node<String, String>> createNodeMap(ClusterElement member) {
        Map<String, Node<String, String>> nodes = new LinkedHashMap<>();

        for (Node<String, String> node : createNodes(getMembers(member))) {
            nodes.put(node.getName(), node);
        }

        return nodes;
    }

    private List<Node<String, String>> createNodes(List<ClusterElement> members) {
        return members.stream()
            .map(this::createNode)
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

    private String joinReplies(String groupName, List<ClusterElement> members, List<@Nullable String> replies) {
        List<String> skippedMemberNames = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        Map<String, Object> values = new LinkedHashMap<>();
        String lastReply = "";

        for (int i = 0; i < members.size(); i++) {
            ClusterElement member = members.get(i);
            String reply = replies.get(i);

            String name = member.getWorkflowNodeName();

            if (reply == null) {
                skippedMemberNames.add(name);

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

    private String runAgent(ClusterElement member, String input, ExecutionContext context) {
        String name = member.getWorkflowNodeName();

        if (agentRuns.incrementAndGet() > maxAgentRuns) {
            throw new IllegalStateException(
                "The Spring Agent stopped after %d agent runs, the maximum that is set for it".formatted(
                    maxAgentRuns));
        }

        Parameters parameters = ParametersFactory.create(
            memberExpressionResolver.resolveMap(member.getParameters(), memberOutputs));
        ClusterElementMap clusterElementMap = ClusterElementMap.of(
            memberExpressionResolver.resolveMap(member.getExtensions(), memberOutputs));

        Agent<String, String> agent = memberAgentFactory.createAgent(member, parameters, clusterElementMap);

        String userPrompt = parameters.getString(USER_PROMPT);
        Conversation conversation = parameters.get(CONVERSATION, Conversation.class, Conversation.SHARED);

        String reply = agent.nestedResult(
            userPrompt == null || userPrompt.isBlank() ? input : userPrompt, context, name,
            conversation == Conversation.SHARED
                ? ExecutionContextPropagation.DELEGATED : ExecutionContextPropagation.ISOLATED)
            .output();

        Object value = memberAgentFactory.toValue(member, parameters, reply);

        if (value.equals(reply)) {
            memberOutputs.put(name, reply);
        } else {
            memberOutputs.putStructured(name, reply, value);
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

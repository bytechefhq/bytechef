import {GRAPH_TRANSITION_EDGE_COLOR} from '@/shared/constants';
import {ClusterElementItemType, ClusterElementsType, GraphTransitionType} from '@/shared/types';
import {Edge, MarkerType} from '@xyflow/react';

import {SPRING_AGENT_COMPONENT_NAME} from './agentGraph';
import {toClusterElementItems} from './clusterElementsUtils';

export const AGENT_FLOW_EDGE_TYPE = 'agentFlow';

const AGENT_FLOW_EDGE_Z_INDEX = 5;

export interface AgentTransitionI {
    clusterRootId: string;
    graphName: string;
    /** The position in the list of transitions of the graph. */
    index: number;
    transition: GraphTransitionType;
}

export interface AgentFlowEdgeDataI {
    /** The edge has no line of its own, only a label on its target. */
    labelOnly?: boolean;
    label?: string;
    /** How far the edge reaches: 1 leads to the next agent, 0 or less leads back. */
    span: number;
    /** Only the lines of a graph have one: they can be selected, changed and deleted. */
    transition?: AgentTransitionI;
}

interface CreateAgentFlowEdgesProps {
    clusterElements?: ClusterElementsType;
    clusterRootId?: string;
    groupName: string;
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    parameters?: {[key: string]: any};
    type: string;
}

interface CreateEdgeProps extends AgentFlowEdgeDataI {
    groupName: string;
    id?: string;
    index: number;
    source: string;
    target: string;
}

function createEdge({groupName, id, index, label, labelOnly, source, span, target, transition}: CreateEdgeProps): Edge {
    return {
        data: {label, labelOnly, span, transition},
        id: id ?? `${groupName}-agent-flow-${index}`,
        markerEnd: labelOnly ? undefined : {color: GRAPH_TRANSITION_EDGE_COLOR, type: MarkerType.ArrowClosed},
        selectable: !!transition,
        source,
        target,
        type: AGENT_FLOW_EDGE_TYPE,
        zIndex: AGENT_FLOW_EDGE_Z_INDEX,
    };
}

export function toConditionLabel(condition: string | undefined): string {
    return (condition ?? '').trim().replace(/^=/, '').trim();
}

function toList<T>(value: unknown): T[] {
    return Array.isArray(value) ? value.filter((item) => !!item && typeof item === 'object') : [];
}

function createGroupEdges(
    clusterRootId: string,
    groupName: string,
    groupType: string,
    members: ClusterElementItemType[],
    parameters: CreateAgentFlowEdgesProps['parameters']
): Edge[] {
    const memberIndexes = new Map(members.map((member, memberIndex) => [member.name, memberIndex]));

    if (groupType === 'parallel') {
        return [];
    }

    if (groupType === 'conditional') {
        return toList<GraphTransitionType>(parameters?.branches).flatMap((branch, index) =>
            memberIndexes.has(branch.to)
                ? [
                      createEdge({
                          groupName,
                          index,
                          label: toConditionLabel(branch.condition) || 'otherwise',
                          labelOnly: true,
                          source: groupName,
                          span: 1,
                          target: branch.to,
                      }),
                  ]
                : []
        );
    }

    if (groupType === 'graph') {
        const transitions: unknown[] = Array.isArray(parameters?.transitions) ? parameters.transitions : [];
        const transitionCounts = new Map<string, number>();

        return transitions.flatMap((item, index) => {
            const transition = item as GraphTransitionType | null;
            const sourceIndex = memberIndexes.get(transition?.from ?? '');
            const targetIndex = memberIndexes.get(transition?.to ?? '');

            if (!transition || sourceIndex === undefined || targetIndex === undefined) {
                return [];
            }

            const {from, to} = transition;

            // Deleting a transition moves the ones after it, so the position can't identify the selected line
            const baseId = `${groupName}-agent-transition-${from}-${to}`;
            const transitionCount = transitionCounts.get(baseId) ?? 0;

            transitionCounts.set(baseId, transitionCount + 1);

            return [
                createEdge({
                    groupName,
                    id: `${baseId}-${transitionCount}`,
                    index,
                    label: toConditionLabel(transition.condition),
                    source: from,
                    span: targetIndex - sourceIndex,
                    target: to,
                    transition: {clusterRootId, graphName: groupName, index, transition},
                }),
            ];
        });
    }

    const edges = members.slice(1).map((member, index) =>
        createEdge({
            groupName,
            index,
            source: members[index].name,
            span: 1,
            target: member.name,
        })
    );

    if (groupType === 'loop' && members.length > 0) {
        const until = toConditionLabel(parameters?.until);

        edges.push(
            createEdge({
                groupName,
                index: edges.length,
                label: until ? `until ${until}` : 'repeat',
                source: members[members.length - 1].name,
                span: 1 - members.length,
                target: members[0].name,
            })
        );
    }

    return edges;
}

/**
 * Creates the lines that show in which order the agents of a Spring Agent run. The container itself runs its agents one
 * after the other.
 */
export default function createAgentFlowEdges({
    clusterElements,
    groupName,
    clusterRootId = groupName,
    parameters,
    type,
}: CreateAgentFlowEdgesProps): Edge[] {
    const [componentName, , groupType] = type.split('/');

    if (componentName !== SPRING_AGENT_COMPONENT_NAME) {
        return [];
    }

    const members = toClusterElementItems(clusterElements?.agents);

    return [
        ...createGroupEdges(clusterRootId, groupName, groupType, members, parameters),
        ...members.flatMap((member) =>
            createAgentFlowEdges({
                clusterElements: member.clusterElements,
                clusterRootId,
                groupName: member.name,
                parameters: member.parameters,
                type: member.type,
            })
        ),
    ];
}

function getGroupEntryAgentNames(
    groupType: string,
    members: ClusterElementItemType[],
    parameters: CreateAgentFlowEdgesProps['parameters']
): string[] {
    const memberNames = members.map((member) => member.name);

    if (groupType === 'parallel') {
        return memberNames;
    }

    if (groupType === 'conditional') {
        const branchTargets = new Set(toList<GraphTransitionType>(parameters?.branches).map((branch) => branch.to));

        return memberNames.filter((memberName) => branchTargets.has(memberName));
    }

    if (groupType === 'graph' && parameters?.startNode) {
        return memberNames.filter((memberName) => memberName === parameters.startNode);
    }

    return memberNames.slice(0, 1);
}

/**
 * Returns the agents that a group, or the container, can start with.
 */
export function getEntryAgentNames({
    clusterElements,
    parameters,
    type,
}: Pick<ClusterElementItemType, 'clusterElements' | 'parameters' | 'type'>): string[] {
    const [componentName, , groupType] = type.split('/');

    if (componentName !== SPRING_AGENT_COMPONENT_NAME) {
        return [];
    }

    const members = toClusterElementItems(clusterElements?.agents);

    return [
        ...getGroupEntryAgentNames(groupType, members, parameters),
        ...members.flatMap((member) => getEntryAgentNames(member)),
    ];
}

/**
 * Returns the Spring Agents that are a tool of another agent, at any depth.
 */
export function getSpringAgentTools(clusterElements: ClusterElementsType | undefined): ClusterElementItemType[] {
    return Object.values(clusterElements ?? {})
        .flatMap(toClusterElementItems)
        .flatMap((element) => {
            const [componentName, , elementName] = (element.type ?? '').split('/');

            const isTool = [componentName, elementName].every((name) => name === SPRING_AGENT_COMPONENT_NAME);

            return [...(isTool ? [element] : []), ...getSpringAgentTools(element.clusterElements)];
        });
}

/**
 * Turns the lines from a group to its agents into the direction of the run: the line to an agent that the group starts
 * with gets an arrow, and the line to an agent that follows another one is hidden. The layout still needs the hidden
 * lines. An agent that nothing leads to keeps its plain line, which shows that it never runs.
 */
export function withAgentFlow(edges: Edge[], agentFlowEdges: Edge[], entryAgentNames: string[]): Edge[] {
    const entryNames = new Set(entryAgentNames);

    const followingNames = new Set(
        agentFlowEdges
            .filter((edge) => !(edge.data as unknown as AgentFlowEdgeDataI).labelOnly && edge.source !== edge.target)
            .map((edge) => edge.target)
    );

    const agentColorStyle = {stroke: GRAPH_TRANSITION_EDGE_COLOR, strokeWidth: 2};

    // The line to the button that adds an agent lies on top of the line to the first agent
    const entrySourceHandles = new Set(
        edges.filter((edge) => entryNames.has(edge.target)).map((edge) => `${edge.source}/${edge.sourceHandle}`)
    );

    return edges.map((edge) => {
        if (entryNames.has(edge.target)) {
            return {
                ...edge,
                markerEnd: {color: GRAPH_TRANSITION_EDGE_COLOR, type: MarkerType.ArrowClosed},
                style: {...edge.style, ...agentColorStyle},
            };
        }

        if (followingNames.has(edge.target)) {
            return {...edge, hidden: true};
        }

        return edge.target.endsWith('-agents-placeholder-0') &&
            entrySourceHandles.has(`${edge.source}/${edge.sourceHandle}`)
            ? {...edge, style: {...edge.style, ...agentColorStyle}}
            : edge;
    });
}

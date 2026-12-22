import {GraphTransitionType, NodeDataType, UpdateWorkflowMutationType} from '@/shared/types';
import {Connection, Edge, Node} from '@xyflow/react';

import useWorkflowNodeDetailsPanelStore from '../../workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {removeTransition} from '../../workflow-editor/utils/graph/graphTransitionMutations';
import saveClusterElements from '../../workflow-editor/utils/saveClusterElements';
import {updateGraphTransitions} from './agentGraph';
import {AGENT_FLOW_EDGE_TYPE, AgentFlowEdgeDataI, AgentTransitionI} from './createAgentFlowEdges';

export const AGENT_TRANSITION_SOURCE_HANDLE_SUFFIX = '-agent-transition-source';
export const AGENT_TRANSITION_TARGET_HANDLE_SUFFIX = '-agent-transition-target';

export interface AgentConnectionI {
    clusterRootId: string;
    from: string;
    graphName: string;
    to: string;
}

/**
 * A line can be drawn only between two agents of the same graph. An agent that leads to itself has to be set in the
 * panel, because a short drag would otherwise create one by accident.
 */
export function resolveAgentConnection(connection: Connection | Edge, nodes: Node[]): AgentConnectionI | undefined {
    const {source, sourceHandle, target, targetHandle} = connection;

    if (
        source === target ||
        !sourceHandle?.endsWith(AGENT_TRANSITION_SOURCE_HANDLE_SUFFIX) ||
        !targetHandle?.endsWith(AGENT_TRANSITION_TARGET_HANDLE_SUFFIX)
    ) {
        return undefined;
    }

    const sourceData = nodes.find((node) => node.id === source)?.data as NodeDataType | undefined;
    const targetData = nodes.find((node) => node.id === target)?.data as NodeDataType | undefined;

    const graphName = sourceData?.agentGraphName;
    const clusterRootId = sourceData?.topLevelClusterRootId;

    if (!graphName || !clusterRootId || graphName !== targetData?.agentGraphName) {
        return undefined;
    }

    return {clusterRootId, from: source, graphName, to: target};
}

export function findSelectedAgentTransition(edges: Edge[]): AgentTransitionI | undefined {
    const selectedEdge = edges.find((edge) => edge.selected && edge.type === AGENT_FLOW_EDGE_TYPE);

    return (selectedEdge?.data as AgentFlowEdgeDataI | undefined)?.transition;
}

interface SaveAgentTransitionsProps {
    clusterRootId: string;
    graphName: string;
    mutate: (transitions: GraphTransitionType[]) => GraphTransitionType[];
    updateWorkflowMutation: UpdateWorkflowMutationType;
}

export function saveAgentTransitions({
    clusterRootId,
    graphName,
    mutate,
    updateWorkflowMutation,
}: SaveAgentTransitionsProps): void {
    let savedTransitions: GraphTransitionType[] | undefined;

    saveClusterElements({
        clusterRootName: clusterRootId,
        onSuccess: () => {
            const {currentNode, setCurrentNode} = useWorkflowNodeDetailsPanelStore.getState();

            if (savedTransitions && currentNode?.workflowNodeName === graphName) {
                setCurrentNode({
                    ...currentNode,
                    parameters: {...currentNode.parameters, transitions: savedTransitions},
                });
            }
        },
        updateClusterElements: (clusterElements) =>
            updateGraphTransitions(clusterElements, graphName, (transitions) => {
                savedTransitions = mutate(transitions);

                return savedTransitions;
            }),
        updateWorkflowMutation,
    });
}

export function deleteAgentTransition(
    {clusterRootId, graphName, index, transition}: AgentTransitionI,
    updateWorkflowMutation: UpdateWorkflowMutationType
): void {
    saveAgentTransitions({
        clusterRootId,
        graphName,
        mutate: (transitions) => removeTransition({expectedTransition: transition, index, transitions}),
        updateWorkflowMutation,
    });
}

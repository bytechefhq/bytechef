import {UpdateWorkflowMutationType} from '@/shared/types';
import {Connection, Edge, Node} from '@xyflow/react';
import {useCallback} from 'react';

import {addTransition} from '../../workflow-editor/utils/graph/graphTransitionMutations';
import {resolveAgentConnection, saveAgentTransitions} from '../utils/agentTransitions';

interface UseAgentConnectionsProps {
    getNodes: () => Node[];
    updateWorkflowMutation?: UpdateWorkflowMutationType;
}

/**
 * Lets the user draw a transition from one agent of a graph to another.
 */
export default function useAgentConnections({getNodes, updateWorkflowMutation}: UseAgentConnectionsProps) {
    const isValidConnection = useCallback(
        (connection: Connection | Edge) => !!resolveAgentConnection(connection, getNodes()),
        [getNodes]
    );

    const handleConnect = useCallback(
        (connection: Connection) => {
            const agentConnection = resolveAgentConnection(connection, getNodes());

            if (!agentConnection || !updateWorkflowMutation) {
                return;
            }

            const {clusterRootId, from, graphName, to} = agentConnection;

            saveAgentTransitions({
                clusterRootId,
                graphName,
                mutate: (transitions) => addTransition({from, to, transitions}),
                updateWorkflowMutation,
            });
        },
        [getNodes, updateWorkflowMutation]
    );

    return {handleConnect, isValidConnection};
}

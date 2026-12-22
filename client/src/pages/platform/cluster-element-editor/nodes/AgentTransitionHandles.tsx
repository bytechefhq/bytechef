import {GRAPH_TRANSITION_EDGE_COLOR} from '@/shared/constants';
import {Handle, Position, useConnection} from '@xyflow/react';
import {memo} from 'react';
import {twMerge} from 'tailwind-merge';

import styles from '../../workflow-editor/nodes/NodeTypes.module.css';
import {AGENT_TRANSITION_SOURCE_HANDLE_SUFFIX, AGENT_TRANSITION_TARGET_HANDLE_SUFFIX} from '../utils/agentTransitions';

/**
 * A transition is drawn from the dot at the side of an agent. It can be dropped anywhere on another agent, so the
 * target covers the whole agent, but only while a line is being drawn.
 */
const AgentTransitionHandles = ({nodeId}: {nodeId: string}) => {
    const isDrawing = useConnection((connection) => connection.inProgress);

    return (
        <>
            <Handle
                className={twMerge(
                    'top-0! left-0! size-full! transform-none! rounded-md! border-0! bg-transparent!',
                    !isDrawing && 'pointer-events-none!'
                )}
                id={`${nodeId}${AGENT_TRANSITION_TARGET_HANDLE_SUFFIX}`}
                isConnectableStart={false}
                position={Position.Left}
                type="target"
            />

            <Handle
                aria-label={`Draw a transition from ${nodeId}`}
                className={styles.handleConnectable}
                id={`${nodeId}${AGENT_TRANSITION_SOURCE_HANDLE_SUFFIX}`}
                position={Position.Right}
                style={{outline: `1.5px solid ${GRAPH_TRANSITION_EDGE_COLOR}`}}
                type="source"
            />
        </>
    );
};

export default memo(AgentTransitionHandles);

import {NodeDataType} from '@/shared/types';

import useWorkflowNodeDetailsPanelStore from '../../stores/useWorkflowNodeDetailsPanelStore';

/**
 * Sets fields on the node the details panel has open, as the store holds it now.
 *
 * An effect that writes back `{...currentNode, ...fields}` uses the node from its render. Another effect of
 * the same commit may already have updated the store (useSyncCurrentNodeParameters takes over parameters
 * that changed outside the panel), and the spread would put the older parameters back. Nothing is written
 * when the panel has moved on to another node.
 */
export default function updateCurrentNodeFields(
    workflowNodeName: string | undefined,
    fields: Partial<NodeDataType>
): void {
    useWorkflowNodeDetailsPanelStore
        .getState()
        .setCurrentNode((currentNode) =>
            currentNode && currentNode.workflowNodeName === workflowNodeName ? {...currentNode, ...fields} : currentNode
        );
}

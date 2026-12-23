import {
    getNestedClusterElements,
    isPlainObject,
} from '@/pages/platform/cluster-element-editor/utils/clusterElementsUtils';
import {ClusterElementItemType, ClusterElementsType} from '@/shared/types';

import {type WorkflowTestNodeStateI} from '../stores/useWorkflowEditorStore';

/**
 * The server reports the runs of agents, not of the groups around them, so a group shows what its agents do.
 */
export default function getAgentGroupNodeState(
    clusterElements: ClusterElementsType | undefined,
    workflowTestNodeStates: Record<string, WorkflowTestNodeStateI>
): WorkflowTestNodeStateI | undefined {
    const statuses = new Set<WorkflowTestNodeStateI['status']>();

    const visitAgents = (currentClusterElements: ClusterElementsType | undefined) => {
        const agents = currentClusterElements?.agents;

        if (!Array.isArray(agents)) {
            return;
        }

        agents.filter(isPlainObject).forEach((agent) => {
            const element = agent as ClusterElementItemType;
            const elementName = (element as {workflowNodeName?: string}).workflowNodeName ?? element.name;
            const status = workflowTestNodeStates[elementName]?.status;

            if (status) {
                statuses.add(status);
            }

            visitAgents(getNestedClusterElements(element));
        });
    };

    visitAgents(clusterElements);

    const groupStatus = (['FAILED', 'RUNNING', 'COMPLETED'] as const).find((status) => statuses.has(status));

    return groupStatus && {clusterElement: true, status: groupStatus};
}

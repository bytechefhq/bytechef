import {
    getClusterElementByName,
    getTypeSegments,
    toClusterElementItems,
} from '@/pages/platform/cluster-element-editor/utils/clusterElementsUtils';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {getTask} from '@/pages/platform/workflow-editor/utils/getTask';
import {resolveMainClusterRootName} from '@/pages/platform/workflow-editor/utils/resolveClusterRootId';
import {WorkflowTask} from '@/shared/middleware/platform/configuration';
import {ClusterElementItemType, ClusterElementsType, NodeDataType} from '@/shared/types';
import {useMemo} from 'react';

export const APPROVAL_CHANNELS = 'approvalChannels';

export interface SlackChannelElementI {
    clusterElementWorkflowNodeName: string;
    workflowNodeName: string;
}

interface FindSlackChannelElementProps {
    currentNode?: NodeDataType;
    definition?: string;
    rootClusterElementNodeData?: NodeDataType;
}

function parseTasks(definition: string): Array<WorkflowTask> {
    try {
        return JSON.parse(definition).tasks ?? [];
    } catch {
        return [];
    }
}

function findSlackChannelElement({
    currentNode,
    definition,
    rootClusterElementNodeData,
}: FindSlackChannelElementProps): SlackChannelElementI | undefined {
    if (!currentNode?.workflowNodeName || !definition) {
        return undefined;
    }

    const workflowNodeName =
        resolveMainClusterRootName(currentNode, rootClusterElementNodeData) || currentNode.workflowNodeName;

    const task = getTask({tasks: parseTasks(definition), workflowNodeName});

    const taskClusterElements = task?.clusterElements as ClusterElementsType | undefined;

    if (!taskClusterElements) {
        return undefined;
    }

    const clusterElements = currentNode.clusterElementType
        ? getClusterElementByName(taskClusterElements, currentNode.workflowNodeName)?.clusterElements
        : taskClusterElements;

    const slackChannel = toClusterElementItems(clusterElements?.[APPROVAL_CHANNELS]).find(
        (channel: ClusterElementItemType) => getTypeSegments(channel.type).componentName === 'slack'
    );

    return slackChannel ? {clusterElementWorkflowNodeName: slackChannel.name, workflowNodeName} : undefined;
}

const useSlackChannelElement = (): SlackChannelElementI | undefined => {
    const definition = useWorkflowDataStore((state) => state.workflow.definition);

    const rootClusterElementNodeData = useWorkflowEditorStore((state) => state.rootClusterElementNodeData);

    const currentNode = useWorkflowNodeDetailsPanelStore((state) => state.currentNode);

    return useMemo(
        () => findSlackChannelElement({currentNode, definition, rootClusterElementNodeData}),
        [currentNode, definition, rootClusterElementNodeData]
    );
};

export default useSlackChannelElement;

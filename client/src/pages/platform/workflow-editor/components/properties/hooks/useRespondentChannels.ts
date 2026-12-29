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

const CHANNEL_PLACES: Record<string, string> = {
    discord: 'DISCORD',
    microsoftTeamsBot: 'MICROSOFT_TEAMS_BOT',
    slack: 'SLACK',
    telegram: 'TELEGRAM',
    whatsApp: 'WHATSAPP',
};

export interface SlackChannelElementI {
    clusterElementWorkflowNodeName: string;
    workflowNodeName: string;
}

interface RespondentChannelsI {
    placesWithoutChannel: Array<string>;
    slackChannel?: SlackChannelElementI;
}

interface FindRespondentChannelsProps {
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

const UNKNOWN_CHANNELS: RespondentChannelsI = {placesWithoutChannel: []};

function findRespondentChannels({
    currentNode,
    definition,
    rootClusterElementNodeData,
}: FindRespondentChannelsProps): RespondentChannelsI {
    if (!currentNode?.workflowNodeName || !definition) {
        return UNKNOWN_CHANNELS;
    }

    const workflowNodeName =
        resolveMainClusterRootName(currentNode, rootClusterElementNodeData) || currentNode.workflowNodeName;

    const task = getTask({tasks: parseTasks(definition), workflowNodeName});

    const taskClusterElements = (task?.clusterElements ?? {}) as ClusterElementsType;

    const element =
        workflowNodeName === currentNode.workflowNodeName
            ? task
            : getClusterElementByName(taskClusterElements, currentNode.workflowNodeName);

    if (!element) {
        return UNKNOWN_CHANNELS;
    }

    const clusterElements = element.clusterElements as ClusterElementsType | undefined;

    const channels = toClusterElementItems(clusterElements?.[APPROVAL_CHANNELS]);

    const getComponentName = (channel: ClusterElementItemType) => getTypeSegments(channel.type).componentName;

    const channelPlaces = channels.map((channel) => CHANNEL_PLACES[getComponentName(channel)]);

    const slackChannel = channels.find((channel) => getComponentName(channel) === 'slack');

    return {
        placesWithoutChannel: Object.values(CHANNEL_PLACES).filter((place) => !channelPlaces.includes(place)),
        slackChannel: slackChannel && {clusterElementWorkflowNodeName: slackChannel.name, workflowNodeName},
    };
}

const useRespondentChannels = (): RespondentChannelsI => {
    const definition = useWorkflowDataStore((state) => state.workflow.definition);

    const rootClusterElementNodeData = useWorkflowEditorStore((state) => state.rootClusterElementNodeData);

    const currentNode = useWorkflowNodeDetailsPanelStore((state) => state.currentNode);

    return useMemo(
        () => findRespondentChannels({currentNode, definition, rootClusterElementNodeData}),
        [currentNode, definition, rootClusterElementNodeData]
    );
};

export default useRespondentChannels;

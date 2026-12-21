import useOpenAiHubWorkflowChat from '@/ee/pages/automation/ai-hub/hooks/useOpenAiHubWorkflowChat';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {ModelPickerWorkflowChatI} from '@/shared/components/ai/model-picker/ModelPicker';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useLoadWorkspaceScopes} from '@/shared/hooks/useLoadWorkspaceScopes';
import {useWorkspaceChatWorkflowsQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo} from 'react';

export interface AiHubWorkflowChatI extends ModelPickerWorkflowChatI {
    projectName: string;
    workflowLabel: string;
}

export interface AiHubChatLaunchersI {
    onSelectWorkflowChat: (workflowExecutionId: string, label: string) => void;
    workflowChats: AiHubWorkflowChatI[];
}

export const useAiHubChatLaunchers = (): AiHubChatLaunchersI => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    useLoadWorkspaceScopes(currentWorkspaceId);

    const canViewWorkflows = useHasWorkspaceScope(currentWorkspaceId, 'WORKFLOW_VIEW');

    const {data: chatWorkflowsData} = useWorkspaceChatWorkflowsQuery(
        {environmentId: String(currentEnvironmentId), workspaceId: String(currentWorkspaceId ?? 0)},
        {enabled: currentWorkspaceId != null && canViewWorkflows}
    );

    const openAiHubWorkflowChat = useOpenAiHubWorkflowChat();

    const pickerWorkflowChats = useMemo(
        () =>
            (chatWorkflowsData?.workspaceChatWorkflows ?? []).map((chat) => ({
                label: `${chat.projectName} - ${chat.workflowLabel}`,
                projectName: chat.projectName,
                workflowExecutionId: chat.workflowExecutionId,
                workflowLabel: chat.workflowLabel,
            })),
        [chatWorkflowsData]
    );

    return {
        onSelectWorkflowChat: openAiHubWorkflowChat,
        workflowChats: pickerWorkflowChats,
    };
};

export default useAiHubChatLaunchers;

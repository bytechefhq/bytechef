import PageLoader from '@/components/PageLoader';
import SystemPromptForm from '@/ee/pages/settings/automation/ai/system-prompt/components/SystemPromptForm';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useWorkspaceSystemPromptQuery} from '@/shared/middleware/graphql';

const SystemPromptPanel = () => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId)?.toString();

    const {data, error, isLoading} = useWorkspaceSystemPromptQuery(
        {workspaceId: workspaceId ?? ''},
        {enabled: workspaceId !== undefined}
    );

    return (
        <PageLoader errors={[error]} loading={isLoading || workspaceId === undefined}>
            {data && workspaceId !== undefined && (
                <SystemPromptForm
                    key={workspaceId}
                    savedPrompt={data.workspaceSystemPrompt?.prompt ?? ''}
                    workspaceId={workspaceId}
                />
            )}
        </PageLoader>
    );
};

export default SystemPromptPanel;

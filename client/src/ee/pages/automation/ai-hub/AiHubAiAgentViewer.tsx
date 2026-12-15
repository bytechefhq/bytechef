import Button from '@/components/Button/Button';
import AiHubOpenInFullViewLink from '@/ee/pages/automation/ai-hub/AiHubOpenInFullViewLink';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import getAiHubResourceLoadState from '@/ee/pages/automation/ai-hub/resources/getAiHubResourceLoadState';
import AgentDetailContent from '@/pages/automation/agents/AgentDetailContent';
import AgentTestChatPanel from '@/pages/automation/agents/components/detail/AgentTestChatPanel';
import getAgentPath from '@/pages/automation/agents/utils/getAgentPath';
import ProjectPublishDeployButtons from '@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons';
import ProjectReadOnlyBreadcrumb from '@/pages/automation/project/components/project-header/components/ProjectReadOnlyBreadcrumb';
import useProjectOfItem from '@/pages/automation/project/hooks/useProjectOfItem';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import SavingIndicator from '@/shared/components/SavingIndicator';
import {useAiAgentQuery, useAiAgentsQuery} from '@/shared/middleware/graphql';
import {PlayIcon} from 'lucide-react';
import {useState} from 'react';

interface AiHubAiAgentViewerPropsI {
    aiAgentId: string;
    name: string;
}

const AiHubAiAgentViewer = ({aiAgentId, name}: AiHubAiAgentViewerPropsI) => {
    const [testPanelOpen, setTestPanelOpen] = useState(false);

    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data, dataUpdatedAt, error, failureReason, isLoading} = useAiAgentQuery(
        {id: aiAgentId},
        {enabled: !!aiAgentId}
    );

    const loadError = failureReason ?? error;

    const {
        data: agentsData,
        isFetching: agentsFetching,
        isLoading: agentsLoading,
    } = useAiAgentsQuery({workspaceId: String(workspaceId)}, {enabled: loadError != null && workspaceId != null});

    const agent = data?.aiAgent;

    const project = useProjectOfItem({itemUpdatedAt: dataUpdatedAt, projectId: agent?.projectId});

    const testPanelVisible = testPanelOpen && !!agent?.draftWorkflowId;

    const loadState = getAiHubResourceLoadState({
        error: loadError,
        isListFetching: agentsFetching,
        isListLoading: agentsLoading,
        isListed: agentsData?.aiAgents?.some((item) => item?.id === aiAgentId),
        isLoading,
        isResourceLoaded: agent != null,
    });

    if (loadState === 'missing') {
        return <AiHubViewerMessage message="This AI Agent no longer exists. It may have been deleted." />;
    }

    return (
        <div className="flex size-full flex-col">
            <header className="flex shrink-0 items-center justify-between gap-2 border-b border-stroke-neutral-secondary px-3 py-2.5">
                <div className="flex min-w-0 flex-1 items-center gap-2">
                    <ProjectReadOnlyBreadcrumb itemLabel={agent?.title || name} project={project} />

                    <SavingIndicator />
                </div>

                {agent && (
                    <div className="flex shrink-0 items-center gap-1">
                        {agent.draftWorkflowId && (
                            <Button
                                aria-label={testPanelVisible ? 'Hide Test Agent panel' : 'Test Agent'}
                                icon={<PlayIcon />}
                                label="Test"
                                onClick={() => setTestPanelOpen((open) => !open)}
                            />
                        )}

                        {project && <ProjectPublishDeployButtons project={project} />}

                        <AiHubOpenInFullViewLink to={getAgentPath(agent)} />
                    </div>
                )}
            </header>

            <div className="relative min-h-0 flex-1">
                <div className="size-full overflow-y-auto">
                    <AgentDetailContent agentId={aiAgentId} />
                </div>

                {testPanelVisible && agent?.draftWorkflowId && (
                    <div className="absolute inset-y-0 right-0 z-10 m-3 w-[calc(100%-1.5rem)] max-w-[420px] overflow-hidden rounded-lg border border-stroke-neutral-secondary bg-background shadow-lg">
                        <AgentTestChatPanel
                            key={agent.id}
                            onClose={() => setTestPanelOpen(false)}
                            workflowId={agent.draftWorkflowId}
                        />
                    </div>
                )}
            </div>
        </div>
    );
};

export default AiHubAiAgentViewer;

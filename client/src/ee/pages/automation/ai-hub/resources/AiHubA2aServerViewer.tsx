import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AiHubReadOnlyWorkflowContent from '@/ee/pages/automation/ai-hub/resources/AiHubReadOnlyWorkflowContent';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import A2aServerTabs from '@/pages/automation/a2a-servers/components/A2aServerTabs';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {A2aServer, useA2aServersQuery} from '@/shared/middleware/graphql';

const AiHubA2aServerViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data, error, isLoading} = useA2aServersQuery(
        {workspaceId: String(workspaceId)},
        {enabled: workspaceId != null}
    );

    const a2aServer = data?.a2aServers?.find((server) => server?.id === resourceId);

    if (error && !data) {
        return <AiHubViewerMessage message="Failed to load the A2A server." />;
    }

    if (isLoading || workspaceId == null) {
        return <AiHubViewerLoading label="Loading A2A server..." />;
    }

    if (!a2aServer) {
        return <AiHubViewerMessage message="This A2A server no longer exists. It may have been deleted." />;
    }

    return (
        <AiHubReadOnlyWorkflowContent>
            <A2aServerTabs a2aServer={a2aServer as A2aServer} />
        </AiHubReadOnlyWorkflowContent>
    );
};

export default AiHubA2aServerViewer;

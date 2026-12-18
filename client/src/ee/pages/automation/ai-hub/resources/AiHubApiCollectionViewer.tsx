import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AiHubReadOnlyWorkflowContent from '@/ee/pages/automation/ai-hub/resources/AiHubReadOnlyWorkflowContent';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import ApiCollectionEndpoints from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionEndpoints';
import {useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';

const AiHubApiCollectionViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data: apiCollections, error, isLoading} = useGetApiCollectionsQuery({id: workspaceId!}, workspaceId != null);

    const apiCollection = apiCollections?.find((collection) => String(collection.id) === resourceId);

    if (error && !apiCollections) {
        return <AiHubViewerMessage message="Failed to load the API collection." />;
    }

    if (isLoading || workspaceId == null) {
        return <AiHubViewerLoading label="Loading API collection..." />;
    }

    if (!apiCollection) {
        return <AiHubViewerMessage message="This API collection no longer exists. It may have been deleted." />;
    }

    return (
        <AiHubReadOnlyWorkflowContent>
            <ApiCollectionEndpoints apiCollection={apiCollection} />
        </AiHubReadOnlyWorkflowContent>
    );
};

export default AiHubApiCollectionViewer;

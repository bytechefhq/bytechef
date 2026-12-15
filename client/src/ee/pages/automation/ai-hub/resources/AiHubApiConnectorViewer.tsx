import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AiHubResourceRowList from '@/ee/pages/automation/ai-hub/resources/AiHubResourceRowList';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import ApiConnectorEndpointDetailPanel from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointDetailPanel';
import ApiConnectorRow2 from '@/ee/pages/settings/platform/api-connectors2/components/ApiConnectorRow2';
import {useApiConnectorsQuery} from '@/shared/middleware/graphql';

const AiHubApiConnectorViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const {data, error, isLoading} = useApiConnectorsQuery();

    const apiConnector = data?.apiConnectors?.find(({id}) => id === resourceId);

    if (error && !data) {
        return <AiHubViewerMessage message="Failed to load the API connector." />;
    }

    if (isLoading) {
        return <AiHubViewerLoading label="Loading API connector..." />;
    }

    if (!apiConnector) {
        return <AiHubViewerMessage message="This API connector no longer exists. It may have been deleted." />;
    }

    return (
        <div className="flex size-full flex-col overflow-y-auto p-3">
            <AiHubResourceRowList label="API Connector">
                <ApiConnectorRow2 apiConnector={apiConnector} defaultExpanded />
            </AiHubResourceRowList>

            <ApiConnectorEndpointDetailPanel />
        </div>
    );
};

export default AiHubApiConnectorViewer;

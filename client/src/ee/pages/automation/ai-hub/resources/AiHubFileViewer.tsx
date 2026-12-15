import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import AssetFileDetail from '@/pages/automation/asset-files/components/AssetFileDetail';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useGetAssetFileQuery, useGetAssetFilesQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

const AiHubFileViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {data: fileData, error, isLoading} = useGetAssetFileQuery({id: resourceId});

    const {data: filesData, isLoading: filesLoading} = useGetAssetFilesQuery(
        {environment: currentEnvironmentId, workspaceId: String(workspaceId)},
        {enabled: error != null && workspaceId != null}
    );

    const file = fileData?.assetFile;
    const isListed = filesData?.assetFiles?.some((item) => item?.id === resourceId);

    if (isLoading || filesLoading) {
        return <AiHubViewerMessage message="Loading file..." />;
    }

    if (error && (isListed || !filesData)) {
        return <AiHubViewerMessage message="Failed to load the file." />;
    }

    if (error || !file) {
        return <AiHubViewerMessage message="This file no longer exists. It may have been deleted." />;
    }

    return (
        <div className="flex size-full flex-col">
            <AssetFileDetail file={file} key={file.id} />
        </div>
    );
};

export default AiHubFileViewer;

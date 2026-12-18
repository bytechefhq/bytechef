import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import getAiHubResourceLoadState from '@/ee/pages/automation/ai-hub/resources/getAiHubResourceLoadState';
import AssetFileDetail from '@/pages/automation/asset-files/components/AssetFileDetail';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useGetAssetFileQuery, useGetAssetFilesQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

const AiHubFileViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {data: fileData, error, failureReason, isLoading} = useGetAssetFileQuery({id: resourceId});

    const loadError = failureReason ?? error;

    const {
        data: filesData,
        isFetching: filesFetching,
        isLoading: filesLoading,
    } = useGetAssetFilesQuery(
        {environment: currentEnvironmentId, workspaceId: String(workspaceId)},
        {enabled: loadError != null && workspaceId != null}
    );

    const file = fileData?.assetFile;

    const isListed =
        file && Number(file.environmentId) !== currentEnvironmentId
            ? undefined
            : filesData?.assetFiles?.some((item) => item?.id === resourceId);

    const loadState = getAiHubResourceLoadState({
        error: loadError,
        isListFetching: filesFetching,
        isListLoading: filesLoading,
        isListed,
        isLoading,
        isResourceLoaded: file != null,
    });

    if (loadState === 'loading') {
        return <AiHubViewerLoading label="Loading file..." />;
    }

    if (loadState === 'failed') {
        return <AiHubViewerMessage message="Failed to load the file." />;
    }

    if (loadState === 'missing' || !file) {
        return <AiHubViewerMessage message="This file no longer exists. It may have been deleted." />;
    }

    return (
        <div className="flex size-full flex-col">
            <AssetFileDetail file={file} keepUnsavedDraft key={file.id} />
        </div>
    );
};

export default AiHubFileViewer;

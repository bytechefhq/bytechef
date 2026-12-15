import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import getAiHubResourceLoadState from '@/ee/pages/automation/ai-hub/resources/getAiHubResourceLoadState';
import DataSyncSaveStatus from '@/pages/automation/data-syncs/components/detail/DataSyncSaveStatus';
import DataSyncWizard from '@/pages/automation/data-syncs/components/wizard/DataSyncWizard';
import getDataSyncPath from '@/pages/automation/data-syncs/utils/getDataSyncPath';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {DataSync, useDataSyncQuery, useDataSyncsQuery} from '@/shared/middleware/graphql';
import {ExternalLinkIcon} from 'lucide-react';
import {useLayoutEffect} from 'react';
import {Link} from 'react-router-dom';

const AiHubDataSyncViewer = ({onClose, resourceId}: AiHubResourceViewerProps) => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data: dataSyncData, error, isLoading} = useDataSyncQuery({id: resourceId});

    const {
        data: dataSyncsData,
        isFetching: dataSyncsFetching,
        isLoading: dataSyncsLoading,
    } = useDataSyncsQuery({workspaceId: String(workspaceId)}, {enabled: error != null && workspaceId != null});

    const dataSync = dataSyncData?.dataSync;
    const isListed = dataSyncsData?.dataSyncs?.some((item) => item?.id === resourceId);

    const loadState = getAiHubResourceLoadState({
        error,
        isListFetching: dataSyncsFetching,
        isListLoading: dataSyncsLoading,
        isListed,
        isLoading,
        isResourceLoaded: dataSync != null,
    });

    useLayoutEffect(() => {
        useWorkflowNodeDetailsPanelStore.getState().reset();
    }, []);

    if (loadState === 'loading') {
        return <AiHubViewerLoading label="Loading data sync..." />;
    }

    if (loadState === 'failed') {
        return <AiHubViewerMessage message="Failed to load the data sync." />;
    }

    if (loadState === 'missing' || !dataSync) {
        return <AiHubViewerMessage message="This data sync no longer exists. It may have been deleted." />;
    }

    return (
        <div className="flex size-full flex-col">
            <header className="flex shrink-0 items-center justify-between gap-2 border-b border-stroke-neutral-secondary px-4 py-3">
                <span className="truncate text-sm font-semibold text-content-neutral-primary">{dataSync.title}</span>

                <div className="flex shrink-0 items-center gap-3">
                    <DataSyncSaveStatus dataSyncId={dataSync.id} />

                    <Link
                        className="flex items-center gap-1 text-xs text-content-brand-primary hover:underline"
                        rel="noreferrer"
                        target="_blank"
                        to={getDataSyncPath(dataSync)}
                    >
                        <span>Open in full view</span>

                        <ExternalLinkIcon className="size-3" />
                    </Link>
                </div>
            </header>

            <div className="min-h-0 flex-1">
                <DataSyncWizard dataSync={dataSync as DataSync} key={dataSync.id} onFinish={onClose} />
            </div>
        </div>
    );
};

export default AiHubDataSyncViewer;

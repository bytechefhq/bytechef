import AiHubOpenInFullViewLink from '@/ee/pages/automation/ai-hub/AiHubOpenInFullViewLink';
import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import getAiHubResourceLoadState from '@/ee/pages/automation/ai-hub/resources/getAiHubResourceLoadState';
import DataSyncSaveStatus from '@/pages/automation/data-syncs/components/detail/DataSyncSaveStatus';
import DataSyncWizard from '@/pages/automation/data-syncs/components/wizard/DataSyncWizard';
import useSavePendingDataSyncChanges from '@/pages/automation/data-syncs/hooks/useSavePendingDataSyncChanges';
import getDataSyncPath from '@/pages/automation/data-syncs/utils/getDataSyncPath';
import ProjectPublishDeployButtons from '@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons';
import ProjectReadOnlyBreadcrumb from '@/pages/automation/project/components/project-header/components/ProjectReadOnlyBreadcrumb';
import useProjectOfItem from '@/pages/automation/project/hooks/useProjectOfItem';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import SavingIndicator from '@/shared/components/SavingIndicator';
import {DataSync, useDataSyncQuery, useDataSyncsQuery} from '@/shared/middleware/graphql';
import {useLayoutEffect} from 'react';

const AiHubDataSyncViewer = ({onClose, resourceId}: AiHubResourceViewerProps) => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data: dataSyncData, dataUpdatedAt, error, failureReason, isLoading} = useDataSyncQuery({id: resourceId});

    const loadError = failureReason ?? error;

    const {
        data: dataSyncsData,
        isFetching: dataSyncsFetching,
        isLoading: dataSyncsLoading,
    } = useDataSyncsQuery({workspaceId: String(workspaceId)}, {enabled: loadError != null && workspaceId != null});

    const dataSync = dataSyncData?.dataSync;

    const project = useProjectOfItem({itemUpdatedAt: dataUpdatedAt, projectId: dataSync?.projectId});

    const handleBeforePublish = useSavePendingDataSyncChanges(resourceId);

    const isListed = dataSyncsData?.dataSyncs?.some((item) => item?.id === resourceId);

    const loadState = getAiHubResourceLoadState({
        error: loadError,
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
            <header className="flex shrink-0 items-center justify-between gap-2 border-b border-stroke-neutral-secondary px-3 py-2.5">
                <div className="flex min-w-0 flex-1 items-center gap-2">
                    <ProjectReadOnlyBreadcrumb itemLabel={dataSync.title} project={project} />

                    <SavingIndicator />
                </div>

                <div className="flex shrink-0 items-center gap-1">
                    <DataSyncSaveStatus dataSyncId={dataSync.id} />

                    {project && <ProjectPublishDeployButtons onBeforePublish={handleBeforePublish} project={project} />}

                    <AiHubOpenInFullViewLink to={getDataSyncPath(dataSync)} />
                </div>
            </header>

            <div className="min-h-0 flex-1">
                <DataSyncWizard dataSync={dataSync as DataSync} key={dataSync.id} onFinish={onClose} />
            </div>
        </div>
    );
};

export default AiHubDataSyncViewer;

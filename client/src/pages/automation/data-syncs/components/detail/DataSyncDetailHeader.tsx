import {DropdownMenuItem, DropdownMenuSeparator} from '@/components/DropdownMenu/DropdownMenu';
import DataSyncDialog from '@/pages/automation/data-syncs/components/DataSyncDialog';
import DeleteDataSyncAlertDialog from '@/pages/automation/data-syncs/components/DeleteDataSyncAlertDialog';
import DataSyncSaveStatus from '@/pages/automation/data-syncs/components/detail/DataSyncSaveStatus';
import useDataSyncActions from '@/pages/automation/data-syncs/hooks/useDataSyncActions';
import useSavePendingDataSyncChanges from '@/pages/automation/data-syncs/hooks/useSavePendingDataSyncChanges';
import ProjectVersionHistorySheet from '@/pages/automation/project/components/ProjectVersionHistorySheet';
import ProjectPublishDeployButtons from '@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons';
import SettingsMenu from '@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu';
import SavingIndicator from '@/shared/components/SavingIndicator';
import CopilotButton from '@/shared/components/copilot/CopilotButton';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import Header from '@/shared/layout/Header';
import {Project, ProjectStatus} from '@/shared/middleware/automation/configuration';
import {useDataSyncVersionsQuery} from '@/shared/middleware/graphql';
import {useGetProjectWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {EditIcon, HistoryIcon, Trash2Icon} from 'lucide-react';
import {ReactNode, useMemo, useState} from 'react';
import {useNavigate} from 'react-router-dom';

interface DataSyncDetailHeaderProps {
    description?: string | null;
    id: string;
    leading?: ReactNode;
    project?: Project;
    projectId: string;
    title: string;
}

const DataSyncDetailHeader = ({description, id, leading, project, projectId, title}: DataSyncDetailHeaderProps) => {
    const [showVersionHistorySheet, setShowVersionHistorySheet] = useState(false);

    const navigate = useNavigate();

    const {data: projectWorkflows} = useGetProjectWorkflowsQuery(+projectId);

    const {
        deleteDataSync,
        handleDeleteClick,
        isDeleting,
        openEditDialog,
        setShowDeleteConfirmDialog,
        setShowEditDialog,
        showDeleteConfirmDialog,
        showEditDialog,
    } = useDataSyncActions({
        dataSync: {id},
        onDeleted: () => {
            const firstProjectWorkflow = projectWorkflows?.[0];

            if (firstProjectWorkflow) {
                void navigate(
                    `/automation/projects/${projectId}/project-workflows/${firstProjectWorkflow.projectWorkflowId}`
                );
            } else {
                void navigate('/automation/projects');
            }
        },
    });

    const {data: dataSyncVersionsData} = useDataSyncVersionsQuery({id}, {enabled: showVersionHistorySheet});

    const handleBeforePublish = useSavePendingDataSyncChanges(id);

    const dataSyncVersions = useMemo(
        () =>
            (dataSyncVersionsData?.dataSyncVersions ?? []).map((dataSyncVersion) => ({
                description: dataSyncVersion.description ?? undefined,
                publishedDate: dataSyncVersion.publishedDate ? new Date(dataSyncVersion.publishedDate) : undefined,
                status: dataSyncVersion.status === 'PUBLISHED' ? ProjectStatus.Published : ProjectStatus.Draft,
                version: dataSyncVersion.version,
            })),
        [dataSyncVersionsData?.dataSyncVersions]
    );

    const renderDataSyncTab = () => (
        <>
            <DropdownMenuItem icon={<EditIcon />} label="Edit" onSelect={openEditDialog} />

            <DropdownMenuItem
                icon={<HistoryIcon />}
                label="Data Sync History"
                onSelect={() => setShowVersionHistorySheet(true)}
            />

            <DropdownMenuSeparator />

            <DropdownMenuItem
                disabled={isDeleting}
                icon={<Trash2Icon />}
                label="Delete"
                onSelect={handleDeleteClick}
                variant="destructive"
            />
        </>
    );

    return (
        <>
            <Header
                centerTitle
                description={description || undefined}
                position="main"
                right={
                    <div className="flex items-center gap-1">
                        <DataSyncSaveStatus dataSyncId={id} />

                        {project && (
                            <ProjectPublishDeployButtons onBeforePublish={handleBeforePublish} project={project} />
                        )}

                        {project && (
                            <SettingsMenu
                                firstTab={{
                                    ariaLabel: 'Data Sync tab',
                                    content: renderDataSyncTab,
                                    label: 'Data Sync',
                                    value: 'dataSync',
                                }}
                                project={project}
                            />
                        )}

                        <CopilotButton parameters={{dataSyncId: id}} source={Source.DATA_SYNC} />
                    </div>
                }
                title={
                    <div className="flex min-w-0 items-center gap-2">
                        {leading || title}

                        <SavingIndicator />
                    </div>
                }
            />

            {showEditDialog && (
                <DataSyncDialog dataSync={{description, id, title}} onOpenChange={setShowEditDialog} open />
            )}

            {showDeleteConfirmDialog && (
                <DeleteDataSyncAlertDialog
                    dataSyncTitle={title}
                    onClose={() => setShowDeleteConfirmDialog(false)}
                    onDelete={deleteDataSync}
                />
            )}

            {showVersionHistorySheet && (
                <ProjectVersionHistorySheet
                    onSheetOpenChange={setShowVersionHistorySheet}
                    projectVersions={dataSyncVersions}
                    sheetOpen={showVersionHistorySheet}
                    title="Data Sync History"
                />
            )}
        </>
    );
};

export default DataSyncDetailHeader;

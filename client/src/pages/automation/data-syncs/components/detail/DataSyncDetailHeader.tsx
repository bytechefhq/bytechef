import {DropdownMenuItem, DropdownMenuSeparator} from '@/components/DropdownMenu/DropdownMenu';
import DataSyncDialog from '@/pages/automation/data-syncs/components/DataSyncDialog';
import DeleteDataSyncAlertDialog from '@/pages/automation/data-syncs/components/DeleteDataSyncAlertDialog';
import DataSyncSaveStatus from '@/pages/automation/data-syncs/components/detail/DataSyncSaveStatus';
import useDataSyncActions from '@/pages/automation/data-syncs/hooks/useDataSyncActions';
import useSavePendingDataSyncChanges from '@/pages/automation/data-syncs/hooks/useSavePendingDataSyncChanges';
import ProjectPublishDeployButtons from '@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons';
import SettingsMenu from '@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu';
import SavingIndicator from '@/shared/components/SavingIndicator';
import CopilotButton from '@/shared/components/copilot/CopilotButton';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import Header from '@/shared/layout/Header';
import {Project} from '@/shared/middleware/automation/configuration';
import {useGetProjectWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {EditIcon, Trash2Icon} from 'lucide-react';
import {ReactNode} from 'react';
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

    const handleBeforePublish = useSavePendingDataSyncChanges(id);

    const renderDataSyncTab = () => (
        <>
            <DropdownMenuItem icon={<EditIcon />} label="Edit" onSelect={openEditDialog} />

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
        </>
    );
};

export default DataSyncDetailHeader;

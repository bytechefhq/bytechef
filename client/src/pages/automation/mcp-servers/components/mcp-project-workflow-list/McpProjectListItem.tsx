import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import ProjectDeploymentDialog from '@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialog';
import {useGetProjectVersionsQuery} from '@/shared/queries/automation/projectVersions.queries';
import hasNewerPublishedVersion from '@/shared/util/hasNewerPublishedVersion';
import {FolderIcon} from 'lucide-react';

import McpProjectWorkflowDialog from '../McpProjectWorkflowDialog';
import McpProjectListItemDropdownMenu from './McpProjectListItemDropdownMenu';
import McpProjectWorkflowList from './McpProjectWorkflowList';
import {McpProjectItemType} from './hooks/useMcpProjectList';
import useMcpProjectListItem from './hooks/useMcpProjectListItem';

interface McpProjectListItemProps {
    mcpProject: McpProjectItemType;
}

const McpProjectListItem = ({mcpProject}: McpProjectListItemProps) => {
    const {
        handleOnProjectDeploymentDialogClose,
        mcpWorkflowUuids,
        projectDeployment,
        setShowChangeProjectVersionDialog,
        setShowEditWorkflowsDialog,
        showChangeProjectVersionDialog,
        showEditWorkflowsDialog,
    } = useMcpProjectListItem(mcpProject);

    const {data: projectVersions} = useGetProjectVersionsQuery(
        Number(mcpProject.project?.id),
        mcpProject.project?.id != null
    );

    const newerVersionAvailable = hasNewerPublishedVersion(projectVersions, mcpProject.projectVersion);

    return (
        <>
            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                <div className="flex items-center gap-2.5 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary px-3 py-1">
                    <FolderIcon aria-hidden="true" className="size-6 shrink-0 text-content-neutral-secondary" />

                    <span className="min-w-0 truncate text-sm font-medium">
                        {mcpProject.project?.name || `Project ${mcpProject.projectDeploymentId}`}
                    </span>

                    <div className="min-w-0 flex-1" />

                    <div className="mr-4 flex shrink-0 items-center gap-8">
                        {newerVersionAvailable && <Badge label="Newer version available" styleType="warning-filled" />}

                        {mcpProject.projectVersion && (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <Badge
                                        label={`V${mcpProject.projectVersion}`}
                                        styleType="secondary-filled"
                                        weight="semibold"
                                    />
                                </TooltipTrigger>

                                <TooltipContent>Project Version</TooltipContent>
                            </Tooltip>
                        )}

                        {mcpProject.lastModifiedDate && (
                            <span className="min-w-52 text-right text-xs whitespace-nowrap text-content-neutral-secondary tabular-nums">
                                {`Modified at ${new Date(mcpProject.lastModifiedDate).toLocaleDateString()} ${new Date(mcpProject.lastModifiedDate).toLocaleTimeString()}`}
                            </span>
                        )}
                    </div>

                    <McpProjectListItemDropdownMenu
                        mcpProject={mcpProject}
                        onChangeProjectVersionClick={() => setShowChangeProjectVersionDialog(true)}
                        onEditWorkflowsClick={() => setShowEditWorkflowsDialog(true)}
                    />
                </div>

                <div className="px-3">
                    <McpProjectWorkflowList
                        mcpProject={mcpProject}
                        mcpProjectWorkflows={mcpProject.mcpProjectWorkflows}
                    />
                </div>
            </div>

            {showEditWorkflowsDialog && (
                <McpProjectWorkflowDialog mcpProject={mcpProject} onClose={() => setShowEditWorkflowsDialog(false)} />
            )}

            {showChangeProjectVersionDialog && (
                <ProjectDeploymentDialog
                    changeProjectVersion={true}
                    filterWorkflowUuids={mcpWorkflowUuids}
                    onClose={handleOnProjectDeploymentDialogClose}
                    projectDeployment={projectDeployment}
                    redirectOnSubmit={false}
                />
            )}
        </>
    );
};

export default McpProjectListItem;

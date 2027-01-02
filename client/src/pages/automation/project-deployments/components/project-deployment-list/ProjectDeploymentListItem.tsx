import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {CollapsibleTrigger} from '@/components/ui/collapsible';
import useProjectDeploymentApps from '@/pages/automation/apps/hooks/useProjectDeploymentApps';
import {useProjectDeploymentListItemActions} from '@/pages/automation/project-deployments/components/project-deployment-list/useProjectDeploymentListItemActions';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {ProjectDeployment, ProjectStatus, Tag} from '@/shared/middleware/automation/configuration';
import {useGetProjectVersionsQuery} from '@/shared/queries/automation/projectVersions.queries';
import {useCallback, useRef} from 'react';
import {twMerge} from 'tailwind-merge';

import TagList from '../../../../../shared/components/TagList';

interface ProjectDeploymentListItemProps {
    projectDeployment: ProjectDeployment;
    remainingTags?: Tag[];
    showTags?: boolean;
}

const ProjectDeploymentListItem = ({
    projectDeployment,
    remainingTags,
    showTags = true,
}: ProjectDeploymentListItemProps) => {
    const workflowsCollapsibleTriggerRef = useRef<HTMLButtonElement | null>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const workflowCount = projectDeployment.projectDeploymentWorkflows?.length ?? 0;

    const {dialogs, enabledSwitch, menu, updateProjectDeploymentTagsMutation} =
        useProjectDeploymentListItemActions(projectDeployment);

    const {data: projectVersions} = useGetProjectVersionsQuery(
        projectDeployment.projectId!,
        projectDeployment.projectId != null
    );

    const canEditDeployment = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_EDIT');

    const {appInstances, error: appsError} = useProjectDeploymentApps(projectDeployment, workflowCount === 0);

    const handleProjectDeploymentListItemClick = useCallback((event: React.MouseEvent) => {
        const target = event.target as HTMLElement;

        const interactiveSelectors = [
            '[data-interactive]',
            '[role="menu"]',
            '[data-radix-dropdown-menu-item]',
            '[data-radix-dropdown-menu-trigger]',
            '[data-radix-collapsible-trigger]',
            'button',
            'input',
            'svg',
        ].join(', ');

        if (target.closest(interactiveSelectors)) {
            return;
        }

        if (workflowsCollapsibleTriggerRef.current?.contains(target)) {
            return;
        }

        workflowsCollapsibleTriggerRef.current?.click();
    }, []);

    const expandable = workflowCount > 0 || appInstances.length > 0 || !!appsError;

    const lastPublishedProjectVersion = (projectVersions ?? [])
        .filter((projectVersion) => projectVersion.status === ProjectStatus.Published)
        .reduce((lastVersion, projectVersion) => Math.max(lastVersion, projectVersion.version ?? 0), 0);

    const newerVersionAvailable =
        projectDeployment.projectVersion != null && lastPublishedProjectVersion > projectDeployment.projectVersion;

    return (
        <>
            <div
                className={twMerge(
                    'flex w-full items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover',
                    expandable && 'cursor-pointer'
                )}
                onClick={(event) => handleProjectDeploymentListItemClick(event)}
                role="presentation"
            >
                <ListItemExpandButton hidden={!expandable} label="Toggle deployment" />

                <div className="flex flex-1 items-center py-1 group-data-[state='open']:border-none">
                    <div className="flex-1">
                        <div className="flex items-center justify-between">
                            <div className="flex w-full items-center gap-2">
                                {projectDeployment.description ? (
                                    <Tooltip>
                                        <TooltipTrigger asChild>
                                            <span className="text-base font-semibold">{projectDeployment.name}</span>
                                        </TooltipTrigger>

                                        <TooltipContent>{projectDeployment.description}</TooltipContent>
                                    </Tooltip>
                                ) : (
                                    <span className="text-base font-semibold">{projectDeployment.name}</span>
                                )}
                            </div>
                        </div>

                        <div className="mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                            <div className="flex items-center">
                                <CollapsibleTrigger
                                    className="group mr-4 flex text-xs font-semibold text-muted-foreground"
                                    disabled={!expandable}
                                    ref={workflowsCollapsibleTriggerRef}
                                >
                                    <span className="mr-1">
                                        {workflowCount === 1 ? `1 workflow` : `${workflowCount} workflows`}
                                    </span>
                                </CollapsibleTrigger>

                                <div onClick={(event) => event.stopPropagation()} role="presentation">
                                    {showTags && projectDeployment.tags && (
                                        <TagList
                                            getRequest={(id, tags) => ({
                                                id: id!,
                                                updateTagsRequest: {tags: tags || []},
                                            })}
                                            id={projectDeployment.id!}
                                            readOnly={!canEditDeployment}
                                            remainingTags={remainingTags}
                                            tags={projectDeployment.tags}
                                            updateTagsMutation={updateProjectDeploymentTagsMutation}
                                        />
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        {newerVersionAvailable && <Badge label="Newer version available" styleType="warning-filled" />}

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Badge
                                    label={`V${projectDeployment.projectVersion}`}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            </TooltipTrigger>

                            <TooltipContent>The project version</TooltipContent>
                        </Tooltip>

                        <div className="flex min-w-52 flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            {enabledSwitch}

                            <Tooltip>
                                <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                                    {projectDeployment.lastExecutionDate ? (
                                        <span className="text-xs">
                                            {`Executed at ${projectDeployment.lastExecutionDate?.toLocaleDateString()} ${projectDeployment.lastExecutionDate?.toLocaleTimeString()}`}
                                        </span>
                                    ) : projectDeployment.lastExecutionStartDate ? (
                                        <span className="text-xs">
                                            {`Started at ${projectDeployment.lastExecutionStartDate.toLocaleDateString()} ${projectDeployment.lastExecutionStartDate.toLocaleTimeString()}`}
                                        </span>
                                    ) : (
                                        <span className="text-xs">No executions</span>
                                    )}
                                </TooltipTrigger>

                                <TooltipContent side="left">Last Execution Date</TooltipContent>
                            </Tooltip>
                        </div>

                        {menu}
                    </div>
                </div>
            </div>

            {dialogs}
        </>
    );
};

export default ProjectDeploymentListItem;

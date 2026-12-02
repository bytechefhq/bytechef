import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {CollapsibleTrigger} from '@/components/ui/collapsible';
import ProjectDeploymentListItemDropdownMenu from '@/pages/automation/project-deployments/components/project-deployment-list/ProjectDeploymentListItemDropdownMenu';
import {useProjectDeploymentsEnabledStore} from '@/pages/automation/project-deployments/stores/useProjectDeploymentsEnabledStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import EEVersion from '@/shared/edition/EEVersion';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {ProjectDeployment, ProjectStatus, Tag} from '@/shared/middleware/automation/configuration';
import {PromotionResourceType, useEnvironmentsQuery} from '@/shared/middleware/graphql';
import {useUpdateProjectDeploymentTagsMutation} from '@/shared/mutations/automation/projectDeploymentTags.mutations';
import {
    useDeleteProjectDeploymentMutation,
    useEnableProjectDeploymentMutation,
} from '@/shared/mutations/automation/projectDeployments.mutations';
import {ProjectDeploymentTagKeys} from '@/shared/queries/automation/projectDeploymentTags.queries';
import {ProjectDeploymentKeys} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetProjectVersionsQuery} from '@/shared/queries/automation/projectVersions.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {useQueryClient} from '@tanstack/react-query';
import {Suspense, lazy, useCallback, useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import TagList from '../../../../../shared/components/TagList';
import ProjectDeploymentDialog from '../project-deployment-dialog/ProjectDeploymentDialog';

const EnvironmentPromotionDialog = lazy(
    () => import('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog')
);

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
    const [showEditDialog, setShowEditDialog] = useState(false);
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showChangeProjectVersionDialog, setShowChangeProjectVersionDialog] = useState(false);
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const workflowsCollapsibleTriggerRef = useRef<HTMLButtonElement | null>(null);

    const setProjectDeploymentEnabled = useProjectDeploymentsEnabledStore(
        ({setProjectDeploymentEnabled}) => setProjectDeploymentEnabled
    );
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {captureProjectDeploymentEnabled} = useAnalytics();

    const {data: projectVersions} = useGetProjectVersionsQuery(
        projectDeployment.projectId!,
        projectDeployment.projectId != null
    );

    const canEditDeployment = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_EDIT');

    const queryClient = useQueryClient();

    const environmentsQuery = useEnvironmentsQuery();

    const deleteProjectDeploymentMutation = useDeleteProjectDeploymentMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
            void queryClient.invalidateQueries({queryKey: ['aiAgentDeployments']});
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentTagKeys.projectDeploymentTags});
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
        },
    });

    const updateProjectDeploymentTagsMutation = useUpdateProjectDeploymentTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentTagKeys.projectDeploymentTags});
        },
    });

    const enableProjectDeploymentMutation = useEnableProjectDeploymentMutation({
        onSuccess: (_, variables) => {
            if (variables.enable) {
                captureProjectDeploymentEnabled();
            }

            void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
            void queryClient.invalidateQueries({queryKey: ['aiAgentDeployments']});
        },
    });

    const handleOnCheckedChange = (value: boolean) => {
        enableProjectDeploymentMutation.mutate(
            {enable: value, id: projectDeployment.id!},
            {
                onSuccess: () => {
                    setProjectDeploymentEnabled(projectDeployment.id!, !projectDeployment.enabled);
                    projectDeployment!.enabled = !projectDeployment.enabled;
                },
            }
        );
    };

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

    const workflowCount = projectDeployment.projectDeploymentWorkflows?.length ?? 0;

    const enabledProjectDeploymentWorkflows =
        projectDeployment.projectDeploymentWorkflows?.filter((workflow) => workflow.enabled) ?? [];

    const enabledWorkflowCount = enabledProjectDeploymentWorkflows.length;

    const isDeploymentSwitchDisabled =
        !canEditDeployment ||
        enableProjectDeploymentMutation.isPending ||
        (enabledWorkflowCount < 1 && !projectDeployment.enabled);

    const lastPublishedProjectVersion = (projectVersions ?? [])
        .filter((projectVersion) => projectVersion.status === ProjectStatus.Published)
        .reduce((lastVersion, projectVersion) => Math.max(lastVersion, projectVersion.version ?? 0), 0);

    const showPromoteToEnvironment = (environmentsQuery.data?.environments?.length ?? 0) >= 2;

    const newerVersionAvailable =
        projectDeployment.projectVersion != null && lastPublishedProjectVersion > projectDeployment.projectVersion;

    return (
        <>
            <div
                className={twMerge(
                    'flex w-full items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover',
                    workflowCount > 0 && 'cursor-pointer'
                )}
                onClick={(event) => handleProjectDeploymentListItemClick(event)}
                role="presentation"
            >
                <ListItemExpandButton hidden={workflowCount === 0} label="Toggle deployment" />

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
                                    disabled={workflowCount === 0}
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
                            <div className="flex items-center">
                                {enableProjectDeploymentMutation.isPending && <LoadingIcon />}

                                <Switch
                                    aria-label="Enable Deployment"
                                    checked={projectDeployment.enabled}
                                    disabled={isDeploymentSwitchDisabled}
                                    onCheckedChange={handleOnCheckedChange}
                                    onClick={(event) => event.stopPropagation()}
                                />
                            </div>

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

                        <ProjectDeploymentListItemDropdownMenu
                            onChangeProjectVersionClick={() => setShowChangeProjectVersionDialog(true)}
                            onDeleteClick={() => setShowDeleteDialog(true)}
                            onEditClick={() => setShowEditDialog(true)}
                            onPromoteClick={() => setShowPromotionDialog(true)}
                            showPromoteToEnvironment={showPromoteToEnvironment}
                        />
                    </div>
                </div>
            </div>

            {showDeleteDialog && (
                <AlertDialog
                    description="This action cannot be undone. This will permanently delete the deployment. The project and its workflows are not affected."
                    isPending={deleteProjectDeploymentMutation.isPending}
                    onCancel={() => setShowDeleteDialog(false)}
                    onConfirm={() => {
                        if (projectDeployment.id) {
                            deleteProjectDeploymentMutation.mutate(projectDeployment.id);
                        }
                    }}
                    open
                />
            )}

            {showEditDialog && (
                <ProjectDeploymentDialog
                    onClose={() => setShowEditDialog(false)}
                    projectDeployment={projectDeployment}
                    redirectOnSubmit={false}
                />
            )}

            {showChangeProjectVersionDialog && (
                <ProjectDeploymentDialog
                    changeProjectVersion={true}
                    onClose={() => setShowChangeProjectVersionDialog(false)}
                    projectDeployment={projectDeployment}
                    redirectOnSubmit={false}
                />
            )}

            {showPromotionDialog && projectDeployment.id != null && projectDeployment.environmentId != null && (
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <EnvironmentPromotionDialog
                            onClose={() => setShowPromotionDialog(false)}
                            onPromoted={() => {
                                void queryClient.invalidateQueries({
                                    queryKey: ProjectDeploymentKeys.projectDeployments,
                                });
                                void queryClient.invalidateQueries({queryKey: ['aiAgentDeployments']});
                            }}
                            resourceType={PromotionResourceType.ProjectDeployment}
                            sourceEnvironmentId={projectDeployment.environmentId}
                            sourceId={String(projectDeployment.id)}
                            sourceName={projectDeployment.name}
                            targetListPath={`/automation/deployments?projectId=${projectDeployment.projectId}`}
                        />
                    </Suspense>
                </EEVersion>
            )}
        </>
    );
};

export default ProjectDeploymentListItem;

import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible} from '@/components/ui/collapsible';
import ProjectDeploymentApps from '@/pages/automation/apps/components/ProjectDeploymentApps';
import useProjectDeploymentApps from '@/pages/automation/apps/hooks/useProjectDeploymentApps';
import ProjectDeploymentAgentList from '@/pages/automation/project-deployments/components/project-deployment-agent-list/ProjectDeploymentAgentList';
import ProjectDeploymentDataSyncList from '@/pages/automation/project-deployments/components/project-deployment-data-sync-list/ProjectDeploymentDataSyncList';
import {useProjectDeploymentListItemActions} from '@/pages/automation/project-deployments/components/project-deployment-list/useProjectDeploymentListItemActions';
import ProjectDeploymentWorkflowList from '@/pages/automation/project-deployments/components/project-deployment-workflow-list/ProjectDeploymentWorkflowList';
import useProjectDeploymentContents from '@/pages/automation/project-deployments/hooks/useProjectDeploymentContents';
import useProjectDeploymentWorkflowSheetStore from '@/pages/automation/project-deployments/stores/useProjectDeploymentWorkflowSheetStore';
import {useProjectDeploymentsEnabledStore} from '@/pages/automation/project-deployments/stores/useProjectDeploymentsEnabledStore';
import useWorkflowExecutionSheetStore from '@/pages/automation/workflow-executions/stores/useWorkflowExecutionSheetStore';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import ListRowWorkflowsPanel from '@/shared/components/list2/ListRowWorkflowsPanel';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {
    ProjectBasic,
    ProjectDeployment,
    ProjectDeploymentWorkflow,
    Tag,
    WorkflowApi,
} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {ProjectWorkflowKeys} from '@/shared/queries/automation/projectWorkflows.queries';
import {useQueryClient} from '@tanstack/react-query';
import {format, formatDistanceToNow} from 'date-fns';
import {AlertTriangleIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {type DeploymentAttentionType, isUpdateAvailable} from '../utils/deploymentStatus';
import {DEPLOYMENT_ROW_AREA_CLASS_NAMES, DEPLOYMENT_ROW_GRID_CLASS_NAME} from './deploymentRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="menu"]', '[role="switch"]', '[role="dialog"]'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface DeploymentRowProps {
    arrived?: boolean;
    attention?: DeploymentAttentionType;
    componentDefinitions?: ComponentDefinitionBasic[];
    embedded?: boolean;
    hideOpenWorkflowInProject?: boolean;
    latestPublishedVersion?: number;
    nested?: boolean;
    onChanged?: () => void;
    onOpenChange: (open: boolean) => void;
    open: boolean;
    project?: Pick<ProjectBasic, 'id' | 'name'>;
    projectDeployment: ProjectDeployment;
    remainingTags?: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}

const pluralize = (count: number, singular: string) => `${count} ${singular}${count === 1 ? '' : 's'}`;

const describeEnabledCount = (workflows: ProjectDeploymentWorkflow[], singular: string) => {
    const enabledCount = workflows.filter((workflow) => workflow.enabled).length;

    return workflows.length === enabledCount
        ? pluralize(workflows.length, singular)
        : `${enabledCount} of ${pluralize(workflows.length, singular)}`;
};

const DeploymentRow = ({
    arrived = false,
    attention,
    componentDefinitions,
    embedded = false,
    hideOpenWorkflowInProject,
    latestPublishedVersion,
    nested = false,
    onChanged,
    onOpenChange,
    open,
    project,
    projectDeployment,
    remainingTags,
    taskDispatcherDefinitions,
}: DeploymentRowProps) => {
    const projectDeploymentMap = useProjectDeploymentsEnabledStore(({projectDeploymentMap}) => projectDeploymentMap);
    const openProjectDeploymentWorkflowSheet = useProjectDeploymentWorkflowSheetStore(
        (state) => state.openProjectDeploymentWorkflowSheet
    );
    const setWorkflowExecutionSheetOpen = useWorkflowExecutionSheetStore(
        (state) => state.setWorkflowExecutionSheetOpen
    );

    const {dialogs, enabledSwitch, menu, openChangeProjectVersion, openEdit, updateProjectDeploymentTagsMutation} =
        useProjectDeploymentListItemActions(projectDeployment, onChanged);

    const {agentDeployments, agentWorkflows, dataSyncDeployments, dataSyncWorkflows, workflows} =
        useProjectDeploymentContents(projectDeployment);

    const deploymentWorkflows = projectDeployment.projectDeploymentWorkflows ?? [];
    const hasWorkflows = deploymentWorkflows.length > 0;

    const {appInstances, error: appsError} = useProjectDeploymentApps(projectDeployment, !hasWorkflows);

    const queryClient = useQueryClient();

    const updateAvailable = isUpdateAvailable(projectDeployment, latestPublishedVersion);
    const hasAgents = agentWorkflows.length > 0;
    const hasDataSyncs = dataSyncWorkflows.length > 0;
    const showWorkflows = workflows.length > 0 || (!hasAgents && !hasDataSyncs);
    const isExpandable = (hasWorkflows || appInstances.length > 0 || !!appsError) && project?.id !== undefined;

    const projectDeploymentEnabled = projectDeploymentMap.has(projectDeployment.id!)
        ? projectDeploymentMap.get(projectDeployment.id!)!
        : !!projectDeployment.enabled;

    const handleViewExecutionsClick = async () => {
        if (attention?.kind !== 'failedRun' || project?.id === undefined || !projectDeployment.projectVersion) {
            return;
        }

        const projectId = project.id;
        const projectVersion = projectDeployment.projectVersion;

        const versionWorkflows = await queryClient.query({
            queryFn: () =>
                new WorkflowApi().getProjectVersionWorkflows({id: projectId, includeAllFields: true, projectVersion}),
            queryKey: ProjectWorkflowKeys.projectVersionWorkflows(projectId, projectVersion),
        });

        const failedWorkflow = versionWorkflows.find((workflow) => workflow.id === attention.workflowId);

        if (!failedWorkflow) {
            onOpenChange(true);

            return;
        }

        setWorkflowExecutionSheetOpen(false);

        openProjectDeploymentWorkflowSheet({
            projectDeploymentId: projectDeployment.id!,
            projectId,
            projectName: project.name,
            projectVersion,
            workflow: failedWorkflow,
        });
    };

    const deploymentName = projectDeployment.description ? (
        <Tooltip>
            <TooltipTrigger asChild>
                <span className="truncate">{projectDeployment.name}</span>
            </TooltipTrigger>

            <TooltipContent>{projectDeployment.description}</TooltipContent>
        </Tooltip>
    ) : (
        <span className="truncate">{projectDeployment.name}</span>
    );

    let lastRun = <span className="text-sm text-content-neutral-secondary">No runs</span>;

    if (projectDeployment.lastExecutionDate) {
        lastRun = (
            <Tooltip>
                <TooltipTrigger asChild>
                    <span
                        className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                        data-interactive
                    >
                        <span className="sr-only">Last run </span>

                        {format(projectDeployment.lastExecutionDate, DATE_FORMAT)}
                    </span>
                </TooltipTrigger>

                <TooltipContent>{`Last run ${format(projectDeployment.lastExecutionDate, DATE_TIME_FORMAT)}`}</TooltipContent>
            </Tooltip>
        );
    } else if (projectDeployment.lastExecutionStartDate) {
        lastRun = (
            <Tooltip>
                <TooltipTrigger asChild>
                    <span className="cursor-default truncate text-sm text-content-neutral-secondary" data-interactive>
                        Running
                    </span>
                </TooltipTrigger>

                <TooltipContent>{`Running since ${format(projectDeployment.lastExecutionStartDate, DATE_TIME_FORMAT)}`}</TooltipContent>
            </Tooltip>
        );
    }

    return (
        <li
            className={twMerge(
                'border-b border-stroke-neutral-secondary last:border-b-0',
                !embedded && 'bg-background',
                embedded && open && isExpandable && 'border-b-0'
            )}
            data-list-arrival={arrived || undefined}
            data-project-deployment-id={projectDeployment.id}
            style={{viewTransitionName: `project-deployment-${projectDeployment.id}`}}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <Collapsible onOpenChange={onOpenChange} open={open && isExpandable}>
                <div
                    className={twMerge(
                        'group/list-row transition-colors',
                        open && isExpandable
                            ? !embedded && 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                            : 'hover:bg-surface-neutral-primary-hover',
                        arrived && LIST_ROW_ARRIVED_CLASS_NAME
                    )}
                >
                    <div
                        className={twMerge(
                            DEPLOYMENT_ROW_GRID_CLASS_NAME,
                            'min-h-12 py-2 @4xl/list2:py-1.5',
                            embedded && 'pr-0',
                            isExpandable && 'cursor-pointer'
                        )}
                        onClick={
                            isExpandable
                                ? (event) => {
                                      if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                          onOpenChange(!open);
                                      }
                                  }
                                : undefined
                        }
                        role="presentation"
                    >
                        <div className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.expand}>
                            {isExpandable && (
                                <ListItemExpandButton className="mr-0" label={`Toggle ${projectDeployment.name}`} />
                            )}
                        </div>

                        <div className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.name, 'flex min-w-0 flex-col')}>
                            <span
                                className={twMerge(
                                    'flex min-w-0 text-sm font-medium',
                                    !projectDeploymentEnabled && 'text-content-neutral-secondary'
                                )}
                            >
                                {deploymentName}
                            </span>

                            {!nested && project && (
                                <span className="truncate text-xs text-content-neutral-secondary">{project.name}</span>
                            )}
                        </div>

                        <div
                            className={twMerge(
                                DEPLOYMENT_ROW_AREA_CLASS_NAMES.workflows,
                                'flex flex-col text-sm text-content-neutral-secondary tabular-nums'
                            )}
                        >
                            {showWorkflows && (
                                <span className="truncate">{describeEnabledCount(workflows, 'workflow')}</span>
                            )}

                            {hasAgents && (
                                <span className="truncate">{describeEnabledCount(agentWorkflows, 'agent')}</span>
                            )}

                            {hasDataSyncs && (
                                <span className="truncate">{describeEnabledCount(dataSyncWorkflows, 'data sync')}</span>
                            )}
                        </div>

                        <div
                            className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.tags}
                            data-interactive
                            onClick={(event) => event.stopPropagation()}
                            role="presentation"
                        >
                            {projectDeployment.tags && projectDeployment.id !== undefined && (
                                <TagList
                                    getRequest={(id, tags) => ({
                                        id: id!,
                                        updateTagsRequest: {tags: tags || []},
                                    })}
                                    id={projectDeployment.id}
                                    remainingTags={remainingTags}
                                    tags={projectDeployment.tags}
                                    updateTagsMutation={updateProjectDeploymentTagsMutation}
                                />
                            )}
                        </div>

                        <div className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.version}>
                            <Badge
                                label={`V${projectDeployment.projectVersion}`}
                                styleType="secondary-filled"
                                weight="semibold"
                            />

                            {updateAvailable && (
                                <Button
                                    aria-label={`Update ${projectDeployment.name} to V${latestPublishedVersion}`}
                                    className="h-auto rounded-full bg-surface-warning-secondary px-2 py-0.5 text-xs font-semibold text-content-warning-primary hover:bg-surface-warning-secondary-hover active:bg-surface-warning-secondary-active"
                                    label={`V${latestPublishedVersion} available`}
                                    onClick={() => openChangeProjectVersion(latestPublishedVersion)}
                                    size="sm"
                                    title="Update to the latest published version"
                                    variant="secondary"
                                />
                            )}
                        </div>

                        <div className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.lastRun}>{lastRun}</div>

                        <div className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.switch}>{enabledSwitch}</div>

                        <div className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.menu}>{menu}</div>
                    </div>

                    {attention && (
                        <div className="flex flex-wrap items-center gap-x-3 gap-y-1 pr-3 pb-2 pl-12 text-sm">
                            <span className="flex items-center gap-1.5 text-content-destructive-primary">
                                <AlertTriangleIcon aria-hidden="true" className="size-4 flex-none" />

                                {attention.kind === 'failedRun'
                                    ? `Last run failed${attention.failedAt ? ` ${formatDistanceToNow(attention.failedAt, {addSuffix: true})}` : ''}${attention.workflowCount > 1 ? ` in ${attention.workflowCount} workflows` : ''}`
                                    : 'No enabled workflows'}
                            </span>

                            {attention.kind === 'failedRun' ? (
                                <Button
                                    className="h-auto p-0"
                                    label="View executions"
                                    onClick={() => void handleViewExecutionsClick()}
                                    variant="link"
                                />
                            ) : (
                                <Button className="h-auto p-0" label="Edit" onClick={openEdit} variant="link" />
                            )}
                        </div>
                    )}

                    {isExpandable && (
                        <ListRowWorkflowsPanel className="[&_li>div:last-child]:gap-x-3" embedded={embedded}>
                            {hasWorkflows && showWorkflows && (
                                <ProjectDeploymentWorkflowList
                                    componentDefinitions={componentDefinitions}
                                    environmentId={projectDeployment.environmentId!}
                                    hideOpenInProject={hideOpenWorkflowInProject}
                                    hideTitle={!hasAgents && !hasDataSyncs && appInstances.length === 0}
                                    projectDeploymentEnabled={projectDeploymentEnabled}
                                    projectDeploymentId={projectDeployment.id!}
                                    projectDeploymentWorkflows={workflows}
                                    projectId={project!.id!}
                                    projectName={project!.name}
                                    projectVersion={projectDeployment.projectVersion!}
                                    taskDispatcherDefinitions={taskDispatcherDefinitions}
                                />
                            )}

                            {hasAgents && (
                                <section aria-label="Agents">
                                    <h3 className="flex justify-start pt-3 pl-3 text-sm heading-tertiary">Agents</h3>

                                    {agentDeployments.length > 0 && (
                                        <ProjectDeploymentAgentList
                                            agentDeployments={agentDeployments}
                                            projectDeploymentWorkflows={deploymentWorkflows}
                                        />
                                    )}
                                </section>
                            )}

                            {hasDataSyncs && (
                                <section aria-label="Data Syncs">
                                    <h3 className="flex justify-start pt-3 pl-3 text-sm heading-tertiary">
                                        Data Syncs
                                    </h3>

                                    {dataSyncDeployments.length > 0 && (
                                        <ProjectDeploymentDataSyncList
                                            dataSyncDeployments={dataSyncDeployments}
                                            projectDeploymentWorkflows={deploymentWorkflows}
                                        />
                                    )}
                                </section>
                            )}

                            {open && (
                                <ProjectDeploymentApps
                                    projectDeployment={{...projectDeployment, enabled: projectDeploymentEnabled}}
                                    title="Apps"
                                />
                            )}
                        </ListRowWorkflowsPanel>
                    )}
                </div>
            </Collapsible>

            {dialogs}
        </li>
    );
};

export default DeploymentRow;

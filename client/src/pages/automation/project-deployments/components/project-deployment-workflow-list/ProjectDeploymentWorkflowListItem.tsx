import Button from '@/components/Button/Button';
import CopyButton from '@/components/CopyButton/CopyButton';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import ProjectDeploymentEditWorkflowDialog from '@/pages/automation/project-deployments/components/ProjectDeploymentEditWorkflowDialog';
import ProjectDeploymentWorkflowListItemDropdownMenu from '@/pages/automation/project-deployments/components/project-deployment-workflow-list/ProjectDeploymentWorkflowListItemDropdownMenu';
import {
    getPageUrl,
    getWorkflowExecutionId,
} from '@/pages/automation/project-deployments/components/project-deployment-workflow-list/util/pageUrl-utils';
import {canRunWorkflowManually} from '@/pages/automation/project-deployments/components/project-deployment-workflow-list/util/workflowActionSlot-utils';
import useOpenInProject from '@/pages/automation/project-deployments/hooks/useOpenInProject';
import useProjectDeploymentWorkflowSheetStore from '@/pages/automation/project-deployments/stores/useProjectDeploymentWorkflowSheetStore';
import invalidateDeployedContentQueries from '@/pages/automation/project-deployments/utils/invalidateDeployedContentQueries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useWorkflowExecutionSheetStore from '@/pages/automation/workflow-executions/stores/useWorkflowExecutionSheetStore';
import OpenInButton from '@/shared/components/OpenInButton';
import WorkflowDescriptionTooltip from '@/shared/components/workflow/WorkflowDescriptionTooltip';
import WorkflowTriggerAndComponentsRow from '@/shared/components/workflow/WorkflowTriggerAndComponentsRow';
import {getChatApi} from '@/shared/edition/chat/chatApi';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {ProjectDeploymentApi, ProjectDeploymentWorkflow, Workflow} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useEnableProjectDeploymentWorkflowMutation} from '@/shared/mutations/automation/projectDeploymentWorkflows.mutations';
import {ProjectDeploymentKeys} from '@/shared/queries/automation/projectDeployments.queries';
import {WorkflowExecutionKeys} from '@/shared/queries/automation/workflowExecutions.queries';
import {useQueryClient} from '@tanstack/react-query';
import {FormIcon, MessageCircleMoreIcon, PlayIcon} from 'lucide-react';
import {MouseEvent, useState} from 'react';
import {Link} from 'react-router-dom';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

const TRIGGER_PAGE_LINK_CLASS_NAME =
    'inline-flex size-9 items-center justify-center rounded-md p-2.5 text-content-neutral-primary hover:bg-surface-neutral-primary-hover focus-visible:ring-1 focus-visible:ring-ring focus-visible:outline-hidden [&_svg]:size-4';

const projectDeploymentApi = new ProjectDeploymentApi();

interface ProjectDeploymentWorkflowListItemProps {
    environmentId: number;
    filteredComponentNames?: string[];
    hideOpenInProject?: boolean;
    projectDeploymentEnabled: boolean;
    projectDeploymentId: number;
    projectDeploymentWorkflow: ProjectDeploymentWorkflow;
    projectId?: number;
    projectName?: string;
    projectVersion?: number;
    showActionSlot?: boolean;
    workflow: Workflow;
    workflowComponentDefinitions: {
        [key: string]: ComponentDefinitionBasic | undefined;
    };
    workflowTaskDispatcherDefinitions: {
        [key: string]: ComponentDefinitionBasic | undefined;
    };
}

const ProjectDeploymentWorkflowListItem = ({
    environmentId,
    filteredComponentNames,
    hideOpenInProject,
    projectDeploymentEnabled,
    projectDeploymentId,
    projectDeploymentWorkflow,
    projectId,
    projectName,
    projectVersion,
    showActionSlot = true,
    workflow,
    workflowComponentDefinitions,
    workflowTaskDispatcherDefinitions,
}: ProjectDeploymentWorkflowListItemProps) => {
    const [showEditWorkflowDialog, setShowEditWorkflowDialog] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const openProjectDeploymentWorkflowSheet = useProjectDeploymentWorkflowSheetStore(
        (state) => state.openProjectDeploymentWorkflowSheet
    );
    const setWorkflowExecutionSheetOpen = useWorkflowExecutionSheetStore(
        (state) => state.setWorkflowExecutionSheetOpen
    );

    const {canOpenInProject, openProjectWorkflow} = useOpenInProject();

    const canEditDeployment = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_EDIT');

    const queryClient = useQueryClient();

    const {enabled, lastExecutionDate, lastExecutionStartDate, lastExecutionStatus, staticWebhookUrl} =
        projectDeploymentWorkflow;

    const executionDate = lastExecutionDate || lastExecutionStartDate;

    const formTrigger =
        workflow.triggers && workflow.triggers.findIndex((trigger) => trigger.type.includes('form/')) !== -1;

    const formTriggerPageUrl = getPageUrl('form', environmentId, staticWebhookUrl);

    const hostedChatTrigger =
        workflow.triggers &&
        workflow.triggers.findIndex((trigger) => trigger.type.includes('chat/')) !== -1 &&
        (workflow.triggers?.[0]?.parameters?.mode ?? 1) === 1;

    const hostedChatTriggerPageUrl = getPageUrl('chats', undefined, staticWebhookUrl);

    const openChat = getChatApi().useOpenChat();

    const enableProjectDeploymentWorkflowMutation = useEnableProjectDeploymentWorkflowMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: ProjectDeploymentKeys.projectDeployments,
            });
            invalidateDeployedContentQueries(queryClient);
        },
    });

    const handleWorkflowClick = () => {
        if (workflow) {
            setWorkflowExecutionSheetOpen(false);

            openProjectDeploymentWorkflowSheet({projectDeploymentId, projectId, projectName, projectVersion, workflow});
        }
    };

    const showOpenInProject = canOpenInProject && !hideOpenInProject && projectId != null;

    const handleOpenInProjectClick = () => {
        if (projectId != null) {
            void openProjectWorkflow(projectId, workflow.workflowUuid);
        }
    };

    const handleRunWorkflowClick = (event: MouseEvent<HTMLButtonElement>) => {
        event?.stopPropagation();

        void projectDeploymentApi
            .createProjectDeploymentWorkflowJob({
                id: projectDeploymentId,
                workflowId: workflow.id!,
            })
            .then(() => {
                toast('Workflow request sent.');

                void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
                void queryClient.invalidateQueries({queryKey: WorkflowExecutionKeys.workflowExecutions});
            });
    };

    interface HandleEnableProjectDeploymentWorkflowProps {
        projectDeploymentId: number;
        value: boolean;
        workflowId: string;
    }

    const handleEnableProjectDeploymentWorkflow = ({
        projectDeploymentId,
        value,
        workflowId,
    }: HandleEnableProjectDeploymentWorkflowProps) => {
        enableProjectDeploymentWorkflowMutation.mutate(
            {
                enable: value,
                id: projectDeploymentId,
                workflowId: workflowId,
            },
            {
                onSuccess: () => {
                    projectDeploymentWorkflow.enabled = !projectDeploymentWorkflow?.enabled;
                },
            }
        );
    };

    return (
        <li className="group/open-in @container flex items-center justify-between gap-x-4 rounded-md px-3 py-1 hover:bg-surface-neutral-primary-hover">
            <div className="relative flex min-w-0 flex-1 items-center">
                <div className="flex w-full max-w-80 min-w-0 shrink flex-col gap-1 @lg:w-44 @lg:shrink-0 @3xl:w-80">
                    <div className="flex min-w-0 items-center gap-2">
                        <button
                            className="line-clamp-1 min-w-0 cursor-pointer truncate text-start after:absolute after:inset-0"
                            onClick={handleWorkflowClick}
                            type="button"
                        >
                            <WorkflowDescriptionTooltip description={workflow.description}>
                                <span
                                    className={twMerge(
                                        'relative z-10 block truncate text-sm font-semibold',
                                        !enabled && 'text-content-neutral-secondary'
                                    )}
                                >
                                    {workflow.label}
                                </span>
                            </WorkflowDescriptionTooltip>
                        </button>

                        {showOpenInProject && (
                            <OpenInButton label="Open in project" onClick={handleOpenInProjectClick} />
                        )}
                    </div>

                    <div className="flex gap-x-6 @4xl:hidden">
                        {executionDate ? (
                            <Tooltip>
                                <TooltipTrigger
                                    className={twMerge(
                                        'relative z-10 flex items-center text-xs text-content-neutral-secondary',
                                        lastExecutionStatus === 'FAILED' && 'text-content-destructive-primary'
                                    )}
                                >
                                    <span className="pr-1 text-xs capitalize">
                                        {lastExecutionStatus?.toLocaleLowerCase() || ''}
                                    </span>

                                    <span className="text-xs">
                                        {`at ${executionDate.toLocaleDateString()} ${executionDate.toLocaleTimeString()}`}
                                    </span>
                                </TooltipTrigger>

                                <TooltipContent side="left">Last Execution Date</TooltipContent>
                            </Tooltip>
                        ) : (
                            <span className="flex items-center text-xs text-content-neutral-secondary">
                                No executions
                            </span>
                        )}
                    </div>
                </div>

                <div className="relative z-10 ml-6 flex min-w-0 items-center gap-1 overflow-hidden">
                    <WorkflowTriggerAndComponentsRow
                        className="hidden @lg:flex"
                        filteredComponentNames={filteredComponentNames}
                        truncateTriggerLabel
                        workflow={workflow}
                        workflowComponentDefinitions={workflowComponentDefinitions}
                        workflowTaskDispatcherDefinitions={workflowTaskDispatcherDefinitions}
                    />
                </div>
            </div>

            <div className="flex shrink-0 items-center gap-x-4">
                <div className="hidden @4xl:block">
                    {executionDate ? (
                        <Tooltip>
                            <TooltipTrigger
                                className={twMerge(
                                    'flex items-center text-sm text-content-neutral-secondary',
                                    lastExecutionStatus === 'FAILED' && 'text-content-destructive-primary'
                                )}
                            >
                                <span className="pr-1 text-xs capitalize">
                                    {lastExecutionStatus?.toLocaleLowerCase() || ''}
                                </span>

                                <span className="text-xs">
                                    {`at ${executionDate.toLocaleDateString()} ${executionDate.toLocaleTimeString()}`}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent side="left">Last Execution Date</TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-xs">No executions</span>
                    )}
                </div>

                <div className="flex items-center gap-x-4">
                    {showActionSlot && (
                        <div className="size-9 shrink-0">
                            {canRunWorkflowManually(workflow) ? (
                                canEditDeployment && (
                                    <Tooltip>
                                        <TooltipTrigger asChild>
                                            <Button
                                                aria-label="Run workflow manually"
                                                disabled={!projectDeploymentEnabled || !enabled}
                                                icon={<PlayIcon className="text-success" />}
                                                onClick={handleRunWorkflowClick}
                                                size="icon"
                                                variant="ghost"
                                            />
                                        </TooltipTrigger>

                                        <TooltipContent>Run workflow manually</TooltipContent>
                                    </Tooltip>
                                )
                            ) : (
                                <>
                                    {!hostedChatTrigger && !formTrigger && staticWebhookUrl && (
                                        <CopyButton
                                            copiedMessage="Webhook URL copied to clipboard"
                                            disabled={!enabled}
                                            tooltip="Copy static workflow webhook trigger url"
                                            value={staticWebhookUrl + (workflow.sseStreamResponse ? '/sse' : '')}
                                            variant="ghost"
                                        />
                                    )}

                                    {formTrigger && staticWebhookUrl && (
                                        <Tooltip>
                                            <TooltipTrigger asChild>
                                                {enabled ? (
                                                    <Link
                                                        aria-label="Open form"
                                                        className={TRIGGER_PAGE_LINK_CLASS_NAME}
                                                        to={formTriggerPageUrl}
                                                    >
                                                        <FormIcon />
                                                    </Link>
                                                ) : (
                                                    <Button
                                                        aria-label="Open form"
                                                        disabled
                                                        icon={<FormIcon />}
                                                        size="icon"
                                                        variant="ghost"
                                                    />
                                                )}
                                            </TooltipTrigger>

                                            <TooltipContent>Click to open a form</TooltipContent>
                                        </Tooltip>
                                    )}

                                    {hostedChatTrigger && staticWebhookUrl && (
                                        <Tooltip>
                                            <TooltipTrigger asChild>
                                                {enabled && openChat ? (
                                                    <Button
                                                        aria-label="Open chat in AI Hub"
                                                        icon={<MessageCircleMoreIcon />}
                                                        onClick={() =>
                                                            openChat({
                                                                title: workflow.label ?? '',
                                                                workflowExecutionId:
                                                                    getWorkflowExecutionId(staticWebhookUrl),
                                                            })
                                                        }
                                                        size="icon"
                                                        variant="ghost"
                                                    />
                                                ) : enabled ? (
                                                    <Link
                                                        aria-label="Open hosted chat"
                                                        className={TRIGGER_PAGE_LINK_CLASS_NAME}
                                                        to={hostedChatTriggerPageUrl}
                                                    >
                                                        <MessageCircleMoreIcon />
                                                    </Link>
                                                ) : (
                                                    <Button
                                                        aria-label="Open hosted chat"
                                                        disabled
                                                        icon={<MessageCircleMoreIcon />}
                                                        size="icon"
                                                        variant="ghost"
                                                    />
                                                )}
                                            </TooltipTrigger>

                                            <TooltipContent>
                                                {openChat
                                                    ? 'Open chat in AI Hub'
                                                    : 'Open hosted chat (URL is not copied)'}
                                            </TooltipContent>
                                        </Tooltip>
                                    )}
                                </>
                            )}
                        </div>
                    )}

                    <div className="relative flex items-center">
                        {enableProjectDeploymentWorkflowMutation.isPending && (
                            <LoadingIcon className="absolute top-[3px] left-[-15px]" />
                        )}

                        <Switch
                            aria-label="Enable Deployment Workflow"
                            checked={enabled}
                            disabled={!canEditDeployment || enableProjectDeploymentWorkflowMutation.isPending}
                            onCheckedChange={(value) =>
                                handleEnableProjectDeploymentWorkflow({
                                    projectDeploymentId,
                                    value,
                                    workflowId: workflow.id!,
                                })
                            }
                            onClick={(event) => event.stopPropagation()}
                        />
                    </div>
                </div>

                <ProjectDeploymentWorkflowListItemDropdownMenu
                    onEditClick={() => setShowEditWorkflowDialog(true)}
                    workflow={workflow}
                />
            </div>

            {showEditWorkflowDialog && projectDeploymentWorkflow && (
                <ProjectDeploymentEditWorkflowDialog
                    onClose={() => setShowEditWorkflowDialog(false)}
                    projectDeploymentWorkflow={projectDeploymentWorkflow}
                    workflow={workflow}
                />
            )}
        </li>
    );
};

export default ProjectDeploymentWorkflowListItem;

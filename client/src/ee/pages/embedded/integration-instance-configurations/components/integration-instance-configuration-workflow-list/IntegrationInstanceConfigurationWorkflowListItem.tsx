import Badge from '@/components/Badge/Badge';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import IntegrationInstanceConfigurationEditWorkflowDialog from '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationEditWorkflowDialog';
import IntegrationInstanceConfigurationWorkflowListItemDropDownMenu from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-list/IntegrationInstanceConfigurationWorkflowListItemDropDownMenu';
import useIntegrationInstanceConfigurationWorkflowSheetStore from '@/ee/pages/embedded/integration-instance-configurations/stores/useIntegrationInstanceConfigurationWorkflowSheetStore';
import OpenIntegrationWorkflowButton from '@/ee/pages/embedded/shared/OpenIntegrationWorkflowButton';
import {IntegrationInstanceConfigurationWorkflow, Workflow} from '@/ee/shared/middleware/embedded/configuration';
import {useEnableIntegrationInstanceConfigurationWorkflowMutation} from '@/ee/shared/mutations/embedded/integrationInstanceConfigurations.mutations';
import {IntegrationInstanceConfigurationKeys} from '@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries';
import {useGetWorkflowQuery} from '@/ee/shared/queries/embedded/workflows.queries';
import WorkflowDescriptionTooltip from '@/shared/components/workflow/WorkflowDescriptionTooltip';
import WorkflowTriggerAndComponentsRow from '@/shared/components/workflow/WorkflowTriggerAndComponentsRow';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useQueryClient} from '@tanstack/react-query';
import {useState} from 'react';
import {twMerge} from 'tailwind-merge';

const IntegrationInstanceConfigurationWorkflowListItem = ({
    componentName,
    filteredComponentNames,
    integrationId,
    integrationInstanceConfigurationId,
    integrationInstanceConfigurationName,
    integrationInstanceConfigurationWorkflow,
    integrationVersion,
    isMcpWorkflow,
    showOpenInIntegration = false,
    workflow,
    workflowComponentDefinitions,
    workflowTaskDispatcherDefinitions,
}: {
    componentName: string;
    filteredComponentNames?: string[];
    integrationId: number;
    integrationInstanceConfigurationId: number;
    integrationInstanceConfigurationName?: string;
    integrationInstanceConfigurationWorkflow: IntegrationInstanceConfigurationWorkflow;
    integrationVersion?: number;
    isMcpWorkflow: boolean;
    showOpenInIntegration?: boolean;
    workflow: Workflow;
    workflowComponentDefinitions: {
        [key: string]: ComponentDefinitionBasic | undefined;
    };
    workflowTaskDispatcherDefinitions: {
        [key: string]: ComponentDefinitionBasic | undefined;
    };
}) => {
    const [showEditWorkflowDialog, setShowEditWorkflowDialog] = useState(false);

    const {data: fetchedWorkflow} = useGetWorkflowQuery(workflow.id!, showEditWorkflowDialog);

    const openIntegrationInstanceConfigurationWorkflowSheet = useIntegrationInstanceConfigurationWorkflowSheetStore(
        (state) => state.openIntegrationInstanceConfigurationWorkflowSheet
    );

    const canEditConfiguration = useHasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_EDIT');

    const queryClient = useQueryClient();

    const enableIntegrationInstanceConfigurationWorkflowMutation =
        useEnableIntegrationInstanceConfigurationWorkflowMutation({
            onSuccess: () => {
                void queryClient.invalidateQueries({
                    queryKey: IntegrationInstanceConfigurationKeys.integrationInstanceConfigurations,
                });
            },
        });

    const handleEnableIntegrationInstanceConfigurationWorkflow = (value: boolean) => {
        enableIntegrationInstanceConfigurationWorkflowMutation.mutate(
            {
                enable: value,
                id: integrationInstanceConfigurationId,
                workflowId: workflow.id!,
            },
            {
                onSuccess: () => {
                    integrationInstanceConfigurationWorkflow.enabled =
                        !integrationInstanceConfigurationWorkflow?.enabled;
                },
            }
        );
    };

    const handleWorkflowClick = () => {
        if (workflow) {
            openIntegrationInstanceConfigurationWorkflowSheet({
                integrationInstanceConfigurationId,
                integrationInstanceConfigurationName,
                integrationVersion,
                workflow,
            });
        }
    };

    return (
        <li
            className="group/open-in flex items-center justify-between gap-x-4 rounded-md px-3 py-1 hover:bg-surface-neutral-primary-hover"
            key={workflow.id}
        >
            <div className="relative flex min-w-0 flex-1 items-center">
                <div
                    className={twMerge(
                        'flex w-full max-w-80 min-w-0 shrink items-center gap-2 text-sm font-semibold sm:w-80 sm:shrink-0',
                        !integrationInstanceConfigurationWorkflow.enabled && 'text-muted-foreground'
                    )}
                >
                    <button
                        className="min-w-0 cursor-pointer text-left after:absolute after:inset-0"
                        onClick={handleWorkflowClick}
                        type="button"
                    >
                        <WorkflowDescriptionTooltip description={workflow.description}>
                            <span className="line-clamp-1">{workflow.label}</span>
                        </WorkflowDescriptionTooltip>
                    </button>

                    {showOpenInIntegration && (
                        <OpenIntegrationWorkflowButton
                            integrationId={integrationId}
                            workflowUuid={workflow.workflowUuid}
                        />
                    )}

                    {isMcpWorkflow && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span className="relative z-10">
                                    <Badge label="MCP" styleType="secondary-outline" />
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>Exposed as a tool on an MCP server</TooltipContent>
                        </Tooltip>
                    )}
                </div>

                <div className="relative z-10 ml-6 flex min-w-0 items-center gap-1 overflow-hidden">
                    <WorkflowTriggerAndComponentsRow
                        className="hidden sm:flex"
                        filteredComponentNames={filteredComponentNames}
                        workflow={workflow}
                        workflowComponentDefinitions={workflowComponentDefinitions}
                        workflowTaskDispatcherDefinitions={workflowTaskDispatcherDefinitions}
                    />
                </div>
            </div>

            <div className="flex shrink-0 items-center gap-x-3">
                <div className="flex items-center gap-x-6">
                    {integrationInstanceConfigurationWorkflow?.lastExecutionDate ? (
                        <Tooltip>
                            <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                                <span className="text-xs whitespace-nowrap">
                                    {`Executed at ${integrationInstanceConfigurationWorkflow.lastExecutionDate?.toLocaleDateString()} ${integrationInstanceConfigurationWorkflow.lastExecutionDate?.toLocaleTimeString()}`}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent side="left">Last Execution Date</TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-xs whitespace-nowrap">No executions</span>
                    )}

                    <div className="relative flex items-center">
                        {enableIntegrationInstanceConfigurationWorkflowMutation.isPending && (
                            <LoadingIcon className="absolute top-[3px] left-[-15px]" />
                        )}

                        <Switch
                            checked={integrationInstanceConfigurationWorkflow.enabled}
                            disabled={
                                !canEditConfiguration ||
                                enableIntegrationInstanceConfigurationWorkflowMutation.isPending
                            }
                            onCheckedChange={handleEnableIntegrationInstanceConfigurationWorkflow}
                        />
                    </div>
                </div>

                {canEditConfiguration ? (
                    <IntegrationInstanceConfigurationWorkflowListItemDropDownMenu
                        onEditClick={() => setShowEditWorkflowDialog(true)}
                        workflow={workflow}
                    />
                ) : (
                    <div aria-hidden="true" className="size-9 shrink-0" />
                )}
            </div>

            {showEditWorkflowDialog && integrationInstanceConfigurationWorkflow && fetchedWorkflow && (
                <IntegrationInstanceConfigurationEditWorkflowDialog
                    componentName={componentName}
                    integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                    onClose={() => setShowEditWorkflowDialog(false)}
                    workflow={fetchedWorkflow}
                />
            )}
        </li>
    );
};

export default IntegrationInstanceConfigurationWorkflowListItem;

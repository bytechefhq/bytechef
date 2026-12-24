import ComboBox from '@/components/ComboBox/ComboBox';
import DatePicker from '@/components/DatePicker/DatePicker';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Label} from '@/components/ui/label';
import {useEmbeddedWorkflowExecutionsPage} from '@/ee/pages/embedded/workflow-executions/hooks/useEmbeddedWorkflowExecutionsPage';
import {getIntegrationInstanceConfigurationIntegrationName} from '@/ee/pages/embedded/workflow-executions/utils/workflowExecutionsFilters';
import {
    WORKFLOW_EXECUTIONS_SOURCE_OPTIONS,
    WorkflowExecutionsSource,
} from '@/ee/pages/embedded/workflow-executions/utils/workflowExecutionsSources';
import {Integration} from '@/ee/shared/middleware/embedded/configuration';
import {GetWorkflowExecutionsPageJobStatusEnum} from '@/ee/shared/middleware/embedded/workflow/execution';
import {ConnectedUserProjectsQuery} from '@/shared/middleware/graphql';

const ANY_FILTER_OPTION = {label: 'Any', value: ''};

const jobStatusOptions = [
    ANY_FILTER_OPTION,
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Started,
        value: GetWorkflowExecutionsPageJobStatusEnum.Started,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Completed,
        value: GetWorkflowExecutionsPageJobStatusEnum.Completed,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Created,
        value: GetWorkflowExecutionsPageJobStatusEnum.Created,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Waiting,
        value: GetWorkflowExecutionsPageJobStatusEnum.Waiting,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Stopped,
        value: GetWorkflowExecutionsPageJobStatusEnum.Stopped,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Failed,
        value: GetWorkflowExecutionsPageJobStatusEnum.Failed,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.PaymentRequired,
        value: GetWorkflowExecutionsPageJobStatusEnum.PaymentRequired,
    },
];

type ConnectedUserProjectType = ConnectedUserProjectsQuery['connectedUserProjects'][number];

const ConnectedUserLabel = ({project}: {project: ConnectedUserProjectType}) => (
    <div className="flex items-center">
        <span className="mr-1">User {project.connectedUser.externalId}</span>
    </div>
);

const IntegrationLabel = ({integration}: {integration: Integration}) => (
    <div className="flex items-center">
        <span className="mr-1">{integration.name}</span>

        <span className="text-xs text-content-neutral-secondary">
            {integration?.tags?.map((tag) => tag.name).join(', ')}
        </span>
    </div>
);

interface EmbeddedWorkflowExecutionsFilterFieldsProps {
    workflowExecutions: ReturnType<typeof useEmbeddedWorkflowExecutionsPage>;
}

const EmbeddedWorkflowExecutionsFilterFields = ({workflowExecutions}: EmbeddedWorkflowExecutionsFilterFieldsProps) => {
    const {
        automations,
        connectedUserProjects,
        connectedUsers,
        filterConnectedUserId,
        filterEndDate,
        filterIntegrationId,
        filterIntegrationInstanceConfigurationId,
        filterSource,
        filterStartDate,
        filterStatus,
        filterWorkflowId,
        handleConnectedUserChange,
        handleConnectedUserSearchChange,
        handleEndDateChange,
        handleIntegrationChange,
        handleIntegrationInstanceConfigurationChange,
        handleSourceChange,
        handleStartDateChange,
        handleStatusChange,
        handleWorkflowChange,
        integrationInstanceConfigurations,
        integrations,
        setFiltersInteracted,
        workflows,
    } = workflowExecutions;

    return (
        <>
            <div className="flex flex-col space-y-2">
                <Label>Source</Label>

                <Select onValueChange={handleSourceChange} value={filterSource}>
                    <SelectTrigger aria-label="Source" className="w-full bg-background">
                        <SelectValue placeholder="Select source" />
                    </SelectTrigger>

                    <SelectContent>
                        {WORKFLOW_EXECUTIONS_SOURCE_OPTIONS.map((option) => (
                            <SelectItem key={option.value} value={option.value}>
                                {option.label}
                            </SelectItem>
                        ))}
                    </SelectContent>
                </Select>
            </div>

            <div className="flex flex-col space-y-2">
                <Label>Status</Label>

                <ComboBox items={jobStatusOptions} onChange={handleStatusChange} value={filterStatus} />
            </div>

            <div className="flex flex-col space-y-2">
                <Label>Start date</Label>

                <DatePicker onChange={handleStartDateChange} value={filterStartDate} />
            </div>

            <div className="flex flex-col space-y-2">
                <Label>End date</Label>

                <DatePicker onChange={handleEndDateChange} value={filterEndDate} />
            </div>

            {filterSource === WorkflowExecutionsSource.Integrations && (
                <div className="flex flex-col space-y-2">
                    <Label>Integration</Label>

                    <ComboBox
                        emptyMessage={!integrations ? 'Loading...' : 'No item found.'}
                        items={[
                            ANY_FILTER_OPTION,
                            ...(integrations?.map((integration) => ({
                                label: <IntegrationLabel integration={integration} />,
                                value: integration.id,
                            })) ?? []),
                        ]}
                        onChange={handleIntegrationChange}
                        onOpen={() => setFiltersInteracted(true)}
                        value={filterIntegrationId}
                    />
                </div>
            )}

            {filterSource === WorkflowExecutionsSource.Integrations && (
                <div className="flex flex-col space-y-2">
                    <Label>Instance Configuration</Label>

                    <ComboBox
                        emptyMessage={!integrationInstanceConfigurations ? 'Loading...' : 'No item found.'}
                        items={[
                            ANY_FILTER_OPTION,
                            ...(integrationInstanceConfigurations?.map((integrationInstanceConfiguration) => ({
                                label: (
                                    <span className="flex items-center">
                                        <span className="mr-1">
                                            {getIntegrationInstanceConfigurationIntegrationName(
                                                integrationInstanceConfiguration,
                                                integrations
                                            )}
                                        </span>

                                        <span className="text-xs text-content-neutral-secondary">
                                            {integrationInstanceConfiguration?.tags?.map((tag) => tag.name).join(', ')}
                                        </span>
                                    </span>
                                ),
                                value: integrationInstanceConfiguration.id,
                            })) ?? []),
                        ]}
                        onChange={handleIntegrationInstanceConfigurationChange}
                        onOpen={() => setFiltersInteracted(true)}
                        value={filterIntegrationInstanceConfigurationId}
                    />
                </div>
            )}

            {filterSource !== WorkflowExecutionsSource.Automations && (
                <div className="flex flex-col space-y-2">
                    <Label>Connected User</Label>

                    <ComboBox
                        emptyMessage={!connectedUsers ? 'Loading...' : 'No item found.'}
                        items={[
                            ANY_FILTER_OPTION,
                            ...(connectedUsers?.map((connectedUser) => ({
                                label: `User ${connectedUser.externalId}`,
                                value: connectedUser.id,
                            })) ?? []),
                        ]}
                        onChange={handleConnectedUserChange}
                        onSearchChange={handleConnectedUserSearchChange}
                        value={filterConnectedUserId}
                    />
                </div>
            )}

            {filterSource === WorkflowExecutionsSource.Automations && (
                <div className="flex flex-col space-y-2">
                    <Label>Connected Users</Label>

                    <ComboBox
                        items={[
                            ANY_FILTER_OPTION,
                            ...(connectedUserProjects?.map((connectedUserProject) => ({
                                label: <ConnectedUserLabel project={connectedUserProject} />,
                                value: +connectedUserProject.connectedUser.id,
                            })) ?? []),
                        ]}
                        onChange={handleConnectedUserChange}
                        value={filterConnectedUserId}
                    />
                </div>
            )}

            {filterSource === WorkflowExecutionsSource.Automations && (
                <div className="flex flex-col space-y-2">
                    <Label>Workflow</Label>

                    <ComboBox
                        items={[
                            ANY_FILTER_OPTION,
                            ...automations.map((workflow) => ({
                                label: workflow.label || 'undefined label',
                                value: workflow.id,
                            })),
                        ]}
                        maxHeight
                        name="workflow"
                        onChange={handleWorkflowChange}
                        value={filterWorkflowId}
                    />
                </div>
            )}

            {filterSource === WorkflowExecutionsSource.Integrations && (
                <div className="flex flex-col space-y-2">
                    <Label>Workflow</Label>

                    <ComboBox
                        items={[
                            ANY_FILTER_OPTION,
                            ...(workflows?.map((workflow) => ({
                                label: workflow.label || 'undefined label',
                                value: workflow.id,
                            })) ?? []),
                        ]}
                        maxHeight
                        name="workflow"
                        onChange={handleWorkflowChange}
                        value={filterWorkflowId}
                    />
                </div>
            )}
        </>
    );
};

export default EmbeddedWorkflowExecutionsFilterFields;

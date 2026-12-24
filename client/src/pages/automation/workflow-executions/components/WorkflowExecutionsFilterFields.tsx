import ComboBox from '@/components/ComboBox/ComboBox';
import DatePicker from '@/components/DatePicker/DatePicker';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Label} from '@/components/ui/label';
import {useWorkflowExecutions} from '@/pages/automation/workflow-executions/hooks/useWorkflowExecutions';
import {getProjectDeploymentLabel} from '@/pages/automation/workflow-executions/utils/workflowExecutionsFilters';
import {getWorkflowExecutionsSources} from '@/pages/automation/workflow-executions/utils/workflowExecutionsSources';
import {Project} from '@/shared/middleware/automation/configuration';
import {
    GetWorkflowExecutionsPageJobStatusEnum,
    GetWorkflowExecutionsPageSourceEnum,
} from '@/shared/middleware/automation/workflow/execution';

const ANY_FILTER_OPTION = {label: 'Any', value: ''};

export const jobStatusOptions = [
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

const ProjectLabel = ({project}: {project: Project}) => (
    <div className="flex items-center">
        <span className="mr-1">{project.name}</span>

        <span className="text-xs text-content-neutral-secondary">
            {project?.tags?.map((tag) => tag.name).join(', ')}
        </span>
    </div>
);

interface WorkflowExecutionsFilterFieldsProps {
    showStatus?: boolean;
    sources: ReturnType<typeof getWorkflowExecutionsSources>;
    workflowExecutions: ReturnType<typeof useWorkflowExecutions>;
}

const WorkflowExecutionsFilterFields = ({
    showStatus = true,
    sources,
    workflowExecutions,
}: WorkflowExecutionsFilterFieldsProps) => {
    const {
        filterEndDate,
        filterProjectDeploymentId,
        filterProjectId,
        filterSource,
        filterStartDate,
        filterStatus,
        filterWorkflowId,
        handleEndDateChange,
        handleProjectChange,
        handleProjectDeploymentChange,
        handleSourceChange,
        handleStartDateChange,
        handleStatusChange,
        handleWorkflowChange,
        projectDeployments,
        projects,
        setFiltersInteracted,
        workflows,
    } = workflowExecutions;

    return (
        <>
            <div className="flex flex-col space-y-2">
                <Label>Source</Label>

                <Select
                    onValueChange={(value) => handleSourceChange(value as GetWorkflowExecutionsPageSourceEnum)}
                    value={filterSource}
                >
                    <SelectTrigger aria-label="Source" className="w-full bg-background">
                        <SelectValue placeholder="Select type" />
                    </SelectTrigger>

                    <SelectContent>
                        {sources.map((source) => (
                            <SelectItem key={source.value} value={source.value}>
                                {source.label}
                            </SelectItem>
                        ))}
                    </SelectContent>
                </Select>
            </div>

            {showStatus && (
                <div className="flex flex-col space-y-2">
                    <Label>Status</Label>

                    <ComboBox items={jobStatusOptions} onChange={handleStatusChange} value={filterStatus} />
                </div>
            )}

            <div className="flex flex-col space-y-2">
                <Label>Start date</Label>

                <DatePicker onChange={handleStartDateChange} value={filterStartDate} />
            </div>

            <div className="flex flex-col space-y-2">
                <Label>End date</Label>

                <DatePicker onChange={handleEndDateChange} value={filterEndDate} />
            </div>

            <div className="flex flex-col space-y-2">
                <Label>Project</Label>

                <ComboBox
                    emptyMessage={!projects ? 'Loading...' : 'No item found.'}
                    items={[
                        ANY_FILTER_OPTION,
                        ...(projects?.map((project) => ({
                            label: <ProjectLabel project={project} />,
                            value: project.id,
                        })) ?? []),
                    ]}
                    onChange={handleProjectChange}
                    onOpen={() => setFiltersInteracted(true)}
                    value={filterProjectId}
                />
            </div>

            {(filterSource === GetWorkflowExecutionsPageSourceEnum.Any ||
                filterSource === GetWorkflowExecutionsPageSourceEnum.ProjectDeployment) && (
                <div className="flex flex-col space-y-2">
                    <Label>Deployment</Label>

                    <ComboBox
                        emptyMessage={!projectDeployments ? 'Loading...' : 'No item found.'}
                        items={[
                            ANY_FILTER_OPTION,
                            ...(projectDeployments?.map((projectDeployment) => ({
                                label: (
                                    <span className="flex items-center">
                                        <span className="mr-1">{getProjectDeploymentLabel(projectDeployment)}</span>

                                        <span className="text-xs text-content-neutral-secondary">
                                            {projectDeployment?.tags?.map((tag) => tag.name).join(', ')}
                                        </span>
                                    </span>
                                ),
                                value: projectDeployment.id,
                            })) ?? []),
                        ]}
                        onChange={handleProjectDeploymentChange}
                        onOpen={() => setFiltersInteracted(true)}
                        value={filterProjectDeploymentId}
                    />
                </div>
            )}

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
                    onChange={handleWorkflowChange}
                    value={filterWorkflowId}
                />
            </div>
        </>
    );
};

export default WorkflowExecutionsFilterFields;

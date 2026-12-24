import {GetWorkflowExecutionsPageJobStatusEnum} from '@/shared/middleware/automation/workflow/execution';

const JOB_STATUSES = [
    GetWorkflowExecutionsPageJobStatusEnum.Started,
    GetWorkflowExecutionsPageJobStatusEnum.Completed,
    GetWorkflowExecutionsPageJobStatusEnum.Created,
    GetWorkflowExecutionsPageJobStatusEnum.Waiting,
    GetWorkflowExecutionsPageJobStatusEnum.Stopped,
    GetWorkflowExecutionsPageJobStatusEnum.Failed,
    GetWorkflowExecutionsPageJobStatusEnum.PaymentRequired,
];

export const WORKFLOW_EXECUTIONS_JOB_STATUS_OPTIONS = [
    {label: 'Any', value: ''},
    ...JOB_STATUSES.map((jobStatus) => ({label: jobStatus as string, value: jobStatus as string})),
];

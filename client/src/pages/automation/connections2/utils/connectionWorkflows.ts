import {type ConnectionWorkflowI} from '@/shared/components/connection/ConnectionWorkflowList';

/**
 * One use of a connection by a workflow. The API lists a workflow once per use: once for each deployed version and once
 * for the editor's test runs. Every use of the same workflow shares a `workflowKey`, so counts can be of workflows.
 */
export interface ConnectionWorkflowUsageI extends ConnectionWorkflowI {
    workflowKey: string;
}

export const getWorkflowKey = (projectId: string, workflowName: string, workflowUuid?: string | null) =>
    `${projectId}:${workflowUuid || workflowName}`;

/** How many different workflows the uses belong to. */
export const countDistinctWorkflows = (connectionWorkflowUsages: ConnectionWorkflowUsageI[]) =>
    new Set(connectionWorkflowUsages.map((connectionWorkflowUsage) => connectionWorkflowUsage.workflowKey)).size;

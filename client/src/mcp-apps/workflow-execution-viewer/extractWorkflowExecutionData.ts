import {toOptionalString, toRecord} from '../shared/toRecord';

export interface TaskExecutionDataI {
    endDate?: string;
    error?: string;
    executionTime?: number;
    input?: unknown;
    name?: string;
    output?: unknown;
    startDate?: string;
    status?: string;
    type?: string;
}

export interface TriggerExecutionDataI {
    error?: string;
    output?: unknown;
    status?: string;
    type?: string;
}

export interface WorkflowExecutionDataI {
    endDate?: string;
    error?: string;
    id?: number;
    projectName?: string;
    startDate?: string;
    status?: string;
    taskExecutions: TaskExecutionDataI[];
    trigger?: TriggerExecutionDataI;
    workflowLabel?: string;
}

function toTaskExecution(record: Record<string, unknown>): TaskExecutionDataI {
    return {
        endDate: toOptionalString(record.endDate),
        error: toOptionalString(record.error),
        executionTime: typeof record.executionTime === 'number' ? record.executionTime : undefined,
        input: record.input ?? undefined,
        name: toOptionalString(record.name),
        output: record.output ?? undefined,
        startDate: toOptionalString(record.startDate),
        status: toOptionalString(record.status),
        type: toOptionalString(record.type),
    };
}

export function extractWorkflowExecutionData(structuredContent: unknown): WorkflowExecutionDataI | undefined {
    const content = toRecord(structuredContent);

    if (!content || !Array.isArray(content.taskExecutions)) {
        return undefined;
    }

    const trigger = toRecord(content.trigger);

    return {
        endDate: toOptionalString(content.endDate),
        error: toOptionalString(content.error),
        id: typeof content.id === 'number' ? content.id : undefined,
        projectName: toOptionalString(content.projectName),
        startDate: toOptionalString(content.startDate),
        status: toOptionalString(content.status),
        taskExecutions: content.taskExecutions
            .map(toRecord)
            .filter((record): record is Record<string, unknown> => record !== undefined)
            .map(toTaskExecution),
        trigger: trigger
            ? {
                  error: toOptionalString(trigger.error),
                  output: trigger.output ?? undefined,
                  status: toOptionalString(trigger.status),
                  type: toOptionalString(trigger.type),
              }
            : undefined,
        workflowLabel: toOptionalString(content.workflowLabel),
    };
}

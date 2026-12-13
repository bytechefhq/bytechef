import {WorkflowExecutionDataI} from '../extractWorkflowExecutionData';

export const SAMPLE_WORKFLOW_EXECUTION: WorkflowExecutionDataI = {
    endDate: '2026-12-01T10:00:04.000Z',
    error: 'Task getUser failed',
    id: 1024,
    projectName: 'Lead Routing',
    startDate: '2026-12-01T10:00:00.000Z',
    status: 'FAILED',
    taskExecutions: [
        {
            endDate: '2026-12-01T10:00:01.000Z',
            executionTime: 1000,
            input: {score: 72},
            name: 'Check score',
            output: true,
            startDate: '2026-12-01T10:00:00.000Z',
            status: 'COMPLETED',
            type: 'condition/v1',
        },
        {
            endDate: '2026-12-01T10:00:04.000Z',
            error: '404 Not Found',
            executionTime: 3000,
            input: {url: 'https://api.example.com/users/42'},
            name: 'Get user',
            startDate: '2026-12-01T10:00:01.000Z',
            status: 'FAILED',
            type: 'httpClient/v1/get',
        },
    ],
    trigger: {output: {leadId: 42}, status: 'COMPLETED', type: 'webhook/v1/autoRespondWithHTTP200'},
    workflowLabel: 'Route new leads',
};

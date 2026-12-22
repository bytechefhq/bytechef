import {WorkflowTestApi} from '@/shared/middleware/platform/workflow/test';
import {clearTestRunStops, createTestRunStop} from '@/shared/util/createTestRunStop';

const workflowTestApi = new WorkflowTestApi();

export const clearWorkflowTestRunStops = clearTestRunStops;

export const stopWorkflowTestRun = createTestRunStop((jobId) =>
    workflowTestApi.stopWorkflowTest({jobId}, {keepalive: true})
);

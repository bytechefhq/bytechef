import {WorkflowTestApi} from '@/shared/middleware/platform/workflow/test';

const stopRequests = new Map<string, Promise<void>>();

const workflowTestApi = new WorkflowTestApi();

export function clearWorkflowTestRunStops() {
    stopRequests.clear();
}

export function stopWorkflowTestRun(jobId: string): Promise<void> {
    const sentStopRequest = stopRequests.get(jobId);

    if (sentStopRequest) {
        return sentStopRequest;
    }

    const stopRequest = workflowTestApi.stopWorkflowTest({jobId}, {keepalive: true});

    stopRequests.set(jobId, stopRequest);

    stopRequest.catch(() => stopRequests.delete(jobId));

    return stopRequest;
}

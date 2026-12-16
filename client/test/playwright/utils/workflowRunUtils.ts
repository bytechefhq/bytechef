import {type Page, expect} from '@playwright/test';

import {readXsrfToken} from './aiHubUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from './apiUtils';
import {CHAT_STREAM_TIMEOUT, parseSseEvents} from './sseUtils';

interface EditorRunTaskExecutionI {
    output?: unknown;
    workflowTask?: {name?: string};
}

export async function runWorkflowInEditor(page: Page, workflowId: string): Promise<Record<string, unknown>> {
    const response = await page.request.post(`/api/platform/internal/workflows/${workflowId}/tests`, {
        data: {},
        headers: {Accept: 'text/event-stream', 'X-XSRF-TOKEN': await readXsrfToken(page)},
        params: {environmentId: DEVELOPMENT_ENVIRONMENT_ID},
        timeout: CHAT_STREAM_TIMEOUT,
    });

    const streamBody = await response.text();

    const resultEvent = parseSseEvents(streamBody).find((sseEvent) => sseEvent.event === 'result');

    expect(resultEvent, streamBody).toBeDefined();

    const {job} = JSON.parse(resultEvent!.data) as {job: {taskExecutions?: EditorRunTaskExecutionI[]}};

    return Object.fromEntries(
        (job.taskExecutions ?? []).map((taskExecution) => [
            String(taskExecution.workflowTask?.name),
            taskExecution.output,
        ])
    );
}

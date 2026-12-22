import {BASE_PATH, ResponseError} from '@/shared/middleware/platform/workflow/test';
import {createTestRunStop} from '@/shared/util/createTestRunStop';

export const AI_AGENT_TESTS_URL = `${BASE_PATH}/ai-agent-tests`;

export const stopAiAgentTestRun = createTestRunStop('aiAgent', async (testId) => {
    const response = await fetch(`${AI_AGENT_TESTS_URL}/${encodeURIComponent(testId)}/stop`, {
        keepalive: true,
        method: 'POST',
    });

    if (!response.ok) {
        throw new ResponseError(response, `HTTP ${response.status}`);
    }
});

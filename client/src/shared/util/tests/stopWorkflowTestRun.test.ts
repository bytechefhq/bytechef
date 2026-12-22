import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {clearWorkflowTestRunStops, stopWorkflowTestRun} from '../stopWorkflowTestRun';

const getStopUrl = (jobId: string) => `${BASE_PATH}/workflow-tests/${jobId}/stop`;

describe('stopWorkflowTestRun', () => {
    let server: ReturnType<typeof createTestRunServer>;

    beforeEach(() => {
        clearWorkflowTestRunStops();

        server = createTestRunServer();

        vi.stubGlobal('fetch', vi.fn(server.fetch));
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('sends one request per run, also after the first one was answered', async () => {
        await Promise.all([stopWorkflowTestRun('1'), stopWorkflowTestRun('1')]);
        await stopWorkflowTestRun('1');
        await stopWorkflowTestRun('2');

        expect(server.stoppedUrls).toEqual([getStopUrl('1'), getStopUrl('2')]);
    });

    it('outlives the page', async () => {
        await stopWorkflowTestRun('1');

        expect(vi.mocked(fetch).mock.lastCall![1]).toMatchObject({keepalive: true});
    });

    it('can be sent again after a failed request', async () => {
        server.failStops(500);

        await expect(stopWorkflowTestRun('1')).rejects.toThrow();
        await expect(stopWorkflowTestRun('1')).rejects.toThrow();

        expect(server.stoppedUrls).toEqual([getStopUrl('1'), getStopUrl('1')]);
    });
});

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

    describe('when the request fails', () => {
        const stop = (jobId = '1') => {
            const outcome = vi.fn();

            void stopWorkflowTestRun(jobId).then(
                () => outcome('stopped'),
                () => outcome('failed')
            );

            return outcome;
        };

        beforeEach(() => {
            vi.useFakeTimers();
        });

        afterEach(() => {
            vi.useRealTimers();
        });

        it.each([
            ['gets no answer', new TypeError('Failed to fetch')],
            ['is answered with a server error', 503],
        ])('repeats a request that %s after growing pauses', async (_, failure) => {
            server.failStops(failure);

            const outcome = stop();

            const attempts: number[] = [];

            for (const pause of [0, 999, 1, 1999, 1, 3999, 1, 60000]) {
                await vi.advanceTimersByTimeAsync(pause);

                attempts.push(server.stoppedUrls.length);
            }

            expect(attempts).toEqual([1, 1, 2, 2, 3, 3, 4, 4]);
            expect(outcome).toHaveBeenCalledExactlyOnceWith('failed');
        });

        it('ends with the first attempt that succeeds', async () => {
            server.failStops(503, 2);

            const outcome = stop();

            await vi.advanceTimersByTimeAsync(60000);

            expect(server.stoppedUrls).toHaveLength(3);
            expect(outcome).toHaveBeenCalledExactlyOnceWith('stopped');
        });

        it.each([400, 403, 404])('does not repeat a request that is refused with %s', async (status) => {
            server.failStops(status);

            const outcome = stop();

            await vi.advanceTimersByTimeAsync(60000);

            expect(server.stoppedUrls).toHaveLength(1);
            expect(outcome).toHaveBeenCalledExactlyOnceWith('failed');
        });

        it('shares the attempts between the callers of one run', async () => {
            server.failStops(503, 1);

            const firstOutcome = stop();

            await vi.advanceTimersByTimeAsync(500);

            const secondOutcome = stop();

            await vi.advanceTimersByTimeAsync(60000);

            expect(server.stoppedUrls).toHaveLength(2);
            expect(firstOutcome).toHaveBeenCalledExactlyOnceWith('stopped');
            expect(secondOutcome).toHaveBeenCalledExactlyOnceWith('stopped');
        });

        it('can be sent again after the last attempt', async () => {
            server.failStops(503, 4);

            stop();

            await vi.advanceTimersByTimeAsync(60000);

            const outcome = stop();

            await vi.advanceTimersByTimeAsync(0);

            expect(server.stoppedUrls).toHaveLength(5);
            expect(outcome).toHaveBeenCalledExactlyOnceWith('stopped');
        });
    });
});

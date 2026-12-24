import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {clearTestRunStops} from '@/shared/util/createTestRunStop';
import {toast} from 'sonner';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {resendTestRunStops} from '../resendTestRunStops';
import {stopAiAgentTestRun} from '../stopAiAgentTestRun';
import {stopWorkflowTestRun} from '../stopWorkflowTestRun';

vi.mock('sonner', () => ({toast: {error: vi.fn()}}));

const RUNS: [string, (runId: string) => Promise<void>, string, string][] = [
    ['workflow test', stopWorkflowTestRun, 'bytechef.test-run-stop.workflow:1', `${BASE_PATH}/workflow-tests/1/stop`],
    ['Playground', stopAiAgentTestRun, 'bytechef.test-run-stop.aiAgent:1', `${BASE_PATH}/ai-agent-tests/1/stop`],
];

const MINUTE_MILLIS = 60 * 1000;

const getRecordKeys = () => Object.keys(localStorage).filter((key) => key.startsWith('bytechef.test-run-stop.'));

describe('resendTestRunStops', () => {
    let server: ReturnType<typeof createTestRunServer>;

    const flush = (millis = 0) => vi.advanceTimersByTimeAsync(millis);

    const stopAndReload = async (stop: (runId: string) => Promise<void>) => {
        server.failStops(new TypeError('Failed to fetch'), 1);

        stop('1').catch(() => undefined);

        await flush();

        const records = getRecordKeys().map((key) => [key, localStorage.getItem(key)!]);

        vi.clearAllTimers();
        clearTestRunStops();
        server.stoppedUrls.length = 0;

        records.forEach(([key, value]) => localStorage.setItem(key, value));
    };

    beforeEach(() => {
        vi.useFakeTimers();
        vi.spyOn(console, 'error').mockImplementation(() => undefined);

        localStorage.clear();
        clearTestRunStops();

        server = createTestRunServer();

        vi.stubGlobal('fetch', vi.fn(server.fetch));
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.unstubAllGlobals();
        vi.restoreAllMocks();
        vi.clearAllMocks();
    });

    describe.each(RUNS)('for a %s run', (_, stop, recordKey, stopUrl) => {
        it('records the stop before its request and forgets it once it is answered', async () => {
            let recordAtRequest: string | null = null;

            vi.stubGlobal(
                'fetch',
                vi.fn(async () => {
                    recordAtRequest = localStorage.getItem(recordKey);

                    return new Response(null, {status: 200});
                })
            );

            await stop('1');

            expect(recordAtRequest).toBe(String(Date.now()));
            expect(getRecordKeys()).toEqual([]);
        });

        it('sends a recorded stop again', async () => {
            await stopAndReload(stop);

            resendTestRunStops();
            resendTestRunStops();

            await flush();

            expect(server.stoppedUrls).toEqual([stopUrl]);
            expect(getRecordKeys()).toEqual([]);
            expect(toast.error).not.toHaveBeenCalled();
        });

        it('forgets the stop and shows one toast after the last failed attempt', async () => {
            await stopAndReload(stop);

            server.failStops(503);

            resendTestRunStops();
            resendTestRunStops();

            await flush(MINUTE_MILLIS);

            expect(server.stoppedUrls).toEqual(Array(4).fill(stopUrl));
            expect(getRecordKeys()).toEqual([]);
            expect(toast.error).toHaveBeenCalledOnce();
        });

        it('keeps the stop without a toast when the session has ended', async () => {
            await stopAndReload(stop);

            const recordedAt = localStorage.getItem(recordKey);

            await flush(MINUTE_MILLIS);

            server.failStops(401, 1);

            resendTestRunStops();

            await flush();

            expect(server.stoppedUrls).toEqual([stopUrl]);
            expect(recordedAt).not.toBeNull();
            expect(localStorage.getItem(recordKey)).toBe(recordedAt);
            expect(toast.error).not.toHaveBeenCalled();

            resendTestRunStops();

            await flush();

            expect(server.stoppedUrls).toEqual([stopUrl, stopUrl]);
            expect(getRecordKeys()).toEqual([]);
        });

        it('forgets the stop when it is refused', async () => {
            await stopAndReload(stop);

            server.failStops(403, 1);

            resendTestRunStops();

            await flush();

            expect(server.stoppedUrls).toEqual([stopUrl]);
            expect(getRecordKeys()).toEqual([]);
        });
    });

    it.each([
        ['is older than 15 minutes', 'workflow:1', () => String(Date.now() - 15 * MINUTE_MILLIS - 1)],
        ['has no time', 'workflow:1', () => 'yesterday'],
        ['has an unknown endpoint', 'other:1', () => String(Date.now())],
    ])('drops a record without a request when it %s', async (_, record, getValue) => {
        localStorage.setItem(`bytechef.test-run-stop.${record}`, getValue());

        resendTestRunStops();

        await flush();

        expect(server.stoppedUrls).toEqual([]);
        expect(getRecordKeys()).toEqual([]);
    });

    it('stops a run although the storage is blocked', async () => {
        vi.stubGlobal('localStorage', {
            getItem: () => {
                throw new DOMException('Blocked', 'SecurityError');
            },
            removeItem: () => {
                throw new DOMException('Blocked', 'SecurityError');
            },
            setItem: () => {
                throw new DOMException('Blocked', 'SecurityError');
            },
        });

        await expect(stopWorkflowTestRun('1')).resolves.toBeUndefined();

        expect(server.stoppedUrls).toHaveLength(1);

        vi.stubGlobal(
            'localStorage',
            new Proxy(
                {},
                {
                    ownKeys: () => {
                        throw new DOMException('Blocked', 'SecurityError');
                    },
                }
            )
        );

        expect(resendTestRunStops).not.toThrow();
    });
});

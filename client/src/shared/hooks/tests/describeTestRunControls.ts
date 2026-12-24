import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {act, cleanup, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {createTestRunServer} from './createTestRunServer';

interface RunControlsI {
    handleRunClick: () => void;
    handleStopClick: () => void;
    workflowIsRunning?: boolean;
}

interface RenderedRunControlsI {
    result: {current: RunControlsI};
    unmount: () => void;
}

const FIRST_JOB_ID = '9007199254740993';
const PERSISTED_JOB_ID_KEY = 'bytechef.workflow-test-run.workflow-1:1';
const SECOND_JOB_ID = '9007199254740995';

const SWITCHES: [string, string, () => void][] = [
    [
        'workflow',
        'bytechef.workflow-test-run.workflow-2:1',
        () => useWorkflowDataStore.setState({workflow: {id: 'workflow-2', nodeNames: []}}),
    ],
    [
        'environment',
        'bytechef.workflow-test-run.workflow-1:2',
        () => environmentStore.setState({currentEnvironmentId: 2}),
    ],
];

const switchBack = () => {
    environmentStore.setState({currentEnvironmentId: 1});
    useWorkflowDataStore.setState({workflow: {id: 'workflow-1', nodeNames: []}});
};

const getAttachUrl = (jobId: string) => `${BASE_PATH}/workflow-tests/${jobId}/attach`;
const getStopUrl = (jobId: string) => `${BASE_PATH}/workflow-tests/${jobId}/stop`;

export const describeTestRunControls = (renderRunControls: () => RenderedRunControlsI) =>
    describe('test run controls', () => {
        let server: ReturnType<typeof createTestRunServer>;

        const clickRun = ({result}: RenderedRunControlsI) => act(async () => result.current.handleRunClick());

        const clickStop = ({result}: RenderedRunControlsI) => act(async () => result.current.handleStopClick());

        const isRunning = ({result}: RenderedRunControlsI) =>
            result.current.workflowIsRunning ?? useWorkflowEditorStore.getState().workflowIsRunning;

        beforeEach(() => {
            clearWorkflowTestRunStops();
            localStorage.clear();

            environmentStore.setState({currentEnvironmentId: 1});
            useWorkflowDataStore.setState({workflow: {id: 'workflow-1', nodeNames: []}});
            useWorkflowEditorStore.setState({
                workflowIsRunning: false,
                workflowTestExecution: undefined,
                workflowTestNodeStates: {},
            });

            server = createTestRunServer();

            vi.stubGlobal('fetch', vi.fn(server.fetch));
        });

        afterEach(() => {
            vi.unstubAllGlobals();
        });

        it.each([
            ['result', {job: {status: 'COMPLETED'}}],
            ['error', 'Aborted'],
        ])('Stop before the start stops the run once its id is known and shows no %s', async (event, data) => {
            const runControls = renderRunControls();

            await clickRun(runControls);

            expect(isRunning(runControls)).toBe(true);

            await clickStop(runControls);

            expect(isRunning(runControls)).toBe(false);
            expect(server.stoppedUrls).toEqual([]);

            await act(async () => {
                server.send('start', {jobId: FIRST_JOB_ID});
                server.send(event, data);
            });

            await waitFor(() => expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]));
            expect(server.streamRequests[0].disconnected).toBe(true);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
            expect(isRunning(runControls)).toBe(false);
            expect(useWorkflowEditorStore.getState()).toMatchObject({
                workflowTestExecution: undefined,
                workflowTestNodeStates: {},
            });
        });

        it('Stop before the start leaves the next run alone', async () => {
            const runControls = renderRunControls();

            await clickRun(runControls);
            await clickStop(runControls);
            await clickRun(runControls);

            expect(server.streamRequests).toHaveLength(2);

            await act(async () => {
                server.send('start', {jobId: SECOND_JOB_ID}, 1);
                server.send('start', {jobId: FIRST_JOB_ID}, 0);
            });

            await waitFor(() => expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]));
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(SECOND_JOB_ID);
            expect(isRunning(runControls)).toBe(true);

            await clickStop(runControls);

            await waitFor(() =>
                expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID), getStopUrl(SECOND_JOB_ID)])
            );
            await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull());
            expect(isRunning(runControls)).toBe(false);
        });

        it('a late answer to Stop leaves the id of the next run alone', async () => {
            const runControls = renderRunControls();

            await clickRun(runControls);
            await act(async () => server.send('start', {jobId: FIRST_JOB_ID}));
            await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID));

            server.holdStops();

            await clickStop(runControls);
            await clickRun(runControls);
            await act(async () => server.send('start', {jobId: SECOND_JOB_ID}));
            await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(SECOND_JOB_ID));

            await act(async () => server.releaseStops());

            expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(SECOND_JOB_ID);

            await clickStop(runControls);

            expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID), getStopUrl(SECOND_JOB_ID)]);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
        });

        it.each(SWITCHES)(
            'switching the %s before the start stops the run once its id is known',
            async (_, nextJobIdKey, switchTo) => {
                const runControls = renderRunControls();

                await clickRun(runControls);
                await act(async () => switchTo());

                expect(isRunning(runControls)).toBe(false);

                await act(async () => {
                    server.send('start', {jobId: FIRST_JOB_ID});
                    server.send('result', {job: {status: 'COMPLETED'}});
                });

                await waitFor(() => expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]));
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
                expect(localStorage.getItem(nextJobIdKey)).toBeNull();
                expect(useWorkflowEditorStore.getState()).toMatchObject({
                    workflowTestExecution: undefined,
                    workflowTestNodeStates: {},
                });
            }
        );

        it.each(SWITCHES)(
            'switching the %s attaches to the run that works there',
            async (_, nextJobIdKey, switchTo) => {
                localStorage.setItem(nextJobIdKey, SECOND_JOB_ID);

                const runControls = renderRunControls();

                await clickRun(runControls);
                await act(async () => switchTo());

                expect(server.streamRequests).toHaveLength(2);
                expect(server.streamRequests[1].url).toBe(`${BASE_PATH}/workflow-tests/${SECOND_JOB_ID}/attach`);
                expect(isRunning(runControls)).toBe(true);

                await act(async () => server.send('start', {jobId: FIRST_JOB_ID}, 0));

                await waitFor(() => expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]));
                expect(server.streamRequests[1].disconnected).toBeUndefined();
                expect(localStorage.getItem(nextJobIdKey)).toBe(SECOND_JOB_ID);
                expect(isRunning(runControls)).toBe(true);
            }
        );

        it.each(SWITCHES)('switching the %s stops a run that has started once', async (_, key, switchTo) => {
            const runControls = renderRunControls();

            await clickRun(runControls);
            await act(async () => server.send('start', {jobId: FIRST_JOB_ID}));
            await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID));

            await act(async () => switchTo());

            expect(server.streamRequests[0].disconnected).toBe(true);
            expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
            expect(localStorage.getItem(key)).toBeNull();
            expect(isRunning(runControls)).toBe(false);
        });

        it.each(SWITCHES)('switching the %s stops a run that the page attached to once', async (_, key, switchTo) => {
            localStorage.setItem(PERSISTED_JOB_ID_KEY, FIRST_JOB_ID);

            const runControls = renderRunControls();

            await waitFor(() => expect(server.streamRequests).toHaveLength(1));
            await act(async () => switchTo());

            expect(server.streamRequests[0].disconnected).toBe(true);
            expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
            expect(isRunning(runControls)).toBe(false);
        });

        it('Run stops a run that is still being attached once', async () => {
            localStorage.setItem(PERSISTED_JOB_ID_KEY, FIRST_JOB_ID);
            server.holdNextStream();

            const runControls = renderRunControls();

            await waitFor(() => expect(server.streamRequests).toHaveLength(1));
            await clickRun(runControls);

            expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]);
            expect(server.streamRequests).toHaveLength(2);
        });

        it('leaving before the start stops the run once its id is known', async () => {
            const runControls = renderRunControls();

            await clickRun(runControls);

            runControls.unmount();

            await act(async () => server.send('start', {jobId: FIRST_JOB_ID}));

            await waitFor(() => expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]));
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
        });

        it('leaving does not stop a run that the page attached to after a reload', async () => {
            localStorage.setItem(PERSISTED_JOB_ID_KEY, FIRST_JOB_ID);

            const runControls = renderRunControls();

            await waitFor(() => expect(server.streamRequests).toHaveLength(1));
            expect(server.streamRequests[0].url).toBe(`${BASE_PATH}/workflow-tests/${FIRST_JOB_ID}/attach`);

            runControls.unmount();

            await waitFor(() => expect(server.streamRequests[0].disconnected).toBe(true));
            expect(server.stoppedUrls).toEqual([]);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID);
        });

        describe('when every attempt of Stop fails', () => {
            const failStop = async (runControls: RenderedRunControlsI, whileRepeating?: () => Promise<void> | void) => {
                vi.useFakeTimers();

                await clickStop(runControls);

                expect(isRunning(runControls)).toBe(false);

                await whileRepeating?.();
                await act(async () => vi.advanceTimersByTimeAsync(60000));

                vi.useRealTimers();
            };

            const startRun = async () => {
                const runControls = renderRunControls();

                await clickRun(runControls);
                await act(async () => server.send('start', {jobId: FIRST_JOB_ID}));
                await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID));

                server.failStops(503, 4);

                return runControls;
            };

            beforeEach(() => {
                vi.spyOn(console, 'error').mockImplementation(() => undefined);
            });

            afterEach(async () => {
                vi.useRealTimers();

                await act(async () => cleanup());

                vi.mocked(console.error).mockRestore();
            });

            it('gets the run back and can stop it', async () => {
                const runControls = await startRun();

                await failStop(runControls);

                expect(server.stoppedUrls).toHaveLength(4);
                expect(isRunning(runControls)).toBe(true);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID);
                expect(server.streamRequests.at(-1)!.url).toBe(getAttachUrl(FIRST_JOB_ID));

                await clickStop(runControls);

                expect(server.stoppedUrls).toHaveLength(5);
                expect(isRunning(runControls)).toBe(false);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
            });

            it('shows the end of the run that it got back', async () => {
                const runControls = await startRun();

                await failStop(runControls);
                await act(async () => server.send('result', {job: {status: 'COMPLETED'}}));

                await waitFor(() => expect(isRunning(runControls)).toBe(false));
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
            });

            it('keeps a working Stop when the server cannot be reached for the attach either', async () => {
                const runControls = await startRun();

                server.breakNextStream();

                await failStop(runControls);

                expect(server.streamRequests).toHaveLength(2);
                expect(isRunning(runControls)).toBe(true);

                await clickStop(runControls);

                expect(server.stoppedUrls).toHaveLength(5);
                expect(isRunning(runControls)).toBe(false);
            });

            it('gets a run back that was stopped before its start', async () => {
                const runControls = renderRunControls();

                server.failStops(503, 4);

                await clickRun(runControls);
                await failStop(runControls, () => act(async () => server.send('start', {jobId: FIRST_JOB_ID})));

                expect(server.stoppedUrls).toHaveLength(4);
                expect(isRunning(runControls)).toBe(true);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID);
            });

            it.each([
                ['has started', true],
                ['has not reported its start', false],
            ])('leaves a newer run alone that %s', async (_, started) => {
                const runControls = await startRun();

                await failStop(runControls, async () => {
                    await clickRun(runControls);

                    if (started) {
                        await act(async () => server.send('start', {jobId: SECOND_JOB_ID}));
                    }
                });

                expect(server.stoppedUrls).toEqual(Array(4).fill(getStopUrl(FIRST_JOB_ID)));
                expect(server.streamRequests).toHaveLength(2);
                expect(server.streamRequests[1].disconnected).toBeUndefined();
                expect(isRunning(runControls)).toBe(true);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(started ? SECOND_JOB_ID : null);
            });

            it.each(SWITCHES)(
                'keeps the id for the next visit when the %s has changed',
                async (_, nextJobIdKey, switchTo) => {
                    const runControls = await startRun();

                    await failStop(runControls, () => act(async () => switchTo()));

                    expect(isRunning(runControls)).toBe(false);
                    expect(server.streamRequests).toHaveLength(1);
                    expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID);
                    expect(localStorage.getItem(nextJobIdKey)).toBeNull();
                }
            );

            it.each(SWITCHES)(
                'only keeps the id when the %s has changed and is changed back',
                async (_, nextJobIdKey, switchTo) => {
                    const runControls = await startRun();

                    vi.useFakeTimers();

                    await act(async () => switchTo());
                    await act(async () => switchBack());
                    await act(async () => vi.advanceTimersByTimeAsync(60000));

                    expect(server.stoppedUrls).toHaveLength(4);

                    expect(isRunning(runControls)).toBe(false);
                    expect(server.streamRequests).toHaveLength(1);
                    expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID);
                    expect(localStorage.getItem(nextJobIdKey)).toBeNull();
                }
            );

            it.each(SWITCHES)(
                'keeps the id although a run of another %s has started meanwhile',
                async (_, nextJobIdKey, switchTo) => {
                    const runControls = await startRun();

                    server.failStops(503);

                    vi.useFakeTimers();

                    await act(async () => switchTo());
                    await clickRun(runControls);
                    await act(async () => server.send('start', {jobId: SECOND_JOB_ID}));
                    await act(async () => switchBack());
                    await act(async () => vi.advanceTimersByTimeAsync(60000));

                    expect(isRunning(runControls)).toBe(false);
                    expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID);
                    expect(localStorage.getItem(nextJobIdKey)).toBe(SECOND_JOB_ID);
                }
            );

            it('stops the run before the next one when the page was opened again before the last attempt', async () => {
                const runControls = await startRun();

                let reopenedRunControls = runControls;

                await failStop(runControls, () => {
                    runControls.unmount();

                    reopenedRunControls = renderRunControls();
                });

                expect(server.stoppedUrls).toHaveLength(4);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID);

                await clickRun(reopenedRunControls);

                expect(server.stoppedUrls).toEqual(Array(5).fill(getStopUrl(FIRST_JOB_ID)));
                expect(server.streamRequests).toHaveLength(2);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
            });

            it('stops the run and does not show it after a reload before the last attempt', async () => {
                const runControls = await startRun();

                vi.useFakeTimers();

                await clickStop(runControls);

                expect(server.stoppedUrls).toHaveLength(1);

                runControls.unmount();
                vi.clearAllTimers();
                vi.useRealTimers();
                vi.resetModules();
                server.failStops(503, 0);

                const {resendTestRunStops} = await import('@/shared/util/resendTestRunStops');

                const reloadedRunControls = renderRunControls();

                await act(async () => resendTestRunStops());

                await waitFor(() => expect(server.stoppedUrls).toEqual(Array(2).fill(getStopUrl(FIRST_JOB_ID))));
                expect(isRunning(reloadedRunControls)).toBe(false);
                expect(server.streamRequests).toHaveLength(1);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
            });

            it('keeps the id for the next visit when the page was left', async () => {
                const runControls = await startRun();

                await failStop(runControls, () => runControls.unmount());

                expect(server.stoppedUrls).toHaveLength(4);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID);
                expect(server.streamRequests).toHaveLength(1);
            });
        });
    });

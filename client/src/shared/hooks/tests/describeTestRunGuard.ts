import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {environmentStore, useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {act, cleanup, renderHook, waitFor} from '@testing-library/react';
import {RefObject} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';
import {Mock, afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useWorkflowTestRunGuard} from '../useWorkflowTestRunGuard';
import {createTestRunServer} from './createTestRunServer';

interface BlockerI {
    proceed: Mock;
    reset: Mock;
    state: string;
}

type UseHeaderType = (bottomResizablePanelRef: RefObject<PanelImperativeHandle | null>) => {
    handleRunClick: () => void;
};

const JOB_ID = '9007199254740997';
const NEXT_JOB_ID = '9007199254740999';
const PERSISTED_JOB_ID_KEY = 'bytechef.workflow-test-run.workflow-1:1';
const NEXT_PERSISTED_JOB_ID_KEY = 'bytechef.workflow-test-run.workflow-2:1';
const STOP_URL = `${BASE_PATH}/workflow-tests/${JOB_ID}/stop`;

const LATE_EVENTS: [string, unknown][] = [
    ['result', {job: {id: JOB_ID, status: 'COMPLETED', taskExecutions: []}}],
    ['progress', {job: {id: JOB_ID, status: 'STARTED', taskExecutions: []}}],
    ['task_started', {name: 'task_1'}],
    ['error', 'Aborted'],
];

const getPersistedRunKeys = () =>
    Object.keys(localStorage).filter((key) => key.startsWith('bytechef.workflow-test-run.'));

export const describeTestRunGuard = (useHeader: UseHeaderType, blocker: BlockerI) =>
    describe('on a page that guards the running test run', () => {
        const resize = vi.fn();

        const bottomResizablePanelRef = {
            current: {getSize: () => ({asPercentage: 0, inPixels: 0}), resize} as unknown as PanelImperativeHandle,
        };

        let server: ReturnType<typeof createTestRunServer>;

        const renderPage = () =>
            renderHook(
                () => ({
                    guard: useWorkflowTestRunGuard(
                        useWorkflowDataStore((state) => state.workflow.id),
                        useEnvironmentStore((state) => state.currentEnvironmentId)
                    ),
                    header: useHeader(bottomResizablePanelRef),
                }),
                {wrapper: createTestQueryClientWrapper()}
            );

        const startRun = () => act(async () => server.send('start', {jobId: JOB_ID}));

        const renderPageWithRun = async (started: boolean) => {
            const page = renderPage();

            await act(async () => page.result.current.header.handleRunClick());

            if (started) {
                await startRun();
            }

            return page;
        };

        const openLeaveDialog = ({rerender, result}: ReturnType<typeof renderPage>) => {
            blocker.state = 'blocked';

            rerender();

            expect(result.current.guard.showLeaveDialog).toBe(true);
        };

        const changeRoute = () => {
            blocker.state = 'unblocked';

            useWorkflowEditorStore.getState().setWorkflowTestExecution(undefined);
            useWorkflowEditorStore.getState().resetWorkflowTestNodeStates(undefined);

            resize.mockClear();
        };

        const confirmLeave = async (page: ReturnType<typeof renderPage>) => {
            openLeaveDialog(page);

            await act(async () => page.result.current.guard.confirmLeave());

            expect(blocker.proceed).toHaveBeenCalledOnce();

            act(changeRoute);
        };

        const loadNextWorkflow = () =>
            act(async () => useWorkflowDataStore.setState({workflow: {id: 'workflow-2', nodeNames: []}}));

        const expectNothingShown = () => {
            expect(useWorkflowEditorStore.getState()).toMatchObject({
                workflowIsRunning: false,
                workflowTestExecution: undefined,
                workflowTestNodeStates: {},
            });
            expect(getPersistedRunKeys()).toEqual([]);
            expect(resize).not.toHaveBeenCalled();
        };

        beforeEach(() => {
            clearWorkflowTestRunStops();
            localStorage.clear();

            blocker.proceed.mockClear();
            blocker.reset.mockClear();
            blocker.state = 'unblocked';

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

        afterEach(async () => {
            vi.useRealTimers();

            await act(async () => cleanup());

            vi.unstubAllGlobals();
            vi.restoreAllMocks();
        });

        describe.each([
            ['has started', true],
            ['has not started', false],
        ])('when the left run %s', (_, started) => {
            it.each(LATE_EVENTS)('shows no late %s and stops the run once', async (event, data) => {
                const page = await renderPageWithRun(started);

                await confirmLeave(page);

                await act(async () => {
                    if (!started) {
                        server.send('start', {jobId: JOB_ID});
                    }

                    server.send(event, data);
                });

                await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
                expectNothingShown();

                await loadNextWorkflow();

                expectNothingShown();

                page.unmount();

                expect(server.stoppedUrls).toHaveLength(1);
                expect(server.streamRequests[0].disconnected).toBe(true);
            });
        });

        it('stops a run that starts after the next workflow is loaded once', async () => {
            const page = await renderPageWithRun(false);

            await confirmLeave(page);
            await loadNextWorkflow();
            await startRun();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expectNothingShown();
        });

        it('stops a run that starts after the page is gone once', async () => {
            const page = await renderPageWithRun(false);

            await confirmLeave(page);

            page.unmount();

            await startRun();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expectNothingShown();
        });

        it('attaches to the run of the next workflow', async () => {
            localStorage.setItem(NEXT_PERSISTED_JOB_ID_KEY, NEXT_JOB_ID);

            const page = await renderPageWithRun(true);

            await confirmLeave(page);
            await loadNextWorkflow();

            expect(server.streamRequests.at(-1)!.url).toBe(`${BASE_PATH}/workflow-tests/${NEXT_JOB_ID}/attach`);
            expect(server.stoppedUrls).toEqual([STOP_URL]);
            expect(localStorage.getItem(NEXT_PERSISTED_JOB_ID_KEY)).toBe(NEXT_JOB_ID);
            expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(true);
        });

        it('keeps the run and its stream when the dialog is cancelled', async () => {
            const page = await renderPageWithRun(true);

            openLeaveDialog(page);

            act(() => page.result.current.guard.cancelLeave());

            expect(blocker.reset).toHaveBeenCalledOnce();
            expect(server.stoppedUrls).toEqual([]);
            expect(server.streamRequests[0].disconnected).toBeUndefined();
            expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(true);

            await act(async () => server.send('result', {job: {id: JOB_ID, status: 'COMPLETED'}}));

            await waitFor(() =>
                expect(useWorkflowEditorStore.getState().workflowTestExecution?.job?.status).toBe('COMPLETED')
            );
        });

        it('leaves the page although the stop request fails', async () => {
            vi.spyOn(console, 'error').mockImplementation(() => undefined);
            server.failStops(500);

            const page = await renderPageWithRun(true);

            vi.useFakeTimers();

            await confirmLeave(page);

            expectNothingShown();

            page.unmount();

            await act(async () => vi.advanceTimersByTimeAsync(60000));

            expect(server.stoppedUrls).toEqual(Array(4).fill(STOP_URL));
            expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID);
        });

        it.each([
            ['has started', true],
            ['has not started', false],
        ])(
            'does not show a left run that %s when its stop fails while the next workflow is loading',
            async (_, started) => {
                vi.spyOn(console, 'error').mockImplementation(() => undefined);
                server.failStops(500);

                const page = await renderPageWithRun(started);

                vi.useFakeTimers();

                await confirmLeave(page);

                if (!started) {
                    await startRun();
                }

                await act(async () => vi.advanceTimersByTimeAsync(60000));

                const expectOnlyIdKept = () => {
                    expect(server.stoppedUrls).toEqual(Array(4).fill(STOP_URL));
                    expect(server.streamRequests).toHaveLength(1);
                    expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false);
                    expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID);
                };

                expectOnlyIdKept();

                await loadNextWorkflow();

                expectOnlyIdKept();
            }
        );

        it.each([
            ['workflow', loadNextWorkflow],
            ['environment', () => act(async () => environmentStore.setState({currentEnvironmentId: 2}))],
        ])('stops the run once when the %s changes without a dialog', async (_, change) => {
            await renderPageWithRun(true);
            await change();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(getPersistedRunKeys()).toEqual([]);
            expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false);
        });

        it('leaves a run whose connection was lost to the next page load', async () => {
            const page = await renderPageWithRun(true);

            await act(async () => server.breakStream());
            await waitFor(() => expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false));
            await act(async () => window.dispatchEvent(new Event('pagehide')));

            page.unmount();

            expect(server.stoppedUrls).toEqual([]);

            renderPage();

            await waitFor(() => expect(server.streamRequests).toHaveLength(2));
            expect(server.streamRequests[1].url).toBe(`${BASE_PATH}/workflow-tests/${JOB_ID}/attach`);
        });
    });

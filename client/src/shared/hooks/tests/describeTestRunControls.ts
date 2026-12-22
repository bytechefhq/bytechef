import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {act, waitFor} from '@testing-library/react';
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
    });

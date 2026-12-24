import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {act, cleanup, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {createTestRunServer} from './createTestRunServer';

interface RenderedHeaderI {
    result: {current: {handleRunClick: () => void}};
    unmount: () => void;
}

const FIRST_JOB_ID = '9007199254740993';
const PERSISTED_JOB_ID_KEY = 'bytechef.workflow-test-run.workflow-1:1';
const NEXT_PERSISTED_JOB_ID_KEY = 'bytechef.workflow-test-run.workflow-2:1';
const SECOND_JOB_ID = '9007199254740995';

const getAttachUrl = (jobId: string) => `${BASE_PATH}/workflow-tests/${jobId}/attach`;
const getStopUrl = (jobId: string) => `${BASE_PATH}/workflow-tests/${jobId}/stop`;

export const describeLostTestRun = (renderHeader: () => RenderedHeaderI) =>
    describe('when the connection of a test run is lost', () => {
        let server: ReturnType<typeof createTestRunServer>;

        const waitUntilNotRunning = () =>
            waitFor(() => expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false));

        const clickRun = ({result}: RenderedHeaderI) => act(async () => result.current.handleRunClick());

        const loseRun = async (loseConnection: () => void) => {
            const header = renderHeader();

            await clickRun(header);
            await act(async () => server.send('start', {jobId: FIRST_JOB_ID}));
            await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID));
            await act(async () => loseConnection());
            await waitUntilNotRunning();

            return header;
        };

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

        afterEach(async () => {
            await act(async () => cleanup());

            vi.unstubAllGlobals();
        });

        describe.each([
            ['by a network error', () => server.breakStream()],
            ['by the end of its stream', () => server.end()],
        ])('%s', (_, loseConnection) => {
            it('keeps its id and attaches to it when the page is opened again', async () => {
                const {unmount} = await loseRun(loseConnection);

                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(FIRST_JOB_ID);

                unmount();
                renderHeader();

                await waitFor(() => expect(server.streamRequests).toHaveLength(2));
                expect(server.streamRequests[1].url).toBe(getAttachUrl(FIRST_JOB_ID));
                expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(true);
                expect(server.stoppedUrls).toEqual([]);
            });

            it('stops it once before the next run starts', async () => {
                const header = await loseRun(loseConnection);

                await clickRun(header);

                expect(server.streamRequests).toHaveLength(2);
                expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();

                await act(async () => server.send('start', {jobId: SECOND_JOB_ID}));

                await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(SECOND_JOB_ID));
                expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]);
            });

            it('stops it once when the workflow changes and attaches to the run of the next one', async () => {
                localStorage.setItem(NEXT_PERSISTED_JOB_ID_KEY, SECOND_JOB_ID);

                await loseRun(loseConnection);

                await act(async () => useWorkflowDataStore.setState({workflow: {id: 'workflow-2', nodeNames: []}}));

                await waitFor(() => expect(server.stoppedUrls).toEqual([getStopUrl(FIRST_JOB_ID)]));
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
                expect(localStorage.getItem(NEXT_PERSISTED_JOB_ID_KEY)).toBe(SECOND_JOB_ID);
                expect(server.streamRequests[1].url).toBe(getAttachUrl(SECOND_JOB_ID));
                expect(server.streamRequests[1].disconnected).toBeUndefined();
                expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(true);
            });
        });

        it('forgets a run whose attach request is refused', async () => {
            localStorage.setItem(PERSISTED_JOB_ID_KEY, FIRST_JOB_ID);
            server.refuseNextStream(404);

            renderHeader();

            await waitFor(() => expect(server.streamRequests).toHaveLength(1));
            await waitUntilNotRunning();

            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
        });

        it('is not running after a refused start', async () => {
            server.refuseNextStream(500);

            await clickRun(renderHeader());
            await waitUntilNotRunning();

            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
            expect(server.stoppedUrls).toEqual([]);
        });
    });

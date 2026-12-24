import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {describeTestRunControls} from '@/shared/hooks/tests/describeTestRunControls';
import {useWorkflowTestRunGuard} from '@/shared/hooks/useWorkflowTestRunGuard';
import {useWorkflowTestStream} from '@/shared/hooks/useWorkflowTestStream';
import {Workflow} from '@/shared/middleware/platform/configuration';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {act, cleanup, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import useWorkflowCodeEditorSheet from '../useWorkflowCodeEditorSheet';

vi.mock('@/pages/platform/workflow-editor/providers/workflowEditorProvider', () => ({
    useWorkflowEditor: () => ({updateWorkflowMutation: undefined}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useValidateWorkflowQuery: () => ({data: undefined, refetch: vi.fn()}),
}));

vi.mock('react-router-dom', () => ({useBlocker: () => ({state: 'unblocked'})}));

const JOB_ID = '9007199254740997';
const PERSISTED_JOB_ID_KEY = 'bytechef.workflow-test-run.workflow-1:1';

const useSheet = () =>
    useWorkflowCodeEditorSheet({
        invalidateWorkflowQueries: vi.fn(),
        onSheetOpenClose: vi.fn(),
        workflow: {
            definition: '{"tasks": []}',
            id: useWorkflowDataStore((state) => state.workflow.id),
        } as Workflow,
    });

describe('useWorkflowCodeEditorSheet', () => {
    describeTestRunControls(() => renderHook(useSheet, {wrapper: createTestQueryClientWrapper()}));

    describe('on a page with the guard', () => {
        let server: ReturnType<typeof createTestRunServer>;

        const startSheetRun = async () => {
            const page = renderHook(() => ({guard: useWorkflowTestRunGuard('workflow-1', 1), sheet: useSheet()}), {
                wrapper: createTestQueryClientWrapper(),
            });

            await act(async () => page.result.current.sheet.handleRunClick());
            await act(async () => server.send('start', {jobId: JOB_ID}));

            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID);

            return page;
        };

        const hidePage = () => act(async () => window.dispatchEvent(new Event('pagehide')));

        beforeEach(() => {
            clearWorkflowTestRunStops();
            localStorage.clear();

            environmentStore.setState({currentEnvironmentId: 1});
            useWorkflowDataStore.setState({workflow: {id: 'workflow-1', nodeNames: []}});
            useWorkflowEditorStore.setState({workflowIsRunning: false, workflowTestExecution: undefined});

            server = createTestRunServer();

            vi.stubGlobal('fetch', vi.fn(server.fetch));
        });

        afterEach(async () => {
            await act(async () => cleanup());

            vi.unstubAllGlobals();
        });

        it('stops the run once when the tab is closed or reloaded', async () => {
            await startSheetRun();
            await hidePage();

            expect(server.stoppedUrls).toEqual([`${BASE_PATH}/workflow-tests/${JOB_ID}/stop`]);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
        });

        it('leaves the run of the header running when the sheet is closed', async () => {
            localStorage.setItem(PERSISTED_JOB_ID_KEY, JOB_ID);
            useWorkflowEditorStore.setState({workflowIsRunning: true});

            const header = renderHook(() => useWorkflowTestStream({workflowId: 'workflow-1'}));

            act(() => header.result.current.attachToRun(JOB_ID));

            const sheet = renderHook(useSheet, {wrapper: createTestQueryClientWrapper()});

            await waitFor(() => expect(server.streamRequests).toHaveLength(2));

            sheet.unmount();

            expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(true);
            expect(server.stoppedUrls).toEqual([]);
        });

        it('leaves a run whose connection was lost to the next page load', async () => {
            await startSheetRun();
            await act(async () => server.breakStream());
            await hidePage();

            expect(server.stoppedUrls).toEqual([]);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID);
        });
    });
});

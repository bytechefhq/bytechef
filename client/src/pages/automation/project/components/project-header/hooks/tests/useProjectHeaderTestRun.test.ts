import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {describeLostTestRun} from '@/shared/hooks/tests/describeLostTestRun';
import {describeTestRunControls} from '@/shared/hooks/tests/describeTestRunControls';
import {useWorkflowTestRunGuard} from '@/shared/hooks/useWorkflowTestRunGuard';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useProjectHeader} from '../useProjectHeader';

const blocker = vi.hoisted(() => ({proceed: vi.fn(), reset: vi.fn(), state: 'unblocked'}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectPublished: vi.fn(), captureProjectWorkflowTested: vi.fn()}),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    ProjectKeys: {},
    useGetProjectQuery: () => ({data: {id: 42}}),
    useGetWorkspaceProjectsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectVersionWorkflowsQuery: () => ({data: []}),
    useGetProjectWorkflowsQuery: () => ({data: []}),
}));

vi.mock('@/shared/mutations/automation/projects.mutations', () => ({
    usePublishProjectMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('react-router-dom', () => ({
    useBlocker: () => ({...blocker}),
    useLoaderData: () => undefined,
    useNavigate: () => vi.fn(),
    useSearchParams: () => [new URLSearchParams('')],
}));

const useHeader = () => useProjectHeader({bottomResizablePanelRef: {current: null}, projectId: 42});

describe('useProjectHeader', () => {
    describeTestRunControls(() => renderHook(useHeader, {wrapper: createTestQueryClientWrapper()}));
    describeLostTestRun(() => renderHook(useHeader, {wrapper: createTestQueryClientWrapper()}));

    describe('on a page that guards the running test run', () => {
        const JOB_ID = '9007199254740997';

        beforeEach(() => {
            blocker.proceed.mockClear();
            blocker.state = 'unblocked';

            useWorkflowDataStore.setState({workflow: {id: 'workflow-1', nodeNames: []}});
            useWorkflowEditorStore.setState({workflowIsRunning: false, workflowTestExecution: undefined});
        });

        afterEach(() => {
            vi.unstubAllGlobals();
        });

        it.each([
            ['has started', true],
            ['has not started', false],
        ])('stops a run that %s once when the user confirms to leave', async (_, started) => {
            clearWorkflowTestRunStops();
            localStorage.clear();

            const server = createTestRunServer();

            vi.stubGlobal('fetch', vi.fn(server.fetch));

            const {result, unmount} = renderHook(
                () => ({guard: useWorkflowTestRunGuard('workflow-1', 1), header: useHeader()}),
                {wrapper: createTestQueryClientWrapper()}
            );

            const start = () => act(async () => server.send('start', {jobId: JOB_ID}));

            await act(async () => result.current.header.handleRunClick());

            if (started) {
                await start();
            }

            await act(async () => result.current.guard.confirmLeave());

            unmount();

            if (!started) {
                await start();
            }

            await waitFor(() => expect(server.stoppedUrls).toEqual([`${BASE_PATH}/workflow-tests/${JOB_ID}/stop`]));
            await waitFor(() => expect(server.streamRequests[0].disconnected).toBe(true));
        });

        it.each([
            ['before the other workflow is loaded', true],
            ['after the other workflow is loaded', false],
        ])('stops a run that starts %s once', async (_, startsBeforeLoad) => {
            clearWorkflowTestRunStops();
            localStorage.clear();

            const server = createTestRunServer();

            vi.stubGlobal('fetch', vi.fn(server.fetch));

            const {rerender, result} = renderHook(
                () => ({
                    guard: useWorkflowTestRunGuard(
                        useWorkflowDataStore((state) => state.workflow.id),
                        1
                    ),
                    header: useHeader(),
                }),
                {wrapper: createTestQueryClientWrapper()}
            );

            const start = () => act(async () => server.send('start', {jobId: JOB_ID}));

            await act(async () => result.current.header.handleRunClick());

            blocker.state = 'blocked';

            rerender();

            expect(result.current.guard.showLeaveDialog).toBe(true);

            await act(async () => result.current.guard.confirmLeave());

            expect(blocker.proceed).toHaveBeenCalledOnce();

            blocker.state = 'unblocked';

            rerender();

            if (startsBeforeLoad) {
                await start();
            }

            await act(async () => useWorkflowDataStore.setState({workflow: {id: 'workflow-2', nodeNames: []}}));

            if (!startsBeforeLoad) {
                await start();
            }

            await waitFor(() => expect(server.stoppedUrls).toEqual([`${BASE_PATH}/workflow-tests/${JOB_ID}/stop`]));
            await waitFor(() => expect(server.streamRequests[0].disconnected).toBe(true));
            expect(Object.keys(localStorage)).toEqual([]);
            expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false);
        });
    });
});

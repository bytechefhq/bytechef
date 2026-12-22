import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {describeTestRunControls} from '@/shared/hooks/tests/describeTestRunControls';
import {useWorkflowTestRunGuard} from '@/shared/hooks/useWorkflowTestRunGuard';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';

import {useProjectHeader} from '../useProjectHeader';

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
    useBlocker: () => ({state: 'unblocked'}),
    useLoaderData: () => undefined,
    useNavigate: () => vi.fn(),
    useSearchParams: () => [new URLSearchParams('')],
}));

const useHeader = () => useProjectHeader({bottomResizablePanelRef: {current: null}, projectId: 42});

describe('useProjectHeader', () => {
    describeTestRunControls(() => renderHook(useHeader, {wrapper: createTestQueryClientWrapper()}));

    describe('on a page that guards the running test run', () => {
        const JOB_ID = '9007199254740997';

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
    });
});

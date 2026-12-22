import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {useWorkflowTestStream} from '@/shared/hooks/useWorkflowTestStream';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {act, cleanup, render, screen, waitFor} from '@testing-library/react';
import {RouterProvider, createMemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useWorkflowTestRunGuard} from '../useWorkflowTestRunGuard';
import {createTestRunServer} from './createTestRunServer';

describe('useWorkflowTestRunGuard with a router', () => {
    let guard: ReturnType<typeof useWorkflowTestRunGuard>;
    let server: ReturnType<typeof createTestRunServer>;
    let stream: ReturnType<typeof useWorkflowTestStream>;

    const Page = () => {
        guard = useWorkflowTestRunGuard('workflow-1', 1);
        stream = useWorkflowTestStream({workflowId: 'workflow-1'});

        return 'editor';
    };

    const renderBlockedPage = async () => {
        const router = createMemoryRouter([
            {element: <Page />, path: '/'},
            {element: 'next page', path: '/next'},
        ]);

        render(<RouterProvider router={router} />);

        await act(async () => {
            useWorkflowEditorStore.getState().setWorkflowIsRunning(true);
            stream.startRun({url: '/run'});
        });
        await act(async () => server.send('start', {jobId: '42'}));
        await act(async () => router.navigate('/next'));

        expect(guard.showLeaveDialog).toBe(true);
        expect(router.state.location.pathname).toBe('/');

        return router;
    };

    beforeEach(() => {
        clearWorkflowTestRunStops();
        localStorage.clear();

        environmentStore.setState({currentEnvironmentId: 1});
        useWorkflowEditorStore.setState({workflowIsRunning: false, workflowTestExecution: undefined});

        server = createTestRunServer();

        vi.stubGlobal('fetch', vi.fn(server.fetch));
    });

    afterEach(async () => {
        await act(async () => cleanup());

        vi.unstubAllGlobals();
    });

    it('opens the next page once the leave is confirmed and the stop is answered', async () => {
        const router = await renderBlockedPage();

        server.holdStops();

        await act(async () => void guard.confirmLeave());

        expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false);

        await act(async () => server.releaseStops());

        await waitFor(() => expect(router.state.location.pathname).toBe('/next'));
        expect(screen.getByText('next page')).toBeInTheDocument();
        expect(server.stoppedUrls).toHaveLength(1);
    });

    it('stays on the page with the run when the leave is cancelled', async () => {
        const router = await renderBlockedPage();

        await act(async () => guard.cancelLeave());

        expect(router.state.location.pathname).toBe('/');
        expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(true);
        expect(server.streamRequests[0].disconnected).toBeUndefined();
        expect(server.stoppedUrls).toEqual([]);
    });
});

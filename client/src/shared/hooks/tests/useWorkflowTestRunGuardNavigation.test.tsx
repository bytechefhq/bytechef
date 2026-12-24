import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {useWorkflowTestStream} from '@/shared/hooks/useWorkflowTestStream';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {act, cleanup, render, screen} from '@testing-library/react';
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
            {element: 'other page', path: '/other'},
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

    it('opens the next page before the stop is answered, so that no run can start on the page that is left', async () => {
        const router = await renderBlockedPage();

        server.holdStops();

        await act(async () => void guard.confirmLeave());

        expect(router.state.location.pathname).toBe('/next');
        expect(screen.getByText('next page')).toBeInTheDocument();
        expect(screen.queryByText('editor')).not.toBeInTheDocument();
        expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false);

        await act(async () => server.releaseStops());

        expect(server.stoppedUrls).toHaveLength(1);
    });

    it('allows another navigation while the stop is slow', async () => {
        const router = await renderBlockedPage();

        server.holdStops();

        let leave: Promise<void> | void = undefined;

        await act(async () => {
            leave = guard.confirmLeave();
        });
        await act(async () => router.navigate('/other'));
        await act(async () => {
            server.releaseStops();

            await expect(Promise.resolve(leave)).resolves.toBeUndefined();
        });

        expect(router.state.location.pathname).toBe('/other');
    });

    it('reloads before the stop is answered, with a request that outlives the page', async () => {
        const reload = vi.fn();

        await renderBlockedPage();
        await act(async () => guard.cancelLeave());

        server.holdStops();
        vi.stubGlobal('location', {...window.location, reload});

        act(() => void window.dispatchEvent(new KeyboardEvent('keydown', {key: 'F5'})));

        await act(async () => void guard.confirmLeave());

        expect(reload).toHaveBeenCalledOnce();
        expect(server.stoppedUrls).toHaveLength(1);
        expect(vi.mocked(fetch).mock.lastCall![1]).toMatchObject({keepalive: true});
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

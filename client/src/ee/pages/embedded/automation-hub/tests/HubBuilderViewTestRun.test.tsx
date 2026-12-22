import {HubBuilderContext} from '@/ee/pages/embedded/automation-hub/hubBuilderContext';
import {useAutomationHubStore} from '@/ee/pages/embedded/automation-hub/stores/useAutomationHubStore';
import {useWorkflowBuilderHeader} from '@/ee/pages/embedded/workflow-builder/components/workflow-builder-header/hooks/useWorkflowBuilderHeader';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {ReactNode, useContext} from 'react';
import {RouterProvider, createMemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import HubBuilderView from '../HubBuilderView';

const JOB_ID = '9007199254740993';
const PERSISTED_JOB_ID_KEY = 'bytechef.workflow-test-run.workflow-1:1';

const {connectedUserProjectWorkflows} = vi.hoisted(() => ({
    connectedUserProjectWorkflows: {
        'uuid-1': {connectedUserId: 1, projectId: 2, workflow: {id: 'workflow-1', nodeNames: []}, workflowVersion: 1},
    } as Record<string, unknown>,
}));

vi.mock('@/ee/pages/embedded/automation-hub/queries/automationHub.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/ee/pages/embedded/automation-hub/queries/automationHub.queries')>()),
    useGetWorkflowQuery: () => ({data: {label: 'Sync leads'}}),
}));

vi.mock('@/ee/shared/queries/embedded/connectedUserProjectWorkflows.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/ee/shared/queries/embedded/connectedUserProjectWorkflows.queries')>()),
    useGetConnectedUserProjectWorkflowQuery: (workflowUuid: string) => ({
        data: connectedUserProjectWorkflows[workflowUuid],
    }),
}));

vi.mock('@/components/ui/resizable', () => ({
    ResizableHandle: () => null,
    ResizablePanel: ({children}: {children?: ReactNode}) => <div>{children}</div>,
    ResizablePanelGroup: ({children}: {children?: ReactNode}) => <div>{children}</div>,
}));

vi.mock('@/pages/platform/workflow-editor/WorkflowEditorLayout', () => ({default: () => null}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowExecutionsTestOutput', () => ({default: () => null}));

vi.mock('@/pages/platform/workflow-editor/hooks/useRun', () => ({
    useRun: () => ({runDisabled: false, runDisabledReasons: []}),
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectPublished: vi.fn(), captureProjectWorkflowTested: vi.fn()}),
}));

const HeaderProbe = () => {
    const hubContext = useContext(HubBuilderContext);
    const {handleRunClick} = useWorkflowBuilderHeader({bottomResizablePanelRef: {current: null}, projectId: 2});

    return (
        <>
            <button onClick={handleRunClick}>Run</button>

            <button onClick={hubContext?.onBack}>Back</button>
        </>
    );
};

vi.mock('@/ee/pages/embedded/workflow-builder/components/workflow-builder-header/WorkflowBuilderHeader', () => ({
    default: () => <HeaderProbe />,
}));

describe('HubBuilderView with a working test run', () => {
    let router: ReturnType<typeof createMemoryRouter>;
    let server: ReturnType<typeof createTestRunServer>;

    beforeEach(async () => {
        clearWorkflowTestRunStops();
        localStorage.clear();

        environmentStore.setState({currentEnvironmentId: 1});
        useAutomationHubStore.setState({connectionDialogAllowed: true, editWorkflowAllowed: true});
        useWorkflowDataStore.setState({workflow: {nodeNames: []}});
        useWorkflowEditorStore.setState({
            workflowIsRunning: false,
            workflowTestExecution: undefined,
            workflowTestNodeStates: {},
        });

        server = createTestRunServer();

        vi.stubGlobal('fetch', vi.fn(server.fetch));

        router = createMemoryRouter(
            [
                {element: <HubBuilderView />, path: '/embedded/hub/builder/:workflowUuid'},
                {element: 'automations', path: '/embedded/hub'},
            ],
            {initialEntries: ['/embedded/hub/builder/uuid-1']}
        );

        render(
            <QueryClientProvider client={new QueryClient()}>
                <RouterProvider router={router} />
            </QueryClientProvider>
        );

        fireEvent.click(await screen.findByRole('button', {name: 'Run'}));

        await waitFor(() => expect(server.streamRequests).toHaveLength(1));
        await act(async () => server.send('start', {jobId: JOB_ID}));
        await act(async () => server.send('task_started', {name: 'agent_1'}));

        expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(true);
    });

    afterEach(async () => {
        await act(async () => cleanup());

        vi.unstubAllGlobals();
    });

    it.each([
        ['Back', async () => void fireEvent.click(screen.getByRole('button', {name: 'Back'}))],
        ['a changed workflowUuid', () => router.navigate('/embedded/hub/builder/uuid-2')],
    ])('shows nothing as running after %s and attaches when the workflow is opened again', async (_, leave) => {
        await act(async () => leave());

        await waitFor(() => expect(screen.queryByRole('button', {name: 'Run'})).not.toBeInTheDocument());
        expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false);
        expect(Object.values(useWorkflowEditorStore.getState().workflowTestNodeStates)).not.toContainEqual(
            expect.objectContaining({status: 'RUNNING'})
        );
        expect(server.stoppedUrls).toEqual([]);
        expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID);

        await act(async () => router.navigate('/embedded/hub/builder/uuid-1'));

        await waitFor(() => expect(server.streamRequests).toHaveLength(2));
        expect(server.streamRequests[1].url).toContain(`/workflow-tests/${JOB_ID}/attach`);
        expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(true);
    });
});

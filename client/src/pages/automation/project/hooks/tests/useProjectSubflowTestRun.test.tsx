import SubflowBanner from '@/pages/platform/workflow-editor/components/SubflowBanner';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {useWorkflowTestRunGuard} from '@/shared/hooks/useWorkflowTestRunGuard';
import {useWorkflowTestStream} from '@/shared/hooks/useWorkflowTestStream';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {RouterProvider, createMemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useProject} from '../useProject';

const JOB_ID = '9007199254740993';
const PROJECT_URL = '/automation/projects/7/project-workflows';

const {workflows} = vi.hoisted(() => ({
    workflows: [1, 2, 3].map((projectWorkflowId) => ({
        id: `workflow-${projectWorkflowId}`,
        projectWorkflowId,
        workflowUuid: `uuid-${projectWorkflowId}`,
    })),
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/automation/projectWorkflows.queries')>()),
    useGetProjectWorkflowQuery: (_projectId: number, projectWorkflowId: number) => ({
        data: workflows[projectWorkflowId - 1],
        isLoading: false,
    }),
    useGetProjectWorkflowsQuery: () => ({data: workflows}),
}));

vi.mock('@/shared/queries/automation/projectCategories.queries', () => ({
    useGetProjectCategoriesQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/queries/automation/projectTags.queries', () => ({
    useGetProjectTagsQuery: () => ({data: undefined}),
}));

describe('useProject with a test run and a subflow', () => {
    let guard: ReturnType<typeof useWorkflowTestRunGuard>;
    let project: ReturnType<typeof useProject>;
    let router: ReturnType<typeof createMemoryRouter>;
    let server: ReturnType<typeof createTestRunServer>;
    let stream: ReturnType<typeof useWorkflowTestStream>;

    const Page = () => {
        const workflowId = useWorkflowDataStore((state) => state.workflow.id);

        guard = useWorkflowTestRunGuard(workflowId, 1);
        project = useProject();
        stream = useWorkflowTestStream({workflowId: workflowId!});

        return <SubflowBanner />;
    };

    const expectWorkflow = (projectWorkflowId: number) =>
        waitFor(() => {
            expect(router.state.location.pathname).toBe(`${PROJECT_URL}/${projectWorkflowId}`);
            expect(useWorkflowDataStore.getState().workflow.id).toBe(`workflow-${projectWorkflowId}`);
        });

    const openSubflow = (projectWorkflowId: number) =>
        act(async () => project.handleEditSubflowClick(`uuid-${projectWorkflowId}`));

    const returnToParent = async (projectWorkflowId: number) => {
        fireEvent.click(screen.getByRole('button', {name: 'Return to parent flow'}));

        await expectWorkflow(projectWorkflowId);
    };

    const startRun = async () => {
        await act(async () => {
            useWorkflowEditorStore.setState({
                showBottomPanel: true,
                showWorkflowCodeEditorSheet: true,
                workflowIsRunning: true,
                workflowTestExecution: undefined,
            });

            stream.startRun({url: '/run'});
        });
        await act(async () => server.send('start', {jobId: JOB_ID}));
        await act(async () => {
            server.send('progress', {job: {id: JOB_ID, status: 'STARTED'}});
            server.send('task_started', {name: 'subflow_1'});
        });

        expect(useWorkflowEditorStore.getState()).toMatchObject({
            workflowTestExecution: {job: {status: 'STARTED'}},
            workflowTestNodeStates: {subflow_1: {status: 'RUNNING'}},
        });
    };

    const endRun = () =>
        act(async () => {
            server.send('task_completed', {name: 'subflow_1'});
            server.send('result', {job: {id: JOB_ID, status: 'COMPLETED'}});
        });

    const expectEndedRunShown = () =>
        expect(useWorkflowEditorStore.getState()).toMatchObject({
            showBottomPanel: true,
            workflowIsRunning: false,
            workflowTestExecution: {job: {id: JOB_ID, status: 'COMPLETED'}},
            workflowTestNodeStates: {subflow_1: {status: 'COMPLETED'}},
        });

    beforeEach(async () => {
        clearWorkflowTestRunStops();
        localStorage.clear();

        environmentStore.setState({currentEnvironmentId: 1});
        useWorkflowEditorStore.setState({
            parentWorkflowTestExecution: undefined,
            parentWorkflowTestNodeStates: undefined,
            showBottomPanel: false,
            showWorkflowCodeEditorSheet: false,
            workflowIsRunning: false,
            workflowTestExecution: undefined,
            workflowTestNodeStates: {},
        });

        server = createTestRunServer();

        vi.stubGlobal('fetch', vi.fn(server.fetch));

        router = createMemoryRouter(
            [{element: <Page />, path: '/automation/projects/:projectId/project-workflows/:projectWorkflowId'}],
            {initialEntries: [`${PROJECT_URL}/1`]}
        );

        render(
            <QueryClientProvider client={new QueryClient()}>
                <RouterProvider router={router} />
            </QueryClientProvider>
        );

        await expectWorkflow(1);
    });

    afterEach(async () => {
        await act(async () => cleanup());

        vi.unstubAllGlobals();
    });

    it('shows nothing of a run that opening the subflow stopped after the return', async () => {
        await startRun();
        await openSubflow(2);

        expect(guard.showLeaveDialog).toBe(true);

        await act(async () => void guard.confirmLeave());
        await expectWorkflow(2);
        await returnToParent(1);

        expect(server.stoppedUrls).toHaveLength(1);
        expect(useWorkflowEditorStore.getState()).toMatchObject({
            showBottomPanel: false,
            workflowIsRunning: false,
            workflowTestExecution: undefined,
            workflowTestNodeStates: {},
        });
    });

    it('changes nothing when the dialog is cancelled and restores the result of the run later', async () => {
        await startRun();
        await openSubflow(2);
        await act(async () => guard.cancelLeave());

        expect(router.state.location.pathname).toBe(`${PROJECT_URL}/1`);
        expect(server.stoppedUrls).toEqual([]);
        expect(useWorkflowEditorStore.getState()).toMatchObject({
            parentWorkflowTestExecution: undefined,
            parentWorkflowTestNodeStates: undefined,
            showBottomPanel: true,
            showWorkflowCodeEditorSheet: true,
            workflowIsRunning: true,
            workflowTestNodeStates: {subflow_1: {status: 'RUNNING'}},
        });

        await endRun();
        await openSubflow(2);
        await expectWorkflow(2);

        expect(useWorkflowEditorStore.getState()).toMatchObject({
            showBottomPanel: false,
            showWorkflowCodeEditorSheet: false,
        });

        await returnToParent(1);

        expectEndedRunShown();
    });

    it('restores a run that had ended through nested subflows', async () => {
        await startRun();
        await endRun();
        await openSubflow(2);
        await expectWorkflow(2);
        await openSubflow(3);
        await expectWorkflow(3);
        await returnToParent(2);
        await returnToParent(1);

        expectEndedRunShown();
    });

    it('does not show the run of a subflow in the parent whose own run was stopped', async () => {
        await startRun();
        await openSubflow(2);
        await act(async () => void guard.confirmLeave());
        await expectWorkflow(2);

        await startRun();
        await endRun();
        await openSubflow(3);
        await expectWorkflow(3);
        await returnToParent(2);
        await returnToParent(1);

        expect(useWorkflowEditorStore.getState()).toMatchObject({
            showBottomPanel: false,
            workflowTestExecution: undefined,
            workflowTestNodeStates: {},
        });
    });
});

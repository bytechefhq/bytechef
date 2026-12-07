import DevelopmentProjectDeploymentsRedirect from '@/pages/automation/project-deployments/DevelopmentProjectDeploymentsRedirect';
import {DEVELOPMENT_ENVIRONMENT, PRODUCTION_ENVIRONMENT} from '@/shared/constants';
import useNavigateInDevelopment from '@/shared/hooks/useNavigateInDevelopment';
import useRestoreReturnEnvironment from '@/shared/hooks/useRestoreReturnEnvironment';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {act, render, screen, waitFor} from '@testing-library/react';
import {Outlet, RouterProvider, createMemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it} from 'vitest';

const EDITOR_PATH = '/automation/projects/1/project-workflows/2';

const AppShell = () => {
    useRestoreReturnEnvironment();

    return <Outlet />;
};

const DeploymentsPage = () => {
    const navigateInDevelopment = useNavigateInDevelopment();

    return <button onClick={() => void navigateInDevelopment(EDITOR_PATH)}>Open in project</button>;
};

const createRouter = () =>
    createMemoryRouter(
        [
            {
                children: [
                    {
                        element: (
                            <DevelopmentProjectDeploymentsRedirect>
                                <DeploymentsPage />
                            </DevelopmentProjectDeploymentsRedirect>
                        ),
                        path: '/automation/deployments',
                    },
                    {element: <div>Projects page</div>, path: '/automation/projects'},
                    {
                        element: <div>Workflow editor</div>,
                        path: '/automation/projects/:projectId/project-workflows/:id',
                    },
                ],
                element: <AppShell />,
            },
        ],
        {initialEntries: ['/automation/deployments?projectId=1']}
    );

const openWorkflowEditor = async () => {
    const router = createRouter();

    render(<RouterProvider router={router} />);

    act(() => screen.getByText('Open in project').click());

    await waitFor(() => expect(screen.getByText('Workflow editor')).toBeInTheDocument());

    return router;
};

describe('useNavigateInDevelopment', () => {
    beforeEach(() => {
        environmentStore.setState({currentEnvironmentId: PRODUCTION_ENVIRONMENT});
    });

    it('opens the target in Development', async () => {
        const router = await openWorkflowEditor();

        expect(router.state.location.pathname).toBe(EDITOR_PATH);
        expect(environmentStore.getState().currentEnvironmentId).toBe(DEVELOPMENT_ENVIRONMENT);
    });

    it('returns to the page and environment it was opened from on Back', async () => {
        const router = await openWorkflowEditor();

        await act(() => router.navigate(-1));

        await waitFor(() => expect(screen.getByText('Open in project')).toBeInTheDocument());

        expect(`${router.state.location.pathname}${router.state.location.search}`).toBe(
            '/automation/deployments?projectId=1'
        );
        expect(environmentStore.getState().currentEnvironmentId).toBe(PRODUCTION_ENVIRONMENT);
        expect(router.state.location.state).toBeNull();
    });

    it('still redirects to Projects when Development is picked after returning', async () => {
        const router = await openWorkflowEditor();

        await act(() => router.navigate(-1));

        await waitFor(() => expect(screen.getByText('Open in project')).toBeInTheDocument());

        act(() => environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT}));

        await waitFor(() => expect(screen.getByText('Projects page')).toBeInTheDocument());

        expect(`${router.state.location.pathname}${router.state.location.search}`).toBe(
            '/automation/projects?projectId=1&tab=deployments'
        );
    });

    it('does not mark the page when it is already in Development', async () => {
        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});

        const router = createMemoryRouter(
            [
                {
                    children: [
                        {element: <DeploymentsPage />, path: '/automation/projects'},
                        {element: <div>Workflow editor</div>, path: EDITOR_PATH},
                    ],
                    element: <AppShell />,
                },
            ],
            {initialEntries: ['/automation/projects']}
        );

        render(<RouterProvider router={router} />);

        act(() => screen.getByText('Open in project').click());

        await waitFor(() => expect(screen.getByText('Workflow editor')).toBeInTheDocument());

        await act(() => router.navigate(-1));

        await waitFor(() => expect(screen.getByText('Open in project')).toBeInTheDocument());

        expect(router.state.location.state).toBeNull();
        expect(environmentStore.getState().currentEnvironmentId).toBe(DEVELOPMENT_ENVIRONMENT);
    });
});

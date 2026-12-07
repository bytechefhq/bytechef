import DevelopmentProjectDeploymentsRedirect from '@/pages/automation/project-deployments/DevelopmentProjectDeploymentsRedirect';
import {DEVELOPMENT_ENVIRONMENT, PRODUCTION_ENVIRONMENT, STAGING_ENVIRONMENT} from '@/shared/constants';
import useEnvironmentHistory from '@/shared/hooks/useEnvironmentHistory';
import useNavigateInEnvironment from '@/shared/hooks/useNavigateInEnvironment';
import {useOnEnvironmentChange} from '@/shared/hooks/useOnEnvironmentChange';
import useSwitchEnvironment from '@/shared/hooks/useSwitchEnvironment';
import {endEnvironmentTransition, registerEnvironmentHistoryRestore} from '@/shared/navigation/environmentHistory';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {act, cleanup, render, screen, waitFor} from '@testing-library/react';
import {Outlet, RouterProvider, createBrowserRouter, useLocation, useNavigate} from 'react-router-dom';
import {afterAll, afterEach, beforeAll, beforeEach, describe, expect, it} from 'vitest';

const EDITOR_PATH = '/automation/projects/1/project-workflows/2';

const AppShell = () => {
    const location = useLocation();
    const navigateInEnvironment = useNavigateInEnvironment();
    const switchEnvironment = useSwitchEnvironment();

    useEnvironmentHistory();

    return (
        <>
            <div>{`at ${location.pathname}${location.search}`}</div>

            <button onClick={() => void switchEnvironment(DEVELOPMENT_ENVIRONMENT)}>Switch to Development</button>

            <button onClick={() => void switchEnvironment(STAGING_ENVIRONMENT)}>Switch to Staging</button>

            <button onClick={() => void switchEnvironment(PRODUCTION_ENVIRONMENT, '/automation/deployments')}>
                Switch to Production deployments
            </button>

            <button onClick={() => navigateInEnvironment(DEVELOPMENT_ENVIRONMENT, EDITOR_PATH)}>Open in project</button>

            <button onClick={() => navigateInEnvironment(DEVELOPMENT_ENVIRONMENT, '/automation/datatables/5')}>
                Open data table in Development
            </button>

            <Outlet />
        </>
    );
};

const DataTablePage = () => {
    const navigate = useNavigate();

    useOnEnvironmentChange(() => void navigate('/automation/datatables', {replace: true}));

    return <div>Data table page</div>;
};

const renderApp = (initialPath: string) => {
    window.history.replaceState(null, '', initialPath);

    const unregisterEnvironmentHistoryRestore = registerEnvironmentHistoryRestore();

    const router = createBrowserRouter([
        {
            children: [
                {
                    element: (
                        <DevelopmentProjectDeploymentsRedirect>
                            <div>Deployments page</div>
                        </DevelopmentProjectDeploymentsRedirect>
                    ),
                    path: '/automation/deployments',
                },
                {element: <div>Projects page</div>, path: '/automation/projects'},
                {element: <div>Workflow editor</div>, path: '/automation/projects/:projectId/project-workflows/:id'},
                {element: <div>Data tables page</div>, path: '/automation/datatables'},
                {element: <DataTablePage />, path: '/automation/datatables/:id'},
                {element: <div>Executions page</div>, path: '/automation/workflow-executions'},
            ],
            element: <AppShell />,
        },
    ]);

    render(<RouterProvider router={router} />);

    disposeApp = () => {
        cleanup();

        router.dispose();

        unregisterEnvironmentHistoryRestore();
    };

    return router;
};

const click = (label: string) => act(() => screen.getByText(label).click());

const goBack = () => act(() => window.history.back());

const goForward = () => act(() => window.history.forward());

const expectAt = (path: string, environmentId: number) =>
    waitFor(
        () => {
            expect(screen.getByText(`at ${path}`)).toBeInTheDocument();
            expect(environmentStore.getState().currentEnvironmentId).toBe(environmentId);
        },
        {interval: 5, timeout: 5000}
    );

const setupLocation = window.location;
const setupPushState = window.history.pushState;
const setupReplaceState = window.history.replaceState;

let disposeApp: () => void = () => undefined;

describe('useEnvironmentHistory', () => {
    beforeAll(() => {
        Object.defineProperty(window, 'location', {value: document.location, writable: true});

        window.history.pushState = History.prototype.pushState;
        window.history.replaceState = History.prototype.replaceState;
    });

    afterAll(() => {
        Object.defineProperty(window, 'location', {value: setupLocation, writable: true});

        window.history.pushState = setupPushState;
        window.history.replaceState = setupReplaceState;
    });

    afterEach(() => {
        disposeApp();
    });

    beforeEach(() => {
        endEnvironmentTransition();

        environmentStore.setState({currentEnvironmentId: PRODUCTION_ENVIRONMENT});
    });

    it('returns to the previous environment on Back after a plain switch, and forward again', async () => {
        renderApp('/automation/workflow-executions');

        click('Switch to Staging');

        await expectAt('/automation/workflow-executions', STAGING_ENVIRONMENT);

        goBack();

        await expectAt('/automation/workflow-executions', PRODUCTION_ENVIRONMENT);

        goForward();

        await expectAt('/automation/workflow-executions', STAGING_ENVIRONMENT);
    });

    it('returns to Deployments in Production from the editor it opened in Development', async () => {
        renderApp('/automation/deployments?projectId=1');

        click('Open in project');

        await expectAt(EDITOR_PATH, DEVELOPMENT_ENVIRONMENT);

        goBack();

        await expectAt('/automation/deployments?projectId=1', PRODUCTION_ENVIRONMENT);

        expect(screen.getByText('Deployments page')).toBeInTheDocument();
    });

    it('returns to Projects in Development after switching to Production deployments', async () => {
        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});

        renderApp('/automation/projects');

        click('Switch to Production deployments');

        await expectAt('/automation/deployments', PRODUCTION_ENVIRONMENT);

        goBack();

        await expectAt('/automation/projects', DEVELOPMENT_ENVIRONMENT);

        expect(screen.getByText('Projects page')).toBeInTheDocument();
    });

    it('lets Development redirect Deployments to Projects as one history step', async () => {
        renderApp('/automation/deployments');

        click('Switch to Development');

        await expectAt('/automation/projects', DEVELOPMENT_ENVIRONMENT);

        goBack();

        await expectAt('/automation/deployments', PRODUCTION_ENVIRONMENT);

        expect(screen.getByText('Deployments page')).toBeInTheDocument();
    });

    it('does not let a page that reacts to environment changes take over a Back', async () => {
        renderApp('/automation/workflow-executions');

        click('Open data table in Development');

        await expectAt('/automation/datatables/5', DEVELOPMENT_ENVIRONMENT);

        goBack();

        await expectAt('/automation/workflow-executions', PRODUCTION_ENVIRONMENT);
    });

    it('replaces the step of a switch when the page redirects because of it', async () => {
        renderApp('/automation/datatables/5');

        click('Switch to Staging');

        await expectAt('/automation/datatables', STAGING_ENVIRONMENT);

        goBack();

        await expectAt('/automation/datatables/5', PRODUCTION_ENVIRONMENT);

        expect(screen.getByText('Data table page')).toBeInTheDocument();
    });
});

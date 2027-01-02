import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {useProjectDeploymentListItemActions} from '../useProjectDeploymentListItemActions';

const hoisted = vi.hoisted(() => ({
    appInstances: [] as {inVersion: boolean}[],
    useProjectDeploymentApps: vi.fn(),
}));

vi.mock('@/pages/automation/apps/hooks/useProjectDeploymentApps', () => ({
    default: hoisted.useProjectDeploymentApps,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => true,
}));

vi.mock('../../project-deployment-dialog/ProjectDeploymentDialog', () => ({
    default: ({initialProjectVersion, onClose}: {initialProjectVersion?: number; onClose: () => void}) => (
        <div role="dialog">
            <span>{`Initial version: ${initialProjectVersion ?? 'none'}`}</span>

            <button onClick={onClose} type="button">
                Close
            </button>
        </div>
    ),
}));

const projectDeployment: ProjectDeployment = {enabled: true, id: 5, name: 'Payments', projectId: 7, projectVersion: 1};

const ListItemActions = () => {
    const {dialogs, menu, openChangeProjectVersion} = useProjectDeploymentListItemActions(projectDeployment);

    return (
        <>
            <button onClick={() => openChangeProjectVersion(2)} type="button">
                V2 available
            </button>

            {menu}

            {dialogs}
        </>
    );
};

const EnabledSwitch = ({deployment}: {deployment: ProjectDeployment}) =>
    useProjectDeploymentListItemActions(deployment).enabledSwitch;

const renderEnabledSwitch = (deployment: Partial<ProjectDeployment>) => {
    render(
        <QueryClientProvider client={new QueryClient()}>
            <EnabledSwitch deployment={{...projectDeployment, ...deployment}} />
        </QueryClientProvider>
    );

    return screen.getByRole('switch', {name: 'Enable Payments'});
};

describe('useProjectDeploymentListItemActions', () => {
    beforeEach(() => {
        hoisted.appInstances = [];
        hoisted.useProjectDeploymentApps.mockReset();
        hoisted.useProjectDeploymentApps.mockImplementation(() => ({appInstances: hoisted.appInstances}));
    });

    it('lets a deployment with only an app be switched on', () => {
        hoisted.appInstances = [{inVersion: true}];

        expect(renderEnabledSwitch({enabled: false, projectDeploymentWorkflows: []})).toBeEnabled();
    });

    it('does not let a deployment be switched on when its only app left the deployed version', () => {
        hoisted.appInstances = [{inVersion: false}];

        expect(renderEnabledSwitch({enabled: false, projectDeploymentWorkflows: []})).toBeDisabled();
    });

    it('does not let a deployment with neither an enabled workflow nor an app be switched on', () => {
        expect(
            renderEnabledSwitch({
                enabled: false,
                projectDeploymentWorkflows: [{enabled: false, projectDeploymentId: 5}],
            })
        ).toBeDisabled();
    });

    it('asks for the apps only when the workflows do not decide it', () => {
        renderEnabledSwitch({enabled: false, projectDeploymentWorkflows: [{enabled: true, projectDeploymentId: 5}]});

        expect(hoisted.useProjectDeploymentApps).toHaveBeenLastCalledWith(expect.objectContaining({id: 5}), false);
    });

    it('opens the dialog on the requested version, and on none from the menu afterwards', async () => {
        render(
            <QueryClientProvider client={new QueryClient()}>
                <ListItemActions />
            </QueryClientProvider>
        );

        await userEvent.click(screen.getByRole('button', {name: 'V2 available'}));

        expect(screen.getByText('Initial version: 2')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Close'}));
        await userEvent.click(screen.getByRole('button', {name: 'More Deployment Actions'}));
        await userEvent.click(await screen.findByRole('menuitem', {name: 'Change Project Version'}));

        expect(screen.getByText('Initial version: none')).toBeInTheDocument();
    });
});

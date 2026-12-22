import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {describe, expect, it, vi} from 'vitest';

import {useProjectDeploymentListItemActions} from '../useProjectDeploymentListItemActions';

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

describe('useProjectDeploymentListItemActions', () => {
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

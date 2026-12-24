import ConnectedUserSheetPanel from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheetPanel';
import {ConnectedUser} from '@/ee/shared/middleware/embedded/connected-user';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    tenantAdmin: true,
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', () => ({
    useHasEmbeddedScope: () => true,
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => hoisted.tenantAdmin,
}));

vi.mock(
    '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheetPanelIntegrationList',
    () => ({default: () => <div>integration list</div>})
);

vi.mock(
    '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheetPanelMcpServerList',
    () => ({default: () => <div>mcp server list</div>})
);

vi.mock(
    '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheetPanelConnectionList',
    () => ({
        default: ({connectedUserId}: {connectedUserId: number}) => <div>{`connection list ${connectedUserId}`}</div>,
    })
);

vi.mock('@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheetPanelProfile', () => ({
    default: () => <div>profile</div>,
}));

vi.mock(
    '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheetPanelExternalInvocationList',
    () => ({
        default: ({connectedUserId}: {connectedUserId: number}) => (
            <div>{`external invocation list ${connectedUserId}`}</div>
        ),
    })
);

vi.mock(
    '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheetPanelTriggerSubscriptionList',
    () => ({
        default: ({connectedUserId}: {connectedUserId: number}) => (
            <div>{`trigger subscription list ${connectedUserId}`}</div>
        ),
    })
);

vi.mock(
    '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheetPanelWorkflowList',
    () => ({
        default: ({
            connectedUserEmail,
            connectedUserId,
            connectedUserName,
        }: {
            connectedUserEmail?: string;
            connectedUserId: number;
            connectedUserName?: string;
        }) => <div>{`workflow list ${connectedUserId} ${connectedUserName} ${connectedUserEmail}`}</div>,
    })
);

describe('ConnectedUserSheetPanel', () => {
    beforeEach(() => {
        hoisted.tenantAdmin = true;
    });

    it("shows the connected user's external invocations on the External Invocations tab", async () => {
        render(<ConnectedUserSheetPanel connectedUser={{externalId: 'external-user-1', id: 7} as ConnectedUser} />);

        expect(screen.queryByText('external invocation list 7')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'External Invocations'}));

        expect(screen.getByText('external invocation list 7')).toBeInTheDocument();
    });

    it("shows the connected user's connections on the Connections tab", async () => {
        render(<ConnectedUserSheetPanel connectedUser={{externalId: 'external-user-1', id: 7} as ConnectedUser} />);

        expect(screen.queryByText('connection list 7')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'Connections'}));

        expect(screen.getByText('connection list 7')).toBeInTheDocument();
    });

    it("passes the connected user's name and email to the Workflows tab", async () => {
        render(
            <ConnectedUserSheetPanel
                connectedUser={
                    {email: 'jane@example.com', externalId: 'external-user-1', id: 7, name: 'Jane'} as ConnectedUser
                }
            />
        );

        await userEvent.click(screen.getByRole('tab', {name: 'Automations'}));

        expect(screen.getByText('workflow list 7 Jane jane@example.com')).toBeInTheDocument();
    });

    it("shows the connected user's trigger subscriptions on the Triggers tab before External Invocations", async () => {
        render(<ConnectedUserSheetPanel connectedUser={{externalId: 'external-user-1', id: 7} as ConnectedUser} />);

        expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual([
            'Integrations',
            'Automations',
            'MCP Servers',
            'Connections',
            'Workflow Executions',
            'Triggers',
            'External Invocations',
        ]);

        await userEvent.click(screen.getByRole('tab', {name: 'Triggers'}));

        expect(screen.getByText('trigger subscription list 7')).toBeInTheDocument();
    });

    it('hides the Triggers tab from a member who is not a tenant admin', () => {
        hoisted.tenantAdmin = false;

        render(<ConnectedUserSheetPanel connectedUser={{externalId: 'external-user-1', id: 7} as ConnectedUser} />);

        expect(screen.queryByRole('tab', {name: 'Triggers'})).not.toBeInTheDocument();
        expect(screen.getByRole('tab', {name: 'External Invocations'})).toBeInTheDocument();
    });
});

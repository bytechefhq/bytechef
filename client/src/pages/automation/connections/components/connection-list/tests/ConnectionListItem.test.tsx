import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Connection} from '@/shared/middleware/automation/configuration';
import {render, resetAll, screen, userEvent, windowResizeObserver, within} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ConnectionListItem from '../ConnectionListItem';

const ALL_SCOPES = ['CONNECTION_DELETE', 'CONNECTION_EDIT'];

const EDITOR_SCOPES = ['CONNECTION_CREATE', 'CONNECTION_DELETE', 'CONNECTION_EDIT', 'CONNECTION_VIEW'];

const VIEWER_SCOPES = ['CONNECTION_VIEW'];

const hoistedScope = vi.hoisted(() => ({grantedScopes: [] as string[]}));

type MutationOptionsType = {onSuccess?: () => void};

const hoistedSharing = vi.hoisted(() => ({
    connectionGrantsEnabled: [] as boolean[],
    grantOptions: undefined as MutationOptionsType | undefined,
    myWorkspaceRole: null as string | null,
    revokeOptions: undefined as MutationOptionsType | undefined,
    visibilityEnabled: false,
    visibilityOptions: undefined as MutationOptionsType | undefined,
}));

vi.mock('@/shared/hooks/useVisibilityFeatureEnabled', () => ({
    useVisibilityFeatureEnabled: () =>
        hoistedSharing.visibilityEnabled
            ? {enabled: true, isAdmin: false, workspaceId: 1}
            : {enabled: false, isAdmin: false, workspaceId: undefined},
}));

vi.mock('@/shared/middleware/graphql', () => ({
    ConnectionWorkflowUsage: {Deployment: 'DEPLOYMENT', Editor: 'EDITOR'},
    useAffectedWorkflowsQuery: () => ({data: undefined}),
    useConnectionGrantsQuery: (_variables: unknown, options: {enabled: boolean}) => {
        hoistedSharing.connectionGrantsEnabled.push(options.enabled);

        return {data: undefined};
    },
    useConnectionWorkflowsQuery: (variables: unknown, options: {enabled: boolean}) => {
        hoisted.connectionWorkflowsQueryOptions(variables, options);

        return {
            data: options.enabled ? {connectionWorkflows: hoisted.connectionWorkflows} : undefined,
            isLoading: false,
        };
    },
    useDisconnectConnectionFromWorkflowMutation: () => ({
        isPending: false,
        mutate: hoisted.disconnectConnectionFromWorkflowMutate,
    }),
    useGrantConnectionAccessMutation: (options: MutationOptionsType) => {
        hoistedSharing.grantOptions = options;

        return {mutate: vi.fn()};
    },
    useMyWorkspaceRoleQuery: () => ({data: {myWorkspaceRole: hoistedSharing.myWorkspaceRole}}),
    useReassignAllConnectionsMutation: () => ({isPending: false, mutate: vi.fn()}),
    useRevokeConnectionAccessMutation: (options: MutationOptionsType) => {
        hoistedSharing.revokeOptions = options;

        return {mutate: vi.fn()};
    },
    useSetConnectionVisibilityMutation: (options: MutationOptionsType) => {
        hoistedSharing.visibilityOptions = options;

        return {mutate: vi.fn()};
    },
    useUnresolvedConnectionsQuery: () => ({data: undefined, isLoading: false}),
    useUsersQuery: () => ({data: undefined}),
    useWorkspaceUsersQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) =>
        hoistedScope.grantedScopes.includes(scope),
}));

const hoisted = vi.hoisted(() => ({
    authenticationState: {
        account: {authorities: ['ROLE_USER'], login: 'owner@localhost.com'},
        authenticated: true,
    },
    connectionWorkflows: [
        {
            id: '11',
            projectId: '3',
            projectName: 'Sales Ops',
            projectVersion: 2,
            usage: 'DEPLOYMENT',
            workflowId: 'workflow-1',
            workflowName: 'Sync leads',
            workflowUuid: 'uuid-1',
        },
        {
            id: '21',
            projectId: '4',
            projectName: 'Support',
            projectVersion: 1,
            usage: 'EDITOR',
            workflowId: 'workflow-2',
            workflowName: 'Route tickets',
            workflowUuid: null,
        },
    ],
    connectionWorkflowsQueryOptions: vi.fn(),
    deleteConnectionMutate: vi.fn(),
    disconnectConnectionFromWorkflowMutate: vi.fn(),
    disconnectConnectionMutate: vi.fn(),
    openProjectWorkflow: vi.fn(),
    updateConnectionCredentialsMutation: vi.fn(),
    updateConnectionTagsMutate: vi.fn(),
}));

vi.mock('@/pages/automation/project-deployments/hooks/useOpenInProject', () => ({
    default: () => ({openProjectWorkflow: hoisted.openProjectWorkflow}),
}));

vi.mock('@/shared/components/connection/ConnectionDialog', () => ({
    default: ({
        onClose,
        useUpdateConnectionCredentialsMutation,
    }: {
        onClose: () => void;
        useUpdateConnectionCredentialsMutation?: unknown;
    }) => (
        <div
            data-credentials-replaceable={
                useUpdateConnectionCredentialsMutation === hoisted.updateConnectionCredentialsMutation
            }
            data-testid="connection-dialog"
        >
            <button onClick={onClose} type="button">
                Close connection dialog
            </button>
        </div>
    ),
}));

vi.mock('@/shared/mutations/automation/connectionTags.mutations', () => ({
    useUpdateConnectionTagsMutation: () => ({mutate: hoisted.updateConnectionTagsMutate}),
}));

vi.mock('@/shared/mutations/automation/connections.mutations', () => ({
    useDeleteConnectionMutation: () => ({isPending: false, mutate: hoisted.deleteConnectionMutate}),
    useDisconnectConnectionMutation: () => ({isPending: false, mutate: hoisted.disconnectConnectionMutate}),
    useUpdateConnectionCredentialsMutation: hoisted.updateConnectionCredentialsMutation,
    useUpdateConnectionMutation: vi.fn(),
}));

vi.mock('@/shared/stores/useAuthenticationStore', () => ({
    useAuthenticationStore: (selector: (state: typeof hoisted.authenticationState) => unknown) =>
        selector(hoisted.authenticationState),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    ConnectionKeys: {connectionTags: ['connectionTags'], connections: ['connections']},
    useGetConnectionTagsQuery: () => ({data: [], error: null, isLoading: false}),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    ComponentDefinitionKeys: {componentDefinitions: ['componentDefinitions']},
}));

const inactiveConnection: Connection = {
    active: false,
    componentName: 'slack',
    connectionVersion: 1,
    credentialStatus: 'VALID',
    id: 7,
    name: 'My Slack',
    parameters: {},
    workflowCount: 0,
};

const activeConnection: Connection = {...inactiveConnection, active: true, workflowCount: 2};

const renderConnectionListItem = (connection: Connection) =>
    render(
        <TooltipProvider>
            <ul>
                <ConnectionListItem componentDefinitions={[]} connection={connection} />
            </ul>
        </TooltipProvider>
    );

const renderConnectionListItemWith = (connectionOverrides: Partial<Connection> = {}) =>
    render(
        <TooltipProvider>
            <ConnectionListItem
                componentDefinitions={[]}
                connection={
                    {
                        active: false,
                        componentName: 'slack',
                        credentialStatus: 'VALID',
                        id: 1,
                        name: 'Slack connection',
                        tags: [],
                        ...connectionOverrides,
                    } as Connection
                }
            />
        </TooltipProvider>
    );

const openMenu = async () => {
    await userEvent.click(screen.getByRole('button', {name: 'Connection actions'}));
};

const openWorkflows = async () => {
    await userEvent.click(screen.getByRole('button', {name: 'Workflows'}));
};

const loginAsTenantAdmin = () => {
    setTenantAdmin(true);
};

const setTenantAdmin = (tenantAdmin: boolean) => {
    hoisted.authenticationState = {
        account: {authorities: tenantAdmin ? ['ROLE_ADMIN'] : ['ROLE_USER'], login: 'owner@localhost.com'},
        authenticated: true,
    };
};

const openEditDialog = async () => {
    await openMenu();

    await userEvent.click(screen.getByRole('menuitem', {name: 'Edit'}));
};

beforeEach(() => {
    hoistedScope.grantedScopes = [...ALL_SCOPES];

    hoistedSharing.connectionGrantsEnabled = [];
    hoistedSharing.myWorkspaceRole = null;
    hoistedSharing.visibilityEnabled = false;

    setTenantAdmin(true);

    windowResizeObserver();
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('ConnectionListItem', () => {
    it('should render with the design-system DropdownMenu', async () => {
        renderConnectionListItem(inactiveConnection);

        await openMenu();

        expect(screen.getByRole('menu')).toHaveClass('bg-surface-neutral-primary');
        expect(screen.getByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toHaveClass('text-content-destructive-primary');
    });

    it('should open the edit dialog when clicking Edit', async () => {
        renderConnectionListItem(inactiveConnection);

        expect(screen.queryByTestId('connection-dialog')).not.toBeInTheDocument();

        await openMenu();

        await userEvent.click(screen.getByRole('menuitem', {name: 'Edit'}));

        expect(screen.getByTestId('connection-dialog')).toBeInTheDocument();
    });

    it('should let the owner replace the connection credentials', async () => {
        setTenantAdmin(false);

        renderConnectionListItem({...inactiveConnection, createdBy: 'owner@localhost.com'});

        await openEditDialog();

        expect(screen.getByTestId('connection-dialog')).toHaveAttribute('data-credentials-replaceable', 'true');
    });

    it('should let a tenant admin replace the credentials of a connection someone else created', async () => {
        hoisted.authenticationState = {
            account: {authorities: ['ROLE_ADMIN'], login: 'admin@localhost.com'},
            authenticated: true,
        };

        renderConnectionListItem({...inactiveConnection, createdBy: 'owner@localhost.com'});

        await openEditDialog();

        expect(screen.getByTestId('connection-dialog')).toHaveAttribute('data-credentials-replaceable', 'true');
    });

    it('should not let another user replace the connection credentials', () => {
        setTenantAdmin(false);

        renderConnectionListItem({...inactiveConnection, createdBy: 'someone-else@localhost.com'});

        expect(screen.queryByRole('button', {name: 'Connection actions'})).not.toBeInTheDocument();
        expect(screen.queryByTestId('connection-dialog')).not.toBeInTheDocument();
    });

    it('should not let anyone but a tenant admin replace the credentials of a connection without a creator', () => {
        setTenantAdmin(false);

        renderConnectionListItem(inactiveConnection);

        expect(screen.queryByRole('button', {name: 'Connection actions'})).not.toBeInTheDocument();
        expect(screen.queryByTestId('connection-dialog')).not.toBeInTheDocument();
    });

    it('should open the delete dialog and delete the connection when clicking Delete', async () => {
        renderConnectionListItem(inactiveConnection);

        await openMenu();

        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        const deleteDialog = await screen.findByRole('alertdialog');

        expect(within(deleteDialog).getByText('Are you absolutely sure?')).toBeInTheDocument();

        await userEvent.click(within(deleteDialog).getByRole('button', {name: 'Delete'}));

        expect(hoisted.deleteConnectionMutate).toHaveBeenCalledWith(7);
    });

    it('should hint that the connection can be deleted when it is not active', async () => {
        renderConnectionListItem(inactiveConnection);

        await openMenu();

        const deleteMenuItem = screen.getByRole('menuitem', {name: 'Delete'});

        expect(screen.getByTitle('Delete the connection')).toContainElement(deleteMenuItem);
        expect(deleteMenuItem).not.toHaveAttribute('data-disabled');
    });

    it('should not offer Disconnect from all when the connection is not active', async () => {
        renderConnectionListItem(inactiveConnection);

        await openMenu();

        expect(screen.queryByRole('menuitem', {name: 'Disconnect from all'})).not.toBeInTheDocument();
    });

    it('should open the disconnect dialog and disconnect the connection when clicking Disconnect from all', async () => {
        renderConnectionListItem(activeConnection);

        await openMenu();

        await userEvent.click(screen.getByRole('menuitem', {name: 'Disconnect from all'}));

        const disconnectDialog = await screen.findByRole('alertdialog');

        expect(within(disconnectDialog).getByText('Disconnect My Slack from all workflows?')).toBeInTheDocument();

        await userEvent.click(within(disconnectDialog).getByRole('button', {name: 'Disconnect from all'}));

        expect(hoisted.disconnectConnectionMutate).toHaveBeenCalledWith(7);
    });

    it('should disable the Delete row and explain why when the connection is active', async () => {
        renderConnectionListItem(activeConnection);

        await openMenu();

        const deleteMenuItem = screen.getByRole('menuitem', {name: 'Delete'});

        expect(deleteMenuItem).toHaveAttribute('data-disabled');
        expect(deleteMenuItem).toHaveAttribute('aria-disabled', 'true');
        expect(deleteMenuItem).toHaveClass('text-content-destructive-primary');

        // A click cannot prove the row is inert here: Radix still calls a consumer `onClick` on a disabled item and
        // jsdom applies no stylesheet, so clicking Delete would open the dialog in this test. In the browser it is
        // this base class that swallows the click, so the class is what keeps the delete dialog from opening.
        expect(deleteMenuItem).toHaveClass('data-[disabled]:pointer-events-none');

        // `pointer-events-none` also swallows the hover that shows a native tooltip, so the hint sits on the wrapper
        expect(screen.getByTitle('Disconnect from all workflows first to enable deletion')).toContainElement(
            deleteMenuItem
        );
    });

    it('should update the connection tags when removing a tag', async () => {
        renderConnectionListItem({
            ...inactiveConnection,
            tags: [
                {id: 1, name: 'first'},
                {id: 2, name: 'second'},
            ],
        });

        await userEvent.click(screen.getAllByRole('button', {name: 'Remove tag'})[0]);

        expect(hoisted.updateConnectionTagsMutate).toHaveBeenCalledWith({
            id: 7,
            updateTagsRequest: {tags: [{id: 2, name: 'second'}]},
        });
    });

    it('should not load the workflows until the Workflows section is opened', async () => {
        renderConnectionListItem(activeConnection);

        expect(hoisted.connectionWorkflowsQueryOptions).toHaveBeenLastCalledWith({connectionId: '7'}, {enabled: false});
        expect(screen.queryByTestId('connection-workflows-list')).not.toBeInTheDocument();

        await openWorkflows();

        expect(hoisted.connectionWorkflowsQueryOptions).toHaveBeenLastCalledWith({connectionId: '7'}, {enabled: true});
    });

    it('should say how many workflows use the connection, as the server counted them', () => {
        renderConnectionListItem({...activeConnection, workflowCount: 5});

        expect(screen.getByTestId('connection-list-item-workflow-count')).toHaveTextContent('Used by 5 workflows');
    });

    it('should not offer to expand a connection that no workflow uses', () => {
        renderConnectionListItem(inactiveConnection);

        expect(screen.getByTestId('connection-list-item-workflow-count')).toHaveTextContent('Not used by any workflow');
        expect(screen.queryByRole('button', {name: 'Workflows'})).not.toBeInTheDocument();
    });

    it('should list each workflow with its project, version and usage', async () => {
        renderConnectionListItem(activeConnection);

        await openWorkflows();

        const rows = within(screen.getByTestId('connection-workflows-list')).getAllByRole('listitem');

        expect(rows).toHaveLength(2);
        expect(rows[0]).toHaveTextContent('Sync leads');
        expect(rows[0]).toHaveTextContent('Sales Ops');
        expect(rows[0]).toHaveTextContent('V2');
        expect(rows[0]).toHaveTextContent('Deployed');
        expect(rows[1]).toHaveTextContent('Route tickets');
        expect(rows[1]).toHaveTextContent('Support');
        expect(rows[1]).toHaveTextContent('V1');
        expect(rows[1]).toHaveTextContent('Editor');
    });

    it('should show the Workflows heading above the list', async () => {
        renderConnectionListItem(activeConnection);

        await openWorkflows();

        expect(screen.getByRole('heading', {name: 'Workflows'})).toBeInTheDocument();
    });

    it('should open the workflow in its project from its name', async () => {
        renderConnectionListItem(activeConnection);

        await openWorkflows();

        const rows = within(screen.getByTestId('connection-workflows-list')).getAllByRole('listitem');

        await userEvent.click(within(rows[0]).getByRole('button', {name: 'Sync leads'}));

        expect(hoisted.openProjectWorkflow).toHaveBeenCalledWith(3, 'uuid-1');
    });

    it('should not offer the link when the workflow has no uuid', async () => {
        renderConnectionListItem(activeConnection);

        await openWorkflows();

        const rows = within(screen.getByTestId('connection-workflows-list')).getAllByRole('listitem');

        expect(within(rows[1]).queryByRole('button', {name: 'Route tickets'})).not.toBeInTheDocument();
    });

    it('should not offer Disconnect on a workflow without CONNECTION_DELETE', async () => {
        hoistedScope.grantedScopes = ['CONNECTION_EDIT'];

        renderConnectionListItem(activeConnection);

        await openWorkflows();

        expect(screen.queryByRole('button', {name: 'Workflow actions'})).not.toBeInTheDocument();
    });

    it('should disconnect the connection from one workflow after confirming', async () => {
        loginAsTenantAdmin();

        renderConnectionListItem(activeConnection);

        await openWorkflows();

        const rows = within(screen.getByTestId('connection-workflows-list')).getAllByRole('listitem');

        await userEvent.click(within(rows[1]).getByRole('button', {name: 'Workflow actions'}));

        await userEvent.click(screen.getByRole('menuitem', {name: 'Disconnect'}));

        const dialog = screen.getByRole('alertdialog');

        expect(dialog).toHaveTextContent('Disconnect My Slack from Route tickets?');

        await userEvent.click(within(dialog).getByRole('button', {name: 'Disconnect'}));

        expect(hoisted.disconnectConnectionFromWorkflowMutate).toHaveBeenCalledWith({
            connectionId: '7',
            id: '21',
            usage: 'EDITOR',
        });
    });

    it('should open the workflows of a connection that arrived from the Command Bar', () => {
        render(
            <TooltipProvider>
                <ul>
                    <ConnectionListItem arrived componentDefinitions={[]} connection={activeConnection} />
                </ul>
            </TooltipProvider>
        );

        expect(hoisted.connectionWorkflowsQueryOptions).toHaveBeenLastCalledWith({connectionId: '7'}, {enabled: true});
        expect(screen.getByTestId('connection-workflows-list')).toBeInTheDocument();
    });
});

describe('ConnectionListItem scopes', () => {
    it('should show Edit, Disconnect from all and Delete with every connection scope', async () => {
        const user = userEvent.setup();

        renderConnectionListItemWith({active: true});

        expect(screen.getByRole('button', {name: 'Add tag'})).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Connection actions'}));

        expect(screen.getByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Disconnect from all'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toBeInTheDocument();
    });

    it('should show Edit, Disconnect from all and Delete for an EDITOR owner who is not a tenant admin', async () => {
        hoistedScope.grantedScopes = EDITOR_SCOPES;

        hoisted.authenticationState = {
            account: {authorities: ['ROLE_USER'], login: 'owner@example.com'},
            authenticated: true,
        };

        const user = userEvent.setup();

        renderConnectionListItemWith({active: true, createdBy: 'owner@example.com'});

        expect(screen.getByRole('button', {name: 'Add tag'})).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Connection actions'}));

        expect(screen.getByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Disconnect from all'})).toBeInTheDocument();
    });

    it('should hide Edit and Delete from a VIEWER owner, who lacks the connection scopes', () => {
        hoistedScope.grantedScopes = VIEWER_SCOPES;

        hoisted.authenticationState = {
            account: {authorities: ['ROLE_USER'], login: 'owner@example.com'},
            authenticated: true,
        };

        renderConnectionListItemWith({active: true, createdBy: 'owner@example.com'});

        expect(screen.queryByRole('button', {name: 'Add tag'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Connection actions'})).not.toBeInTheDocument();
    });

    it('should show Delete but hide Edit for an owner who holds only CONNECTION_DELETE', async () => {
        hoistedScope.grantedScopes = ['CONNECTION_DELETE'];

        hoisted.authenticationState = {
            account: {authorities: ['ROLE_USER'], login: 'owner@example.com'},
            authenticated: true,
        };

        const user = userEvent.setup();

        renderConnectionListItemWith({active: true, createdBy: 'owner@example.com'});

        await user.click(screen.getByRole('button', {name: 'Connection actions'}));

        expect(screen.queryByRole('menuitem', {name: 'Edit'})).not.toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toBeInTheDocument();
    });

    it('should hide Edit and Delete and make tags read-only for an EDITOR who is neither owner nor tenant admin', () => {
        hoistedScope.grantedScopes = EDITOR_SCOPES;

        hoisted.authenticationState = {
            account: {authorities: ['ROLE_USER'], login: 'member@example.com'},
            authenticated: true,
        };

        renderConnectionListItemWith({active: true, createdBy: 'owner@example.com'});

        expect(screen.queryByRole('button', {name: 'Add tag'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Connection actions'})).not.toBeInTheDocument();
    });

    it('should hide the actions menu when no action is available', () => {
        setTenantAdmin(false);

        renderConnectionListItemWith({active: true});

        expect(screen.queryByRole('button', {name: 'Connection actions'})).not.toBeInTheDocument();
    });
});

describe('ConnectionListItem sharing', () => {
    const setOwner = () => {
        hoisted.authenticationState = {
            account: {authorities: ['ROLE_USER'], login: 'owner@example.com'},
            authenticated: true,
        };
    };

    it('should refresh the grants list after granting or revoking access', () => {
        hoistedSharing.visibilityEnabled = true;

        setOwner();

        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        renderConnectionListItemWith({createdBy: 'owner@example.com', visibility: 'PRIVATE'});

        hoistedSharing.grantOptions?.onSuccess?.();

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['ConnectionGrants']});

        invalidateQueriesSpy.mockClear();

        hoistedSharing.revokeOptions?.onSuccess?.();

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['ConnectionGrants']});

        invalidateQueriesSpy.mockClear();

        hoistedSharing.visibilityOptions?.onSuccess?.();

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['ConnectionGrants']});

        invalidateQueriesSpy.mockRestore();
    });

    it('should not fetch grants or offer the visibility picker to a member who neither owns the connection nor is a tenant admin', () => {
        hoistedSharing.visibilityEnabled = true;

        setOwner();

        renderConnectionListItemWith({createdBy: 'someone-else@example.com', visibility: 'PRIVATE'});

        expect(hoistedSharing.connectionGrantsEnabled).not.toContain(true);
        expect(screen.queryByRole('button', {name: 'Change visibility'})).not.toBeInTheDocument();
    });

    it('should fetch grants and offer the visibility picker to a workspace admin who does not own the connection', () => {
        hoistedSharing.myWorkspaceRole = 'ADMIN';
        hoistedSharing.visibilityEnabled = true;

        setOwner();

        renderConnectionListItemWith({createdBy: 'someone-else@example.com', visibility: 'PRIVATE'});

        expect(hoistedSharing.connectionGrantsEnabled).toContain(true);
        expect(screen.getByRole('button', {name: 'Change visibility'})).toBeInTheDocument();
    });

    it('should not offer the visibility picker to a workspace editor who does not own the connection', () => {
        hoistedSharing.myWorkspaceRole = 'EDITOR';
        hoistedSharing.visibilityEnabled = true;

        setOwner();

        renderConnectionListItemWith({createdBy: 'someone-else@example.com', visibility: 'PRIVATE'});

        expect(hoistedSharing.connectionGrantsEnabled).not.toContain(true);
        expect(screen.queryByRole('button', {name: 'Change visibility'})).not.toBeInTheDocument();
    });

    it('should not offer sharing controls for an organization connection, even to its owner', () => {
        hoistedSharing.visibilityEnabled = true;

        setOwner();

        renderConnectionListItemWith({createdBy: 'owner@example.com', visibility: 'ORGANIZATION'});

        expect(hoistedSharing.connectionGrantsEnabled).not.toContain(true);
        expect(screen.queryByRole('button', {name: 'Change visibility'})).not.toBeInTheDocument();
    });

    it('should fetch grants and offer the visibility picker to the owner', () => {
        hoistedSharing.visibilityEnabled = true;

        setOwner();

        renderConnectionListItemWith({createdBy: 'owner@example.com', visibility: 'PRIVATE'});

        expect(hoistedSharing.connectionGrantsEnabled).toContain(true);
        expect(screen.getByRole('button', {name: 'Change visibility'})).toBeInTheDocument();
    });

    it('should load grants for a shared connection once the sharing menu is opened', async () => {
        hoistedSharing.visibilityEnabled = true;

        setOwner();

        const user = userEvent.setup();

        renderConnectionListItemWith({createdBy: 'owner@example.com', visibility: 'WORKSPACE'});

        expect(hoistedSharing.connectionGrantsEnabled).not.toContain(true);

        await user.click(screen.getByRole('button', {name: 'Change visibility'}));

        expect(hoistedSharing.connectionGrantsEnabled).toContain(true);
    });

    it('should offer Reassign owner to a tenant admin for a connection pending reassignment', async () => {
        hoistedSharing.visibilityEnabled = true;

        const user = userEvent.setup();

        renderConnectionListItemWith({createdBy: 'removed@example.com', status: 'PENDING_REASSIGNMENT'});

        await user.click(screen.getByRole('button', {name: 'Connection actions'}));

        expect(screen.getByRole('menuitem', {name: 'Reassign owner'})).toBeInTheDocument();
    });

    it('should not offer Reassign owner for an active connection', async () => {
        hoistedSharing.visibilityEnabled = true;

        const user = userEvent.setup();

        renderConnectionListItemWith({createdBy: 'owner@example.com', status: 'ACTIVE'});

        await user.click(screen.getByRole('button', {name: 'Connection actions'}));

        expect(screen.queryByRole('menuitem', {name: 'Reassign owner'})).not.toBeInTheDocument();
    });
});

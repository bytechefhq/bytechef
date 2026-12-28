import {McpComponent, McpServer, WorkspaceRole} from '@/shared/middleware/graphql';
import {act, render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import McpComponentRolesDialog from '../McpComponentRolesDialog';

const hoisted = vi.hoisted(() => ({
    canManageMembers: true,
    customRolesOptions: [] as unknown[],
    invalidateQueries: vi.fn(),
    onSuccess: undefined as (() => void) | undefined,
    requiredRolesResult: {} as Record<string, unknown>,
    updateMutate: vi.fn(),
}));

vi.mock('@tanstack/react-query', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@tanstack/react-query')>()),
    useQueryClient: () => ({invalidateQueries: hoisted.invalidateQueries}),
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => hoisted.canManageMembers,
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => {
    const state = {currentWorkspaceId: 1};

    return {useWorkspaceStore: (selector: (currentState: typeof state) => unknown) => selector(state)};
});

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useCustomRolesQuery: (_variables: unknown, options: {enabled: boolean}) => {
        hoisted.customRolesOptions.push(options);

        return options.enabled
            ? {
                  data: {
                      customRoles: [
                          {id: '9', name: 'Support', scopes: ['WORKFLOW_VIEW']},
                          {id: '7', name: 'Finance', scopes: ['MCP_VIEW']},
                      ],
                  },
              }
            : {};
    },
    useMcpComponentRequiredRolesQuery: () => hoisted.requiredRolesResult,
    useUpdateMcpComponentRequiredRolesMutation: ({onSuccess}: {onSuccess: () => void}) => {
        hoisted.onSuccess = onSuccess;

        return {isPending: false, mutate: hoisted.updateMutate};
    },
}));

const editorRole = {builtInRole: WorkspaceRole.Editor, connectable: true, customRoleId: null, name: 'Editor'};
const financeRole = {builtInRole: null, connectable: true, customRoleId: '7', name: 'Finance'};
const mcpComponent = {componentName: 'stripe', id: '3', title: 'Stripe'} as McpComponent;
const mcpServer = {enforceToolAuthorization: true, environmentId: '2', id: '1'} as McpServer;

const givenRequiredRoles = (roles: unknown[]) => {
    hoisted.requiredRolesResult = {data: {mcpComponentRequiredRoles: [{mcpComponentId: '3', roles}]}};
};

const onOpenChange = vi.fn();

const renderDialog = (server = mcpServer) =>
    render(<McpComponentRolesDialog mcpComponent={mcpComponent} mcpServer={server} onOpenChange={onOpenChange} />);

const openOptions = () => userEvent.click(screen.getByLabelText('Roles'));

beforeEach(() => {
    windowResizeObserver();

    Element.prototype.scrollIntoView = vi.fn();

    hoisted.canManageMembers = true;
    hoisted.customRolesOptions = [];

    givenRequiredRoles([editorRole]);
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('McpComponentRolesDialog', () => {
    it('lists the built-in roles, then the custom roles by name', async () => {
        renderDialog();

        expect(screen.getByText('Who can use these tools')).toBeInTheDocument();

        await openOptions();

        const optionTexts = screen.getAllByRole('option').map((option) => option.textContent);

        expect(optionTexts).toEqual([
            'Select All',
            'Viewer and above',
            'Editor and above',
            'Admin',
            'Finance',
            'SupportCannot connect to MCP servers',
        ]);
        expect(screen.getByRole('option', {name: /Support/})).toHaveAttribute('aria-disabled', 'true');
    });

    it('saves the whole list, refreshes the roles and closes', async () => {
        renderDialog();

        await openOptions();
        await userEvent.click(screen.getByRole('option', {name: 'Finance'}));
        await userEvent.keyboard('{Escape}');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.updateMutate).toHaveBeenCalledWith({
            mcpComponentId: '3',
            roles: [{builtInRole: WorkspaceRole.Editor}, {customRoleId: '7'}],
        });

        act(() => hoisted.onSuccess!());

        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['mcpComponentRequiredRoles']});
        expect(onOpenChange).toHaveBeenCalledWith(false);
    });

    it('says who is left when no role is chosen', () => {
        givenRequiredRoles([]);

        renderDialog();

        expect(screen.getByText('Only organization admins can use these tools')).toBeInTheDocument();
    });

    it.each([{isLoading: true}, {isError: true}])('cannot save before the stored roles are known: %o', (result) => {
        hoisted.requiredRolesResult = result;

        renderDialog();

        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
        expect(screen.queryByText('Only organization admins can use these tools')).not.toBeInTheDocument();
    });

    it('only lists the roles for a user who cannot manage members', () => {
        hoisted.canManageMembers = false;

        givenRequiredRoles([editorRole, financeRole]);

        renderDialog();

        expect(screen.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
            'Editor and above',
            'Finance',
        ]);
        expect(screen.queryByRole('button', {name: 'Save'})).not.toBeInTheDocument();
        expect(hoisted.customRolesOptions.every((options) => !(options as {enabled: boolean}).enabled)).toBe(true);
    });

    it('explains that the roles need the limit of the server', () => {
        renderDialog({...mcpServer, enforceToolAuthorization: false});

        expect(
            screen.getByText('The roles apply once Limit tools by role is turned on for this server.')
        ).toBeInTheDocument();
    });
});

import {McpServer, PlatformType} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpServerDialog from '../McpServerDialog';

const hoisted = vi.hoisted(() => ({
    canManageMembers: true,
    ceEdition: false,
    createMutate: vi.fn(),
    onOpenChange: vi.fn(),
    scopeCalls: [] as unknown[][],
    toolAuthorizationMutate: vi.fn(),
    updateMutate: vi.fn(),
}));

vi.mock('@/shared/edition/useCeEdition', () => ({
    default: () => hoisted.ceEdition,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (...scopeArguments: unknown[]) => {
        hoisted.scopeCalls.push(scopeArguments);

        return hoisted.canManageMembers;
    },
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useCreateMcpServerMutation: () => ({isPending: false, mutateAsync: hoisted.createMutate}),
    useUpdateMcpServerMutation: () => ({isPending: false, mutateAsync: hoisted.updateMutate}),
    useUpdateMcpServerToolAuthorizationMutation: () => ({
        isPending: false,
        mutateAsync: hoisted.toolAuthorizationMutate,
    }),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => {
    const state = {currentEnvironmentId: 2};

    return {useEnvironmentStore: (selector: (currentState: typeof state) => unknown) => selector(state)};
});

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => {
    const state = {currentWorkspaceId: 1};

    return {useWorkspaceStore: (selector: (currentState: typeof state) => unknown) => selector(state)};
});

const renderDialog = (mcpServer?: McpServer) => {
    const queryClient = new QueryClient();

    const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

    const getDialog = (currentMcpServer?: McpServer) => (
        <QueryClientProvider client={queryClient}>
            <McpServerDialog
                mcpServer={currentMcpServer}
                onOpenChange={hoisted.onOpenChange}
                open
                triggerNode={<button type="button">open</button>}
            />
        </QueryClientProvider>
    );

    const {rerender} = render(getDialog(mcpServer));

    return {invalidateQueriesSpy, refetch: (currentMcpServer: McpServer) => rerender(getDialog(currentMcpServer))};
};

const getAuthenticationCheckbox = () => screen.getByRole('checkbox', {name: 'Require authentication'});

const getLimitToolsCheckbox = () => screen.getByRole('checkbox', {name: 'Limit tools by role'});

const existingMcpServer = {
    authenticationRequired: true,
    enabled: true,
    enforceToolAuthorization: true,
    environmentId: '1',
    id: '7',
    name: 'Sales tools',
} as McpServer;

describe('McpServerDialog', () => {
    beforeEach(() => {
        hoisted.canManageMembers = true;
        hoisted.ceEdition = false;
        hoisted.scopeCalls = [];

        hoisted.createMutate.mockReset().mockResolvedValue({});
        hoisted.onOpenChange.mockReset();
        hoisted.toolAuthorizationMutate.mockReset().mockResolvedValue({});
        hoisted.updateMutate.mockReset().mockResolvedValue({});
    });

    it('creates a server that requires authentication by default', async () => {
        const user = userEvent.setup();

        renderDialog();

        expect(getAuthenticationCheckbox()).toBeChecked();
        expect(screen.queryByRole('checkbox', {name: 'Limit tools by role'})).not.toBeInTheDocument();

        await user.type(screen.getByPlaceholderText('Enter server name'), 'Sales tools');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.createMutate).toHaveBeenCalledTimes(1));

        expect(hoisted.createMutate.mock.calls[0][0]).toEqual({
            input: {
                authenticationRequired: true,
                enabled: false,
                environmentId: '2',
                name: 'Sales tools',
                type: PlatformType.Automation,
                workspaceId: '1',
            },
        });
    });

    it('creates a server without authentication when the checkbox is cleared', async () => {
        const user = userEvent.setup();

        renderDialog();

        await user.type(screen.getByPlaceholderText('Enter server name'), 'Open tools');
        await user.click(getAuthenticationCheckbox());
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.createMutate).toHaveBeenCalledTimes(1));

        expect(hoisted.createMutate.mock.calls[0][0].input.authenticationRequired).toBe(false);
    });

    it('turns the limit off before authentication', async () => {
        const user = userEvent.setup();

        renderDialog(existingMcpServer);

        expect(getLimitToolsCheckbox()).toBeChecked();
        expect(getLimitToolsCheckbox()).toBeEnabled();

        await user.click(getAuthenticationCheckbox());

        await waitFor(() => expect(getLimitToolsCheckbox()).not.toBeChecked());

        expect(getLimitToolsCheckbox()).toBeDisabled();

        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.onOpenChange).toHaveBeenCalledWith(false));

        expect(hoisted.toolAuthorizationMutate).toHaveBeenCalledExactlyOnceWith({
            enforceToolAuthorization: false,
            id: '7',
        });
        expect(hoisted.updateMutate).toHaveBeenCalledExactlyOnceWith({
            id: '7',
            input: {authenticationRequired: false, enabled: true, name: 'Sales tools'},
        });
        expect(hoisted.toolAuthorizationMutate.mock.invocationCallOrder[0]).toBeLessThan(
            hoisted.updateMutate.mock.invocationCallOrder[0]
        );
    });

    it('turns authentication on before the limit', async () => {
        const user = userEvent.setup();

        renderDialog({...existingMcpServer, authenticationRequired: false, enforceToolAuthorization: false});

        expect(getLimitToolsCheckbox()).toBeDisabled();

        await user.click(getAuthenticationCheckbox());
        await user.click(getLimitToolsCheckbox());
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.onOpenChange).toHaveBeenCalledWith(false));

        expect(hoisted.toolAuthorizationMutate).toHaveBeenCalledWith({enforceToolAuthorization: true, id: '7'});
        expect(hoisted.updateMutate.mock.invocationCallOrder[0]).toBeLessThan(
            hoisted.toolAuthorizationMutate.mock.invocationCallOrder[0]
        );
    });

    it('sends only the limit when nothing else changed', async () => {
        const user = userEvent.setup();

        renderDialog({...existingMcpServer, enforceToolAuthorization: false});

        await user.click(getLimitToolsCheckbox());
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.onOpenChange).toHaveBeenCalledWith(false));

        expect(hoisted.toolAuthorizationMutate).toHaveBeenCalledTimes(1);
        expect(hoisted.updateMutate).not.toHaveBeenCalled();
    });

    it('does not send an unchanged limit', async () => {
        const user = userEvent.setup();

        renderDialog(existingMcpServer);

        await user.type(screen.getByPlaceholderText('Enter server name'), ' EU');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.onOpenChange).toHaveBeenCalledWith(false));

        expect(hoisted.updateMutate.mock.calls[0][0].input).toEqual({
            authenticationRequired: true,
            enabled: true,
            name: 'Sales tools EU',
        });
        expect(hoisted.toolAuthorizationMutate).not.toHaveBeenCalled();
    });

    it('keeps a limit that somebody else turned on while the dialog was open', async () => {
        const user = userEvent.setup();

        const {refetch} = renderDialog({...existingMcpServer, enforceToolAuthorization: false});

        refetch(existingMcpServer);

        await user.type(screen.getByPlaceholderText('Enter server name'), ' EU');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.onOpenChange).toHaveBeenCalledWith(false));

        expect(hoisted.updateMutate).toHaveBeenCalledTimes(1);
        expect(hoisted.toolAuthorizationMutate).not.toHaveBeenCalled();
    });

    it('stays open and skips the second save when the first one fails', async () => {
        const user = userEvent.setup();

        hoisted.toolAuthorizationMutate.mockRejectedValue(new Error('denied'));

        const {invalidateQueriesSpy} = renderDialog(existingMcpServer);

        await user.click(getAuthenticationCheckbox());
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['workspaceMcpServers']}));

        expect(hoisted.updateMutate).not.toHaveBeenCalled();
        expect(hoisted.onOpenChange).not.toHaveBeenCalled();
    });

    it('stays open and refreshes the servers when the second save fails', async () => {
        const user = userEvent.setup();

        hoisted.updateMutate.mockRejectedValue(new Error('denied'));

        const {invalidateQueriesSpy} = renderDialog(existingMcpServer);

        await user.click(getAuthenticationCheckbox());
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['workspaceMcpServers']}));

        expect(hoisted.toolAuthorizationMutate).toHaveBeenCalledTimes(1);
        expect(hoisted.onOpenChange).not.toHaveBeenCalled();
    });

    it('turns the limit back on after the second save failed', async () => {
        const user = userEvent.setup();

        hoisted.updateMutate.mockRejectedValueOnce(new Error('denied'));

        renderDialog(existingMcpServer);

        await user.click(getLimitToolsCheckbox());
        await user.type(screen.getByPlaceholderText('Enter server name'), ' EU');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.updateMutate).toHaveBeenCalledTimes(1));

        await user.click(getLimitToolsCheckbox());
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.onOpenChange).toHaveBeenCalledWith(false));

        expect(hoisted.toolAuthorizationMutate.mock.calls).toEqual([
            [{enforceToolAuthorization: false, id: '7'}],
            [{enforceToolAuthorization: true, id: '7'}],
        ]);
    });

    it('locks the limit and authentication for a user who cannot manage members', () => {
        hoisted.canManageMembers = false;

        renderDialog(existingMcpServer);

        expect(getLimitToolsCheckbox()).toBeDisabled();
        expect(getAuthenticationCheckbox()).toBeDisabled();
        expect(hoisted.scopeCalls).toContainEqual([1, 'WORKSPACE_MEMBER_MANAGE', 1]);
    });

    it('leaves authentication editable without the limit for a user who cannot manage members', () => {
        hoisted.canManageMembers = false;

        renderDialog({...existingMcpServer, enforceToolAuthorization: false});

        expect(getLimitToolsCheckbox()).toBeDisabled();
        expect(getAuthenticationCheckbox()).toBeEnabled();
    });

    it('hides the limit in the community edition', () => {
        hoisted.ceEdition = true;

        renderDialog(existingMcpServer);

        expect(screen.queryByRole('checkbox', {name: 'Limit tools by role'})).not.toBeInTheDocument();
        expect(getAuthenticationCheckbox()).toBeEnabled();
    });

    it('turns the limit off with authentication in the community edition', async () => {
        const user = userEvent.setup();

        hoisted.ceEdition = true;

        renderDialog(existingMcpServer);

        await user.click(getAuthenticationCheckbox());
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.onOpenChange).toHaveBeenCalledWith(false));

        expect(hoisted.toolAuthorizationMutate).toHaveBeenCalledExactlyOnceWith({
            enforceToolAuthorization: false,
            id: '7',
        });
        expect(hoisted.toolAuthorizationMutate.mock.invocationCallOrder[0]).toBeLessThan(
            hoisted.updateMutate.mock.invocationCallOrder[0]
        );
    });

    it('keeps the hidden limit in the community edition when authentication stays on', async () => {
        const user = userEvent.setup();

        hoisted.ceEdition = true;

        renderDialog(existingMcpServer);

        await user.click(getAuthenticationCheckbox());
        await user.click(getAuthenticationCheckbox());
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.onOpenChange).toHaveBeenCalledWith(false));

        expect(hoisted.toolAuthorizationMutate).not.toHaveBeenCalled();
    });
});

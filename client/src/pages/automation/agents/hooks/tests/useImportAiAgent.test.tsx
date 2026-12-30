import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook, waitFor} from '@testing-library/react';
import {ChangeEvent, ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useImportAiAgent from '../useImportAiAgent';

const hoisted = vi.hoisted(() => ({
    importMutate: vi.fn(),
    importOptions: undefined as
        | {onError?: (error: unknown) => void; onSuccess?: (data: {importAiAgent: {hasRespondents: boolean}}) => void}
        | undefined,
    importPending: false,
    invalidateAgentQueriesMock: vi.fn(),
    toastErrorMock: vi.fn(),
    toastSuccessMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useImportAiAgentMutation: (options: typeof hoisted.importOptions) => {
        hoisted.importOptions = options;

        return {isPending: hoisted.importPending, mutate: hoisted.importMutate};
    },
}));

vi.mock('@/pages/automation/agents/utils/invalidateAgentQueries', () => ({
    default: hoisted.invalidateAgentQueriesMock,
}));

vi.mock('sonner', () => ({toast: {error: hoisted.toastErrorMock, success: hoisted.toastSuccessMock}}));

const queryClient = new QueryClient();

const renderImportHook = (workspaceId?: number) =>
    renderHook(() => useImportAiAgent({projectId: 5, workspaceId}), {
        wrapper: ({children}: {children: ReactNode}) => (
            <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
        ),
    });

const createChangeEvent = (files: File[]) => {
    const target = {files, value: 'C:\\fakepath\\agent.json'};

    return {event: {target} as unknown as ChangeEvent<HTMLInputElement>, target};
};

beforeEach(() => {
    hoisted.importMutate.mockReset();
    hoisted.importPending = false;
    hoisted.invalidateAgentQueriesMock.mockReset();
    hoisted.toastErrorMock.mockReset();
    hoisted.toastSuccessMock.mockReset();
});

describe('useImportAiAgent', () => {
    it('imports the picked file into the project and workspace, and resets the input for the next pick', async () => {
        const {result} = renderImportHook(9);

        const {event, target} = createChangeEvent([
            new File(['{"title":"Refund Agent"}'], 'agent.json', {type: 'application/json'}),
        ]);

        await act(() => result.current.handleImportFileChange(event));

        expect(target.value).toBe('');
        expect(hoisted.importMutate).toHaveBeenCalledWith({
            json: '{"title":"Refund Agent"}',
            projectId: '5',
            workspaceId: '9',
        });
    });

    it('does nothing when the picker closes without a file', async () => {
        const {result} = renderImportHook(9);

        const {event, target} = createChangeEvent([]);

        await act(() => result.current.handleImportFileChange(event));

        expect(target.value).toBe('');
        expect(hoisted.importMutate).not.toHaveBeenCalled();
    });

    it('opens the file picker through the input ref', () => {
        const {result} = renderImportHook(9);

        const input = document.createElement('input');
        const clickSpy = vi.spyOn(input, 'click');

        result.current.fileInputRef.current = input;

        result.current.triggerImport();

        expect(clickSpy).toHaveBeenCalledTimes(1);
    });

    it('does not fail when the import is triggered before the input mounts', () => {
        const {result} = renderImportHook(9);

        expect(() => result.current.triggerImport()).not.toThrow();
    });

    it('reports the import as running while the mutation is pending', () => {
        hoisted.importPending = true;

        const {result} = renderImportHook(9);

        expect(result.current.isImporting).toBe(true);
    });

    it('refreshes the agents and reminds the user to re-attach references after a successful import', async () => {
        renderImportHook(9);

        act(() => {
            hoisted.importOptions?.onSuccess?.({importAiAgent: {hasRespondents: false}});
        });

        await waitFor(() => expect(hoisted.invalidateAgentQueriesMock).toHaveBeenCalledWith(queryClient));

        expect(hoisted.toastSuccessMock).toHaveBeenCalledWith(
            'Agent imported. Re-attach its connections, skills, knowledge bases and sub-agents.'
        );
    });

    it.each([
        [
            true,
            'Agent imported. Re-attach its connections, skills, knowledge bases and sub-agents. Check who can answer approvals.',
        ],
        [false, 'Agent imported. Re-attach its connections, skills, knowledge bases and sub-agents.'],
    ])('asks to check who can answer only when the imported agent has a list (%s)', (hasRespondents, message) => {
        renderImportHook(9);

        act(() => {
            hoisted.importOptions?.onSuccess?.({importAiAgent: {hasRespondents}});
        });

        expect(hoisted.toastSuccessMock).toHaveBeenCalledWith(message);
    });

    it.each([
        [new Error('Invalid agent file'), 'Invalid agent file'],
        ['boom', 'Failed to import the agent.'],
    ])('reports a failed import (%s)', (error, message) => {
        renderImportHook(9);

        act(() => {
            hoisted.importOptions?.onError?.(error);
        });

        expect(hoisted.toastErrorMock).toHaveBeenCalledWith(message);
        expect(hoisted.invalidateAgentQueriesMock).not.toHaveBeenCalled();
    });
});

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AgentModelCard from '../AgentModelCard';

const {
    addAgentElementMutate,
    deleteAgentElementMutate,
    invalidateAgentQueriesMock,
    mutationOptions,
    toastErrorMock,
    updateAgentElementMutate,
} = vi.hoisted(() => ({
    addAgentElementMutate: vi.fn(),
    deleteAgentElementMutate: vi.fn(),
    invalidateAgentQueriesMock: vi.fn(),
    mutationOptions: {} as Record<string, {onError: (error: unknown) => void}>,
    toastErrorMock: vi.fn(),
    updateAgentElementMutate: vi.fn(),
}));

vi.mock('@/pages/automation/agents/components/detail/AgentModelSummary', () => ({
    default: ({
        disabled,
        model,
        onClick,
        provider,
    }: {
        disabled?: boolean;
        model: string;
        onClick: () => void;
        provider: string;
    }) => (
        <div>
            <span>{`${provider}/${model}`}</span>

            <button disabled={disabled} onClick={onClick} type="button">
                Configure model
            </button>
        </div>
    ),
}));

vi.mock('@/pages/automation/agents/components/detail/AgentModelDialog', () => ({
    default: ({
        onClose,
        onSubmit,
    }: {
        onClose: () => void;
        onSubmit: (values: {
            connectionId: string | null;
            model: string;
            parameters: Record<string, unknown>;
            provider: string;
        }) => void;
    }) => (
        <div>
            <button
                onClick={() => onSubmit({connectionId: null, model: 'gpt-4o', parameters: {}, provider: 'openAi'})}
                type="button"
            >
                save-openai-without-connection
            </button>

            <button
                onClick={() =>
                    onSubmit({connectionId: null, model: 'claude-opus-4-1', parameters: {}, provider: 'anthropic'})
                }
                type="button"
            >
                save-anthropic
            </button>

            <button
                onClick={() =>
                    onSubmit({
                        connectionId: 'conn-2',
                        model: 'gpt-4o-mini',
                        parameters: {temperature: 0.2},
                        provider: 'openAi',
                    })
                }
                type="button"
            >
                save-openai-with-connection
            </button>

            <button
                onClick={() => onSubmit({connectionId: null, model: '', parameters: {}, provider: ''})}
                type="button"
            >
                save-nothing
            </button>

            <button onClick={onClose} type="button">
                close
            </button>
        </div>
    ),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector) => selector({currentWorkspaceId: 7})),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAddAiAgentElementMutation: (options: never) => {
        mutationOptions.add = options;

        return {isPending: false, mutate: addAgentElementMutate};
    },
    useDeleteAiAgentElementMutation: () => ({isPending: false, mutate: deleteAgentElementMutate}),
    useUpdateAiAgentElementMutation: () => ({isPending: false, mutate: updateAgentElementMutate}),
}));

vi.mock('@/pages/automation/agents/utils/invalidateAgentQueries', () => ({default: invalidateAgentQueriesMock}));

vi.mock('sonner', () => ({toast: {error: toastErrorMock}}));

const OPEN_AI_ELEMENT = {
    connectionId: 'conn-1',
    id: 'model-element-1',
    kind: 'MODEL',
    parameters: {model: 'gpt-4o', parameters: {temperature: 0.5}, provider: 'openAi'},
    position: 0,
    referenceId: null,
};

const wrap = (ui: ReactNode) => {
    const queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    return render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>{ui}</TooltipProvider>
        </QueryClientProvider>
    );
};

const openDialog = async (user: ReturnType<typeof userEvent.setup>) =>
    user.click(screen.getByRole('button', {name: 'Configure model'}));

const rejectAdd = (message: string) => (_variables: unknown, options?: {onError?: (error: Error) => void}) => {
    const error = new Error(message);

    mutationOptions.add.onError(error);
    options?.onError?.(error);
};

beforeEach(() => {
    addAgentElementMutate.mockReset();
    deleteAgentElementMutate.mockReset();
    updateAgentElementMutate.mockReset();
    invalidateAgentQueriesMock.mockReset();
    toastErrorMock.mockReset();
});

describe('AgentModelCard', () => {
    it('creates the MODEL element from a dialog save carrying both provider and model', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(<AgentModelCard agentId="agent-1" elements={[]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-openai-without-connection'}));

        expect(addAgentElementMutate).toHaveBeenCalledTimes(1);
        expect(addAgentElementMutate).toHaveBeenCalledWith(
            {
                input: {
                    agentId: 'agent-1',
                    connectionId: null,
                    kind: 'MODEL',
                    parameters: {model: 'gpt-4o', parameters: {}, provider: 'openAi'},
                },
            },
            expect.objectContaining({onError: expect.any(Function), onSuccess: expect.any(Function)})
        );
    });

    it('replaces the MODEL element via delete-then-add on a provider switch instead of updating it', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        deleteAgentElementMutate.mockImplementation((_variables, options) => {
            options?.onSuccess?.();
        });

        wrap(<AgentModelCard agentId="agent-1" elements={[OPEN_AI_ELEMENT]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-anthropic'}));

        expect(updateAgentElementMutate).not.toHaveBeenCalled();
        expect(deleteAgentElementMutate).toHaveBeenCalledWith(
            {id: 'model-element-1'},
            expect.objectContaining({onSuccess: expect.any(Function)})
        );
        expect(addAgentElementMutate).toHaveBeenCalledWith(
            {
                input: {
                    agentId: 'agent-1',
                    connectionId: null,
                    kind: 'MODEL',
                    parameters: {model: 'claude-opus-4-1', parameters: {}, provider: 'anthropic'},
                },
            },
            expect.objectContaining({onError: expect.any(Function), onSuccess: expect.any(Function)})
        );
    });

    it('clears a wired connection via delete-then-add rather than a no-op update', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        deleteAgentElementMutate.mockImplementation((_variables, options) => {
            options?.onSuccess?.();
        });

        wrap(<AgentModelCard agentId="agent-1" elements={[OPEN_AI_ELEMENT]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-openai-without-connection'}));

        expect(deleteAgentElementMutate).toHaveBeenCalledWith(
            {id: 'model-element-1'},
            expect.objectContaining({onSuccess: expect.any(Function)})
        );
        expect(addAgentElementMutate).toHaveBeenCalledWith(
            {
                input: {
                    agentId: 'agent-1',
                    connectionId: null,
                    kind: 'MODEL',
                    parameters: {model: 'gpt-4o', parameters: {}, provider: 'openAi'},
                },
            },
            expect.objectContaining({onError: expect.any(Function), onSuccess: expect.any(Function)})
        );
    });

    it('puts the previous model back when the model that replaces it is rejected', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        deleteAgentElementMutate.mockImplementation((_variables, options) => {
            options?.onSuccess?.();
        });
        addAgentElementMutate.mockImplementationOnce(rejectAdd('Unknown model provider'));
        addAgentElementMutate.mockImplementationOnce((_variables, options) => {
            options?.onSuccess?.({addAiAgentElement: {id: 'model-element-2'}});
        });

        wrap(<AgentModelCard agentId="agent-1" elements={[OPEN_AI_ELEMENT]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-anthropic'}));

        expect(toastErrorMock).toHaveBeenCalledWith('Unknown model provider');
        expect(addAgentElementMutate).toHaveBeenLastCalledWith(
            {
                input: {
                    agentId: 'agent-1',
                    connectionId: 'conn-1',
                    kind: 'MODEL',
                    parameters: {model: 'gpt-4o', parameters: {temperature: 0.5}, provider: 'openAi'},
                },
            },
            expect.anything()
        );
        expect(screen.getByText('openAi/gpt-4o')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Configure model'})).toBeEnabled();

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-openai-with-connection'}));

        expect(updateAgentElementMutate).toHaveBeenCalledWith(
            {input: expect.objectContaining({id: 'model-element-2'})},
            expect.anything()
        );
    });

    it('shows the saved model again when a change to it is rejected', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        updateAgentElementMutate.mockImplementation((_variables, options) => {
            options?.onError?.(new Error('no such model'));
        });

        wrap(<AgentModelCard agentId="agent-1" elements={[OPEN_AI_ELEMENT]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-openai-with-connection'}));

        expect(screen.getByText('openAi/gpt-4o')).toBeInTheDocument();
    });

    it('adds a new MODEL element on the next save when the previous model could not be put back either', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        deleteAgentElementMutate.mockImplementation((_variables, options) => {
            options?.onSuccess?.();
        });
        addAgentElementMutate.mockImplementationOnce(rejectAdd('add failed'));
        addAgentElementMutate.mockImplementationOnce(rejectAdd('add failed'));

        wrap(<AgentModelCard agentId="agent-1" elements={[OPEN_AI_ELEMENT]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-anthropic'}));

        expect(addAgentElementMutate).toHaveBeenCalledTimes(2);
        expect(screen.queryByText('openAi/gpt-4o')).not.toBeInTheDocument();
        expect(screen.getByText('/')).toBeInTheDocument();
        expect(invalidateAgentQueriesMock).toHaveBeenCalled();

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-openai-without-connection'}));

        expect(updateAgentElementMutate).not.toHaveBeenCalled();
        expect(deleteAgentElementMutate).toHaveBeenCalledTimes(1);
        expect(addAgentElementMutate).toHaveBeenCalledTimes(3);
    });

    it('locks the model picker while the new element saves and keeps its id for the next save', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(<AgentModelCard agentId="agent-1" elements={[]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-openai-without-connection'}));

        expect(screen.getByRole('button', {name: 'Configure model'})).toBeDisabled();

        const [, options] = addAgentElementMutate.mock.calls[0];

        act(() => {
            options.onSuccess({addAiAgentElement: {id: 'model-element-9'}});
        });

        expect(invalidateAgentQueriesMock).toHaveBeenCalled();
        expect(screen.getByRole('button', {name: 'Configure model'})).toBeEnabled();

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-openai-with-connection'}));

        expect(updateAgentElementMutate).toHaveBeenCalledWith(
            {
                input: {
                    connectionId: 'conn-2',
                    id: 'model-element-9',
                    parameters: {model: 'gpt-4o-mini', parameters: {temperature: 0.2}, provider: 'openAi'},
                },
            },
            expect.objectContaining({onSuccess: expect.any(Function)})
        );
    });

    it('updates the existing MODEL element in place when only the model and connection change', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        updateAgentElementMutate.mockImplementation((_variables, options) => {
            options?.onSuccess?.();
        });

        wrap(<AgentModelCard agentId="agent-1" elements={[OPEN_AI_ELEMENT]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-openai-with-connection'}));

        expect(deleteAgentElementMutate).not.toHaveBeenCalled();
        expect(addAgentElementMutate).not.toHaveBeenCalled();
        expect(updateAgentElementMutate).toHaveBeenCalledWith(
            {
                input: {
                    connectionId: 'conn-2',
                    id: 'model-element-1',
                    parameters: {model: 'gpt-4o-mini', parameters: {temperature: 0.2}, provider: 'openAi'},
                },
            },
            expect.objectContaining({onSuccess: expect.any(Function)})
        );
        expect(invalidateAgentQueriesMock).toHaveBeenCalled();
        expect(screen.getByRole('button', {name: 'Configure model'})).toBeEnabled();
    });

    it('saves nothing when the dialog is submitted without a provider and model', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(<AgentModelCard agentId="agent-1" elements={[]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-nothing'}));

        expect(addAgentElementMutate).not.toHaveBeenCalled();
        expect(screen.queryByRole('button', {name: 'save-nothing'})).not.toBeInTheDocument();
    });

    it('closes the dialog without saving', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(<AgentModelCard agentId="agent-1" elements={[]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'close'}));

        expect(screen.queryByRole('button', {name: 'close'})).not.toBeInTheDocument();
        expect(addAgentElementMutate).not.toHaveBeenCalled();
    });

    it('shows no model when the first one is rejected', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        addAgentElementMutate.mockImplementationOnce(rejectAdd('Unknown model'));

        wrap(<AgentModelCard agentId="agent-1" elements={[]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-anthropic'}));

        expect(toastErrorMock).toHaveBeenCalledWith('Unknown model');
        expect(screen.getByText('/')).toBeInTheDocument();
    });

    it('reports a failed save and unlocks the model picker', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(<AgentModelCard agentId="agent-1" elements={[]} />);

        await openDialog(user);
        await user.click(await screen.findByRole('button', {name: 'save-openai-without-connection'}));

        expect(screen.getByRole('button', {name: 'Configure model'})).toBeDisabled();

        act(() => {
            mutationOptions.add.onError(new Error('Model not available'));
        });

        expect(toastErrorMock).toHaveBeenCalledWith('Model not available');
        expect(screen.getByRole('button', {name: 'Configure model'})).toBeEnabled();

        act(() => {
            mutationOptions.add.onError('boom');
        });

        expect(toastErrorMock).toHaveBeenCalledWith('Failed to save the model.');
    });
});

import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, fireEvent, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import AgentKnowledgeBaseCard from '../AgentKnowledgeBaseCard';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
    Element.prototype.scrollIntoView = vi.fn();
});

const {
    addAiAgentElementMutate,
    deleteAiAgentElementMutate,
    invalidateAgentQueriesMock,
    mutationOptions,
    toastErrorMock,
    updateAiAgentElementMutate,
} = vi.hoisted(() => ({
    addAiAgentElementMutate: vi.fn(),
    deleteAiAgentElementMutate: vi.fn(),
    invalidateAgentQueriesMock: vi.fn(),
    mutationOptions: {} as Record<string, {onError: (error: unknown) => void; onSuccess: () => void}>,
    toastErrorMock: vi.fn(),
    updateAiAgentElementMutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAddAiAgentElementMutation: (options: never) => {
        mutationOptions.add = options;

        return {isPending: false, mutate: addAiAgentElementMutate};
    },
    useDeleteAiAgentElementMutation: (options: never) => {
        mutationOptions.delete = options;

        return {isPending: false, mutate: deleteAiAgentElementMutate};
    },
    useKnowledgeBasesQuery: vi.fn(),
    useUpdateAiAgentElementMutation: (options: never) => {
        mutationOptions.update = options;

        return {isPending: false, mutate: updateAiAgentElementMutate};
    },
}));

vi.mock('@/pages/automation/agents/utils/invalidateAgentQueries', () => ({default: invalidateAgentQueriesMock}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector) => selector({currentWorkspaceId: 3})),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector) => selector({currentEnvironmentId: 2})),
}));

vi.mock('sonner', () => ({toast: {error: toastErrorMock}}));

const {useKnowledgeBasesQuery} = await import('@/shared/middleware/graphql');

const mockUseKnowledgeBasesQuery = vi.mocked(useKnowledgeBasesQuery);

const KNOWLEDGE_BASES = [{id: 'kb-1', name: 'Policies'}, {id: 'kb-2', name: 'Product Docs'}, null];

const KNOWLEDGE_BASE_ELEMENT = {
    connectionId: null,
    id: 'element-1',
    kind: 'KNOWLEDGE_BASE',
    parameters: {similarityThreshold: 0.7, topK: 5},
    position: 0,
    referenceId: 'kb-1',
};

const wrap = (ui: ReactNode) => {
    const queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    return render(<QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>);
};

beforeEach(() => {
    addAiAgentElementMutate.mockReset();
    deleteAiAgentElementMutate.mockReset();
    invalidateAgentQueriesMock.mockReset();
    toastErrorMock.mockReset();
    updateAiAgentElementMutate.mockReset();
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    mockUseKnowledgeBasesQuery.mockReset().mockReturnValue({data: {knowledgeBases: KNOWLEDGE_BASES}} as any);
});

describe('AgentKnowledgeBaseCard', () => {
    it('queries the knowledge bases of the current environment and workspace', () => {
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[]} />);

        expect(mockUseKnowledgeBasesQuery).toHaveBeenCalledWith({environmentId: '2', workspaceId: '3'});
    });

    it('shows the empty state when no knowledge base is attached', () => {
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[]} />);

        expect(screen.getByText('No knowledge bases added yet.')).toBeInTheDocument();
    });

    it('attaches the chosen knowledge base, offering only the ones not yet attached', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[KNOWLEDGE_BASE_ELEMENT] as any} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add knowledge base'}));

        expect(screen.getByRole('button', {name: 'Add'})).toBeDisabled();

        await userEvent.click(screen.getByLabelText('Knowledge base'));

        expect(screen.queryByRole('option', {name: 'Policies'})).not.toBeInTheDocument();

        await userEvent.click(await screen.findByRole('option', {name: 'Product Docs'}));
        await userEvent.click(screen.getByRole('button', {name: 'Add'}));

        expect(addAiAgentElementMutate).toHaveBeenCalledWith({
            input: {agentId: 'agent-1', kind: 'KNOWLEDGE_BASE', referenceId: 'kb-2'},
        });
    });

    it('refreshes the agent and closes the picker once the knowledge base is attached', async () => {
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[]} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add knowledge base'}));

        expect(screen.getByRole('button', {name: 'Add'})).toBeInTheDocument();

        act(() => {
            mutationOptions.add.onSuccess();
        });

        expect(invalidateAgentQueriesMock).toHaveBeenCalled();
        expect(screen.queryByRole('button', {name: 'Add'})).not.toBeInTheDocument();
    });

    it('says why nothing can be added when the workspace has no knowledge base', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        mockUseKnowledgeBasesQuery.mockReturnValue({data: {knowledgeBases: []}} as any);

        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[]} />);

        expect(screen.getByText('No knowledge bases available in this workspace yet.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Add knowledge base'})).toBeDisabled();
    });

    it('disables adding when every knowledge base is already attached', () => {
        mockUseKnowledgeBasesQuery.mockReturnValue({
            data: {knowledgeBases: [{id: 'kb-1', name: 'Policies'}]},
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
        } as any);

        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[KNOWLEDGE_BASE_ELEMENT] as any} />);

        expect(screen.getByRole('button', {name: 'Add knowledge base'})).toBeDisabled();
    });

    it('lists an attached knowledge base with its retrieval settings', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[KNOWLEDGE_BASE_ELEMENT] as any} />);

        expect(screen.getByRole('listitem', {name: 'Policies'})).toBeInTheDocument();
        expect(screen.getByLabelText('Top K')).toHaveValue(5);
        expect(screen.getByLabelText('Similarity threshold')).toHaveValue(0.7);
    });

    it('names a knowledge base that is no longer in the workspace as unknown', () => {
        wrap(
            <AgentKnowledgeBaseCard
                agentId="agent-1"
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                elements={[{...KNOWLEDGE_BASE_ELEMENT, parameters: null, referenceId: 'kb-gone'}] as any}
            />
        );

        expect(screen.getByText('Unknown knowledge base')).toBeInTheDocument();
        expect(screen.getByLabelText('Top K')).toHaveValue(null);
    });

    it('removes an attached knowledge base and refreshes the agent', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[KNOWLEDGE_BASE_ELEMENT] as any} />);

        await userEvent.click(screen.getByRole('button', {name: 'Remove Policies'}));

        expect(deleteAiAgentElementMutate).toHaveBeenCalledWith({id: 'element-1'});

        mutationOptions.delete.onSuccess();

        expect(invalidateAgentQueriesMock).toHaveBeenCalled();
    });

    it('saves a changed Top K as a number on blur, keeping the other parameters', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[KNOWLEDGE_BASE_ELEMENT] as any} />);

        const topKInput = screen.getByLabelText('Top K');

        fireEvent.change(topKInput, {target: {value: '8'}});
        fireEvent.blur(topKInput);

        expect(updateAiAgentElementMutate).toHaveBeenCalledWith({
            input: {id: 'element-1', parameters: {similarityThreshold: 0.7, topK: 8}},
        });

        mutationOptions.update.onSuccess();

        expect(invalidateAgentQueriesMock).toHaveBeenCalled();
    });

    it('drops the similarity threshold when its field is cleared', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[KNOWLEDGE_BASE_ELEMENT] as any} />);

        const similarityThresholdInput = screen.getByLabelText('Similarity threshold');

        fireEvent.change(similarityThresholdInput, {target: {value: ''}});
        fireEvent.blur(similarityThresholdInput);

        expect(updateAiAgentElementMutate).toHaveBeenCalledWith({input: {id: 'element-1', parameters: {topK: 5}}});
    });

    it('ignores a value that is not a finite number', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[KNOWLEDGE_BASE_ELEMENT] as any} />);

        const topKInput = screen.getByLabelText('Top K');

        Object.defineProperty(topKInput, 'value', {configurable: true, value: 'Infinity'});

        fireEvent.blur(topKInput);

        expect(updateAiAgentElementMutate).not.toHaveBeenCalled();
    });

    it('shows the error message of a failed save, or a generic one', () => {
        wrap(<AgentKnowledgeBaseCard agentId="agent-1" elements={[]} />);

        mutationOptions.add.onError(new Error('Knowledge base is gone'));
        mutationOptions.update.onError('boom');

        expect(toastErrorMock).toHaveBeenCalledWith('Knowledge base is gone');
        expect(toastErrorMock).toHaveBeenCalledWith('Failed to save the knowledge base.');
    });
});

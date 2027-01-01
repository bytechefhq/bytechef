import {render, resetAll, screen, userEvent} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {toast} from 'sonner';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkillUpdateDialog from '../AiSkillUpdateDialog';

const {acceptMutate, useAcceptAiSkillUpdateMutation, useAiSkillUpdateQuery} = vi.hoisted(() => ({
    acceptMutate: vi.fn(),
    useAcceptAiSkillUpdateMutation: vi.fn(),
    useAiSkillUpdateQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<Record<string, unknown>>()),
    useAcceptAiSkillUpdateMutation,
    useAiSkillUpdateQuery,
}));

vi.mock('sonner', () => ({toast: {error: vi.fn(), success: vi.fn()}}));

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => ({
    default: ({language, modified, original}: {language: string; modified: string; original: string}) => (
        <div data-testid="diff">{`${language}|${original}|${modified}`}</div>
    ),
}));

const files = [
    {binary: false, changeType: 'CHANGED', currentContent: 'old', newContent: 'new', path: 'SKILL.md'},
    {binary: true, changeType: 'ADDED', currentContent: null, newContent: null, path: 'logo.png'},
];

const refetch = vi.fn();

const mockUpdate = (update: Record<string, unknown> = {}) =>
    useAiSkillUpdateQuery.mockReturnValue({
        data: {
            aiSkillUpdate: {commitSha: 'abc', editedSinceImport: false, files, name: 'refunds', version: 3, ...update},
        },
        error: null,
        isFetching: false,
        refetch,
    });

const onClose = vi.fn();
const onUpdated = vi.fn();

const renderDialog = (unsavedChanges = false) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AiSkillUpdateDialog onClose={onClose} onUpdated={onUpdated} skillId="7" unsavedChanges={unsavedChanges} />
        </QueryClientProvider>
    );

describe('AiSkillUpdateDialog', () => {
    beforeEach(() => {
        useAcceptAiSkillUpdateMutation.mockImplementation(({onSuccess}: {onSuccess: () => void}) => ({
            isPending: false,
            mutate: (variables: unknown) => {
                acceptMutate(variables);

                onSuccess();
            },
        }));
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    it('shows the changes and accepts the reviewed commit', async () => {
        mockUpdate();
        renderDialog();

        expect(await screen.findByTestId('diff')).toHaveTextContent('markdown|old|new');
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Added logo.png'}));

        expect(screen.getByText('Binary file added')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Accept update'}));

        expect(acceptMutate).toHaveBeenCalledWith({commitSha: 'abc', id: '7', version: 3});
        expect(onUpdated).toHaveBeenCalled();
        expect(onClose).toHaveBeenCalled();
    });

    it('compares again when the skill changed during the review', async () => {
        useAcceptAiSkillUpdateMutation.mockImplementation(({onError}: {onError: (error: Error) => void}) => ({
            isPending: false,
            mutate: () => onError(new Error('The skill was changed in the meantime.')),
        }));
        mockUpdate();
        renderDialog();

        await userEvent.click(screen.getByRole('button', {name: 'Accept update'}));

        expect(toast.error).toHaveBeenCalledWith('Failed to update the skill', {
            description: 'The skill was changed in the meantime.',
        });
        expect(refetch).toHaveBeenCalled();
        expect(onClose).not.toHaveBeenCalled();
    });

    it('warns about edits that the update replaces', () => {
        mockUpdate({editedSinceImport: true});
        renderDialog(true);

        expect(screen.getByRole('alert')).toHaveTextContent('was edited in ByteChef since the last import');
        expect(screen.getByRole('alert')).toHaveTextContent('Your unsaved changes will be lost.');
    });

    it('cannot be accepted when the changes could not be loaded', () => {
        useAiSkillUpdateQuery.mockReturnValue({
            data: undefined,
            error: new Error('GitHub could not be reached.'),
            isFetching: false,
        });
        renderDialog();

        expect(screen.getByText('GitHub could not be reached.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Accept update'})).toBeDisabled();
    });
});

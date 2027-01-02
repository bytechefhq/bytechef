import {render, resetAll, screen, userEvent} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkillSourceBar from '../AiSkillSourceBar';

const {checkMutate, unlinkMutate, useAiSkillSourcesQuery, useCheckAiSkillUpdateMutation} = vi.hoisted(() => ({
    checkMutate: vi.fn(),
    unlinkMutate: vi.fn(),
    useAiSkillSourcesQuery: vi.fn(),
    useCheckAiSkillUpdateMutation: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<Record<string, unknown>>()),
    useAiSkillSourcesQuery,
    useCheckAiSkillUpdateMutation,
    useDeleteAiSkillSourceMutation: () => ({isPending: false, mutate: unlinkMutate}),
}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillUpdateDialog', () => ({
    default: () => <div data-testid="update-dialog" />,
}));

const mockSource = (source: Record<string, unknown> = {}) =>
    useAiSkillSourcesQuery.mockReturnValue({
        data: {
            aiSkillSources: [
                {
                    aiSkillId: '7',
                    branch: 'main',
                    checkedDate: Date.now(),
                    commitSha: 'abc',
                    path: 'skills/refund rules',
                    repositoryName: 'skills',
                    repositoryOwner: 'acme',
                    updateAvailable: false,
                    ...source,
                },
            ],
        },
    });

const renderBar = (skillId = '7') =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AiSkillSourceBar onUpdated={vi.fn()} skillId={skillId} unsavedChanges={false} />
        </QueryClientProvider>
    );

describe('AiSkillSourceBar', () => {
    beforeEach(() => {
        useCheckAiSkillUpdateMutation.mockReturnValue({error: null, isPending: false, mutate: checkMutate});
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    it('shows nothing for a skill without a repository', () => {
        mockSource();
        renderBar('8');

        expect(screen.queryByRole('link')).not.toBeInTheDocument();
        expect(checkMutate).not.toHaveBeenCalled();
    });

    it('links to the imported commit and does not check again within an hour', () => {
        mockSource();
        renderBar();

        expect(screen.getByRole('link', {name: 'acme/skills/skills/refund rules (main)'})).toHaveAttribute(
            'href',
            'https://github.com/acme/skills/tree/abc/skills/refund%20rules'
        );
        expect(checkMutate).not.toHaveBeenCalled();
        expect(screen.queryByRole('button', {name: 'Review update'})).not.toBeInTheDocument();
    });

    it('checks once when the last check is older than an hour', () => {
        mockSource({checkedDate: Date.now() - 2 * 60 * 60 * 1000});

        const {rerender} = renderBar();

        rerender(
            <QueryClientProvider client={new QueryClient()}>
                <AiSkillSourceBar onUpdated={vi.fn()} skillId="7" unsavedChanges />
            </QueryClientProvider>
        );

        expect(checkMutate).toHaveBeenCalledTimes(1);
        expect(checkMutate).toHaveBeenCalledWith({id: '7'});
    });

    it('opens the review of an available update', async () => {
        mockSource({updateAvailable: true});
        renderBar();

        await userEvent.click(screen.getByRole('button', {name: 'Review update'}));

        expect(screen.getByTestId('update-dialog')).toBeInTheDocument();
    });

    it('checks and unlinks on request', async () => {
        mockSource();
        renderBar();

        await userEvent.click(screen.getByRole('button', {name: 'Check for updates'}));
        await userEvent.click(screen.getByRole('button', {name: 'Unlink'}));

        expect(checkMutate).toHaveBeenCalledWith({id: '7'});
        expect(unlinkMutate).toHaveBeenCalledWith({id: '7'});
    });

    it('shows why a check failed', () => {
        useCheckAiSkillUpdateMutation.mockReturnValue({
            error: new Error('GitHub could not be reached.'),
            isPending: false,
            mutate: checkMutate,
        });
        mockSource();
        renderBar();

        expect(screen.getByText('GitHub could not be reached.')).toBeInTheDocument();
    });
});

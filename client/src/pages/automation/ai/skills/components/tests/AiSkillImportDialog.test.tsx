import {render, resetAll, screen, userEvent} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkillImportDialog from '../AiSkillImportDialog';

const {importMutate, useAiSkillImportPreviewQuery, useImportAiSkillsMutation} = vi.hoisted(() => ({
    importMutate: vi.fn(),
    useAiSkillImportPreviewQuery: vi.fn(),
    useImportAiSkillsMutation: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<Record<string, unknown>>()),
    useAiSkillImportPreviewQuery,
    useImportAiSkillsMutation,
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: [{id: 5, name: 'Acme GitHub'}]}),
}));

const preview = {
    branch: 'main',
    candidates: [
        {
            description: 'Refund rules',
            fileCount: 2,
            name: 'refunds',
            path: 'skills/refunds',
            problem: null,
            scriptCount: 1,
            size: 2048,
        },
        {
            description: null,
            fileCount: 1,
            name: 'shipping',
            path: 'skills/shipping',
            problem: null,
            scriptCount: 0,
            size: 100,
        },
        {
            description: null,
            fileCount: 1,
            name: 'links',
            path: 'links',
            problem: 'It contains a symbolic link',
            scriptCount: 0,
            size: 1,
        },
    ],
    commitSha: 'abcdef1234567890',
    repositoryName: 'skills',
    repositoryOwner: 'acme',
};

const onCreated = vi.fn();
const onOpenChange = vi.fn();

const renderDialog = () =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AiSkillImportDialog onCreated={onCreated} onOpenChange={onOpenChange} />
        </QueryClientProvider>
    );

const findSkills = async () => {
    await userEvent.type(screen.getByLabelText('Repository'), ' acme/skills ');
    await userEvent.click(screen.getByRole('button', {name: 'Find skills'}));
};

describe('AiSkillImportDialog', () => {
    beforeEach(() => {
        useAiSkillImportPreviewQuery.mockImplementation((_variables: unknown, {enabled}: {enabled: boolean}) => ({
            data: enabled ? {aiSkillImportPreview: preview} : undefined,
            error: null,
            isFetching: false,
            refetch: vi.fn(),
        }));
        useImportAiSkillsMutation.mockImplementation(
            ({onSuccess}: {onSuccess: (data: {importAiSkills: {id: string}[]}) => void}) => ({
                isPending: false,
                mutate: (variables: {input: {paths: string[]}}) => {
                    importMutate(variables);

                    onSuccess({importAiSkills: variables.input.paths.map((path) => ({id: path}))});
                },
            })
        );
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    it('needs a repository before it looks for skills', () => {
        renderDialog();

        expect(screen.getByRole('button', {name: 'Find skills'})).toBeDisabled();
    });

    it('lists the skills and imports the chosen ones from the previewed commit', async () => {
        renderDialog();

        await findSkills();

        expect(useAiSkillImportPreviewQuery).toHaveBeenLastCalledWith(
            {branch: undefined, connectionId: undefined, path: undefined, repository: 'acme/skills'},
            expect.objectContaining({enabled: true})
        );
        expect(screen.getByRole('button', {name: 'Import'})).toBeDisabled();
        expect(screen.getAllByText(/that an agent can run/)).toHaveLength(1);

        await userEvent.click(screen.getByLabelText('refunds'));
        await userEvent.click(screen.getByRole('button', {name: 'Import'}));

        expect(importMutate).toHaveBeenCalledWith({
            input: {
                branch: 'main',
                commitSha: 'abcdef1234567890',
                connectionId: undefined,
                linked: true,
                paths: ['skills/refunds'],
                repositoryName: 'skills',
                repositoryOwner: 'acme',
            },
        });
        expect(onOpenChange).toHaveBeenCalledWith(false);
        expect(onCreated).toHaveBeenCalledWith('skills/refunds');
    });

    it('imports several skills without a link', async () => {
        renderDialog();

        await findSkills();

        await userEvent.click(screen.getByLabelText('refunds'));
        await userEvent.click(screen.getByLabelText('shipping'));
        await userEvent.click(screen.getByLabelText('Keep linked to the repository'));
        await userEvent.click(screen.getByRole('button', {name: 'Import (2)'}));

        expect(importMutate.mock.calls[0][0].input).toMatchObject({
            linked: false,
            paths: ['skills/refunds', 'skills/shipping'],
        });
        expect(onCreated).toHaveBeenCalledWith(null);
    });

    it('does not let a skill with a problem be chosen', async () => {
        renderDialog();

        await findSkills();

        expect(screen.getByLabelText('links')).toBeDisabled();
        expect(screen.getByText('It contains a symbolic link')).toBeInTheDocument();
    });

    it('keeps the entered repository after going back', async () => {
        renderDialog();

        await findSkills();

        await userEvent.click(screen.getByRole('button', {name: 'Back'}));

        expect(screen.getByLabelText('Repository')).toHaveValue(' acme/skills ');
    });

    it('shows why the repository could not be read', async () => {
        useAiSkillImportPreviewQuery.mockImplementation((_variables: unknown, {enabled}: {enabled: boolean}) => ({
            data: undefined,
            error: enabled ? new Error('A private repository needs a GitHub connection.') : null,
            isFetching: false,
            refetch: vi.fn(),
        }));

        renderDialog();

        await findSkills();

        expect(screen.getByRole('alert')).toHaveTextContent('A private repository needs a GitHub connection.');
        expect(screen.getByRole('button', {name: 'Find skills'})).toBeEnabled();
    });
});

import {AiSkillUsage, AiSkillUsages} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkillDeleteAlertDialog from '../AiSkillDeleteAlertDialog';

const {useAiSkillUsagesQuery} = vi.hoisted(() => ({useAiSkillUsagesQuery: vi.fn()}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<Record<string, unknown>>()),
    useAiSkillUsagesQuery,
}));

const usage = (values: Partial<AiSkillUsage>): AiSkillUsage => ({
    aiSkillVersion: 2,
    behind: false,
    ownerName: 'Support bot',
    ownerType: 'PROJECT',
    ownerVersion: 7,
    pinned: false,
    workflowId: 'workflow-1',
    workflowLabel: 'Handle refund',
    ...values,
});

const noUsages: AiSkillUsages = {drafts: [], hiddenDraftCount: 0, hiddenPublishedCount: 0, published: []};

const onDelete = vi.fn();

const renderDialog = (version?: number) =>
    render(<AiSkillDeleteAlertDialog onClose={vi.fn()} onDelete={onDelete} skillId="7" version={version} />);

describe('AiSkillDeleteAlertDialog', () => {
    beforeEach(() => {
        onDelete.mockReset();
        useAiSkillUsagesQuery.mockReset();
    });

    it('keeps the short text for a skill nobody uses', async () => {
        useAiSkillUsagesQuery.mockReturnValue({data: {aiSkillUsages: noUsages}, isError: false, isFetching: false});

        renderDialog();

        expect(
            screen.getByText('This action cannot be undone. This will permanently delete the skill.')
        ).toBeInTheDocument();
        expect(screen.queryByText(/Published workflows keep using/)).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Delete'}));

        expect(onDelete).toHaveBeenCalled();
    });

    it('names the workflows that use the skill', () => {
        useAiSkillUsagesQuery.mockReturnValue({
            data: {aiSkillUsages: {...noUsages, hiddenDraftCount: 1, hiddenPublishedCount: 2, published: [usage({})]}},
            isError: false,
            isFetching: false,
        });

        renderDialog();

        expect(screen.getByText('Published workflows keep using this skill.')).toBeInTheDocument();
        expect(screen.getByText('Drafts that use it will stop working until you remove it.')).toBeInTheDocument();
        expect(screen.getByText('Support bot, version 7, "Handle refund"')).toBeInTheDocument();
        expect(screen.getByText('and 2 more you cannot see')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Delete'})).toBeEnabled();
    });

    it('does not delete before the usages have loaded', () => {
        useAiSkillUsagesQuery.mockReturnValue({data: undefined, isError: false, isFetching: true});

        renderDialog();

        expect(screen.getByRole('status')).toHaveTextContent('Checking where it is used...');
        expect(screen.getByRole('button', {name: 'Delete'})).toBeDisabled();
    });

    it('says so and allows deleting when the usages cannot be loaded', () => {
        useAiSkillUsagesQuery.mockReturnValue({data: undefined, isError: true, isFetching: false});

        renderDialog();

        expect(screen.getByRole('alert')).toHaveTextContent('Could not check where it is used.');
        expect(screen.getByRole('button', {name: 'Delete'})).toBeEnabled();
    });

    it('asks only for the usages of the version when a version is deleted', () => {
        useAiSkillUsagesQuery.mockReturnValue({
            data: {aiSkillUsages: {...noUsages, published: [usage({})]}},
            isError: false,
            isFetching: false,
        });

        renderDialog(2);

        expect(useAiSkillUsagesQuery).toHaveBeenCalledWith({id: '7', version: 2}, expect.anything());
        expect(
            screen.getByText('This action cannot be undone. This will permanently delete version 2.')
        ).toBeInTheDocument();
        expect(screen.getByText(/Published workflows keep using this version/)).toBeInTheDocument();
        expect(screen.queryByText(/Drafts that pin it/)).not.toBeInTheDocument();
    });
});

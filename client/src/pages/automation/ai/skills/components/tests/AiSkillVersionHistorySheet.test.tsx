import {AiSkillUsages, AiSkillVersion} from '@/shared/middleware/graphql';
import {act, render, screen, userEvent, within} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkillVersionHistorySheet from '../AiSkillVersionHistorySheet';

const {
    deleteMutate,
    invalidateSkillQueries,
    mutationOptions,
    restoreMutate,
    toast,
    useAiSkillUsagesQuery,
    useAiSkillVersionsQuery,
} = vi.hoisted(() => ({
    deleteMutate: vi.fn(),
    invalidateSkillQueries: vi.fn(),
    mutationOptions: {} as Record<
        string,
        {onError: (error: Error) => void; onSuccess: (data: unknown, variables: unknown) => void}
    >,
    restoreMutate: vi.fn(),
    toast: {error: vi.fn(), info: vi.fn(), success: vi.fn()},
    useAiSkillUsagesQuery: vi.fn(),
    useAiSkillVersionsQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<Record<string, unknown>>()),
    useAiSkillUsagesQuery,
    useAiSkillVersionFilesQuery: ({version}: {version: number}) => ({
        data: {aiSkillVersionFiles: [{binary: false, contentHash: String(version), path: 'SKILL.md'}]},
        isError: false,
        isLoading: false,
    }),
    useAiSkillVersionsQuery,
    useDeleteAiSkillVersionMutation: (options: (typeof mutationOptions)[string]) => {
        mutationOptions.delete = options;

        return {isPending: false, mutate: deleteMutate};
    },
    useRestoreAiSkillVersionMutation: (options: (typeof mutationOptions)[string]) => {
        mutationOptions.restore = options;

        return {isPending: false, mutate: restoreMutate};
    },
}));

vi.mock('@/pages/automation/ai/skills/utils/invalidateSkillQueries', () => ({default: invalidateSkillQueries}));

vi.mock('sonner', () => ({toast}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillVersionCompareDialog', () => ({
    default: ({
        initialBaseVersion,
        initialPath,
        initialVersion,
    }: {
        initialBaseVersion: number;
        initialPath?: string;
        initialVersion: number;
    }) => <div data-testid="compare">{`${initialBaseVersion}|${initialVersion}|${initialPath ?? ''}`}</div>,
}));

const version = (values: Partial<AiSkillVersion>): AiSkillVersion => ({
    createdBy: 'marko',
    createdDate: new Date(2026, 11, 12, 10, 12).getTime(),
    description: 'Refund rules',
    latest: false,
    name: 'refunds',
    version: 1,
    ...values,
});

const noUsages: AiSkillUsages = {drafts: [], hiddenDraftCount: 0, hiddenPublishedCount: 0, published: []};

const onClose = vi.fn();
const onRestored = vi.fn();

const renderSheet = (unsavedChanges = false) =>
    render(
        <AiSkillVersionHistorySheet
            onClose={onClose}
            onRestored={onRestored}
            skillId="7"
            skillName="policy"
            unsavedChanges={unsavedChanges}
        />
    );

const openMenu = async (versionNumber: number) =>
    userEvent.click(screen.getByRole('button', {name: `Version ${versionNumber} actions`}));

describe('AiSkillVersionHistorySheet', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        useAiSkillVersionsQuery.mockReturnValue({
            data: {
                aiSkillVersions: [
                    version({createdBy: 'ana', latest: true, name: 'policy', restoredFromVersion: 1, version: 4}),
                    version({version: 2}),
                    version({version: 1}),
                ],
            },
            isError: false,
            isLoading: false,
        });
        useAiSkillUsagesQuery.mockReturnValue({
            data: {aiSkillUsages: noUsages},
            isError: false,
            isFetching: false,
            isLoading: false,
        });
    });

    it('shows the author, the date, the latest version and where it was restored from', () => {
        renderSheet();

        const items = within(screen.getByRole('list', {name: 'Skill versions'})).getAllByRole('listitem');

        expect(items).toHaveLength(3);
        expect(within(items[0]).getByText('V4')).toBeInTheDocument();
        expect(within(items[0]).getByText('ana')).toBeInTheDocument();
        expect(within(items[0]).getByText('Latest')).toBeInTheDocument();
        expect(within(items[0]).getByText('Restored from version 1')).toBeInTheDocument();
        expect(within(items[0]).getByText(/12/, {selector: 'span'})).toBeInTheDocument();
        expect(within(items[1]).queryByText('Latest')).not.toBeInTheDocument();
        expect(screen.queryByText('Published')).not.toBeInTheDocument();
    });

    it('offers no restore or delete on the latest version', async () => {
        renderSheet();

        await openMenu(4);

        expect(screen.getByRole('menuitem', {name: 'Compare with previous'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Restore'})).not.toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Delete'})).not.toBeInTheDocument();
    });

    it('compares an older version with the latest', async () => {
        renderSheet();

        await openMenu(1);
        await userEvent.click(screen.getByRole('menuitem', {name: 'Compare with latest'}));

        expect(screen.getByTestId('compare')).toHaveTextContent('1|4|');
    });

    it('shows the changes since the version before and opens a file', async () => {
        renderSheet();

        await userEvent.click(screen.getByRole('button', {name: 'Toggle changes of version 4'}));

        expect(screen.getByText('Changes since version 2')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Changed SKILL.md'}));

        expect(screen.getByTestId('compare')).toHaveTextContent('2|4|SKILL.md');
    });

    it('asks before it restores', async () => {
        renderSheet(true);

        await openMenu(1);
        await userEvent.click(screen.getByRole('menuitem', {name: 'Restore'}));

        expect(restoreMutate).not.toHaveBeenCalled();
        expect(screen.getByText(/Your unsaved changes will be lost/)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Restore'}));

        expect(restoreMutate).toHaveBeenCalledWith({id: '7', version: 1});
    });

    it.each([
        [5, false, 'success', 'Restored version 1.'],
        [5, true, 'success', 'Restored version 1. The name was kept because another skill already uses "refunds".'],
        [4, false, 'info', 'Nothing to restore. The latest version already has the content of version 1.'],
    ] as const)('tells the result of a restore (%s, %s)', (resultVersion, nameKept, type, message) => {
        renderSheet();

        act(() =>
            mutationOptions.restore.onSuccess(
                {restoreAiSkillVersion: {aiSkill: {id: '7', name: 'policy'}, nameKept, version: resultVersion}},
                {id: '7', version: 1}
            )
        );

        expect(toast[type]).toHaveBeenCalledWith(message);
        expect(invalidateSkillQueries).toHaveBeenCalled();
        expect(onRestored).toHaveBeenCalled();
    });

    it.each([
        ['restore', 'Failed to restore the version'],
        ['delete', 'Failed to delete the version'],
    ])('loads the versions again after a failed %s', (operation, message) => {
        renderSheet();

        act(() => mutationOptions[operation].onError(new Error('Version 2 of the skill no longer exists')));

        expect(toast.error).toHaveBeenCalledWith(message, {description: 'Version 2 of the skill no longer exists'});
        expect(invalidateSkillQueries).toHaveBeenCalled();
    });

    it('deletes a version after the usage check', async () => {
        renderSheet();

        await openMenu(2);
        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(useAiSkillUsagesQuery).toHaveBeenCalledWith({id: '7', version: 2}, expect.anything());

        await userEvent.click(screen.getByRole('button', {name: 'Delete'}));

        expect(deleteMutate).toHaveBeenCalledWith({id: '7', version: 2});
    });

    it('says when no workflow uses the skill', () => {
        renderSheet();

        expect(screen.getByText('No workflow uses this skill.')).toBeInTheDocument();
    });

    it('says when the versions cannot be loaded', () => {
        useAiSkillVersionsQuery.mockReturnValue({data: undefined, isError: true, isLoading: false});

        renderSheet();

        expect(screen.getByText("Couldn't load the versions.")).toBeInTheDocument();
    });
});

import {AiSkillVersion} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkillVersionCompareDialog from '../AiSkillVersionCompareDialog';

const {useAiSkillVersionFileContentQuery, useAiSkillVersionFilesQuery} = vi.hoisted(() => ({
    useAiSkillVersionFileContentQuery: vi.fn(),
    useAiSkillVersionFilesQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<Record<string, unknown>>()),
    useAiSkillVersionFileContentQuery,
    useAiSkillVersionFilesQuery,
}));

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => ({
    default: ({language, modified, original}: {language: string; modified: string; original: string}) => (
        <div data-testid="diff">{`${language}|${original}|${modified}`}</div>
    ),
}));

const files: Record<number, {binary: boolean; contentHash: string; path: string}[]> = {
    1: [
        {binary: false, contentHash: '1', path: 'SKILL.md'},
        {binary: true, contentHash: '1', path: 'logo.png'},
        {binary: false, contentHash: '1', path: 'old.py'},
    ],
    2: [
        {binary: false, contentHash: '2', path: 'SKILL.md'},
        {binary: true, contentHash: '2', path: 'logo.png'},
        {binary: false, contentHash: '1', path: 'added.py'},
    ],
};

const versions = [2, 1].map((version) => ({
    createdBy: 'ana',
    createdDate: 0,
    latest: version === 2,
    name: 'notes',
    version,
})) as AiSkillVersion[];

const renderDialog = (initialPath?: string, initialBaseVersion = 1) =>
    render(
        <AiSkillVersionCompareDialog
            initialBaseVersion={initialBaseVersion}
            initialPath={initialPath}
            initialVersion={2}
            onClose={vi.fn()}
            skillId="7"
            versions={versions}
        />
    );

describe('AiSkillVersionCompareDialog', () => {
    beforeEach(() => {
        useAiSkillVersionFilesQuery.mockImplementation(({version}: {version: number}) => ({
            data: {aiSkillVersionFiles: files[version]},
            isError: false,
            isLoading: false,
        }));
        useAiSkillVersionFileContentQuery.mockImplementation(
            ({path, version}: {path: string; version: number}, {enabled}: {enabled: boolean}) => ({
                data: enabled ? {aiSkillVersionFileContent: `${path}@${version}`} : undefined,
                isError: false,
                isLoading: false,
            })
        );
    });

    it('lists the changed files', () => {
        renderDialog();

        expect(screen.getByRole('button', {name: 'Changed SKILL.md'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Changed logo.png'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Added added.py'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Removed old.py'})).toBeInTheDocument();
    });

    it('opens the first changed file, not the first added one', () => {
        renderDialog();

        expect(screen.getByRole('button', {name: 'Changed logo.png'})).toHaveAttribute('aria-current', 'true');
        expect(screen.getByText('Binary or large file changed')).toBeInTheDocument();
        expect(screen.queryByTestId('diff')).not.toBeInTheDocument();
    });

    it('shows both contents of a changed text file', async () => {
        renderDialog('SKILL.md');

        expect(await screen.findByTestId('diff')).toHaveTextContent('markdown|SKILL.md@1|SKILL.md@2');
    });

    it('shows an added and a removed file against an empty one', async () => {
        renderDialog('added.py');

        expect(await screen.findByTestId('diff')).toHaveTextContent('python||added.py@2');

        await userEvent.click(screen.getByRole('button', {name: 'Removed old.py'}));

        expect(await screen.findByTestId('diff')).toHaveTextContent('python|old.py@1|');
    });

    it('says when the versions have the same files', () => {
        renderDialog(undefined, 2);

        expect(screen.getByText('The files of these versions are the same.')).toBeInTheDocument();
    });
});

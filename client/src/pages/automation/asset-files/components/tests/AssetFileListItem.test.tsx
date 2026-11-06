import {assetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import {AssetFile, AssetFileSource} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AssetFileList from '../AssetFileList';
import AssetFileListItem from '../AssetFileListItem';

interface MutationOptionsI {
    onSuccess: (data?: unknown) => void;
}

const hoisted = vi.hoisted(() => ({
    disableMutate: vi.fn(),
    disableOptions: {} as {current?: MutationOptionsI},
    enableMutate: vi.fn(),
    enableOptions: {} as {current?: MutationOptionsI},
    tagListProps: [] as Array<Record<string, unknown>>,
    toast: {success: vi.fn()},
    updateTagsOptions: {} as {current?: MutationOptionsI},
    writeText: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/middleware/graphql')>();

    return {
        ...actual,
        useDisableAssetFilePublicLinkMutation: (options: MutationOptionsI) => {
            hoisted.disableOptions.current = options;

            return {mutate: hoisted.disableMutate};
        },
        useEnableAssetFilePublicLinkMutation: (options: MutationOptionsI) => {
            hoisted.enableOptions.current = options;

            return {mutate: hoisted.enableMutate};
        },
        useUpdateAssetFileTagsMutation: (options: MutationOptionsI) => {
            hoisted.updateTagsOptions.current = options;

            return {mutate: vi.fn()};
        },
    };
});

vi.mock('@/shared/components/TagList', () => ({
    default: (props: Record<string, unknown>) => {
        hoisted.tagListProps.push(props);

        return (
            <button data-testid="tag-list" type="button">
                tags
            </button>
        );
    },
}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

const baseFile: AssetFile = {
    createdBy: 'user@localhost',
    createdDate: 1700000000000,
    description: null,
    downloadUrl: '/downloads/1',
    environmentId: '0',
    id: '1',
    lastModifiedBy: 'user@localhost',
    lastModifiedDate: 1700000000000,
    mimeType: 'text/markdown',
    name: 'spec.md',
    publicLinkUrl: null,
    sizeBytes: 2048,
    source: AssetFileSource.UserUpload,
    tags: [{id: '10', name: 'docs'}],
} as AssetFile;

const renderItem = (file: Partial<AssetFile> = {}, handlers = {onDelete: vi.fn(), onRename: vi.fn()}) => {
    render(
        <AssetFileListItem
            file={{...baseFile, ...file}}
            onDelete={handlers.onDelete}
            onRename={handlers.onRename}
            remainingTags={[{id: '11', name: 'specs'}]}
        />
    );

    return handlers;
};

const openMenu = async () => {
    await userEvent.click(screen.getByRole('button', {name: 'File menu'}));
};

beforeEach(() => {
    windowResizeObserver();

    hoisted.tagListProps = [];

    assetFilesStore.setState({searchQuery: '', selectedFileId: null, selectedTagIds: []});

    Object.defineProperty(navigator, 'clipboard', {
        configurable: true,
        value: {writeText: hoisted.writeText},
    });
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('AssetFileListItem', () => {
    it('renders the name, size, date and upload badge', () => {
        renderItem();

        expect(screen.getByText('spec.md')).toBeInTheDocument();
        expect(screen.getByText('2.0 KB')).toBeInTheDocument();
        expect(screen.getByText(new Date(1700000000000).toLocaleString())).toBeInTheDocument();
        expect(screen.getByText('Upload')).toBeInTheDocument();
    });

    it('renders the AI badge for generated files', () => {
        renderItem({mimeType: 'image/png', source: AssetFileSource.AiGenerated});

        expect(screen.getByText('AI')).toBeInTheDocument();
    });

    it('renders a binary file without size or date', () => {
        renderItem({lastModifiedDate: null, mimeType: 'application/zip', sizeBytes: 0, tags: []});

        expect(screen.getByText('0 B')).toBeInTheDocument();
        expect(hoisted.tagListProps.at(-1)?.tags).toEqual([]);
    });

    it('opens the file when the row is clicked', async () => {
        renderItem();

        await userEvent.click(screen.getByTestId('asset-file-list-item-1'));

        expect(assetFilesStore.getState().selectedFileId).toBe(1);
    });

    it('opens the file from the keyboard through the name button', async () => {
        renderItem();

        screen.getByTestId('asset-file-name-1').focus();

        await userEvent.keyboard('{Enter}');

        expect(assetFilesStore.getState().selectedFileId).toBe(1);
    });

    it('does not open the file when the tag list is clicked', async () => {
        renderItem();

        await userEvent.click(screen.getByTestId('tag-list'));

        expect(assetFilesStore.getState().selectedFileId).toBeNull();
    });

    it('builds the tag update request from the new tags', () => {
        renderItem();

        const tagListProps = hoisted.tagListProps.at(-1)!;
        const getRequest = tagListProps.getRequest as (id: number, tags: Array<{id?: number; name: string}>) => unknown;

        expect(tagListProps.tags).toEqual([{id: 10, name: 'docs'}]);
        expect(tagListProps.remainingTags).toEqual([{id: 11, name: 'specs'}]);
        expect(getRequest(1, [{id: 10, name: 'docs'}, {name: 'new'}])).toEqual({
            input: {
                id: '1',
                tags: [
                    {id: '10', name: 'docs'},
                    {id: undefined, name: 'new'},
                ],
            },
        });
    });

    it('refreshes the file queries after the tags change', () => {
        renderItem();

        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        hoisted.updateTagsOptions.current!.onSuccess();

        expect(invalidateQueriesSpy.mock.calls.map(([filters]) => filters?.queryKey)).toEqual([
            ['GetAssetFiles'],
            ['GetAssetFile', {id: '1'}],
            ['GetAssetFileTags'],
        ]);

        invalidateQueriesSpy.mockRestore();
    });

    it('opens the file from the Edit menu item without the row click', async () => {
        renderItem();

        await openMenu();
        await userEvent.click(screen.getByText('Edit'));

        expect(assetFilesStore.getState().selectedFileId).toBe(1);
    });

    it('offers a download link', async () => {
        renderItem();

        await openMenu();

        const downloadLink = screen.getByText('Download').closest('a');

        expect(downloadLink).toHaveAttribute('href', '/downloads/1');
        expect(downloadLink).toHaveAttribute('download', 'spec.md');
    });

    it('calls onRename and onDelete from the menu', async () => {
        const {onDelete, onRename} = renderItem();

        await openMenu();
        await userEvent.click(screen.getByText('Rename'));

        expect(onRename).toHaveBeenCalledWith('1', 'spec.md');

        await openMenu();
        await userEvent.click(screen.getByText('Delete'));

        expect(onDelete).toHaveBeenCalledWith('1', 'spec.md');
        expect(assetFilesStore.getState().selectedFileId).toBeNull();
    });

    it('enables a public link and copies it', async () => {
        renderItem();

        await openMenu();
        await userEvent.click(screen.getByText('Enable public link'));

        expect(hoisted.enableMutate).toHaveBeenCalledWith({id: '1'});

        hoisted.enableOptions.current!.onSuccess({enableAssetFilePublicLink: {publicLinkUrl: '/public/abc'}});

        expect(hoisted.writeText).toHaveBeenCalledWith(`${window.location.origin}/public/abc`);
        expect(hoisted.toast.success).toHaveBeenCalledWith('Public link enabled and copied to clipboard');
    });

    it('does not copy when enabling returns no public link', () => {
        renderItem();

        hoisted.enableOptions.current!.onSuccess({enableAssetFilePublicLink: {publicLinkUrl: null}});

        expect(hoisted.writeText).not.toHaveBeenCalled();
        expect(hoisted.toast.success).not.toHaveBeenCalled();
    });

    it('copies and disables an existing public link', async () => {
        renderItem({publicLinkUrl: '/public/xyz'});

        await openMenu();
        await userEvent.click(screen.getByText('Copy public link'));

        expect(hoisted.writeText).toHaveBeenCalledWith(`${window.location.origin}/public/xyz`);
        expect(hoisted.toast.success).toHaveBeenCalledWith('Public link copied to clipboard');

        await openMenu();
        await userEvent.click(screen.getByText('Disable public link'));

        expect(hoisted.disableMutate).toHaveBeenCalledWith({id: '1'});

        hoisted.disableOptions.current!.onSuccess();

        expect(hoisted.toast.success).toHaveBeenCalledWith('Public link disabled');
    });
});

describe('AssetFileList', () => {
    it('renders an item per file with the tags the file does not have yet', () => {
        render(
            <AssetFileList
                files={[baseFile, {...baseFile, id: '2', name: 'other.md', tags: []}]}
                onDelete={vi.fn()}
                onRename={vi.fn()}
                tags={[
                    {id: '10', name: 'docs'},
                    {id: '11', name: 'specs'},
                ]}
            />
        );

        expect(screen.getByTestId('asset-file-list-item-1')).toBeInTheDocument();
        expect(screen.getByTestId('asset-file-list-item-2')).toBeInTheDocument();
        expect(hoisted.tagListProps.at(-2)?.remainingTags).toEqual([{id: 11, name: 'specs'}]);
        expect(hoisted.tagListProps.at(-1)?.remainingTags).toEqual([
            {id: 10, name: 'docs'},
            {id: 11, name: 'specs'},
        ]);
    });
});

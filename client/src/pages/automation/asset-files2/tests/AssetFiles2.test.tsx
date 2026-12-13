import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {assetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import {AssetFile, AssetFileSource} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent, windowResizeObserver, within} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AssetFiles2 from '../AssetFiles2';

const hoisted = vi.hoisted(() => ({
    deleteMutate: vi.fn(),
    mockUseDeleteAssetFileMutation: vi.fn(),
    mockUseGetAssetFileTagsQuery: vi.fn(),
    mockUseGetAssetFilesQuery: vi.fn(),
    mockUseUpdateAssetFileMutation: vi.fn(),
    updateMutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useDeleteAssetFileMutation: hoisted.mockUseDeleteAssetFileMutation,
        useGetAssetFileTagsQuery: hoisted.mockUseGetAssetFileTagsQuery,
        useGetAssetFilesQuery: hoisted.mockUseGetAssetFilesQuery,
        useUpdateAssetFileMutation: hoisted.mockUseUpdateAssetFileMutation,
    };
});

vi.mock('@/pages/automation/asset-files/hooks/useAssetFileUpload', () => ({
    useAssetFileUpload: () => ({progress: 0, upload: vi.fn()}),
}));

vi.mock('@/pages/automation/asset-files/hooks/useAssetFilePublicLink', () => ({
    default: () => ({
        handleCopyPublicLinkClick: vi.fn(),
        handleDisablePublicLinkClick: vi.fn(),
        handleEnablePublicLinkClick: vi.fn(),
    }),
}));

vi.mock('@/pages/automation/asset-files/components/AssetFileTagList', () => ({
    default: () => <div data-testid="asset-file-tag-list" />,
}));

vi.mock('@/pages/automation/asset-files/components/AssetFileDetailSheet', () => ({
    default: () => <div data-testid="asset-file-detail-sheet" />,
}));

vi.mock('@/shared/hooks/useOnEnvironmentChange', () => ({
    useOnEnvironmentChange: vi.fn(),
}));

const createFile = (overrides: Partial<AssetFile>): AssetFile =>
    ({
        description: null,
        downloadUrl: '/downloads/1',
        id: '1',
        lastModifiedDate: 1700000000000,
        mimeType: 'text/markdown',
        name: 'spec.md',
        sizeBytes: 128,
        source: AssetFileSource.UserUpload,
        tags: [],
        ...overrides,
    }) as AssetFile;

const FILES = [
    createFile({id: '1', lastModifiedDate: 1700000000000, name: 'spec.md', sizeBytes: 128}),
    createFile({
        id: '2',
        lastModifiedDate: 1710000000000,
        name: 'Report.pdf',
        sizeBytes: 4096,
        source: AssetFileSource.AiGenerated,
    }),
    createFile({id: '3', lastModifiedDate: 1690000000000, name: 'avatar.png', sizeBytes: 2048}),
];

const mockFiles = (files: AssetFile[], unfilteredFiles?: AssetFile[]) => {
    hoisted.mockUseGetAssetFilesQuery.mockImplementation((_variables: unknown, options?: unknown) => {
        if (options !== undefined) {
            return {data: unfilteredFiles ? {assetFiles: unfilteredFiles} : undefined};
        }

        return {data: {assetFiles: files}, error: null, isLoading: false, refetch: vi.fn()};
    });
};

const renderPage = (initialEntry = '/automation/asset-files2') =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[initialEntry]}>
                <Routes>
                    <Route element={<AssetFiles2 />} path="/automation/asset-files2/:fileId?" />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

const getFileNames = () =>
    within(screen.getByRole('list', {name: 'Files'}))
        .getAllByRole('listitem')
        .map((listItem) => listItem.querySelector('button')?.textContent);

beforeEach(() => {
    windowResizeObserver();

    assetFilesStore.setState({searchQuery: '', selectedFileId: null, selectedTagIds: []});

    hoisted.mockUseGetAssetFileTagsQuery.mockReturnValue({
        data: {assetFileTags: [{id: '7', name: 'docs'}]},
        isLoading: false,
    });
    hoisted.mockUseDeleteAssetFileMutation.mockReturnValue({isPending: false, mutate: hoisted.deleteMutate});
    hoisted.mockUseUpdateAssetFileMutation.mockReturnValue({isPending: false, mutate: hoisted.updateMutate});
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('AssetFiles2', () => {
    it('lists the files sorted by name with a count in the title', () => {
        mockFiles(FILES);

        renderPage();

        expect(screen.getByRole('heading', {name: /All files/})).toBeInTheDocument();
        expect(screen.getByLabelText('3 files')).toBeInTheDocument();
        expect(getFileNames()).toEqual(['avatar.png', 'Report.pdf', 'spec.md']);
        expect(screen.getByText('4.0 KB')).toBeInTheDocument();
    });

    it('marks only generated files with the AI badge', () => {
        mockFiles(FILES);

        renderPage();

        expect(screen.getAllByText('AI')).toHaveLength(1);
        expect(screen.queryByText('Upload', {selector: 'span'})).not.toBeInTheDocument();
    });

    it('sorts the files by size from the column header', async () => {
        mockFiles(FILES);

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Size/}));

        expect(getFileNames()).toEqual(['Report.pdf', 'avatar.png', 'spec.md']);
    });

    it('filters the files by name', async () => {
        mockFiles(FILES);

        renderPage();

        await userEvent.type(screen.getByPlaceholderText('Search files'), 'report');

        expect(getFileNames()).toEqual(['Report.pdf']);
    });

    it('shows only the files of the source in the link', () => {
        mockFiles(FILES);

        renderPage('/automation/asset-files2?source=AI_GENERATED');

        expect(getFileNames()).toEqual(['Report.pdf']);
        expect(screen.getByLabelText('1 file')).toBeInTheDocument();
    });

    it('filters the files by source from the toolbar', async () => {
        mockFiles(FILES);

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort/}));

        expect(screen.getByText('Source')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('menuitemradio', {name: /Generated/}));

        expect(getFileNames()).toEqual(['Report.pdf']);
    });

    it('opens the file details when a row is clicked', async () => {
        mockFiles(FILES);

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'spec.md'}));

        expect(assetFilesStore.getState().selectedFileId).toBe(1);
    });

    it('opens the file details from a deep link', () => {
        mockFiles(FILES);

        renderPage('/automation/asset-files2/2');

        expect(assetFilesStore.getState().selectedFileId).toBe(2);
    });

    it('renames a file from its menu', async () => {
        mockFiles(FILES);

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for spec.md'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Rename'}));

        const nameInput = screen.getByPlaceholderText('Enter new file name');

        expect(nameInput).toHaveValue('spec.md');

        await userEvent.clear(nameInput);
        await userEvent.type(nameInput, 'notes.md');
        await userEvent.click(screen.getByRole('button', {name: 'Rename'}));

        expect(hoisted.updateMutate).toHaveBeenCalledWith({input: {id: '1', name: 'notes.md'}});
    });

    it('shows the first-run state when there are no files', () => {
        mockFiles([]);

        renderPage();

        expect(screen.getByRole('heading', {name: 'Upload your first file'})).toBeInTheDocument();
        expect(screen.queryByRole('list', {name: 'Files'})).not.toBeInTheDocument();
    });

    it('explains an empty tag instead of showing the first-run state', () => {
        mockFiles([], FILES);

        renderPage('/automation/asset-files2?tagId=7');

        expect(screen.getByText('No matching files')).toBeInTheDocument();
        expect(screen.getByRole('heading', {name: /Tagged “docs”/})).toBeInTheDocument();
    });
});

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {assetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import {AssetFile, AssetFileSource} from '@/shared/middleware/graphql';
import {
    act,
    fireEvent,
    render,
    resetAll,
    screen,
    userEvent,
    waitFor,
    windowResizeObserver,
} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AssetFiles from '../AssetFiles';

const hoisted = vi.hoisted(() => ({
    deleteMutate: vi.fn(),
    deleteOptions: {} as {current?: {onSuccess: () => void}},
    environmentChangeCallback: {} as {current?: () => void},
    mockUseDeleteAssetFileMutation: vi.fn(),
    mockUseGetAssetFileQuery: vi.fn(),
    mockUseGetAssetFileTagsQuery: vi.fn(),
    mockUseGetAssetFileTextContentQuery: vi.fn(),
    mockUseGetAssetFilesQuery: vi.fn(),
    mockUseUpdateAssetFileMutation: vi.fn(),
    mockUseUpdateAssetFileTextContentMutation: vi.fn(),
    toast: {error: vi.fn(), success: vi.fn()},
    updateMutate: vi.fn(),
    updateOptions: {} as {current?: {onSuccess: () => void}},
    upload: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useDeleteAssetFileMutation: hoisted.mockUseDeleteAssetFileMutation,
        useGetAssetFileQuery: hoisted.mockUseGetAssetFileQuery,
        useGetAssetFileTagsQuery: hoisted.mockUseGetAssetFileTagsQuery,
        useGetAssetFileTextContentQuery: hoisted.mockUseGetAssetFileTextContentQuery,
        useGetAssetFilesQuery: hoisted.mockUseGetAssetFilesQuery,
        useUpdateAssetFileMutation: hoisted.mockUseUpdateAssetFileMutation,
        useUpdateAssetFileTextContentMutation: hoisted.mockUseUpdateAssetFileTextContentMutation,
    };
});

vi.mock('@/pages/automation/asset-files/hooks/useAssetFileUpload', () => ({
    useAssetFileUpload: () => ({progress: 0, upload: hoisted.upload}),
}));

vi.mock('@/pages/automation/asset-files/components/AssetFileDetailSheet', () => ({
    default: () => <div data-testid="asset-file-detail-sheet-mock" />,
}));

vi.mock('@/shared/hooks/useOnEnvironmentChange', () => ({
    useOnEnvironmentChange: (callback: () => void) => {
        hoisted.environmentChangeCallback.current = callback;
    },
}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

const createFile = (overrides: Partial<AssetFile> = {}): AssetFile =>
    ({
        createdBy: 'user@localhost',
        createdDate: 1700000000000,
        description: null,
        downloadUrl: '/downloads/1',
        id: '1',
        lastModifiedBy: 'user@localhost',
        lastModifiedDate: 1700000000000,
        mimeType: 'text/markdown',
        name: 'spec.md',
        sizeBytes: 128,
        source: AssetFileSource.UserUpload,
        tags: [],
        ...overrides,
    }) as AssetFile;

const refetch = vi.fn();

const mockFiles = (files: AssetFile[], unfilteredFiles?: AssetFile[]) => {
    hoisted.mockUseGetAssetFilesQuery.mockImplementation((_variables: unknown, options?: unknown) => {
        if (options !== undefined) {
            return {data: unfilteredFiles ? {assetFiles: unfilteredFiles} : undefined};
        }

        return {data: {assetFiles: files}, error: null, isLoading: false, refetch};
    });
};

const LocationProbe = () => {
    const location = useLocation();

    return <div data-testid="location">{`${location.pathname}${location.search}`}</div>;
};

const renderPage = (initialEntry = '/files') =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[initialEntry]}>
                <Routes>
                    <Route
                        element={
                            <>
                                <AssetFiles />

                                <LocationProbe />
                            </>
                        }
                        path="/files/:fileId?"
                    />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

beforeEach(() => {
    windowResizeObserver();

    assetFilesStore.setState({searchQuery: '', selectedFileId: null, selectedTagIds: []});

    hoisted.mockUseGetAssetFileTagsQuery.mockReturnValue({data: {assetFileTags: []}, isLoading: false});
    hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: null});
    hoisted.mockUseGetAssetFileTextContentQuery.mockReturnValue({data: null});

    hoisted.mockUseDeleteAssetFileMutation.mockImplementation((options: {onSuccess: () => void}) => {
        hoisted.deleteOptions.current = options;

        return {isPending: false, mutate: hoisted.deleteMutate};
    });
    hoisted.mockUseUpdateAssetFileMutation.mockImplementation((options: {onSuccess: () => void}) => {
        hoisted.updateOptions.current = options;

        return {isPending: false, mutate: hoisted.updateMutate};
    });
    hoisted.mockUseUpdateAssetFileTextContentMutation.mockReturnValue({isPending: false, mutate: vi.fn()});
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('AssetFiles', () => {
    it('renders empty state when no files returned', () => {
        mockFiles([]);

        renderPage();

        expect(screen.getByRole('heading', {name: 'Upload your first file'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How files work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/automation/data/asset-files'
        );
        expect(screen.queryByTestId('asset-file-search')).not.toBeInTheDocument();
    });

    it('renders a row when a file is returned', () => {
        mockFiles([createFile()]);

        renderPage();

        expect(screen.getByText('spec.md')).toBeInTheDocument();
        expect(screen.getByTestId('asset-file-list-item-1')).toBeInTheDocument();
        expect(screen.getByTestId('asset-file-search')).toBeInTheDocument();
    });

    it('renders the loader while files are loading', () => {
        hoisted.mockUseGetAssetFilesQuery.mockReturnValue({data: undefined, error: null, isLoading: true, refetch});

        renderPage();

        expect(screen.queryByText('Upload your first file')).not.toBeInTheDocument();
        expect(screen.queryByTestId('asset-file-upload-zone')).not.toBeInTheDocument();
    });

    it('renders the error state when loading files fails', () => {
        hoisted.mockUseGetAssetFilesQuery.mockReturnValue({
            data: undefined,
            error: new Error('boom'),
            isLoading: false,
            refetch,
        });

        renderPage();

        expect(screen.getByText('Some error occurred.')).toBeInTheDocument();
        expect(screen.queryByText('Upload your first file')).not.toBeInTheDocument();
    });

    it('filters files by the search query', async () => {
        mockFiles([createFile(), createFile({id: '2', name: 'Report.pdf'})]);

        renderPage();

        await userEvent.type(screen.getByTestId('asset-file-search'), ' REPORT ');

        expect(screen.queryByText('spec.md')).not.toBeInTheDocument();
        expect(screen.getByText('Report.pdf')).toBeInTheDocument();

        await userEvent.clear(screen.getByTestId('asset-file-search'));
        await userEvent.type(screen.getByTestId('asset-file-search'), 'missing');

        expect(screen.getByText('No Matching Files')).toBeInTheDocument();
    });

    it.each([
        ['USER_UPLOAD', 'spec.md', 'generated.md'],
        ['AI_GENERATED', 'generated.md', 'spec.md'],
    ])('filters files by the %s source', (source, visibleName, hiddenName) => {
        mockFiles([createFile(), createFile({id: '2', name: 'generated.md', source: AssetFileSource.AiGenerated})]);

        renderPage(`/files?source=${source}`);

        expect(screen.getByText(visibleName)).toBeInTheDocument();
        expect(screen.queryByText(hiddenName)).not.toBeInTheDocument();
    });

    it('ignores an unknown source filter', () => {
        mockFiles([createFile(), createFile({id: '2', name: 'generated.md', source: AssetFileSource.AiGenerated})]);

        renderPage('/files?source=OTHER');

        expect(screen.getByText('spec.md')).toBeInTheDocument();
        expect(screen.getByText('generated.md')).toBeInTheDocument();
    });

    it('lists tags in the sidebar and filters by the selected tag', () => {
        hoisted.mockUseGetAssetFileTagsQuery.mockReturnValue({
            data: {
                assetFileTags: [
                    {id: '10', name: 'docs'},
                    {id: '11', name: 'specs'},
                ],
            },
            isLoading: false,
        });
        mockFiles([], [createFile()]);

        renderPage('/files?tagId=10');

        expect(screen.getByText('docs')).toBeInTheDocument();
        expect(screen.getByText('specs')).toBeInTheDocument();
        expect(screen.getByText('No Matching Files')).toBeInTheDocument();
        expect(hoisted.mockUseGetAssetFilesQuery).toHaveBeenCalledWith(expect.objectContaining({tagIds: ['10']}));
    });

    it('falls back to the filtered count until the unfiltered files load', () => {
        mockFiles([]);

        renderPage('/files?tagId=10');

        expect(screen.getByText('Upload your first file')).toBeInTheDocument();
        expect(screen.getByText('No tags.')).toBeInTheDocument();
    });

    it('selects the deep-linked file', () => {
        mockFiles([createFile()]);

        renderPage('/files/42');

        expect(assetFilesStore.getState().selectedFileId).toBe(42);
    });

    it('ignores a deep link that is not a number', () => {
        mockFiles([createFile()]);

        renderPage('/files/abc');

        expect(assetFilesStore.getState().selectedFileId).toBeNull();
    });

    it('resets the search and tag filter when the environment changes', async () => {
        mockFiles([createFile()]);

        renderPage('/files?tagId=10&source=USER_UPLOAD');

        act(() => assetFilesStore.setState({searchQuery: 'spec'}));
        act(() => hoisted.environmentChangeCallback.current!());

        expect(assetFilesStore.getState().searchQuery).toBe('');

        await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('/files?source=USER_UPLOAD'));
    });

    it('keeps the URL when the environment changes without a tag filter', () => {
        mockFiles([createFile()]);

        renderPage('/files?source=USER_UPLOAD');

        act(() => hoisted.environmentChangeCallback.current!());

        expect(screen.getByTestId('location')).toHaveTextContent('/files?source=USER_UPLOAD');
    });

    it('uploads the selected files and reports failures', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});

        mockFiles([]);

        hoisted.upload.mockResolvedValueOnce({id: 1}).mockRejectedValueOnce(new Error('Upload failed: 500'));

        renderPage();

        const input = screen.getByTestId('asset-file-input') as HTMLInputElement;
        const clickSpy = vi.spyOn(input, 'click');

        await userEvent.click(screen.getByText('Upload a File'));

        expect(clickSpy).toHaveBeenCalled();

        const goodFile = new File(['a'], 'good.txt', {type: 'text/plain'});
        const badFile = new File(['b'], 'bad.txt', {type: 'text/plain'});

        fireEvent.change(input, {target: {files: [goodFile, badFile]}});

        await waitFor(() => expect(refetch).toHaveBeenCalled());

        expect(hoisted.upload).toHaveBeenCalledTimes(2);
        expect(hoisted.toast.error).toHaveBeenCalledWith('Upload failed: bad.txt');
    });

    it('opens the file picker from the toolbar upload button', async () => {
        mockFiles([createFile()]);

        renderPage();

        const clickSpy = vi.spyOn(screen.getByTestId('asset-file-input') as HTMLInputElement, 'click');

        await userEvent.click(screen.getByRole('button', {name: 'Upload'}));

        expect(clickSpy).toHaveBeenCalled();
    });

    it('refetches when a file is uploaded through the drop zone', async () => {
        mockFiles([createFile()]);

        hoisted.upload.mockResolvedValue({id: 2});

        renderPage();

        fireEvent.drop(screen.getByTestId('asset-file-upload-zone'), {
            dataTransfer: {files: [new File(['a'], 'dropped.txt', {type: 'text/plain'})]},
        });

        await waitFor(() => expect(refetch).toHaveBeenCalled());
    });

    it('renames a file through the rename dialog', async () => {
        mockFiles([createFile()]);

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'File menu'}));
        await userEvent.click(screen.getByText('Rename'));

        const nameInput = screen.getByPlaceholderText('Enter new file name');

        expect(nameInput).toHaveValue('spec.md');

        await userEvent.clear(nameInput);

        expect(screen.getByRole('button', {name: 'Rename'})).toBeDisabled();

        await userEvent.type(nameInput, '  renamed.md  ');
        await userEvent.click(screen.getByRole('button', {name: 'Rename'}));

        expect(hoisted.updateMutate).toHaveBeenCalledWith({input: {id: '1', name: 'renamed.md'}});

        act(() => hoisted.updateOptions.current!.onSuccess());

        await waitFor(() => expect(screen.queryByPlaceholderText('Enter new file name')).not.toBeInTheDocument());
    });

    it('closes the rename dialog on cancel', async () => {
        mockFiles([createFile()]);

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'File menu'}));
        await userEvent.click(screen.getByText('Rename'));
        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        await waitFor(() => expect(screen.queryByPlaceholderText('Enter new file name')).not.toBeInTheDocument());

        expect(hoisted.updateMutate).not.toHaveBeenCalled();
    });

    it('deletes a file after confirmation', async () => {
        mockFiles([createFile()]);

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'File menu'}));
        await userEvent.click(screen.getByText('Delete'));
        await userEvent.click(await screen.findByRole('button', {name: 'Delete'}));

        expect(hoisted.deleteMutate).toHaveBeenCalledWith({id: '1'});

        act(() => hoisted.deleteOptions.current!.onSuccess());

        await waitFor(() => expect(screen.queryByText('Are you absolutely sure?')).not.toBeInTheDocument());
    });

    it('keeps the file when the delete is cancelled', async () => {
        mockFiles([createFile()]);

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'File menu'}));
        await userEvent.click(screen.getByText('Delete'));
        await userEvent.click(await screen.findByRole('button', {name: 'Cancel'}));

        await waitFor(() => expect(screen.queryByText('Are you absolutely sure?')).not.toBeInTheDocument());

        expect(hoisted.deleteMutate).not.toHaveBeenCalled();
    });
});

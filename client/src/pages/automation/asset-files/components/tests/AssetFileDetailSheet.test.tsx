import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {assetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {AssetFileSource} from '@/shared/middleware/graphql';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {act, render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AssetFileDetailSheet from '../AssetFileDetailSheet';

const hoisted = vi.hoisted(() => ({
    mockUseAssetFileContent: vi.fn(),
    mockUseGetAssetFileQuery: vi.fn(),
    mockUseGetAssetFileTextContentQuery: vi.fn(),
    mockUseGetAssetFileVersionsQuery: vi.fn(),
    mockUseRestoreAssetFileVersionMutation: vi.fn(),
    mockUseUpdateAssetFileTextContentMutation: vi.fn(),
    toast: {success: vi.fn()},
}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

vi.mock('@/shared/components/asset-file-viewer/useAssetFileContent', () => ({
    default: hoisted.mockUseAssetFileContent,
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useGetAssetFileQuery: hoisted.mockUseGetAssetFileQuery,
        useGetAssetFileTextContentQuery: hoisted.mockUseGetAssetFileTextContentQuery,
        useGetAssetFileVersionsQuery: hoisted.mockUseGetAssetFileVersionsQuery,
        useRestoreAssetFileVersionMutation: hoisted.mockUseRestoreAssetFileVersionMutation,
        useUpdateAssetFileTextContentMutation: hoisted.mockUseUpdateAssetFileTextContentMutation,
    };
});

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({open}: {open: boolean}) => (open ? <span>Copilot panel</span> : null),
}));

vi.mock('@/shared/components/MonacoEditorWrapper', () => ({
    default: ({
        defaultLanguage,
        options,
        value,
    }: {
        defaultLanguage: string;
        options?: {readOnly?: boolean};
        value: string;
    }) => (
        <div
            data-language={defaultLanguage}
            data-read-only={options?.readOnly ? 'true' : 'false'}
            data-testid="monaco-editor-mock"
        >
            {value}
        </div>
    ),
}));

const baseFile = {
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
    tags: [] as Array<{id: string; name: string}>,
};

const setCopilotEnabled = (enabled: boolean) =>
    applicationInfoStore.setState((state) => ({ai: {...state.ai, copilot: {...state.ai.copilot, enabled}}}));

beforeEach(() => {
    windowResizeObserver();

    assetFilesStore.setState({
        searchQuery: '',
        selectedFileId: 1,
        selectedTagIds: [],
    });

    hoisted.mockUseAssetFileContent.mockReturnValue({content: '# Hello', loading: false, mimeType: 'text/markdown'});
    hoisted.mockUseGetAssetFileTextContentQuery.mockReturnValue({
        data: {assetFileTextContent: '# Hello'},
    });
    hoisted.mockUseGetAssetFileVersionsQuery.mockReturnValue({data: {assetFileVersions: []}});
    hoisted.mockUseRestoreAssetFileVersionMutation.mockReturnValue({isPending: false, mutate: vi.fn()});
    hoisted.mockUseUpdateAssetFileTextContentMutation.mockReturnValue({isPending: false, mutate: vi.fn()});
});

afterEach(() => {
    setCopilotEnabled(false);
    resetAll();
    vi.clearAllMocks();

    assetFilesStore.setState({
        searchQuery: '',
        selectedFileId: null,
        selectedTagIds: [],
    });
});

describe('AssetFileDetailSheet', () => {
    it('renders a rendered markdown preview for text/markdown files by default', async () => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile}}});

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-markdown-preview')).toBeInTheDocument();
    });

    it('switches from preview to Monaco editor via the Edit toggle', async () => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile}}});

        render(<AssetFileDetailSheet />);

        const editToggle = await screen.findByTestId('asset-file-edit-toggle');

        await userEvent.click(editToggle);

        expect(await screen.findByTestId('monaco-editor-mock')).toBeInTheDocument();
    });

    it('renders Monaco editor directly for non-previewable text files', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({
            content: 'plain notes',
            loading: false,
            mimeType: 'text/plain',
        });
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {
                assetFile: {
                    ...baseFile,
                    id: '4',
                    mimeType: 'text/plain',
                    name: 'notes.txt',
                },
            },
        });

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('monaco-editor-mock')).toBeInTheDocument();
    });

    it('renders a sandboxed iframe preview for text/html files', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({
            content: '<h1>hi</h1>',
            loading: false,
            mimeType: 'text/html',
        });
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {
                assetFile: {
                    ...baseFile,
                    id: '5',
                    mimeType: 'text/html',
                    name: 'dashboard.html',
                },
            },
        });
        hoisted.mockUseGetAssetFileTextContentQuery.mockReturnValue({
            data: {assetFileTextContent: '<h1>hi</h1>'},
        });

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-html-preview')).toBeInTheDocument();
    });

    it('renders a CSV table preview for text/csv files', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({content: 'a,b\n1,2', loading: false, mimeType: 'text/csv'});
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {
                assetFile: {
                    ...baseFile,
                    id: '6',
                    mimeType: 'text/csv',
                    name: 'data.csv',
                },
            },
        });
        hoisted.mockUseGetAssetFileTextContentQuery.mockReturnValue({
            data: {assetFileTextContent: 'a,b\n1,2'},
        });

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-csv-preview')).toBeInTheDocument();
        expect(await screen.findByText('b')).toBeInTheDocument();
    });

    it('shows the empty version history state via the history toggle', async () => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile}}});

        render(<AssetFileDetailSheet />);

        const historyToggle = await screen.findByTestId('asset-file-history-toggle');

        await userEvent.click(historyToggle);

        expect(await screen.findByTestId('asset-file-versions')).toBeInTheDocument();
        expect(await screen.findByText(/No previous versions/)).toBeInTheDocument();
    });

    it('renders an img element for image/png files', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({content: '', loading: false, mimeType: 'image/png'});
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {
                assetFile: {
                    ...baseFile,
                    id: '2',
                    mimeType: 'image/png',
                    name: 'screenshot.png',
                },
            },
        });

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-image')).toBeInTheDocument();
    });

    it('renders an iframe with inline disposition for application/pdf files', async () => {
        assetFilesStore.setState({selectedFileId: 7});

        hoisted.mockUseAssetFileContent.mockReturnValue({content: '', loading: false, mimeType: 'application/pdf'});
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {
                assetFile: {
                    ...baseFile,
                    downloadUrl: '/api/automation/internal/asset-files/7/content',
                    id: '7',
                    mimeType: 'application/pdf',
                    name: 'report.pdf',
                },
            },
        });

        render(<AssetFileDetailSheet />);

        const iframe = await screen.findByTestId('asset-file-iframe');

        expect(iframe).toHaveAttribute(
            'src',
            '/api/automation/internal/asset-files/7/content?disposition=inline&revision=1700000000000'
        );
    });

    it('renders a Download button for application/octet-stream files', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({
            content: '',
            loading: false,
            mimeType: 'application/octet-stream',
        });
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {
                assetFile: {
                    ...baseFile,
                    id: '3',
                    mimeType: 'application/octet-stream',
                    name: 'archive.bin',
                },
            },
        });

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-download')).toBeInTheDocument();
    });
});

describe('AssetFileDetailSheet actions', () => {
    it('shows a loading placeholder until the file arrives', () => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: undefined});

        render(<AssetFileDetailSheet />);

        expect(screen.getByText('Loading...')).toBeInTheDocument();
    });

    it('can be closed while the file is loading', async () => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: undefined});

        render(<AssetFileDetailSheet />);

        await userEvent.click(screen.getByRole('button', {name: 'Close'}));

        expect(assetFilesStore.getState().selectedFileId).toBeNull();
    });

    it('says why the file could not be loaded and can be closed', async () => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: undefined,
            error: new Error('Access is denied'),
            isError: true,
        });

        render(<AssetFileDetailSheet />);

        expect(screen.getByRole('alert')).toHaveTextContent('The file could not be loaded: Access is denied');
        expect(screen.queryByText('Loading...')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Close'}));

        expect(assetFilesStore.getState().selectedFileId).toBeNull();
    });

    it('says that a file which does not exist anymore could not be loaded', () => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: null}});

        render(<AssetFileDetailSheet />);

        expect(screen.getByRole('alert')).toHaveTextContent('The file could not be loaded: it does not exist anymore');
    });

    it('saves the edited text content and refreshes the file', async () => {
        const mutate = vi.fn();
        let onSuccess: (data: unknown, variables: {content: string; id: string}) => void = () => {};

        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile}}});
        hoisted.mockUseUpdateAssetFileTextContentMutation.mockImplementation(
            (options: {onSuccess: typeof onSuccess}) => {
                onSuccess = options.onSuccess;

                return {isPending: false, mutate};
            }
        );

        render(<AssetFileDetailSheet />);

        await userEvent.click(await screen.findByTestId('asset-file-split-toggle'));

        expect(await screen.findByTestId('monaco-editor-mock')).toBeInTheDocument();
        expect(screen.getByTestId('asset-file-markdown-preview')).toBeInTheDocument();

        await userEvent.click(screen.getByTestId('asset-file-preview-toggle'));

        expect(screen.queryByTestId('monaco-editor-mock')).not.toBeInTheDocument();
        expect(screen.queryByTestId('asset-file-save')).not.toBeInTheDocument();

        await userEvent.click(screen.getByTestId('asset-file-edit-toggle'));

        await userEvent.click(screen.getByTitle('Save'));

        expect(mutate).toHaveBeenCalledWith({content: '# Hello', id: '1'});

        act(() => onSuccess({}, {content: '# Hello', id: '1'}));

        expect(hoisted.toast.success).toHaveBeenCalledWith('File saved');
    });

    it('shows the text content error and keeps the editor read-only and Save disabled', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({
            content: 'plain notes',
            loading: false,
            mimeType: 'text/plain',
        });
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {assetFile: {...baseFile, mimeType: 'text/plain', name: 'notes.txt'}},
        });
        hoisted.mockUseGetAssetFileTextContentQuery.mockReturnValue({
            data: undefined,
            error: new Error('File too large for text editing; use download instead.'),
            isError: true,
        });

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-text-content-error')).toHaveTextContent(
            'File too large for text editing; use download instead.'
        );
        expect(screen.getByTestId('asset-file-save')).toBeDisabled();
        expect(screen.getByTestId('monaco-editor-mock')).toHaveAttribute('data-read-only', 'true');
        expect(screen.getByTestId('monaco-editor-mock')).toHaveTextContent('plain notes');
    });

    it('keeps the editor read-only and Save disabled while the text content loads', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({
            content: 'plain notes',
            loading: false,
            mimeType: 'text/plain',
        });
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {assetFile: {...baseFile, mimeType: 'text/plain', name: 'notes.txt'}},
        });
        hoisted.mockUseGetAssetFileTextContentQuery.mockReturnValue({data: undefined, isError: false, isLoading: true});

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('monaco-editor-mock')).toHaveAttribute('data-read-only', 'true');
        expect(screen.getByTestId('asset-file-save')).toBeDisabled();
        expect(screen.queryByTestId('asset-file-text-content-error')).not.toBeInTheDocument();
    });

    it('enables editing and saving once the text content has loaded', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({
            content: 'plain notes',
            loading: false,
            mimeType: 'text/plain',
        });
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {assetFile: {...baseFile, mimeType: 'text/plain', name: 'notes.txt'}},
        });
        hoisted.mockUseGetAssetFileTextContentQuery.mockReturnValue({data: {assetFileTextContent: 'plain notes'}});

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('monaco-editor-mock')).toHaveAttribute('data-read-only', 'false');
        expect(screen.getByTestId('asset-file-save')).toBeEnabled();
    });

    it('reloads the viewer content when the file changes after a version restore', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({content: '', loading: false, mimeType: 'image/png'});
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {assetFile: {...baseFile, mimeType: 'image/png', name: 'screenshot.png'}},
        });

        const {rerender} = render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-image')).toHaveAttribute(
            'src',
            '/api/automation/internal/asset-files/1/content?revision=1700000000000'
        );
        expect(hoisted.mockUseAssetFileContent).toHaveBeenLastCalledWith('1', '1700000000000');

        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {
                assetFile: {
                    ...baseFile,
                    lastModifiedDate: 1700000999000,
                    mimeType: 'image/png',
                    name: 'screenshot.png',
                },
            },
        });

        rerender(<AssetFileDetailSheet />);

        expect(hoisted.mockUseAssetFileContent).toHaveBeenLastCalledWith('1', '1700000999000');
        expect(screen.getByTestId('asset-file-image')).toHaveAttribute(
            'src',
            '/api/automation/internal/asset-files/1/content?revision=1700000999000'
        );
    });

    it('lists previous versions and restores one', async () => {
        const mutate = vi.fn();
        let onSuccess: () => void = () => {};

        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile}}});
        hoisted.mockUseGetAssetFileVersionsQuery.mockReturnValue({
            data: {
                assetFileVersions: [
                    {
                        createdBy: 'user@localhost',
                        createdDate: 1700000000000,
                        id: '21',
                        sizeBytes: 1536,
                        versionNumber: 2,
                    },
                    {createdBy: null, createdDate: null, id: '20', sizeBytes: 64, versionNumber: 1},
                ],
            },
        });
        hoisted.mockUseRestoreAssetFileVersionMutation.mockImplementation((options: {onSuccess: () => void}) => {
            onSuccess = options.onSuccess;

            return {isPending: false, mutate};
        });

        render(<AssetFileDetailSheet />);

        await userEvent.click(await screen.findByTestId('asset-file-history-toggle'));

        expect(screen.getByTestId('asset-file-version-21')).toHaveTextContent('v2');
        expect(screen.getByTestId('asset-file-version-21')).toHaveTextContent('1.5 KB');
        expect(screen.getByTestId('asset-file-version-21')).toHaveTextContent('user@localhost');
        expect(screen.getByTestId('asset-file-version-20')).toHaveTextContent('64 B');

        await userEvent.click(screen.getAllByText('Restore')[1]);

        expect(mutate).toHaveBeenCalledWith({id: '1', versionId: '20'});

        act(() => onSuccess());

        expect(hoisted.toast.success).toHaveBeenCalledWith('Version restored');

        await userEvent.click(screen.getByTestId('asset-file-history-toggle'));

        expect(screen.queryByTestId('asset-file-versions')).not.toBeInTheDocument();
    });

    it('hides the text actions for binary files', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({content: '', loading: false, mimeType: 'image/png'});
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {assetFile: {...baseFile, mimeType: 'image/png', name: 'screenshot.png'}},
        });

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-image')).toBeInTheDocument();
        expect(screen.queryByTestId('asset-file-edit-toggle')).not.toBeInTheDocument();
        expect(screen.queryByTitle('Save')).not.toBeInTheDocument();
    });

    it.each([
        ['0', 'DEV'],
        ['1', 'STAGING'],
        ['2', 'PROD'],
        ['5', 'ENV 5'],
    ])('labels environment %s as %s', async (environmentId, label) => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile, environmentId}}});

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-environment-badge')).toHaveTextContent(label);
    });

    it('warns when the file lives in another environment', async () => {
        environmentStore.setState({currentEnvironmentId: 0});

        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile, environmentId: '2'}}});

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-env-mismatch')).toHaveTextContent(
            'This file lives in PROD, but you are currently viewing the DEV file list.'
        );
    });

    it('does not warn when the file lives in the current environment', async () => {
        environmentStore.setState({currentEnvironmentId: 0});

        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile, environmentId: '0'}}});

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-environment-badge')).toBeInTheDocument();
        expect(screen.queryByTestId('asset-file-env-mismatch')).not.toBeInTheDocument();
    });

    it('opens text files with a rendered preview by file extension', async () => {
        hoisted.mockUseAssetFileContent.mockReturnValue({content: 'a,b', loading: false, mimeType: 'text/plain'});
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {assetFile: {...baseFile, mimeType: 'text/plain', name: 'data.csv'}},
        });

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-csv-preview')).toBeInTheDocument();
    });

    it('opens the Copilot for the open file', async () => {
        setCopilotEnabled(true);
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile}}});

        render(
            <TooltipProvider>
                <AssetFileDetailSheet />
            </TooltipProvider>
        );

        await userEvent.click(await screen.findByRole('button', {name: 'Open Copilot panel'}));

        expect(screen.getByText('Copilot panel')).toBeInTheDocument();
        expect(useCopilotStore.getState().context).toMatchObject({
            parameters: {assetFileId: '1'},
            source: Source.ASSET_FILE,
        });
    });

    it('opens the Copilot in the environment of the file, not the selected one', async () => {
        setCopilotEnabled(true);
        environmentStore.setState({currentEnvironmentId: 0});
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({
            data: {assetFile: {...baseFile, environmentId: '2'}},
        });

        render(
            <TooltipProvider>
                <AssetFileDetailSheet />
            </TooltipProvider>
        );

        await userEvent.click(await screen.findByRole('button', {name: 'Open Copilot panel'}));

        expect(useCopilotStore.getState().context).toMatchObject({
            environmentId: 2,
            parameters: {assetFileId: '1'},
            source: Source.ASSET_FILE,
        });
    });

    it('has no Copilot button when the Copilot is turned off', async () => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile}}});

        render(<AssetFileDetailSheet />);

        expect(await screen.findByTestId('asset-file-markdown-preview')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Open Copilot panel'})).not.toBeInTheDocument();
    });

    it('refreshes the file after a Copilot turn', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries').mockResolvedValue();

        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile}}});

        render(<AssetFileDetailSheet />);

        useCopilotPostTurnRegistry.getState().runFor(Source.ASSET_FILE);

        expect(invalidateQueriesSpy.mock.calls.map(([filters]) => filters?.queryKey)).toEqual([
            ['GetAssetFiles'],
            ['GetAssetFile'],
            ['GetAssetFileTextContent'],
            ['GetAssetFileVersions'],
        ]);

        invalidateQueriesSpy.mockRestore();
    });

    it('clears the selection when the sheet is closed', async () => {
        hoisted.mockUseGetAssetFileQuery.mockReturnValue({data: {assetFile: {...baseFile}}});

        render(<AssetFileDetailSheet />);

        await userEvent.click(await screen.findByRole('button', {name: 'Close'}));

        expect(assetFilesStore.getState().selectedFileId).toBeNull();
    });
});

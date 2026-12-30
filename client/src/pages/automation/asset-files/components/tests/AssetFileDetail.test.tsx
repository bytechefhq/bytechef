import {AssetFileSource} from '@/shared/middleware/graphql';
import {useSourceDraftStore} from '@/shared/stores/useSourceDraftStore';
import {act, fireEvent, render, screen} from '@/shared/util/test-utils';
import {type QueryClient} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AssetFileDetail from '../AssetFileDetail';

type SaveSuccessType = (data: unknown, variables: {content: string; id: string}) => void;

const hoisted = vi.hoisted(() => ({
    mutate: vi.fn(),
    onErrorRef: {current: undefined as (() => void) | undefined},
    onSuccessRef: {
        current: undefined as ((data: unknown, variables: {content: string; id: string}) => void) | undefined,
    },
    queryClientRef: {current: undefined as QueryClient | undefined},
    textContentRef: {current: 'saved' as string | undefined},
}));

vi.mock('@tanstack/react-query', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@tanstack/react-query')>();

    return {
        ...actual,
        useQueryClient: () => {
            const queryClient = actual.useQueryClient();

            hoisted.queryClientRef.current = queryClient;

            return queryClient;
        },
    };
});

vi.mock('sonner', () => ({toast: {success: vi.fn()}}));

vi.mock('@/shared/components/asset-file-viewer/AssetFileViewer', () => ({
    default: ({
        editorContent,
        onEditorContentChange,
        viewMode,
    }: {
        editorContent?: string;
        onEditorContentChange?: (value: string) => void;
        viewMode: string;
    }) => (
        <textarea
            aria-label="Editor"
            data-view-mode={viewMode}
            onChange={(event) => onEditorContentChange?.(event.target.value)}
            value={editorContent ?? ''}
        />
    ),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useGetAssetFileTextContentQuery: () => ({data: {assetFileTextContent: hoisted.textContentRef.current}}),
    useGetAssetFileVersionsQuery: () => ({data: undefined}),
    useRestoreAssetFileVersionMutation: () => ({isPending: false, mutate: vi.fn()}),
    useUpdateAssetFileTextContentMutation: ({
        onError,
        onSuccess,
    }: {
        onError: () => void;
        onSuccess: SaveSuccessType;
    }) => {
        hoisted.onErrorRef.current = onError;
        hoisted.onSuccessRef.current = onSuccess;

        return {isPending: false, mutate: hoisted.mutate};
    },
}));

const file = {
    createdBy: 'user@localhost',
    createdDate: 1,
    description: null,
    downloadUrl: '/downloads/3',
    environmentId: '0',
    id: '3',
    lastModifiedBy: 'user@localhost',
    lastModifiedDate: 1,
    mimeType: 'text/plain',
    name: 'notes.txt',
    publicLinkUrl: null,
    sizeBytes: 5,
    source: AssetFileSource.UserUpload,
    tags: [],
};

const DRAFT_KEY = 'assetFile:3';

const startSave = (content: string) => {
    let finishSave = () => {};
    let failSave = () => {};

    const pendingSave = new Promise<void>((resolve, reject) => {
        finishSave = resolve;
        failSave = () => reject(new Error('failed'));
    });

    const mutation = hoisted.queryClientRef.current!.getMutationCache().build(hoisted.queryClientRef.current!, {
        mutationFn: () => pendingSave,
        mutationKey: ['UpdateAssetFileTextContent'],
    });

    const execution = mutation.execute({content, id: '3'} as never).catch(() => undefined);

    return {
        fail: async () => {
            failSave();

            await execution;

            hoisted.onErrorRef.current?.();
        },
        finish: async () => {
            finishSave();

            await execution;

            hoisted.textContentRef.current = content;
            hoisted.onSuccessRef.current?.({}, {content, id: '3'});
        },
    };
};

const editor = () => screen.getByRole('textbox', {name: 'Editor'});

const type = (value: string) => fireEvent.change(editor(), {target: {value}});

const drafts = () => useSourceDraftStore.getState().drafts;

describe('AssetFileDetail', () => {
    beforeEach(() => {
        hoisted.mutate.mockReset();
        hoisted.textContentRef.current = 'saved';

        useSourceDraftStore.getState().reset();
    });

    it.each([
        ['sales.chart.json', 'preview'],
        ['sales.chart-2.json', 'preview'],
        ['sales.json', 'editor'],
    ])('opens %s in the %s', (name, viewMode) => {
        render(<AssetFileDetail file={{...file, mimeType: 'application/json', name}} />);

        expect(editor()).toHaveAttribute('data-view-mode', viewMode);
    });

    it('brings unsaved text back after the file was unmounted', () => {
        const {unmount} = render(<AssetFileDetail file={file} keepUnsavedDraft />);

        type('typed');
        unmount();

        expect(drafts()[DRAFT_KEY]).toEqual({baseSource: 'saved', content: 'typed'});

        render(<AssetFileDetail file={file} keepUnsavedDraft />);

        expect(editor()).toHaveValue('typed');
        expect(screen.queryByTestId('asset-file-changed-since-draft')).not.toBeInTheDocument();
    });

    it('drops unsaved text on unmount where it is not kept', () => {
        const {unmount} = render(<AssetFileDetail file={file} />);

        type('typed');
        unmount();

        expect(drafts()).toEqual({});
    });

    it('has nothing unsaved once the text is typed back to what is saved', () => {
        render(<AssetFileDetail file={file} keepUnsavedDraft />);

        type('typed');
        type('saved');

        expect(drafts()).toEqual({});
    });

    it('shows new file content while nothing is unsaved', () => {
        const {rerender} = render(<AssetFileDetail file={file} keepUnsavedDraft />);

        hoisted.textContentRef.current = 'from the assistant';

        rerender(<AssetFileDetail file={{...file}} keepUnsavedDraft />);

        expect(editor()).toHaveValue('from the assistant');
    });

    it.each([
        {action: 'Keep mine', expectedText: 'typed'},
        {action: 'Load new version', expectedText: 'from the assistant'},
    ])('keeps typed text when the file changes underneath, until $action is chosen', ({action, expectedText}) => {
        const {rerender} = render(<AssetFileDetail file={file} keepUnsavedDraft />);

        type('typed');

        hoisted.textContentRef.current = 'from the assistant';

        rerender(<AssetFileDetail file={{...file}} keepUnsavedDraft />);

        expect(editor()).toHaveValue('typed');
        expect(screen.getByTestId('asset-file-changed-since-draft')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: action}));

        expect(editor()).toHaveValue(expectedText);
        expect(screen.queryByTestId('asset-file-changed-since-draft')).not.toBeInTheDocument();
    });

    it('saves the typed text and has nothing unsaved afterwards', () => {
        render(<AssetFileDetail file={file} keepUnsavedDraft />);

        type('typed');
        fireEvent.click(screen.getByTitle('Save'));

        expect(hoisted.mutate).toHaveBeenCalledWith({content: 'typed', id: '3'});

        hoisted.textContentRef.current = 'typed';

        act(() => hoisted.onSuccessRef.current?.({}, {content: 'typed', id: '3'}));

        expect(drafts()).toEqual({});
        expect(editor()).toHaveValue('typed');
    });

    it('keeps text typed while a save is running', () => {
        render(<AssetFileDetail file={file} keepUnsavedDraft />);

        type('typed');
        fireEvent.click(screen.getByTitle('Save'));
        type('typed more');

        hoisted.textContentRef.current = 'typed';

        act(() => hoisted.onSuccessRef.current?.({}, {content: 'typed', id: '3'}));

        expect(editor()).toHaveValue('typed more');
        expect(drafts()[DRAFT_KEY]).toEqual({baseSource: 'typed', content: 'typed more'});
        expect(screen.queryByTestId('asset-file-changed-since-draft')).not.toBeInTheDocument();
    });

    it.each([{reopened: false}, {reopened: true}])(
        'keeps text undone to the old content while a save is running (reopened: $reopened)',
        async ({reopened}) => {
            const {rerender} = render(<AssetFileDetail file={file} keepUnsavedDraft />);

            type('typed');

            const save = startSave('typed');

            if (reopened) {
                rerender(<div />);
                rerender(<AssetFileDetail file={file} keepUnsavedDraft />);
            }

            type('saved');

            await act(() => save.finish());

            expect(editor()).toHaveValue('saved');
            expect(drafts()[DRAFT_KEY]).toEqual({baseSource: 'typed', content: 'saved'});
        }
    );

    it('has nothing unsaved when the save fails after the text was undone', async () => {
        render(<AssetFileDetail file={file} keepUnsavedDraft />);

        type('typed');

        const save = startSave('typed');

        type('saved');

        await act(() => save.fail());

        expect(drafts()).toEqual({});
        expect(editor()).toHaveValue('saved');
    });
});

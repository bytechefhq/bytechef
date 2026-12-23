import {
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    windowResizeObserver,
    within,
} from '@/shared/util/test-utils';
import {useEffect} from 'react';
import {beforeEach, describe, expect, it, onTestFinished, vi} from 'vitest';

import {toSourceDifferenceRevision} from '../../utils/sourceDifferenceRevision';
import ByteChefAppSourceCard from '../ByteChefAppSourceCard';

const CURRENT_SHA256 = 'c'.repeat(64);

const hoisted = vi.hoisted(() => ({
    diffEditorFails: false,
    diffEditorProps: [] as Array<Record<string, unknown>>,
    needsSha256: 'e'.repeat(64),
    sourceDiff: undefined as Record<string, unknown> | null | undefined,
}));

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => ({
    default: function DiffEditor(props: {modified: string; onMount?: () => void; original: string}) {
        hoisted.diffEditorProps.push(props);

        if (hoisted.diffEditorFails) {
            throw new Error('No chunk');
        }

        // eslint-disable-next-line react-hooks/exhaustive-deps
        useEffect(() => props.onMount?.(), []);

        return (
            <div>
                <pre data-testid="original-source">{props.original}</pre>

                <pre data-testid="current-source">{props.modified}</pre>
            </div>
        );
    },
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useByteChefAppSourceDiffQuery: vi.fn(() => ({data: {byteChefAppSourceDiff: hoisted.sourceDiff}, isLoading: false})),
    useGetAssetFilesQuery: vi.fn(() => ({
        data: {
            assetFiles: [
                {id: '61', name: 'requests-app.tsx'},
                {id: '62', name: 'other-app.tsx'},
            ],
        },
        isLoading: false,
    })),
    useSetByteChefAppSourceDraftMutation: vi.fn(),
}));

const {useByteChefAppSourceDiffQuery, useGetAssetFilesQuery, useSetByteChefAppSourceDraftMutation} =
    await import('@/shared/middleware/graphql');

const setDraftMutation = stubMutation(vi.mocked(useSetByteChefAppSourceDraftMutation));

const changedSourceDiff = {
    accepted: false,
    acceptedSha256: 'a'.repeat(64),
    acceptedSource: 'export default function App() {\n    return <p>Old</p>;\n}\n',
    acceptedSourceAvailable: true,
    assetFileId: '61',
    currentSha256: CURRENT_SHA256,
    currentSource: 'export default function App() {\n    return <p>New</p>;\n}\n',
};

const acceptedSourceDiff = {
    ...changedSourceDiff,
    accepted: true,
    acceptedSha256: CURRENT_SHA256,
    acceptedSource: changedSourceDiff.currentSource,
};

describe('ByteChefAppSourceCard', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        windowResizeObserver();

        hoisted.diffEditorFails = false;
        hoisted.diffEditorProps.length = 0;
        mockScrollIntoView();

        hoisted.sourceDiff = changedSourceDiff;
    });

    it('leaves Accept to the draft panel, which accepts the source and the needs together', () => {
        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        expect(screen.queryByRole('button', {name: 'Accept'})).not.toBeInTheDocument();
        expect(screen.getByText(/Changed since it was accepted/)).toBeInTheDocument();
    });

    it('reports every difference that is on the screen by its revision', async () => {
        const onSourceShown = vi.fn();
        const props = {appId: '5', canManage: true, onSourceShown, workspaceId: '7'};

        const {rerender} = render(<ByteChefAppSourceCard {...props} />);

        await screen.findByTestId('current-source');

        expect(onSourceShown).toHaveBeenLastCalledWith(toSourceDifferenceRevision(changedSourceDiff));

        const replacedSourceDiff = {...changedSourceDiff, currentSha256: 'd'.repeat(64), currentSource: 'other'};

        hoisted.sourceDiff = replacedSourceDiff;

        rerender(<ByteChefAppSourceCard {...props} />);

        expect(onSourceShown).toHaveBeenLastCalledWith(toSourceDifferenceRevision(replacedSourceDiff));
    });

    it('reports a difference that cannot be shown', async () => {
        hoisted.diffEditorFails = true;

        vi.spyOn(console, 'error').mockImplementation(() => {});

        const onSourceShowFailed = vi.fn();
        const onSourceShown = vi.fn();

        render(
            <ByteChefAppSourceCard
                appId="5"
                canManage
                onSourceShowFailed={onSourceShowFailed}
                onSourceShown={onSourceShown}
                workspaceId="7"
            />
        );

        expect(await screen.findByText('The source could not be shown. Reload the page.')).toBeInTheDocument();
        expect(onSourceShowFailed).toHaveBeenCalledWith(toSourceDifferenceRevision(changedSourceDiff));
        expect(onSourceShown).not.toHaveBeenCalled();
    });

    it('says when the source is accepted', () => {
        hoisted.sourceDiff = acceptedSourceDiff;

        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        expect(screen.getByText(/^Accepted\./)).toBeInTheDocument();
    });

    it('disables Preview while the app has no preview', () => {
        hoisted.sourceDiff = acceptedSourceDiff;

        render(<ByteChefAppSourceCard appId="5" canManage workspaceId="7" />);

        expect(screen.getByRole('button', {name: 'Preview'})).toBeDisabled();
    });

    it('shows neither Accept nor the source to someone without APP_MANAGE', () => {
        render(<ByteChefAppSourceCard appId="5" canManage={false} previewAppInstanceId="9" workspaceId="7" />);

        expect(screen.queryByRole('button', {name: 'Accept'})).not.toBeInTheDocument();
        expect(screen.queryByTestId('current-source')).not.toBeInTheDocument();
        expect(vi.mocked(useByteChefAppSourceDiffQuery)).toHaveBeenCalledWith({appId: '5'}, {enabled: false});
        expect(vi.mocked(useGetAssetFilesQuery)).toHaveBeenCalledWith(expect.anything(), {enabled: false});
    });

    it('disables Preview until the source is accepted', () => {
        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        expect(screen.getByRole('button', {name: 'Preview'})).toBeDisabled();
    });

    it('opens the preview of the instance in a new tab', async () => {
        hoisted.sourceDiff = acceptedSourceDiff;

        const windowOpen = vi.spyOn(window, 'open').mockImplementation(() => null);

        onTestFinished(() => {
            windowOpen.mockRestore();
        });

        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        await userEvent.click(screen.getByRole('button', {name: 'Preview'}));

        expect(windowOpen).toHaveBeenCalledWith(
            '/app-viewer.html?instance=9&mode=preview',
            '_blank',
            'noopener,noreferrer'
        );
    });

    it('shows the accepted text against the current text', () => {
        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        expect(screen.getByTestId('original-source')).toHaveTextContent('Old');
        expect(screen.getByTestId('current-source')).toHaveTextContent('New');
        expect(screen.getByText(/Changed since it was accepted/)).toBeInTheDocument();
    });

    it('shows the whole file as new when nothing was ever accepted', () => {
        hoisted.sourceDiff = {
            ...changedSourceDiff,
            acceptedSha256: null,
            acceptedSource: null,
            acceptedSourceAvailable: false,
        };

        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        expect(screen.getByText(/Not accepted yet/)).toBeInTheDocument();
        expect(screen.queryByText(/no longer stored/)).not.toBeInTheDocument();
        expect(screen.getByTestId('original-source')).toBeEmptyDOMElement();
    });

    it('says the accepted text is gone when its version is no longer stored', () => {
        hoisted.sourceDiff = {...changedSourceDiff, acceptedSource: null, acceptedSourceAvailable: false};

        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        expect(screen.getByText(/no longer stored/)).toBeInTheDocument();
        expect(screen.queryByText(/Not accepted yet/)).not.toBeInTheDocument();
        expect(screen.getByTestId('original-source')).toBeEmptyDOMElement();
    });

    it('makes invisible and bidirectional characters visible in both texts', () => {
        hoisted.sourceDiff = {
            ...changedSourceDiff,
            acceptedSource: 'const role = "user";​\n',
            currentSource: 'const role = "user‮ ⁦// admin⁩";\n',
        };

        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        const currentSource = screen.getByTestId('current-source').textContent;

        expect(currentSource).toContain('<U+202E>');
        expect(currentSource).toContain('<U+2066>');
        expect(currentSource).toContain('<U+2069>');
        expect(currentSource).not.toMatch(/[‮⁦⁩]/);
        expect(screen.getByTestId('original-source').textContent).toContain('<U+200B>');
        expect(screen.getByText(/3 characters shown as <U\+code point>/)).toBeInTheDocument();
    });

    it('gives the review diff every line in full, wrapped, with whitespace-only changes', () => {
        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        expect(hoisted.diffEditorProps.at(-1)).toMatchObject({
            language: 'typescript',
            options: {
                diffWordWrap: 'on',
                ignoreTrimWhitespace: false,
                stopRenderingLineAfter: -1,
                wordWrap: 'on',
            },
        });
    });

    it('asks before replacing the current draft and its acceptance', async () => {
        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        await userEvent.click(screen.getByRole('combobox', {name: 'Source file'}));
        await userEvent.click(await screen.findByText('other-app.tsx'));

        const replaceDialog = await screen.findByRole('alertdialog');

        expect(replaceDialog).toHaveTextContent(/requests-app\.tsx/);
        expect(replaceDialog).toHaveTextContent(/other-app\.tsx/);
        expect(replaceDialog).toHaveTextContent(/acceptance/);
        expect(setDraftMutation.mutate).not.toHaveBeenCalled();

        await userEvent.click(within(replaceDialog).getByRole('button', {name: 'Replace'}));

        expect(setDraftMutation.mutate).toHaveBeenCalledWith({appId: '5', assetFileId: '62'});
    });

    it('asks for a source file when the app has no draft and sets the chosen one', async () => {
        hoisted.sourceDiff = null;

        render(<ByteChefAppSourceCard appId="5" canManage previewAppInstanceId="9" workspaceId="7" />);

        await userEvent.click(screen.getByRole('combobox', {name: 'Source file'}));
        await userEvent.click(await screen.findByText('requests-app.tsx'));

        expect(setDraftMutation.mutate).toHaveBeenCalledWith({appId: '5', assetFileId: '61'});
        expect(vi.mocked(useGetAssetFilesQuery)).toHaveBeenCalledWith(
            {environment: 0, mimeTypePrefix: null, workspaceId: '7'},
            {enabled: true}
        );
    });
});

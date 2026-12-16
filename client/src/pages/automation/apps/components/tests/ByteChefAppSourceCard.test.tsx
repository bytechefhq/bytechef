import {
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    waitFor,
    windowResizeObserver,
    within,
} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, onTestFinished, vi} from 'vitest';

import ByteChefAppSourceCard from '../ByteChefAppSourceCard';

const CURRENT_SHA256 = 'c'.repeat(64);

const hoisted = vi.hoisted(() => ({
    diffEditorProps: [] as Array<Record<string, unknown>>,
    sourceDiff: undefined as Record<string, unknown> | null | undefined,
}));

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => ({
    default: (props: {modified: string; original: string}) => {
        hoisted.diffEditorProps.push(props);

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
    useAcceptByteChefAppSourceMutation: vi.fn(),
    useAppDataTablesQuery: vi.fn(() => ({
        data: {
            appDataTables: [
                {
                    dataTableId: '31',
                    key: 'requests',
                    operations: ['READ', 'CREATE'],
                    ownerColumn: 'requester',
                    serverSetValues: [{column: 'status', type: 'CONSTANT', value: 'Waiting'}],
                    writableColumns: ['item', 'reason'],
                },
            ],
        },
        error: null,
        isLoading: false,
    })),
    useAppWorkflowsQuery: vi.fn(() => ({
        data: {
            appWorkflows: [
                {
                    appInstanceId: '9',
                    available: true,
                    id: '41',
                    projectDeploymentId: '51',
                    projectDeploymentName: 'Requests',
                    workflowKey: 'approve_request',
                    workflowName: 'Approve request',
                    workflowUuid: 'uuid-1',
                },
            ],
        },
        error: null,
        isLoading: false,
    })),
    useByteChefAppSourceDiffQuery: vi.fn(() => ({data: {byteChefAppSourceDiff: hoisted.sourceDiff}, isLoading: false})),
    useDataTablesQuery: vi.fn(() => ({
        data: {dataTables: [{baseName: 'Equipment requests', columns: [], id: '31'}]},
        isLoading: false,
    })),
    useGetAssetFilesQuery: vi.fn(() => ({
        data: {
            assetFiles: [
                {id: '61', name: 'requests-app.tsx'},
                {id: '62', name: 'other-app.tsx'},
            ],
        },
        isLoading: false,
    })),
    usePublishByteChefAppMutation: vi.fn(),
    useSetByteChefAppSourceDraftMutation: vi.fn(),
}));

const {
    AppInstanceStatus,
    useAcceptByteChefAppSourceMutation,
    useByteChefAppSourceDiffQuery,
    useGetAssetFilesQuery,
    usePublishByteChefAppMutation,
    useSetByteChefAppSourceDraftMutation,
} = await import('@/shared/middleware/graphql');

const acceptMutation = stubMutation(vi.mocked(useAcceptByteChefAppSourceMutation));
const publishMutation = stubMutation(vi.mocked(usePublishByteChefAppMutation));
const setDraftMutation = stubMutation(vi.mocked(useSetByteChefAppSourceDraftMutation));

const appInstance = {environmentId: '0', id: '9', status: AppInstanceStatus.Active, workspaceId: '7'};

const NEWER_SHA256 = 'd'.repeat(64);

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

        hoisted.diffEditorProps.length = 0;
        mockScrollIntoView();

        hoisted.sourceDiff = changedSourceDiff;
    });

    it('shows Accept to an APP_MANAGE holder while the source is not accepted and accepts the hash that was read', async () => {
        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        expect(acceptMutation.mutate).toHaveBeenCalledWith({appId: '5', sha256: CURRENT_SHA256});
    });

    it('hides Accept once the source is accepted', () => {
        hoisted.sourceDiff = acceptedSourceDiff;

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        expect(screen.queryByRole('button', {name: 'Accept'})).not.toBeInTheDocument();
        expect(screen.getByText(/^Accepted\./)).toBeInTheDocument();
    });

    it('shows neither Accept nor the source to someone without APP_MANAGE', () => {
        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage={false} />);

        expect(screen.queryByRole('button', {name: 'Accept'})).not.toBeInTheDocument();
        expect(screen.queryByTestId('current-source')).not.toBeInTheDocument();
        expect(vi.mocked(useByteChefAppSourceDiffQuery)).toHaveBeenCalledWith({appId: '5'}, {enabled: false});
        expect(vi.mocked(useGetAssetFilesQuery)).toHaveBeenCalledWith(expect.anything(), {enabled: false});
    });

    it('disables Publish and Preview until the source is accepted', () => {
        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        expect(screen.getByRole('button', {name: 'Publish'})).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Preview'})).toBeDisabled();
    });

    it('opens the preview of the instance in a new tab', async () => {
        hoisted.sourceDiff = acceptedSourceDiff;

        const windowOpen = vi.spyOn(window, 'open').mockImplementation(() => null);

        onTestFinished(() => {
            windowOpen.mockRestore();
        });

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        await userEvent.click(screen.getByRole('button', {name: 'Preview'}));

        expect(windowOpen).toHaveBeenCalledWith(
            '/app-viewer.html?instance=9&mode=preview',
            '_blank',
            'noopener,noreferrer'
        );
    });

    it('shows the accepted text against the current text', () => {
        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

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

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        expect(screen.getByText(/Not accepted yet/)).toBeInTheDocument();
        expect(screen.queryByText(/no longer stored/)).not.toBeInTheDocument();
        expect(screen.getByTestId('original-source')).toBeEmptyDOMElement();
        expect(screen.getByRole('button', {name: 'Accept'})).toBeInTheDocument();
    });

    it('says the accepted text is gone when its version is no longer stored', () => {
        hoisted.sourceDiff = {...changedSourceDiff, acceptedSource: null, acceptedSourceAvailable: false};

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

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

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        const currentSource = screen.getByTestId('current-source').textContent;

        expect(currentSource).toContain('<U+202E>');
        expect(currentSource).toContain('<U+2066>');
        expect(currentSource).toContain('<U+2069>');
        expect(currentSource).not.toMatch(/[‮⁦⁩]/);
        expect(screen.getByTestId('original-source').textContent).toContain('<U+200B>');
        expect(screen.getByText(/3 characters shown as <U\+code point>/)).toBeInTheDocument();
    });

    it('gives the review diff every line in full, wrapped, with whitespace-only changes', () => {
        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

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

    it('says the instance is terminated instead of naming who may manage it', () => {
        render(
            <ByteChefAppSourceCard
                appId="5"
                appInstance={{...appInstance, status: AppInstanceStatus.Terminated}}
                canManage={false}
            />
        );

        expect(screen.getByText(/This instance is terminated/)).toBeInTheDocument();
        expect(screen.queryByText(/Only people who can manage/)).not.toBeInTheDocument();
    });

    it('asks before replacing the current draft and its acceptance', async () => {
        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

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

    it('publishes the accepted text even when the query returns another current text', async () => {
        hoisted.sourceDiff = {...acceptedSourceDiff, acceptedSource: changedSourceDiff.acceptedSource};

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        await userEvent.click(screen.getByRole('button', {name: 'Publish'}));

        const publishDialog = await screen.findByRole('dialog', {name: 'Publish a version'});

        expect(within(publishDialog).getByText(/return <p>Old<\/p>/)).toBeInTheDocument();
        expect(within(publishDialog).queryByText(/return <p>New<\/p>/)).not.toBeInTheDocument();
    });

    it('says the accepted text cannot be shown and does not publish when the server does not return it', async () => {
        hoisted.sourceDiff = {...acceptedSourceDiff, acceptedSource: null, acceptedSourceAvailable: false};

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        await userEvent.click(screen.getByRole('button', {name: 'Publish'}));

        const publishDialog = await screen.findByRole('dialog', {name: 'Publish a version'});

        expect(within(publishDialog).getByText(/did not return the accepted text/)).toBeInTheDocument();
        expect(within(publishDialog).queryByText(/return <p>New<\/p>/)).not.toBeInTheDocument();

        await userEvent.type(within(publishDialog).getByLabelText('Version name'), '1.0.0');

        expect(within(publishDialog).getByRole('button', {name: 'Publish'})).toBeDisabled();
    });

    it('shows the hidden-character warning in the publish dialog', async () => {
        hoisted.sourceDiff = {...acceptedSourceDiff, acceptedSource: 'const role = "user\u202E";\n'};

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        await userEvent.click(screen.getByRole('button', {name: 'Publish'}));

        const publishDialog = await screen.findByRole('dialog', {name: 'Publish a version'});

        expect(within(publishDialog).getByText(/1 character shown as <U\+code point>/)).toBeInTheDocument();
        expect(within(publishDialog).getByText(/<U\+202E>/)).toBeInTheDocument();
    });

    it.each([
        [
            'the draft changed and is not accepted',
            {
                ...acceptedSourceDiff,
                accepted: false,
                currentSha256: NEWER_SHA256,
                currentSource: 'export default function App() {\n    return <p>Newer</p>;\n}\n',
            },
        ],
        [
            'another text was accepted',
            {
                ...acceptedSourceDiff,
                acceptedSha256: NEWER_SHA256,
                acceptedSource: 'export default function App() {\n    return <p>Newer</p>;\n}\n',
                currentSha256: NEWER_SHA256,
                currentSource: 'export default function App() {\n    return <p>Newer</p>;\n}\n',
            },
        ],
    ])('keeps the text it opened with and stops publishing when %s while the dialog is open', async (_, laterDiff) => {
        hoisted.sourceDiff = acceptedSourceDiff;

        const {rerender} = render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        await userEvent.click(screen.getByRole('button', {name: 'Publish'}));

        const publishDialog = await screen.findByRole('dialog', {name: 'Publish a version'});

        await userEvent.type(within(publishDialog).getByLabelText('Version name'), '1.0.0');

        expect(within(publishDialog).getByRole('button', {name: 'Publish'})).toBeEnabled();

        hoisted.sourceDiff = laterDiff;

        rerender(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        expect(within(publishDialog).getByText(/return <p>New<\/p>/)).toBeInTheDocument();
        expect(within(publishDialog).queryByText(/Newer/)).not.toBeInTheDocument();
        expect(
            within(publishDialog).getByText(/no longer the one accepted when you opened this dialog/)
        ).toBeInTheDocument();
        expect(within(publishDialog).getByRole('button', {name: 'Publish'})).toBeDisabled();
    });

    it('asks for a source file when the app has no draft and sets the chosen one', async () => {
        hoisted.sourceDiff = null;

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        expect(screen.queryByRole('button', {name: 'Accept'})).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Publish'})).toBeDisabled();

        await userEvent.click(screen.getByRole('combobox', {name: 'Source file'}));
        await userEvent.click(await screen.findByText('requests-app.tsx'));

        expect(setDraftMutation.mutate).toHaveBeenCalledWith({appId: '5', assetFileId: '61'});
        expect(vi.mocked(useGetAssetFilesQuery)).toHaveBeenCalledWith(
            {environment: 0, mimeTypePrefix: null, workspaceId: '7'},
            {enabled: true}
        );
    });

    it('publishes the accepted source and shows the bindings next to it', async () => {
        hoisted.sourceDiff = acceptedSourceDiff;

        render(<ByteChefAppSourceCard appId="5" appInstance={appInstance} canManage />);

        await userEvent.click(screen.getByRole('button', {name: 'Publish'}));

        const publishDialog = await screen.findByRole('dialog', {name: 'Publish a version'});

        expect(within(publishDialog).getByText('approve_request')).toBeInTheDocument();
        expect(within(publishDialog).getByText('Approve request')).toBeInTheDocument();
        expect(within(publishDialog).getByText('requests')).toBeInTheDocument();
        expect(within(publishDialog).getByText('Equipment requests')).toBeInTheDocument();
        expect(within(publishDialog).getByText(/return <p>New<\/p>/)).toBeInTheDocument();

        const publishButton = within(publishDialog).getByRole('button', {name: 'Publish'});

        expect(publishButton).toBeDisabled();

        await userEvent.type(within(publishDialog).getByLabelText('Version name'), '1.0.0');
        await userEvent.click(publishButton);

        await waitFor(() => {
            expect(publishMutation.mutate).toHaveBeenCalledWith({
                acceptedSha256: CURRENT_SHA256,
                appInstanceId: '9',
                versionName: '1.0.0',
            });
        });
    });
});

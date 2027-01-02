import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {act, render, screen, stubMutation, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppDraftPanel from '../AppDraftPanel';

const ACCEPTED_SOURCE_SHA256 = 'b'.repeat(64);
const SOURCE_SHA256 = 'c'.repeat(64);

const tableNeed = {
    columns: [{name: 'title', type: 'STRING'}],
    key: 'requests',
    links: [],
    operations: ['READ'],
    ownerColumn: null,
    serverSetValues: [],
    tableName: 'requests',
    writableColumns: [],
};

const emptyNeeds = {agents: [], apiCollections: [], connections: [], tables: [], workflows: []};

const changedDraft = {
    accepted: false,
    acceptedNeeds: {...emptyNeeds, tables: [tableNeed]},
    appId: '5',
    kind: 'BYTECHEF',
    needs: {...emptyNeeds, tables: [{...tableNeed, operations: ['READ', 'DELETE']}]},
    needsAccepted: false,
    needsWithSchemasSha256: 'n'.repeat(64),
    proposal: null,
    sourceAccepted: false,
    sourceSha256: SOURCE_SHA256,
};

const hoisted = vi.hoisted(() => ({
    difference: 'shown' as 'failed' | 'loading' | 'shown',
    draft: undefined as Record<string, unknown> | undefined,
    sourceDiff: undefined as Record<string, unknown> | null | undefined,
    sourceDiffFetching: false,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAcceptAppDraftMutation: vi.fn(),
    useAppDraftQuery: vi.fn(() => ({data: {appDraft: hoisted.draft}, error: null, isLoading: false})),
    useByteChefAppSourceDiffQuery: vi.fn(() => ({
        data: {byteChefAppSourceDiff: hoisted.sourceDiff},
        isFetching: hoisted.sourceDiffFetching,
    })),
    useSetAppCommitMutation: vi.fn(),
}));

vi.mock('@/pages/automation/apps/hooks/useAppWorkflowNames', () => ({
    default: () => ({
        workflowItems: [],
        workflowLabel: ({workflowUuid}: {workflowUuid: string}) => `Billing / Workflow ${workflowUuid}`,
    }),
}));

vi.mock('@/pages/automation/apps/components/ByteChefAppSourceCard', async () => {
    const {useEffect} = await import('react');
    const {toSourceDifferenceRevision} = await import('@/pages/automation/apps/utils/sourceDifferenceRevision');

    return {
        default: function SourceCard({
            onSourceShowFailed,
            onSourceShown,
        }: {
            onSourceShowFailed: (revision: string) => void;
            onSourceShown: (revision: string) => void;
        }) {
            const revision = hoisted.sourceDiff && toSourceDifferenceRevision(hoisted.sourceDiff as never);

            useEffect(() => {
                if (!revision || hoisted.difference === 'loading') {
                    return;
                }

                (hoisted.difference === 'shown' ? onSourceShown : onSourceShowFailed)?.(revision);
                // eslint-disable-next-line react-hooks/exhaustive-deps
            }, [revision]);

            return <section aria-label="Source">Source of the app</section>;
        },
    };
});

const {useAcceptAppDraftMutation, useSetAppCommitMutation} = await import('@/shared/middleware/graphql');

const acceptMutation = stubMutation(vi.mocked(useAcceptAppDraftMutation));

const setCommitMutation = stubMutation(vi.mocked(useSetAppCommitMutation));

const draftChangedError = () =>
    new GraphQLResponseError('The needs changed', {entityClass: 'App', errorCode: 'SOURCE_CHANGED', errorKey: 174});

const standaloneApp = {id: '5', kind: 'STANDALONE', projectId: '3', workspaceId: '7'} as never;

const COMMIT_SHA = 'a'.repeat(40);

const byteChefApp = {id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never;

const getConfirmation = () => screen.getByRole('checkbox', {name: 'I have reviewed the changed draft'});

describe('AppDraftPanel', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.difference = 'shown';
        hoisted.draft = changedDraft;
        hoisted.sourceDiffFetching = false;
        hoisted.sourceDiff = {
            accepted: false,
            acceptedSha256: ACCEPTED_SOURCE_SHA256,
            assetFileId: '61',
            currentSha256: SOURCE_SHA256,
        };
    });

    it('shows the source and the changed needs together before Accept and sends the hashes of what it shows', async () => {
        render(<AppDraftPanel app={byteChefApp} />);

        expect(screen.getByRole('region', {name: 'Source'})).toBeInTheDocument();

        const needs = screen.getByRole('region', {name: 'Needs'});

        expect(within(needs).getByText('requests')).toBeInTheDocument();
        expect(within(needs).getByText('Changed')).toBeInTheDocument();
        expect(within(needs).getByText(/DELETE/)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        expect(acceptMutation.mutate).toHaveBeenCalledWith({
            acceptedSourceSha256: ACCEPTED_SOURCE_SHA256,
            appId: '5',
            needsSha256: 'n'.repeat(64),
            sourceSha256: SOURCE_SHA256,
        });
    });

    it('sends the accepted source of the shown difference, not the one of the draft', async () => {
        hoisted.draft = {...changedDraft, acceptedSourceSha256: 'e'.repeat(64)};

        render(<AppDraftPanel app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        expect(acceptMutation.mutate).toHaveBeenCalledWith(
            expect.objectContaining({acceptedSourceSha256: ACCEPTED_SOURCE_SHA256})
        );
    });

    it('says that nothing was accepted yet when it accepts the first source', async () => {
        hoisted.sourceDiff = {...hoisted.sourceDiff, acceptedSha256: null};

        render(<AppDraftPanel app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        expect(acceptMutation.mutate).toHaveBeenCalledWith(expect.objectContaining({acceptedSourceSha256: null}));
    });

    it('after a refused accept says that the accepted source changed', async () => {
        render(<AppDraftPanel app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        hoisted.sourceDiff = {...hoisted.sourceDiff, acceptedSha256: 'e'.repeat(64)};

        act(() => {
            acceptMutation.triggerOnError(draftChangedError(), {appId: '5', needsSha256: 'n'.repeat(64)});
        });

        const refusal = screen.getByRole('alert');

        expect(refusal).toHaveTextContent('The accepted source that the draft is compared with changed.');
        expect(refusal).not.toHaveTextContent('The source changed.');
    });

    it('accepts the needs of a standalone app without a source hash', async () => {
        hoisted.draft = {...changedDraft, kind: 'STANDALONE', needs: emptyNeeds, sourceSha256: null};

        render(<AppDraftPanel app={standaloneApp} />);

        expect(screen.queryByRole('region', {name: 'Source'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        expect(acceptMutation.mutate).toHaveBeenCalledWith({appId: '5', needsSha256: 'n'.repeat(64)});
    });

    it('says who reaches the rows before the needs of a standalone app are accepted', () => {
        hoisted.draft = {...changedDraft, kind: 'STANDALONE', sourceSha256: null};

        const {unmount} = render(<AppDraftPanel app={standaloneApp} />);

        expect(
            within(screen.getByRole('region', {name: 'Needs'})).getByText(
                'Whoever the app lets in can see and delete these rows.'
            )
        ).toBeInTheDocument();

        unmount();

        hoisted.draft = changedDraft;

        render(<AppDraftPanel app={byteChefApp} />);

        expect(screen.queryByText(/Whoever the app lets in/)).not.toBeInTheDocument();
    });

    describe('with proposed needs', () => {
        beforeEach(() => {
            hoisted.draft = {
                ...changedDraft,
                proposal: {proposedBy: 'dana@localhost.com', proposedDate: '2026-12-31T03:00:00Z'},
            };
        });

        it('links to the needs of an app without a source, which cannot be accepted here', async () => {
            hoisted.sourceDiff = null;

            const handleOpenNeeds = vi.fn();

            render(<AppDraftPanel app={byteChefApp} onOpenNeeds={handleOpenNeeds} />);

            expect(screen.getByRole('button', {name: 'Accept'})).toBeDisabled();

            screen.getByRole('button', {name: 'Review needs'}).focus();

            await userEvent.keyboard('{Enter}');

            expect(handleOpenNeeds).toHaveBeenCalled();
        });

        it('says who proposed them next to the needs of an app with a source', () => {
            render(<AppDraftPanel app={byteChefApp} onOpenNeeds={vi.fn()} />);

            const notice = screen.getByRole('region', {name: 'Proposed needs'});

            expect(notice).toHaveTextContent('Proposed over MCP by dana@localhost.com at');
            expect(screen.getByRole('button', {name: 'Discard proposal'})).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Review needs'})).not.toBeInTheDocument();
        });
    });

    it('after a refused accept shows what changed since the person reviewed the draft', async () => {
        render(<AppDraftPanel app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        hoisted.draft = {
            ...changedDraft,
            needs: {
                ...changedDraft.needs,
                workflows: [
                    {inputSchema: null, key: 'approve', outputSchema: null, projectUuid: 'p1', workflowUuid: 'w1'},
                ],
            },
            needsWithSchemasSha256: 'm'.repeat(64),
        };
        hoisted.sourceDiff = {...hoisted.sourceDiff, currentSha256: 'd'.repeat(64)};

        act(() => {
            acceptMutation.triggerOnError(draftChangedError(), {appId: '5', needsSha256: 'n'.repeat(64)});
        });

        const refusal = screen.getByRole('alert');

        expect(refusal).toHaveTextContent('The draft changed while you were reviewing it, so it was not accepted.');
        expect(refusal).toHaveTextContent('The source changed.');
        expect(within(refusal).getByText('approve')).toBeInTheDocument();
        expect(within(refusal).getByText('Added')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Accept'})).toBeDisabled();

        await userEvent.click(getConfirmation());
        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        expect(acceptMutation.mutate).toHaveBeenLastCalledWith({
            acceptedSourceSha256: ACCEPTED_SOURCE_SHA256,
            appId: '5',
            needsSha256: 'm'.repeat(64),
            sourceSha256: 'd'.repeat(64),
        });
    });

    it('says after a refused accept who reaches the rows of a changed table of a standalone app', async () => {
        const standaloneDraft = {...changedDraft, kind: 'STANDALONE', sourceSha256: null};

        hoisted.draft = standaloneDraft;

        render(<AppDraftPanel app={standaloneApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        hoisted.draft = {
            ...standaloneDraft,
            needs: {...emptyNeeds, tables: [{...tableNeed, operations: ['READ', 'UPDATE', 'DELETE']}]},
            needsWithSchemasSha256: 'm'.repeat(64),
        };

        act(() => {
            acceptMutation.triggerOnError(draftChangedError(), {appId: '5', needsSha256: 'n'.repeat(64)});
        });

        expect(
            within(screen.getByRole('alert')).getByText(
                'Whoever the app lets in can see, change and delete these rows.'
            )
        ).toBeInTheDocument();
    });

    it('announces a draft that a refetch replaced while it was shown', () => {
        const {rerender} = render(<AppDraftPanel app={byteChefApp} />);

        expect(screen.getByRole('status')).toBeEmptyDOMElement();

        hoisted.sourceDiff = {...hoisted.sourceDiff, currentSha256: 'd'.repeat(64)};

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(screen.getByRole('status')).toHaveTextContent(
            'The draft changed while it was shown. Review it again before you accept it.'
        );

        hoisted.draft = {...changedDraft, needsWithSchemasSha256: 'm'.repeat(64)};

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(screen.getByRole('status')).toHaveTextContent(
            'The draft changed while it was shown (2 times). Review it again before you accept it.'
        );
    });

    it('asks for one confirmation only after the shown draft was replaced, and again for every replacement', async () => {
        const {rerender} = render(<AppDraftPanel app={byteChefApp} />);

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Accept'})).toBeEnabled();

        hoisted.sourceDiff = {...hoisted.sourceDiff, currentSha256: 'd'.repeat(64)};

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(screen.getByRole('button', {name: 'Accept'})).toBeDisabled();

        await userEvent.click(getConfirmation());

        expect(screen.getByRole('button', {name: 'Accept'})).toBeEnabled();

        hoisted.sourceDiff = {...hoisted.sourceDiff, currentSha256: 'f'.repeat(64)};

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(getConfirmation()).not.toBeChecked();
        expect(screen.getByRole('button', {name: 'Accept'})).toBeDisabled();
    });

    describe('after a person saved the commit of a standalone app here', () => {
        const OTHER_COMMIT_SHA = 'd'.repeat(40);

        const shownDraft = {
            ...changedDraft,
            gitCommitSha: null,
            gitRef: null,
            kind: 'STANDALONE',
            needs: emptyNeeds,
            sourceSha256: null,
        };

        const savedDraft = {...shownDraft, gitCommitSha: COMMIT_SHA, gitRef: 'main'};

        const saveCommit = async () => {
            await userEvent.clear(screen.getByRole('textbox', {name: 'Ref'}));
            await userEvent.type(screen.getByRole('textbox', {name: 'Ref'}), ' main ');
            await userEvent.clear(screen.getByRole('textbox', {name: 'Commit'}));
            await userEvent.type(screen.getByRole('textbox', {name: 'Commit'}), COMMIT_SHA.toUpperCase());
            await userEvent.click(screen.getByRole('button', {name: 'Save commit'}));
        };

        const renderDraft = () => {
            hoisted.draft = shownDraft;

            const {rerender} = render(<AppDraftPanel app={standaloneApp} canDeploy />);

            return (draft: Record<string, unknown>) => {
                hoisted.draft = draft;

                rerender(<AppDraftPanel app={standaloneApp} canDeploy />);
            };
        };

        it('asks for no confirmation, whether the draft or the answer of the save arrives first', async () => {
            const showDraft = renderDraft();

            await saveCommit();

            showDraft(savedDraft);

            expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
            expect(screen.getByRole('status')).toBeEmptyDOMElement();

            act(() => setCommitMutation.triggerOnSuccess({}, {}));

            expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Accept'})).toBeEnabled();
        });

        it('takes an empty ref for a removed one', async () => {
            const showDraft = renderDraft();

            await userEvent.type(screen.getByRole('textbox', {name: 'Commit'}), COMMIT_SHA);
            await userEvent.click(screen.getByRole('button', {name: 'Save commit'}));

            showDraft({...shownDraft, gitCommitSha: COMMIT_SHA});

            expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        });

        it.each([
            ['the needs', {...savedDraft, needsWithSchemasSha256: 'm'.repeat(64)}],
            ['the commit', {...savedDraft, gitCommitSha: OTHER_COMMIT_SHA}],
            ['the ref', {...savedDraft, gitRef: 'other'}],
        ])('asks when somebody else changed %s before the saved draft was shown', async (_, draft) => {
            const showDraft = renderDraft();

            await saveCommit();

            showDraft(draft);

            expect(getConfirmation()).not.toBeChecked();
            expect(screen.getByRole('button', {name: 'Accept'})).toBeDisabled();
        });

        it('asks when somebody else replaces the saved draft, also with the same commit later', async () => {
            const showDraft = renderDraft();

            await saveCommit();

            showDraft(savedDraft);
            showDraft({...savedDraft, gitCommitSha: OTHER_COMMIT_SHA});

            await userEvent.click(getConfirmation());

            expect(screen.getByRole('button', {name: 'Accept'})).toBeEnabled();

            showDraft(savedDraft);

            expect(getConfirmation()).not.toBeChecked();
            expect(screen.getByRole('button', {name: 'Accept'})).toBeDisabled();
        });

        it('keeps an open confirmation of the change of somebody else, and a given one', async () => {
            const showDraft = renderDraft();

            showDraft({...shownDraft, needsWithSchemasSha256: 'm'.repeat(64)});

            await saveCommit();

            showDraft({...savedDraft, needsWithSchemasSha256: 'm'.repeat(64)});

            expect(getConfirmation()).not.toBeChecked();

            await userEvent.click(getConfirmation());
            await userEvent.clear(screen.getByRole('textbox', {name: 'Ref'}));
            await userEvent.type(screen.getByRole('textbox', {name: 'Ref'}), 'release');
            await userEvent.click(screen.getByRole('button', {name: 'Save commit'}));

            showDraft({...savedDraft, gitRef: 'release', needsWithSchemasSha256: 'm'.repeat(64)});

            expect(getConfirmation()).toBeChecked();
            expect(screen.getByRole('button', {name: 'Accept'})).toBeEnabled();
        });

        it('asks when the save failed and somebody else set the same commit', async () => {
            const showDraft = renderDraft();

            await saveCommit();

            act(() => setCommitMutation.triggerOnError(new Error('refused'), {}));

            showDraft(savedDraft);

            expect(getConfirmation()).not.toBeChecked();
        });
    });

    it('asks again when a confirmed draft is refused', async () => {
        const {rerender} = render(<AppDraftPanel app={byteChefApp} />);

        hoisted.sourceDiff = {...hoisted.sourceDiff, currentSha256: 'd'.repeat(64)};

        rerender(<AppDraftPanel app={byteChefApp} />);

        await userEvent.click(getConfirmation());
        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        act(() => {
            acceptMutation.triggerOnError(draftChangedError(), {appId: '5', needsSha256: 'n'.repeat(64)});
        });

        expect(getConfirmation()).not.toBeChecked();
        expect(screen.getByRole('button', {name: 'Accept'})).toBeDisabled();

        await userEvent.click(getConfirmation());

        expect(screen.getByRole('button', {name: 'Accept'})).toBeEnabled();
    });

    it('asks for no confirmation of the draft that follows an accepted one or belongs to another app', () => {
        const {rerender} = render(<AppDraftPanel app={byteChefApp} />);

        hoisted.draft = {...changedDraft, accepted: true};

        rerender(<AppDraftPanel app={byteChefApp} />);

        hoisted.draft = {...changedDraft, needsWithSchemasSha256: 'm'.repeat(64)};

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();

        hoisted.draft = {...changedDraft, appId: '6', needsWithSchemasSha256: 'k'.repeat(64)};

        rerender(<AppDraftPanel app={{...(byteChefApp as object), id: '6'} as never} />);

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Accept'})).toBeEnabled();
    });

    it.each([
        ['failed', 'The source could not be shown, so the draft cannot be accepted. Reload the page.'],
        ['loading', 'Loading the source.'],
    ] as const)('keeps Accept off with a reason while the difference is %s', (difference, reason) => {
        hoisted.difference = difference;

        render(<AppDraftPanel app={byteChefApp} />);

        const acceptButton = screen.getByRole('button', {name: 'Accept'});

        expect(acceptButton).toBeDisabled();
        expect(acceptButton).toHaveAccessibleDescription(reason);
    });

    it('keeps the confirmation of a replaced draft off while its difference cannot be shown', () => {
        const {rerender} = render(<AppDraftPanel app={byteChefApp} />);

        hoisted.difference = 'failed';
        hoisted.sourceDiff = {...hoisted.sourceDiff, currentSha256: 'd'.repeat(64)};

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(getConfirmation()).toBeDisabled();
        expect(getConfirmation()).toHaveAccessibleDescription(
            'The source could not be shown, so the draft cannot be accepted. Reload the page.'
        );
        expect(screen.getByRole('button', {name: 'Accept'})).toBeDisabled();

        hoisted.difference = 'shown';
        hoisted.sourceDiff = {...hoisted.sourceDiff, currentSha256: 'f'.repeat(64)};

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(getConfirmation()).toBeEnabled();
    });

    it('accepts changed needs alone, without a difference of the source', async () => {
        hoisted.difference = 'loading';
        hoisted.sourceDiff = {...hoisted.sourceDiff, accepted: true, acceptedSha256: SOURCE_SHA256};

        render(<AppDraftPanel app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        expect(acceptMutation.mutate).toHaveBeenCalledTimes(1);
    });

    it('takes a draft and its difference that arrive one after the other for one draft', () => {
        const acceptedSourceDiff = {...hoisted.sourceDiff, accepted: true, acceptedSha256: SOURCE_SHA256};

        hoisted.draft = {...changedDraft, accepted: true};
        hoisted.sourceDiff = acceptedSourceDiff;

        const {rerender} = render(<AppDraftPanel app={byteChefApp} />);

        hoisted.draft = {...changedDraft, sourceSha256: 'd'.repeat(64)};
        hoisted.sourceDiffFetching = true;

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(screen.getByRole('button', {name: 'Accept'})).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Accept'})).toHaveAccessibleDescription('Loading the source.');

        hoisted.sourceDiff = {...acceptedSourceDiff, accepted: false, currentSha256: 'd'.repeat(64)};
        hoisted.sourceDiffFetching = false;

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(screen.getByRole('status')).toBeEmptyDOMElement();
        expect(screen.getByRole('button', {name: 'Accept'})).toBeEnabled();

        hoisted.sourceDiff = {...hoisted.sourceDiff, currentSha256: 'f'.repeat(64)};

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(getConfirmation()).toBeInTheDocument();
    });

    it('announces nothing when the shown draft becomes the accepted one', () => {
        const {rerender} = render(<AppDraftPanel app={byteChefApp} />);

        hoisted.draft = {...changedDraft, accepted: true};
        hoisted.sourceDiff = {...hoisted.sourceDiff, acceptedSha256: SOURCE_SHA256};

        rerender(<AppDraftPanel app={byteChefApp} />);

        expect(screen.getByRole('status')).toBeEmptyDOMElement();
    });

    it('lists the accepted needs and offers no Accept once the draft is accepted', () => {
        hoisted.draft = {
            ...changedDraft,
            accepted: true,
            acceptedNeeds: changedDraft.needs,
            needsAccepted: true,
            sourceAccepted: true,
        };

        render(<AppDraftPanel app={byteChefApp} />);

        expect(screen.getByText(/^Accepted/)).toBeInTheDocument();
        expect(within(screen.getByRole('region', {name: 'Needs'})).getByText('requests')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Accept'})).not.toBeInTheDocument();
    });

    it('does not claim the draft changed when the accept was refused for another reason', async () => {
        render(<AppDraftPanel app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Accept'}));

        act(() => {
            acceptMutation.triggerOnError(new Error('Access denied'), {appId: '5', needsSha256: 'n'.repeat(64)});
        });

        expect(screen.queryByText(/The draft changed while you were reviewing it/)).not.toBeInTheDocument();
    });

    it('lists a workflow whose input schema alone changed as Changed, by its project and workflow name', () => {
        const workflowNeed = {
            inputSchema: {properties: {amount: {type: 'number'}}, type: 'object'},
            key: 'approve',
            outputSchema: null,
            projectUuid: 'p1',
            workflowUuid: 'w1',
        };

        hoisted.draft = {
            ...changedDraft,
            acceptedNeeds: {...emptyNeeds, workflows: [workflowNeed]},
            needs: {
                ...emptyNeeds,
                workflows: [{...workflowNeed, inputSchema: {properties: {amount: {type: 'string'}}, type: 'object'}}],
            },
        };

        render(<AppDraftPanel app={byteChefApp} />);

        const needs = screen.getByRole('region', {name: 'Needs'});

        expect(within(needs).getByText('approve')).toBeInTheDocument();
        expect(within(needs).getByText('Changed')).toBeInTheDocument();
        expect(within(needs).getByText('Changed: input schema')).toBeInTheDocument();
        expect(within(needs).getByText('Billing / Workflow w1')).toBeInTheDocument();
        expect(screen.queryByText('The needs did not change since they were accepted.')).not.toBeInTheDocument();
    });

    it('refreshes the preview and the versions after Accept', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        render(<AppDraftPanel app={byteChefApp} />);

        act(() => {
            acceptMutation.triggerOnSuccess(undefined, {appId: '5', needsSha256: 'n'.repeat(64)});
        });

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['appPreview']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['appVersions']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['byteChefAppBuilderState']});
    });

    describe('the commit of a standalone app', () => {
        beforeEach(() => {
            hoisted.draft = {
                ...changedDraft,
                acceptedGitCommitSha: 'b'.repeat(40),
                acceptedGitRef: 'main',
                gitCommitSha: 'c'.repeat(40),
                gitRef: 'feature',
                kind: 'STANDALONE',
                needs: emptyNeeds,
                sourceSha256: null,
            };
        });

        it('shows the accepted commit next to the draft commit', () => {
            render(<AppDraftPanel app={standaloneApp} />);

            const commit = screen.getByRole('region', {name: 'Commit'});

            expect(within(commit).getByText(`Draft: feature @ ${'c'.repeat(40)}`)).toBeInTheDocument();
            expect(within(commit).getByText(`Accepted: main @ ${'b'.repeat(40)}`)).toBeInTheDocument();
        });

        it('sets the ref and the commit of the draft for someone who can deploy the app', async () => {
            render(<AppDraftPanel app={standaloneApp} canDeploy />);

            const commitField = screen.getByRole('textbox', {name: 'Commit'});

            await userEvent.clear(commitField);
            await userEvent.type(commitField, COMMIT_SHA);

            const refField = screen.getByRole('textbox', {name: 'Ref'});

            await userEvent.clear(refField);
            await userEvent.type(refField, 'release');

            await userEvent.click(screen.getByRole('button', {name: 'Save commit'}));

            expect(setCommitMutation.mutate).toHaveBeenCalledWith({
                appId: '5',
                gitCommitSha: COMMIT_SHA,
                gitRef: 'release',
            });
        });

        it('clears the ref with an empty one, because leaving it out keeps it', async () => {
            render(<AppDraftPanel app={standaloneApp} canDeploy />);

            await userEvent.clear(screen.getByRole('textbox', {name: 'Ref'}));

            await userEvent.click(screen.getByRole('button', {name: 'Save commit'}));

            expect(setCommitMutation.mutate).toHaveBeenCalledWith({
                appId: '5',
                gitCommitSha: 'c'.repeat(40),
                gitRef: '',
            });
        });

        it('refuses a commit that is not a full hash', async () => {
            render(<AppDraftPanel app={standaloneApp} canDeploy />);

            const commitField = screen.getByRole('textbox', {name: 'Commit'});

            await userEvent.clear(commitField);
            await userEvent.type(commitField, 'abc123');

            await userEvent.click(screen.getByRole('button', {name: 'Save commit'}));

            expect(
                screen.getByText('A commit is its full hash of 40 or 64 hexadecimal characters.')
            ).toBeInTheDocument();
            expect(setCommitMutation.mutate).not.toHaveBeenCalled();
        });

        it('keeps the commit fields off for someone who cannot deploy the app', () => {
            render(<AppDraftPanel app={standaloneApp} />);

            expect(screen.getByRole('textbox', {name: 'Commit'})).toBeDisabled();
            expect(screen.getByRole('textbox', {name: 'Ref'})).toBeDisabled();
            expect(screen.queryByRole('button', {name: 'Save commit'})).not.toBeInTheDocument();
        });
    });
});

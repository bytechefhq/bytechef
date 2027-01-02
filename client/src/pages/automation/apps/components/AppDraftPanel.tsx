import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import PageLoader from '@/components/PageLoader';
import {Checkbox} from '@/components/ui/checkbox';
import {Label} from '@/components/ui/label';
import AppNeedChangeList from '@/pages/automation/apps/components/AppNeedChangeList';
import AppNeedsProposalNotice from '@/pages/automation/apps/components/AppNeedsProposalNotice';
import ByteChefAppSourceCard from '@/pages/automation/apps/components/ByteChefAppSourceCard';
import useAppAgents from '@/pages/automation/apps/hooks/useAppAgents';
import useAppWorkflowNames from '@/pages/automation/apps/hooks/useAppWorkflowNames';
import useShownRevisionChanges, {
    OwnRevisionI,
    formatChangeCount,
} from '@/pages/automation/apps/hooks/useShownRevisionChanges';
import {isAppDraftChangedError} from '@/pages/automation/apps/utils/appErrors';
import {AppNeedsType, diffAppNeeds} from '@/pages/automation/apps/utils/appNeeds';
import invalidateAppDraftQueries from '@/pages/automation/apps/utils/invalidateAppDraftQueries';
import {toSourceDifferenceRevision} from '@/pages/automation/apps/utils/sourceDifferenceRevision';
import {
    AppKind,
    useAcceptAppDraftMutation,
    useAppDraftQuery,
    useByteChefAppSourceDiffQuery,
    useSetAppCommitMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useId, useMemo, useRef, useState} from 'react';

const GIT_COMMIT_SHA_PATTERN = /^([0-9a-f]{40}|[0-9a-f]{64})$/;

const formatCommit = (gitRef?: string | null, gitCommitSha?: string | null) =>
    gitCommitSha ? `${gitRef ? `${gitRef} @ ` : ''}${gitCommitSha}` : 'none';

const SOURCE_NOT_SHOWN_REASON = 'The source could not be shown, so the draft cannot be accepted. Reload the page.';

interface SourceDifferenceStateI {
    failed: boolean;
    revision: string;
}

interface ReviewedDraftI {
    acceptedSourceSha256?: string | null;
    needs: AppNeedsType;
    sourceSha256?: string;
}

interface AppCommitI {
    gitCommitSha: string;
    gitRef: string | null;
}

interface AppDraftCommitProps {
    acceptedGitCommitSha?: string | null;
    acceptedGitRef?: string | null;
    appId: string;
    canDeploy: boolean;
    gitCommitSha?: string | null;
    gitRef?: string | null;
    onSave: (commit: AppCommitI) => void;
    onSaveFailed: () => void;
}

const AppDraftCommit = ({
    acceptedGitCommitSha,
    acceptedGitRef,
    appId,
    canDeploy,
    gitCommitSha,
    gitRef,
    onSave,
    onSaveFailed,
}: AppDraftCommitProps) => {
    const [commitError, setCommitError] = useState<string | undefined>();
    const [editedGitCommitSha, setEditedGitCommitSha] = useState<string | undefined>();
    const [editedGitRef, setEditedGitRef] = useState<string | undefined>();

    const queryClient = useQueryClient();

    const setAppCommitMutation = useSetAppCommitMutation({
        onError: onSaveFailed,
        onSuccess: () => {
            setEditedGitCommitSha(undefined);
            setEditedGitRef(undefined);

            void queryClient.invalidateQueries({queryKey: ['appDraft']});
            void queryClient.invalidateQueries({queryKey: ['projectAppPublishReview']});
        },
    });

    const commitValue = editedGitCommitSha ?? gitCommitSha ?? '';
    const refValue = editedGitRef ?? gitRef ?? '';

    const handleSaveCommit = () => {
        const normalizedGitCommitSha = commitValue.trim().toLowerCase();

        if (!GIT_COMMIT_SHA_PATTERN.test(normalizedGitCommitSha)) {
            setCommitError('A commit is its full hash of 40 or 64 hexadecimal characters.');

            return;
        }

        const normalizedGitRef = refValue.trim();

        setCommitError(undefined);

        onSave({gitCommitSha: normalizedGitCommitSha, gitRef: normalizedGitRef || null});

        setAppCommitMutation.mutate({
            appId,
            gitCommitSha: normalizedGitCommitSha,
            gitRef: normalizedGitRef,
        });
    };

    return (
        <section aria-label="Commit" className="space-y-3">
            <h2 className="text-sm font-semibold">Commit</h2>

            <div className="space-y-1 text-sm text-content-neutral-secondary">
                <p>{`Draft: ${formatCommit(gitRef, gitCommitSha)}`}</p>

                <p>{`Accepted: ${formatCommit(acceptedGitRef, acceptedGitCommitSha)}`}</p>
            </div>

            <div className="flex max-w-2xl flex-wrap items-end gap-2">
                <fieldset className="w-40 space-y-1 border-0 p-0">
                    <Label htmlFor={`app-${appId}-git-ref`}>Ref</Label>

                    <Input
                        disabled={!canDeploy}
                        id={`app-${appId}-git-ref`}
                        onChange={(event) => setEditedGitRef(event.target.value)}
                        placeholder="main"
                        value={refValue}
                    />
                </fieldset>

                <fieldset className="min-w-0 flex-1 space-y-1 border-0 p-0">
                    <Label htmlFor={`app-${appId}-git-commit`}>Commit</Label>

                    <Input
                        disabled={!canDeploy}
                        id={`app-${appId}-git-commit`}
                        onChange={(event) => setEditedGitCommitSha(event.target.value)}
                        value={commitValue}
                    />
                </fieldset>

                {canDeploy && (
                    <Button
                        disabled={
                            setAppCommitMutation.isPending ||
                            (editedGitCommitSha === undefined && editedGitRef === undefined)
                        }
                        label="Save commit"
                        onClick={handleSaveCommit}
                    />
                )}
            </div>

            {commitError && (
                <p className="text-sm text-content-destructive" role="alert">
                    {commitError}
                </p>
            )}
        </section>
    );
};

interface AppDraftPanelProps {
    app: {id: string; kind: AppKind; projectId: string; workspaceId: string};
    canDeploy?: boolean;
    onOpenNeeds?: () => void;
    previewAppInstanceId?: string;
}

const AppDraftPanel = ({app, canDeploy = false, onOpenNeeds, previewAppInstanceId}: AppDraftPanelProps) => {
    const [confirmedReplacement, setConfirmedReplacement] = useState<string | undefined>();
    const [ownRevision, setOwnRevision] = useState<OwnRevisionI | undefined>();
    const [refusedDraft, setRefusedDraft] = useState<ReviewedDraftI | undefined>();
    const [settledSubject, setSettledSubject] = useState<string | undefined>();
    const [sourceDifferenceState, setSourceDifferenceState] = useState<SourceDifferenceStateI | undefined>();

    const reviewedDraftRef = useRef<ReviewedDraftI | undefined>(undefined);

    const queryClient = useQueryClient();

    const acceptReasonId = useId();
    const confirmationId = useId();

    const {data, error, isFetching: draftFetching, isLoading} = useAppDraftQuery({appId: app.id});

    const {data: sourceDiffData, isFetching: sourceDiffFetching} = useByteChefAppSourceDiffQuery(
        {appId: app.id},
        {enabled: app.kind === AppKind.Bytechef}
    );

    const {appAgents} = useAppAgents({appId: app.id});

    const {workflowLabel} = useAppWorkflowNames(app.workspaceId, true, appAgents);

    const invalidateDraft = () => void invalidateAppDraftQueries(queryClient);

    const acceptAppDraftMutation = useAcceptAppDraftMutation({
        onError: (acceptError) => {
            if (isAppDraftChangedError(acceptError)) {
                setConfirmedReplacement(undefined);
                setRefusedDraft(reviewedDraftRef.current);
            }

            invalidateDraft();
        },
        onSuccess: () => {
            setConfirmedReplacement(undefined);

            invalidateDraft();
        },
    });

    const runByByteChef = app.kind === AppKind.Bytechef;

    const appDraft = data?.appDraft;

    const sourceDiff = runByByteChef ? sourceDiffData?.byteChefAppSourceDiff : undefined;

    const acceptedSourceSha256 = sourceDiff?.acceptedSha256;
    const currentSourceSha256 = sourceDiff?.currentSha256;

    const draftShown = !!appDraft && !appDraft.accepted && (!runByByteChef || sourceDiff !== undefined);

    const draftSubject = `${app.id}:${appDraft?.accepted ? 'accepted' : 'draft'}`;

    const draftSettled =
        draftShown &&
        (settledSubject === draftSubject ||
            !runByByteChef ||
            (appDraft.sourceSha256 ?? undefined) === currentSourceSha256 ||
            (!draftFetching && !sourceDiffFetching));

    if (draftSettled && settledSubject !== draftSubject) {
        setSettledSubject(draftSubject);
    }

    if (appDraft?.accepted && settledSubject !== undefined) {
        setSettledSubject(undefined);
    }

    const currentDifferenceState =
        sourceDiff && sourceDifferenceState?.revision === toSourceDifferenceRevision(sourceDiff)
            ? sourceDifferenceState
            : undefined;

    const getUnshownReason = () => {
        if (sourceDiff && !sourceDiff.accepted && currentDifferenceState?.failed) {
            return SOURCE_NOT_SHOWN_REASON;
        }

        return draftShown && (!draftSettled || (sourceDiff && !sourceDiff.accepted && !currentDifferenceState))
            ? 'Loading the source.'
            : undefined;
    };

    const unshownReason = getUnshownReason();

    const toDraftRevision = (gitCommitSha?: string | null, gitRef?: string | null) =>
        JSON.stringify([
            appDraft?.needsWithSchemasSha256,
            gitCommitSha ?? null,
            gitRef ?? null,
            acceptedSourceSha256,
            currentSourceSha256,
        ]);

    const draftRevision = draftShown ? toDraftRevision(appDraft.gitCommitSha, appDraft.gitRef) : undefined;

    const {changeCount: draftChangeCount, replacedBy} = useShownRevisionChanges(
        draftSettled ? draftRevision : undefined,
        draftSubject,
        ownRevision
    );

    const replacement = draftChangeCount > 0 ? `${app.id}:${draftChangeCount}:${replacedBy}` : undefined;

    const replacementConfirmed = draftRevision !== undefined && confirmedReplacement === replacement;

    const needChanges = useMemo(
        () =>
            appDraft
                ? diffAppNeeds(appDraft.accepted ? null : appDraft.acceptedNeeds, appDraft.needs, {
                      isStandalone: !runByByteChef,
                      workflowLabel,
                  })
                : [],
        [appDraft, runByByteChef, workflowLabel]
    );

    const changesSinceReview = useMemo(
        () =>
            appDraft && refusedDraft
                ? diffAppNeeds(refusedDraft.needs, appDraft.needs, {isStandalone: !runByByteChef, workflowLabel})
                : [],
        [appDraft, refusedDraft, runByByteChef, workflowLabel]
    );

    const acceptedSourceChangedSinceReview =
        runByByteChef && !!refusedDraft && refusedDraft.acceptedSourceSha256 !== acceptedSourceSha256;

    const sourceChangedSinceReview =
        runByByteChef && !!refusedDraft && refusedDraft.sourceSha256 !== currentSourceSha256;

    const handleAccept = () => {
        if (!appDraft?.needsWithSchemasSha256) {
            return;
        }

        const draftToAccept: ReviewedDraftI = {
            acceptedSourceSha256: runByByteChef ? acceptedSourceSha256 : undefined,
            needs: appDraft.needs,
            sourceSha256: runByByteChef ? currentSourceSha256 : undefined,
        };

        reviewedDraftRef.current = draftToAccept;

        setRefusedDraft(undefined);

        acceptAppDraftMutation.mutate({
            appId: app.id,
            needsSha256: appDraft.needsWithSchemasSha256,
            ...(runByByteChef
                ? {
                      acceptedSourceSha256: draftToAccept.acceptedSourceSha256,
                      sourceSha256: draftToAccept.sourceSha256,
                  }
                : {}),
        });
    };

    return (
        <PageLoader errors={[error as Error | null]} loading={isLoading}>
            {appDraft && (
                <div className="flex flex-col gap-6">
                    <div className="space-y-2">
                        <div className="flex flex-wrap items-center justify-between gap-4">
                            <p className="text-sm text-content-neutral-secondary">
                                {appDraft.accepted
                                    ? 'Accepted. The preview uses the accepted draft, and publishing the project publishes it.'
                                    : 'Not accepted. Review the source and the needs below, then accept them together.'}
                            </p>

                            {!appDraft.accepted && (
                                <Button
                                    aria-describedby={unshownReason && acceptReasonId}
                                    disabled={
                                        acceptAppDraftMutation.isPending ||
                                        unshownReason !== undefined ||
                                        (runByByteChef && !currentSourceSha256) ||
                                        (replacement !== undefined && !replacementConfirmed)
                                    }
                                    label="Accept"
                                    onClick={handleAccept}
                                />
                            )}
                        </div>

                        {unshownReason && (
                            <p className="text-sm text-content-warning-primary" id={acceptReasonId}>
                                {unshownReason}
                            </p>
                        )}

                        <p className="text-sm text-content-warning-primary" role="status">
                            {draftChangeCount > 0 &&
                                !refusedDraft &&
                                `The draft changed while it was shown${formatChangeCount(draftChangeCount)}. Review it again before you accept it.`}
                        </p>

                        {!appDraft.accepted && replacement !== undefined && (
                            <div className="flex items-center gap-2">
                                <Checkbox
                                    aria-describedby={unshownReason && acceptReasonId}
                                    checked={replacementConfirmed}
                                    disabled={unshownReason !== undefined}
                                    id={confirmationId}
                                    onCheckedChange={(checked) =>
                                        setConfirmedReplacement(checked === true ? replacement : undefined)
                                    }
                                />

                                <Label className="font-normal" htmlFor={confirmationId}>
                                    I have reviewed the changed draft
                                </Label>
                            </div>
                        )}
                    </div>

                    {refusedDraft && (
                        <div
                            className="space-y-2 rounded-md border border-stroke-destructive-secondary p-3 text-sm"
                            role="alert"
                        >
                            <p>The draft changed while you were reviewing it, so it was not accepted.</p>

                            {sourceChangedSinceReview && <p>The source changed.</p>}

                            {acceptedSourceChangedSinceReview && (
                                <p>The accepted source that the draft is compared with changed.</p>
                            )}

                            {changesSinceReview.length > 0 && <AppNeedChangeList changes={changesSinceReview} />}

                            <p>Review the draft again before you accept it.</p>
                        </div>
                    )}

                    {runByByteChef ? (
                        <ByteChefAppSourceCard
                            appId={app.id}
                            canManage
                            onSourceShowFailed={(revision) => setSourceDifferenceState({failed: true, revision})}
                            onSourceShown={(revision) => setSourceDifferenceState({failed: false, revision})}
                            previewAppInstanceId={previewAppInstanceId}
                            workspaceId={app.workspaceId}
                        />
                    ) : (
                        <AppDraftCommit
                            acceptedGitCommitSha={appDraft.acceptedGitCommitSha}
                            acceptedGitRef={appDraft.acceptedGitRef}
                            appId={app.id}
                            canDeploy={canDeploy}
                            gitCommitSha={appDraft.gitCommitSha}
                            gitRef={appDraft.gitRef}
                            onSave={({gitCommitSha, gitRef}) =>
                                setOwnRevision({revision: toDraftRevision(gitCommitSha, gitRef)})
                            }
                            onSaveFailed={() => setOwnRevision(undefined)}
                        />
                    )}

                    <section aria-label="Needs" className="space-y-2">
                        <h2 className="text-sm font-semibold">Needs</h2>

                        <AppNeedsProposalNotice
                            appDraft={appDraft}
                            onOpenNeeds={runByByteChef && !currentSourceSha256 ? onOpenNeeds : undefined}
                        />

                        {needChanges.length > 0 ? (
                            <AppNeedChangeList changes={needChanges} showChange={!appDraft.accepted} />
                        ) : (
                            <p className="text-sm text-content-neutral-secondary">
                                {appDraft.accepted
                                    ? 'The app needs nothing from ByteChef.'
                                    : 'The needs did not change since they were accepted.'}
                            </p>
                        )}
                    </section>
                </div>
            )}
        </PageLoader>
    );
};

export default AppDraftPanel;

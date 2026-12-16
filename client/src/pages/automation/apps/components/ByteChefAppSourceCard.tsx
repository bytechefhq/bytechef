import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import ComboBox from '@/components/ComboBox/ComboBox';
import PageLoader from '@/components/PageLoader';
import {Label} from '@/components/ui/label';
import {describeHiddenCharacters, toVisibleSource} from '@/pages/automation/apps/byteChefAppSourceText';
import AppDeployDialog from '@/pages/automation/apps/components/AppDeployDialog';
import MonacoEditorLoader from '@/shared/components/MonacoEditorLoader';
import {
    AppInstance,
    AppInstanceStatus,
    ByteChefAppSourceDiffQuery,
    useAcceptByteChefAppSourceMutation,
    useByteChefAppSourceDiffQuery,
    useGetAssetFilesQuery,
    useSetByteChefAppSourceDraftMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {Suspense, lazy, useMemo, useState} from 'react';

import type {editor} from 'monaco-editor';

const MonacoDiffEditorWrapper = lazy(() => import('@/shared/components/MonacoDiffEditorWrapper'));

const REVIEW_DIFF_OPTIONS: editor.IDiffEditorConstructionOptions = {
    diffWordWrap: 'on',
    ignoreTrimWhitespace: false,
    stopRenderingLineAfter: -1,
    wordWrap: 'on',
};

interface AcceptedSourceSnapshotI {
    acceptedSha256: string;
    acceptedSource: string | null;
}

type ByteChefAppSourceDiffType = NonNullable<ByteChefAppSourceDiffQuery['byteChefAppSourceDiff']>;

const getSourceStatus = (sourceDiff: ByteChefAppSourceDiffType | null | undefined) => {
    if (!sourceDiff) {
        return 'Choose the file that holds the source of the app. It must be a file of the Development environment without a public link.';
    }

    if (sourceDiff.accepted) {
        return 'Accepted. The preview and publishing use this text.';
    }

    if (sourceDiff.acceptedSha256 == null) {
        return 'Not accepted yet. Read the whole file before you accept it; the preview runs only accepted text.';
    }

    if (!sourceDiff.acceptedSourceAvailable) {
        return 'Changed since it was accepted. The accepted text is no longer stored, so the whole file is shown as new.';
    }

    return 'Changed since it was accepted. Review the changes before you accept them.';
};

interface ByteChefAppSourceCardProps {
    appId: string;
    appInstance: Pick<AppInstance, 'environmentId' | 'id' | 'status' | 'workspaceId'>;
    canManage: boolean;
}

const ByteChefAppSourceCard = ({appId, appInstance, canManage}: ByteChefAppSourceCardProps) => {
    const [acceptedSourceSnapshot, setAcceptedSourceSnapshot] = useState<AcceptedSourceSnapshotI | undefined>();
    const [replacementAssetFileId, setReplacementAssetFileId] = useState<string | undefined>();

    const queryClient = useQueryClient();

    const {
        data: sourceDiffData,
        error: sourceDiffError,
        isLoading: sourceDiffLoading,
    } = useByteChefAppSourceDiffQuery({appId}, {enabled: canManage});

    const {data: assetFilesData} = useGetAssetFilesQuery(
        {environment: Number(appInstance.environmentId), mimeTypePrefix: null, workspaceId: appInstance.workspaceId},
        {enabled: canManage}
    );

    const setByteChefAppSourceDraftMutation = useSetByteChefAppSourceDraftMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['byteChefAppSourceDiff']});

            setReplacementAssetFileId(undefined);
        },
    });

    const acceptByteChefAppSourceMutation = useAcceptByteChefAppSourceMutation({
        onError: () => {
            void queryClient.invalidateQueries({queryKey: ['byteChefAppSourceDiff']});
        },
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['byteChefAppSourceDiff']});
        },
    });

    const sourceDiff = sourceDiffData?.byteChefAppSourceDiff;

    const accepted = !!sourceDiff?.accepted;

    const assetFileItems = useMemo(
        () => (assetFilesData?.assetFiles ?? []).map((assetFile) => ({label: assetFile.name, value: assetFile.id})),
        [assetFilesData?.assetFiles]
    );

    const visibleCurrentSource = useMemo(
        () => toVisibleSource(sourceDiff?.currentSource ?? ''),
        [sourceDiff?.currentSource]
    );

    const visibleAcceptedSource = useMemo(
        () => toVisibleSource(sourceDiff?.acceptedSourceAvailable ? (sourceDiff.acceptedSource ?? '') : ''),
        [sourceDiff?.acceptedSource, sourceDiff?.acceptedSourceAvailable]
    );

    const assetFileNames = useMemo(
        () => new Map((assetFilesData?.assetFiles ?? []).map((assetFile) => [assetFile.id, assetFile.name])),
        [assetFilesData?.assetFiles]
    );

    const currentAssetFileName = assetFileNames.get(sourceDiff?.assetFileId ?? '') || 'the current file';
    const replacementAssetFileName = assetFileNames.get(replacementAssetFileId ?? '') || 'the chosen file';

    const hiddenCharacterWarning = describeHiddenCharacters(visibleCurrentSource.hiddenCharacterCount);

    const snapshotStillAccepted =
        !!sourceDiff?.accepted && sourceDiff.acceptedSha256 === acceptedSourceSnapshot?.acceptedSha256;

    if (appInstance.status === AppInstanceStatus.Terminated) {
        return (
            <section aria-label="Source" className="space-y-2">
                <h2 className="text-sm font-semibold">Source</h2>

                <p className="text-sm text-content-neutral-secondary">
                    This instance is terminated, so its source can no longer be reviewed, accepted or published.
                </p>
            </section>
        );
    }

    if (!canManage) {
        return (
            <section aria-label="Source" className="space-y-2">
                <h2 className="text-sm font-semibold">Source</h2>

                <p className="text-sm text-content-neutral-secondary">
                    Only people who can manage this app can review, accept and publish its source.
                </p>
            </section>
        );
    }

    return (
        <section aria-label="Source" className="space-y-2">
            <h2 className="text-sm font-semibold">Source</h2>

            <PageLoader errors={[sourceDiffError as Error | null]} loading={sourceDiffLoading}>
                <div className="space-y-4">
                    <div className="flex flex-wrap items-end justify-between gap-4">
                        <fieldset className="w-full max-w-sm space-y-2 border-0 p-0">
                            <Label>Source file</Label>

                            <ComboBox
                                aria-label="Source file"
                                disabled={setByteChefAppSourceDraftMutation.isPending}
                                emptyMessage="The Development environment of this workspace has no files."
                                items={assetFileItems}
                                onChange={(item) => {
                                    if (!item || item.value === sourceDiff?.assetFileId) {
                                        return;
                                    }

                                    if (sourceDiff) {
                                        setReplacementAssetFileId(item.value);
                                    } else {
                                        setByteChefAppSourceDraftMutation.mutate({appId, assetFileId: item.value});
                                    }
                                }}
                                value={sourceDiff?.assetFileId}
                            />
                        </fieldset>

                        <div className="flex items-center gap-2">
                            {sourceDiff && !accepted && (
                                <Button
                                    disabled={acceptByteChefAppSourceMutation.isPending}
                                    label="Accept"
                                    onClick={() =>
                                        acceptByteChefAppSourceMutation.mutate({
                                            appId,
                                            sha256: sourceDiff.currentSha256,
                                        })
                                    }
                                />
                            )}

                            <Button
                                disabled={!accepted}
                                label="Preview"
                                onClick={() =>
                                    window.open(
                                        `/app-viewer.html?instance=${encodeURIComponent(appInstance.id)}&mode=preview`,
                                        '_blank',
                                        'noopener,noreferrer'
                                    )
                                }
                                variant="outline"
                            />

                            <Button
                                disabled={!accepted}
                                label="Publish"
                                onClick={() => {
                                    if (sourceDiff?.acceptedSha256) {
                                        setAcceptedSourceSnapshot({
                                            acceptedSha256: sourceDiff.acceptedSha256,
                                            acceptedSource: sourceDiff.acceptedSource ?? null,
                                        });
                                    }
                                }}
                                variant="outline"
                            />
                        </div>
                    </div>

                    <p className="text-sm text-content-neutral-secondary">{getSourceStatus(sourceDiff)}</p>

                    {sourceDiff && !accepted && (
                        <>
                            {hiddenCharacterWarning && (
                                <p className="text-sm text-content-warning-primary">{hiddenCharacterWarning}</p>
                            )}

                            <div className="h-96 overflow-hidden rounded-md border">
                                <Suspense fallback={<MonacoEditorLoader />}>
                                    <MonacoDiffEditorWrapper
                                        className="size-full"
                                        language="typescript"
                                        modified={visibleCurrentSource.text}
                                        options={REVIEW_DIFF_OPTIONS}
                                        original={visibleAcceptedSource.text}
                                    />
                                </Suspense>
                            </div>
                        </>
                    )}
                </div>
            </PageLoader>

            <AlertDialog
                confirmButtonVariant="default"
                confirmLabel="Replace"
                description={`Use "${replacementAssetFileName}" as the source instead of "${currentAssetFileName}"? The current draft is replaced, and its acceptance with it: preview and publishing stay off until you read and accept the new file.`}
                isPending={setByteChefAppSourceDraftMutation.isPending}
                onCancel={() => setReplacementAssetFileId(undefined)}
                onConfirm={() => {
                    if (replacementAssetFileId) {
                        setByteChefAppSourceDraftMutation.mutate({appId, assetFileId: replacementAssetFileId});
                    }
                }}
                open={replacementAssetFileId !== undefined}
                title="Replace the source file?"
            />

            {acceptedSourceSnapshot && (
                <AppDeployDialog
                    appInstanceId={appInstance.id}
                    byteChefAppPublication={{
                        acceptedSha256: acceptedSourceSnapshot.acceptedSha256,
                        acceptedSource: acceptedSourceSnapshot.acceptedSource,
                        environmentId: appInstance.environmentId,
                        stillAccepted: snapshotStillAccepted,
                        workspaceId: appInstance.workspaceId,
                    }}
                    onOpenChange={(open) => {
                        if (!open) {
                            setAcceptedSourceSnapshot(undefined);
                        }
                    }}
                    open
                />
            )}
        </section>
    );
};

export default ByteChefAppSourceCard;

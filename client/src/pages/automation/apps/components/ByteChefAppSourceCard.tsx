import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import ComboBox from '@/components/ComboBox/ComboBox';
import PageLoader from '@/components/PageLoader';
import {Label} from '@/components/ui/label';
import {describeHiddenCharacters, toVisibleSource} from '@/pages/automation/apps/byteChefAppSourceText';
import MonacoEditorLoader from '@/shared/components/MonacoEditorLoader';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {
    ByteChefAppSourceDiffQuery,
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

type ByteChefAppSourceDiffType = NonNullable<ByteChefAppSourceDiffQuery['byteChefAppSourceDiff']>;

const getSourceStatus = (sourceDiff: ByteChefAppSourceDiffType | null | undefined) => {
    if (!sourceDiff) {
        return 'Choose the file that holds the source of the app. It must be a file of the Development environment without a public link.';
    }

    if (sourceDiff.accepted) {
        return 'Accepted. The preview uses this text, and publishing the project publishes it.';
    }

    if (sourceDiff.acceptedSha256 == null) {
        return 'Not accepted yet. Read the whole file before you accept the draft; the preview runs only accepted text.';
    }

    if (!sourceDiff.acceptedSourceAvailable) {
        return 'Changed since it was accepted. The accepted text is no longer stored, so the whole file is shown as new.';
    }

    return 'Changed since it was accepted. Review the changes before you accept the draft.';
};

interface ByteChefAppSourceCardProps {
    appId: string;
    canManage: boolean;
    previewAppInstanceId?: string;
    workspaceId: string;
}

const ByteChefAppSourceCard = ({appId, canManage, previewAppInstanceId, workspaceId}: ByteChefAppSourceCardProps) => {
    const [replacementAssetFileId, setReplacementAssetFileId] = useState<string | undefined>();

    const queryClient = useQueryClient();

    const {
        data: sourceDiffData,
        error: sourceDiffError,
        isLoading: sourceDiffLoading,
    } = useByteChefAppSourceDiffQuery({appId}, {enabled: canManage});

    const {data: assetFilesData} = useGetAssetFilesQuery(
        {environment: DEVELOPMENT_ENVIRONMENT, mimeTypePrefix: null, workspaceId},
        {enabled: canManage}
    );

    const setByteChefAppSourceDraftMutation = useSetByteChefAppSourceDraftMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['byteChefAppSourceDiff']});
            void queryClient.invalidateQueries({queryKey: ['appDraft']});

            setReplacementAssetFileId(undefined);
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

                        <Button
                            disabled={!accepted || !previewAppInstanceId}
                            label="Preview"
                            onClick={() =>
                                window.open(
                                    `/app-viewer.html?instance=${encodeURIComponent(previewAppInstanceId ?? '')}&mode=preview`,
                                    '_blank',
                                    'noopener,noreferrer'
                                )
                            }
                            variant="outline"
                        />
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
                description={`Use "${replacementAssetFileName}" as the source instead of "${currentAssetFileName}"? The acceptance covers only the text you accepted: preview and publishing stay off until you read and accept the text of the new file.`}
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
        </section>
    );
};

export default ByteChefAppSourceCard;

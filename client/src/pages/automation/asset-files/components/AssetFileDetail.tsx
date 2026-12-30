import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {formatBytes, formatDate} from '@/pages/automation/asset-files/utils/assetFileFormat';
import AssetFileViewer, {type AssetFileViewerModeType} from '@/shared/components/asset-file-viewer/AssetFileViewer';
import {isChartFile} from '@/shared/components/asset-file-viewer/chartFile';
import {
    type GetAssetFileQuery,
    type GetAssetFileTextContentQuery,
    type UpdateAssetFileTextContentMutationVariables,
    useGetAssetFileTextContentQuery,
    useGetAssetFileVersionsQuery,
    useRestoreAssetFileVersionMutation,
    useUpdateAssetFileTextContentMutation,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {getAssetFileDraftKey, useSourceDraftStore} from '@/shared/stores/useSourceDraftStore';
import {useQueryClient} from '@tanstack/react-query';
import {FileTextIcon, HistoryIcon, SaveIcon} from 'lucide-react';
import {ReactNode, useEffect, useState} from 'react';
import {toast} from 'sonner';

interface AssetFileDetailProps {
    actions?: ReactNode;
    file: NonNullable<GetAssetFileQuery['assetFile']>;
    keepUnsavedDraft?: boolean;
}

const environmentLabel = (environmentId: number): string => {
    switch (environmentId) {
        case 0:
            return 'DEV';
        case 1:
            return 'STAGING';
        case 2:
            return 'PROD';
        default:
            return `ENV ${environmentId}`;
    }
};

const isTextMime = (mimeType: string): boolean => mimeType.startsWith('text/') || mimeType === 'application/json';

const hasRenderedPreview = (fileName: string, mimeType: string): boolean => {
    if (mimeType === 'text/markdown' || mimeType === 'text/csv' || mimeType === 'text/html') {
        return true;
    }

    return (
        isChartFile(fileName) ||
        fileName.endsWith('.md') ||
        fileName.endsWith('.markdown') ||
        fileName.endsWith('.csv') ||
        fileName.endsWith('.html') ||
        fileName.endsWith('.htm')
    );
};

const AssetFileDetail = ({actions, file, keepUnsavedDraft}: AssetFileDetailProps) => {
    const [showVersions, setShowVersions] = useState(false);
    const [viewMode, setViewMode] = useState<AssetFileViewerModeType>(() =>
        isTextMime(file.mimeType) && !hasRenderedPreview(file.name, file.mimeType) ? 'editor' : 'preview'
    );

    const draftKey = keepUnsavedDraft ? getAssetFileDraftKey(file.id) : `assetFileSheet:${file.id}`;

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const draft = useSourceDraftStore((state) => state.drafts[draftKey]);

    const queryClient = useQueryClient();

    const isText = isTextMime(file.mimeType);

    const {
        data: textContentData,
        error: textContentError,
        isError: isTextContentError,
    } = useGetAssetFileTextContentQuery({id: file.id}, {enabled: isText});

    const {data: versionsData} = useGetAssetFileVersionsQuery({id: file.id}, {enabled: showVersions});

    const invalidateFileQueries = () => {
        void queryClient.invalidateQueries({queryKey: ['GetAssetFiles']});
        void queryClient.invalidateQueries({queryKey: ['GetAssetFile', {id: file.id}]});
        void queryClient.invalidateQueries({queryKey: ['GetAssetFileTextContent', {id: file.id}]});
        void queryClient.invalidateQueries({queryKey: ['GetAssetFileVersions', {id: file.id}]});
    };

    const isSaveRunning = () =>
        queryClient.isMutating({
            mutationKey: ['UpdateAssetFileTextContent'],
            predicate: ({state}) =>
                (state.variables as UpdateAssetFileTextContentMutationVariables | undefined)?.id === file.id,
        }) > 0;

    const updateTextContentMutation = useUpdateAssetFileTextContentMutation({
        onError: () => {
            const {clearDraft, drafts} = useSourceDraftStore.getState();

            const currentDraft = drafts[draftKey];

            if (currentDraft && currentDraft.content === currentDraft.baseSource) {
                clearDraft(draftKey);
            }
        },
        onSuccess: (_data, {content, id}) => {
            const {clearDraft, drafts, setDraft} = useSourceDraftStore.getState();

            const currentDraft = drafts[draftKey];

            queryClient.setQueryData<GetAssetFileTextContentQuery>(['GetAssetFileTextContent', {id}], {
                assetFileTextContent: content,
            });

            if (currentDraft?.content === content) {
                clearDraft(draftKey);
            } else if (currentDraft) {
                setDraft(draftKey, {...currentDraft, baseSource: content});
            }

            invalidateFileQueries();

            toast.success('File saved');
        },
    });

    const restoreVersionMutation = useRestoreAssetFileVersionMutation({
        onSuccess: () => {
            invalidateFileQueries();

            toast.success('Version restored');
        },
    });

    const versions = versionsData?.assetFileVersions ?? [];

    const savedContent = textContentData?.assetFileTextContent ?? undefined;

    const isTextContentLoaded = isText && savedContent !== undefined;

    const editorValue = draft?.content ?? savedContent ?? '';

    const isChangedSinceDraft = isTextContentLoaded && draft !== undefined && draft.baseSource !== savedContent;

    const contentRevision = file.lastModifiedDate != null ? String(file.lastModifiedDate) : undefined;

    const handleEditorContentChange = (content: string) => {
        const {clearDraft, drafts, setDraft} = useSourceDraftStore.getState();

        if (content === savedContent && !isSaveRunning()) {
            clearDraft(draftKey);

            return;
        }

        const currentDraft = drafts[draftKey];

        setDraft(draftKey, {baseSource: currentDraft ? currentDraft.baseSource : savedContent, content});
    };

    const handleKeepDraftClick = () => {
        useSourceDraftStore.getState().setDraft(draftKey, {baseSource: savedContent, content: editorValue});
    };

    const handleReloadClick = () => {
        useSourceDraftStore.getState().clearDraft(draftKey);
    };

    const handleSaveClick = () => {
        if (!isTextContentLoaded) {
            return;
        }

        updateTextContentMutation.mutate({content: editorValue, id: file.id});
    };

    const handleRestoreVersionClick = (versionId: string) => {
        restoreVersionMutation.mutate({id: file.id, versionId});
    };

    useEffect(() => {
        if (keepUnsavedDraft) {
            return;
        }

        return () => useSourceDraftStore.getState().clearDraft(draftKey);
    }, [draftKey, keepUnsavedDraft]);

    return (
        <>
            <header className="flex w-full shrink-0 items-center justify-between gap-x-3 rounded-t-md border-b border-b-border/50 bg-surface-neutral-primary p-3">
                <div className="flex items-center gap-x-2">
                    <FileTextIcon className="size-5 text-content-neutral-secondary" />

                    <span className="flex flex-col">
                        <span className="flex items-center gap-x-2">
                            <strong className="text-base text-content-neutral-primary">{file.name}</strong>

                            <Badge
                                data-testid="asset-file-environment-badge"
                                label={environmentLabel(Number(file.environmentId))}
                                styleType={
                                    Number(file.environmentId) === currentEnvironmentId
                                        ? 'secondary-outline'
                                        : 'destructive-outline'
                                }
                            />
                        </span>

                        <span className="text-xs text-content-neutral-secondary">
                            {file.mimeType} &middot; {file.source}
                        </span>
                    </span>
                </div>

                <div className="flex items-center gap-x-2">
                    {isText && (
                        <div className="flex items-center rounded-md border border-border/50">
                            <Button
                                data-testid="asset-file-preview-toggle"
                                label="Preview"
                                onClick={() => setViewMode('preview')}
                                size="sm"
                                variant={viewMode === 'preview' ? 'secondary' : 'ghost'}
                            />

                            <Button
                                data-testid="asset-file-split-toggle"
                                label="Split"
                                onClick={() => setViewMode('split')}
                                size="sm"
                                variant={viewMode === 'split' ? 'secondary' : 'ghost'}
                            />

                            <Button
                                data-testid="asset-file-edit-toggle"
                                label="Edit"
                                onClick={() => setViewMode('editor')}
                                size="sm"
                                variant={viewMode === 'editor' ? 'secondary' : 'ghost'}
                            />
                        </div>
                    )}

                    <Button
                        data-testid="asset-file-history-toggle"
                        icon={<HistoryIcon />}
                        onClick={() => setShowVersions((previousShowVersions) => !previousShowVersions)}
                        size="iconSm"
                        title="Version history"
                        variant={showVersions ? 'secondary' : 'ghost'}
                    />

                    {isText && viewMode !== 'preview' && (
                        <Button
                            data-testid="asset-file-save"
                            disabled={!isTextContentLoaded || updateTextContentMutation.isPending}
                            icon={<SaveIcon />}
                            onClick={handleSaveClick}
                            size="iconSm"
                            title="Save"
                        />
                    )}

                    {actions}
                </div>
            </header>

            {Number(file.environmentId) !== currentEnvironmentId && (
                <div
                    className="shrink-0 border-b border-b-border/50 bg-surface-warning-secondary p-3 text-xs text-content-warning-primary"
                    data-testid="asset-file-env-mismatch"
                >
                    {`This file lives in ${environmentLabel(Number(file.environmentId))}, but you are currently viewing the ${environmentLabel(currentEnvironmentId)} file list. Switch environments via the toolbar selector to see it alongside its peers.`}
                </div>
            )}

            {isText && isTextContentError && (
                <div
                    className="shrink-0 border-b border-b-border/50 bg-surface-destructive-secondary p-3 text-xs text-content-destructive-primary"
                    data-testid="asset-file-text-content-error"
                >
                    {`The file content could not be loaded for editing: ${
                        textContentError instanceof Error ? textContentError.message : 'unknown error'
                    }`}
                </div>
            )}

            {isChangedSinceDraft && (
                <div
                    className="flex shrink-0 items-center justify-between gap-3 border-b border-b-border/50 bg-surface-warning-secondary p-3 text-xs text-content-warning-primary"
                    data-testid="asset-file-changed-since-draft"
                    role="alert"
                >
                    <span>This file changed after you started editing. Your unsaved text is still in the editor.</span>

                    <span className="flex shrink-0 items-center gap-2">
                        <Button label="Keep mine" onClick={handleKeepDraftClick} size="sm" variant="outline" />

                        <Button label="Load new version" onClick={handleReloadClick} size="sm" variant="outline" />
                    </span>
                </div>
            )}

            {showVersions && (
                <div
                    className="max-h-48 shrink-0 overflow-auto border-b border-b-border/50 bg-surface-neutral-primary"
                    data-testid="asset-file-versions"
                >
                    {versions.length === 0 ? (
                        <p className="p-3 text-xs text-muted-foreground">
                            No previous versions. A version is captured every time the file&apos;s content changes.
                        </p>
                    ) : (
                        <ul>
                            {versions.map((version) => (
                                <li
                                    className="flex items-center justify-between border-b border-b-border/30 px-3 py-2 text-xs"
                                    data-testid={`asset-file-version-${version.id}`}
                                    key={version.id}
                                >
                                    <span className="flex items-center gap-3">
                                        <span className="font-semibold">v{version.versionNumber}</span>

                                        <span className="text-muted-foreground">
                                            {formatBytes(Number(version.sizeBytes))}
                                        </span>

                                        <span className="text-muted-foreground">{formatDate(version.createdDate)}</span>

                                        {version.createdBy && (
                                            <span className="text-muted-foreground">{version.createdBy}</span>
                                        )}
                                    </span>

                                    <Button
                                        disabled={restoreVersionMutation.isPending}
                                        label="Restore"
                                        onClick={() => handleRestoreVersionClick(version.id)}
                                        size="sm"
                                        variant="outline"
                                    />
                                </li>
                            ))}
                        </ul>
                    )}
                </div>
            )}

            <div className="flex min-h-0 flex-1 p-3">
                <div className="flex min-w-0 flex-1 flex-col overflow-hidden rounded-lg bg-surface-neutral-primary">
                    <AssetFileViewer
                        contentRevision={contentRevision}
                        editorContent={isTextContentLoaded ? editorValue : undefined}
                        fileId={file.id}
                        name={file.name}
                        onEditorContentChange={isTextContentLoaded ? handleEditorContentChange : undefined}
                        viewMode={viewMode}
                    />
                </div>
            </div>
        </>
    );
};

export default AssetFileDetail;

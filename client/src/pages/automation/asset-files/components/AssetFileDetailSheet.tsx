import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Sheet, SheetCloseButton, SheetContent, SheetTitle} from '@/components/ui/sheet';
import useAssetFileCopilot from '@/pages/automation/asset-files/hooks/useAssetFileCopilot';
import {useAssetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import {formatBytes, formatDate} from '@/pages/automation/asset-files/utils/assetFileFormat';
import AssetFileViewer, {type AssetFileViewerModeType} from '@/shared/components/asset-file-viewer/AssetFileViewer';
import CopilotIconButton from '@/shared/components/copilot/CopilotIconButton';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {
    useGetAssetFileQuery,
    useGetAssetFileTextContentQuery,
    useGetAssetFileVersionsQuery,
    useRestoreAssetFileVersionMutation,
    useUpdateAssetFileTextContentMutation,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {FileTextIcon, HistoryIcon, SaveIcon} from 'lucide-react';
import {VisuallyHidden} from 'radix-ui';
import {useEffect, useState} from 'react';
import {toast} from 'sonner';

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
        fileName.endsWith('.md') ||
        fileName.endsWith('.markdown') ||
        fileName.endsWith('.csv') ||
        fileName.endsWith('.html') ||
        fileName.endsWith('.htm')
    );
};

const AssetFileDetailSheet = () => {
    const [editorValue, setEditorValue] = useState<string>('');
    const [showVersions, setShowVersions] = useState(false);
    const [viewMode, setViewMode] = useState<AssetFileViewerModeType>('preview');

    const selectedFileId = useAssetFilesStore((state) => state.selectedFileId);
    const setSelectedFileId = useAssetFilesStore((state) => state.setSelectedFileId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const queryClient = useQueryClient();

    const fileIdAsString = selectedFileId != null ? String(selectedFileId) : '';
    const enabled = selectedFileId != null;

    const {
        data: fileData,
        error: fileError,
        isError: isFileError,
    } = useGetAssetFileQuery({id: fileIdAsString}, {enabled});

    const file = fileData?.assetFile ?? null;
    const isFileUnavailable = isFileError || (fileData != null && file == null);

    const isText = file ? isTextMime(file.mimeType) : false;
    const isRenderable = file ? hasRenderedPreview(file.name, file.mimeType) : false;

    const {
        data: textContentData,
        error: textContentError,
        isError: isTextContentError,
    } = useGetAssetFileTextContentQuery({id: fileIdAsString}, {enabled: enabled && isText});

    const {data: versionsData} = useGetAssetFileVersionsQuery({id: fileIdAsString}, {enabled: enabled && showVersions});

    const invalidateFileQueries = () => {
        void queryClient.invalidateQueries({queryKey: ['GetAssetFiles']});
        void queryClient.invalidateQueries({queryKey: ['GetAssetFile', {id: fileIdAsString}]});
        void queryClient.invalidateQueries({queryKey: ['GetAssetFileTextContent', {id: fileIdAsString}]});
        void queryClient.invalidateQueries({queryKey: ['GetAssetFileVersions', {id: fileIdAsString}]});
    };

    const updateTextContentMutation = useUpdateAssetFileTextContentMutation({
        onSuccess: () => {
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

    const isTextContentLoaded = isText && textContentData?.assetFileTextContent != null;

    const contentRevision = file?.lastModifiedDate != null ? String(file.lastModifiedDate) : undefined;

    const handleSheetOpenChange = (open: boolean) => {
        if (!open) {
            setSelectedFileId(null);
            setEditorValue('');
            setShowVersions(false);
            setViewMode('preview');
        }
    };

    const {copilotEnabled, copilotPanelOpen, handleCopilotClick, handleCopilotClose, handleOpenChange} =
        useAssetFileCopilot({
            assetFileId: fileIdAsString,
            environmentId: file ? Number(file.environmentId) : undefined,
            onOpenChange: handleSheetOpenChange,
        });

    const handleSaveClick = () => {
        if (!file || !isTextContentLoaded) {
            return;
        }

        updateTextContentMutation.mutate({content: editorValue, id: file.id});
    };

    const handleRestoreVersionClick = (versionId: string) => {
        if (!file) {
            return;
        }

        restoreVersionMutation.mutate({id: file.id, versionId});
    };

    useEffect(() => {
        if (textContentData?.assetFileTextContent != null) {
            setEditorValue(textContentData.assetFileTextContent);
        }
    }, [textContentData?.assetFileTextContent]);

    useEffect(() => {
        setShowVersions(false);
    }, [selectedFileId]);

    useEffect(() => {
        if (!file) {
            return;
        }

        setViewMode(isText && !isRenderable ? 'editor' : 'preview');
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [file?.id]);

    return (
        <Sheet onOpenChange={handleOpenChange} open={selectedFileId !== null}>
            <VisuallyHidden.Root>
                <SheetTitle>{file?.name ?? 'File'}</SheetTitle>
            </VisuallyHidden.Root>

            <SheetContent
                className="top-3 right-4 bottom-4 flex h-auto w-fit max-w-[95vw] flex-row gap-0 rounded-md bg-surface-neutral-secondary p-0 sm:max-w-[95vw]"
                data-testid="asset-file-detail-sheet"
                onFocusOutside={(event) => event.preventDefault()}
                onPointerDownOutside={(event) => event.preventDefault()}
            >
                <div className="flex w-[min(900px,90vw)] min-w-0 flex-col">
                    {file ? (
                        <>
                            <header className="flex w-full shrink-0 items-center justify-between gap-x-3 rounded-t-md border-b border-b-border/50 bg-surface-neutral-primary p-3">
                                <div className="flex items-center gap-x-2">
                                    <FileTextIcon className="size-5 text-content-neutral-secondary" />

                                    <span className="flex flex-col">
                                        <span className="flex items-center gap-x-2">
                                            <strong className="text-base text-content-neutral-primary">
                                                {file.name}
                                            </strong>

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

                                    {isText && (
                                        <Button
                                            data-testid="asset-file-save"
                                            disabled={!isTextContentLoaded || updateTextContentMutation.isPending}
                                            icon={<SaveIcon />}
                                            onClick={handleSaveClick}
                                            size="iconSm"
                                            title="Save"
                                        />
                                    )}

                                    {copilotEnabled && (
                                        <CopilotIconButton
                                            ariaLabel="Open Copilot panel"
                                            onClick={handleCopilotClick}
                                        />
                                    )}

                                    <SheetCloseButton />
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

                            {showVersions && (
                                <div
                                    className="max-h-48 shrink-0 overflow-auto border-b border-b-border/50 bg-surface-neutral-primary"
                                    data-testid="asset-file-versions"
                                >
                                    {versions.length === 0 ? (
                                        <p className="p-3 text-xs text-muted-foreground">
                                            No previous versions. A version is captured every time the file&apos;s
                                            content changes.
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

                                                        <span className="text-muted-foreground">
                                                            {formatDate(version.createdDate)}
                                                        </span>

                                                        {version.createdBy && (
                                                            <span className="text-muted-foreground">
                                                                {version.createdBy}
                                                            </span>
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
                                        fileId={fileIdAsString}
                                        name={file.name}
                                        onEditorContentChange={isTextContentLoaded ? setEditorValue : undefined}
                                        viewMode={viewMode}
                                    />
                                </div>
                            </div>
                        </>
                    ) : (
                        <>
                            <header className="flex w-full shrink-0 items-center justify-end rounded-t-md border-b border-b-border/50 bg-surface-neutral-primary p-3">
                                <SheetCloseButton />
                            </header>

                            <div className="flex min-h-0 flex-1 items-center justify-center p-8 text-center">
                                {isFileUnavailable ? (
                                    <p className="text-sm text-content-destructive-primary" role="alert">
                                        {`The file could not be loaded: ${
                                            fileError instanceof Error ? fileError.message : 'it does not exist anymore'
                                        }`}
                                    </p>
                                ) : (
                                    <span className="text-sm text-muted-foreground">Loading...</span>
                                )}
                            </div>
                        </>
                    )}
                </div>

                {copilotEnabled && (
                    <CopilotPanel
                        className="h-full shrink-0 rounded-r-md border-l border-l-border/50"
                        onClose={handleCopilotClose}
                        open={copilotPanelOpen}
                    />
                )}
            </SheetContent>
        </Sheet>
    );
};

export default AssetFileDetailSheet;

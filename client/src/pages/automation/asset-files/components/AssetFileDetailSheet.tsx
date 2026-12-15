import {Sheet, SheetCloseButton, SheetContent, SheetTitle} from '@/components/ui/sheet';
import AssetFileDetail from '@/pages/automation/asset-files/components/AssetFileDetail';
import useAssetFileCopilot from '@/pages/automation/asset-files/hooks/useAssetFileCopilot';
import {useAssetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import CopilotIconButton from '@/shared/components/copilot/CopilotIconButton';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {useGetAssetFileQuery} from '@/shared/middleware/graphql';
import {VisuallyHidden} from 'radix-ui';

const AssetFileDetailSheet = () => {
    const selectedFileId = useAssetFilesStore((state) => state.selectedFileId);
    const setSelectedFileId = useAssetFilesStore((state) => state.setSelectedFileId);

    const fileIdAsString = selectedFileId != null ? String(selectedFileId) : '';

    const {
        data: fileData,
        error: fileError,
        isError: isFileError,
    } = useGetAssetFileQuery({id: fileIdAsString}, {enabled: selectedFileId != null});

    const file = fileData?.assetFile ?? null;
    const isFileUnavailable = isFileError || (fileData != null && file == null);

    const handleSheetOpenChange = (open: boolean) => {
        if (!open) {
            setSelectedFileId(null);
        }
    };

    const {copilotEnabled, copilotPanelOpen, handleCopilotClick, handleCopilotClose, handleOpenChange} =
        useAssetFileCopilot({
            assetFileId: fileIdAsString,
            environmentId: file ? Number(file.environmentId) : undefined,
            onOpenChange: handleSheetOpenChange,
        });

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
                        <AssetFileDetail
                            actions={
                                <>
                                    {copilotEnabled && (
                                        <CopilotIconButton
                                            ariaLabel="Open Copilot panel"
                                            onClick={handleCopilotClick}
                                        />
                                    )}

                                    <SheetCloseButton />
                                </>
                            }
                            file={file}
                            key={file.id}
                        />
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

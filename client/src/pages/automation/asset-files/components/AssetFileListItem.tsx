import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import AssetFileTagList from '@/pages/automation/asset-files/components/AssetFileTagList';
import useAssetFilePublicLink from '@/pages/automation/asset-files/hooks/useAssetFilePublicLink';
import {useAssetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import {formatBytes, formatDate} from '@/pages/automation/asset-files/utils/assetFileFormat';
import {AssetFile, AssetFileSource, Tag} from '@/shared/middleware/graphql';
import {
    DownloadIcon,
    EditIcon,
    EllipsisVerticalIcon,
    FileIcon,
    FileImageIcon,
    FileTextIcon,
    Link2OffIcon,
    LinkIcon,
    SparklesIcon,
    Trash2Icon,
} from 'lucide-react';
import {MouseEvent} from 'react';

interface AssetFileListItemPropsI {
    file: AssetFile;
    onDelete: (fileId: string, fileName: string) => void;
    onRename: (fileId: string, fileName: string) => void;
    remainingTags?: Tag[];
}

const pickMimeIcon = (mimeType: string) => {
    if (mimeType.startsWith('image/')) {
        return <FileImageIcon className="size-5 text-muted-foreground" />;
    }

    if (mimeType.startsWith('text/') || mimeType === 'application/json') {
        return <FileTextIcon className="size-5 text-muted-foreground" />;
    }

    return <FileIcon className="size-5 text-muted-foreground" />;
};

const AssetFileListItem = ({file, onDelete, onRename, remainingTags}: AssetFileListItemPropsI) => {
    const setSelectedFileId = useAssetFilesStore((state) => state.setSelectedFileId);

    const {handleCopyPublicLinkClick, handleDisablePublicLinkClick, handleEnablePublicLinkClick} =
        useAssetFilePublicLink(file);

    const sizeLabel = formatBytes(Number(file.sizeBytes));
    const lastModifiedLabel = formatDate(file.lastModifiedDate);

    const handleRowClick = () => {
        setSelectedFileId(Number(file.id));
    };

    const handleStopPropagation = (event: MouseEvent) => {
        event.stopPropagation();
    };

    return (
        <div
            className="group mb-2 flex w-full cursor-pointer items-center justify-between rounded border border-border/50 px-3 hover:bg-surface-neutral-primary-hover"
            data-testid={`asset-file-list-item-${file.id}`}
            onClick={handleRowClick}
            role="presentation"
        >
            <div className="flex flex-1 items-center py-3">
                <div className="flex flex-1 items-center gap-3">
                    {pickMimeIcon(file.mimeType)}

                    <div className="flex-1">
                        <div className="flex items-center gap-2">
                            <button
                                className="text-base font-semibold"
                                data-testid={`asset-file-name-${file.id}`}
                                onClick={handleRowClick}
                                type="button"
                            >
                                {file.name}
                            </button>

                            {file.source === AssetFileSource.AiGenerated ? (
                                <Badge
                                    icon={<SparklesIcon className="size-3" />}
                                    label="AI"
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            ) : (
                                <Badge label="Upload" styleType="secondary-outline" weight="semibold" />
                            )}
                        </div>

                        <div className="mt-1 flex items-center gap-3 text-xs text-muted-foreground">
                            <span>{sizeLabel}</span>

                            <div onClick={handleStopPropagation} role="presentation">
                                <AssetFileTagList file={file} remainingTags={remainingTags} />
                            </div>
                        </div>
                    </div>
                </div>

                <div className="flex items-center justify-end gap-4">
                    <span className="text-xs text-muted-foreground">{lastModifiedLabel}</span>

                    <div onClick={handleStopPropagation} role="presentation">
                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label="File menu"
                                    icon={<EllipsisVerticalIcon />}
                                    size="icon"
                                    variant="ghost"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                <DropdownMenuItem
                                    className="dropdown-menu-item"
                                    onClick={() => setSelectedFileId(Number(file.id))}
                                >
                                    <EditIcon /> Edit
                                </DropdownMenuItem>

                                <DropdownMenuItem asChild className="dropdown-menu-item">
                                    <a download={file.name} href={file.downloadUrl} rel="noreferrer">
                                        <DownloadIcon /> Download
                                    </a>
                                </DropdownMenuItem>

                                <DropdownMenuItem
                                    className="dropdown-menu-item"
                                    onClick={() => onRename(file.id, file.name)}
                                >
                                    <EditIcon /> Rename
                                </DropdownMenuItem>

                                {file.publicLinkUrl ? (
                                    <>
                                        <DropdownMenuItem
                                            className="dropdown-menu-item"
                                            onClick={handleCopyPublicLinkClick}
                                        >
                                            <LinkIcon /> Copy public link
                                        </DropdownMenuItem>

                                        <DropdownMenuItem
                                            className="dropdown-menu-item"
                                            onClick={handleDisablePublicLinkClick}
                                        >
                                            <Link2OffIcon /> Disable public link
                                        </DropdownMenuItem>
                                    </>
                                ) : (
                                    <DropdownMenuItem
                                        className="dropdown-menu-item"
                                        onClick={handleEnablePublicLinkClick}
                                    >
                                        <LinkIcon /> Enable public link
                                    </DropdownMenuItem>
                                )}

                                <DropdownMenuSeparator className="m-0" />

                                <DropdownMenuItem
                                    className="dropdown-menu-item-destructive"
                                    onClick={() => onDelete(file.id, file.name)}
                                >
                                    <Trash2Icon /> Delete
                                </DropdownMenuItem>
                            </DropdownMenuContent>
                        </DropdownMenu>
                    </div>
                </div>
            </div>
        </div>
    );
};

export default AssetFileListItem;

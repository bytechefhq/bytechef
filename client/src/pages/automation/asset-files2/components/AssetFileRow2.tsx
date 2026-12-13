import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import AssetFileTagList from '@/pages/automation/asset-files/components/AssetFileTagList';
import useAssetFilePublicLink from '@/pages/automation/asset-files/hooks/useAssetFilePublicLink';
import {useAssetFilesStore} from '@/pages/automation/asset-files/stores/useAssetFilesStore';
import {formatBytes} from '@/pages/automation/asset-files/utils/assetFileFormat';
import ListModifiedDate from '@/shared/components/list2/ListModifiedDate';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {AssetFile, AssetFileSource, Tag} from '@/shared/middleware/graphql';
import {
    DownloadIcon,
    EllipsisVerticalIcon,
    Link2OffIcon,
    LinkIcon,
    PencilIcon,
    SparklesIcon,
    Trash2Icon,
} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {ASSET_FILE_ROW_AREA_CLASS_NAMES, ASSET_FILE_ROW_GRID_CLASS_NAME, toAssetFileDate} from './assetFileRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]', 'textarea'];

interface AssetFileRow2Props {
    file: AssetFile;
    onDelete: (fileId: string) => void;
    onRename: (fileId: string, fileName: string) => void;
    remainingTags: Tag[];
}

const AssetFileRow2 = ({file, onDelete, onRename, remainingTags}: AssetFileRow2Props) => {
    const setSelectedFileId = useAssetFilesStore((state) => state.setSelectedFileId);

    const {handleCopyPublicLinkClick, handleDisablePublicLinkClick, handleEnablePublicLinkClick} =
        useAssetFilePublicLink(file);

    const handleOpenClick = () => setSelectedFileId(Number(file.id));

    const handleDownloadClick = () => {
        const downloadLink = document.createElement('a');

        downloadLink.download = file.name;
        downloadLink.href = file.downloadUrl;
        downloadLink.rel = 'noreferrer';

        downloadLink.click();
    };

    return (
        <li className={LIST_ROW_CLASS_NAME} data-file-id={file.id} {...listRowAttributes(`asset-file-${file.id}`)}>
            <div
                className={twMerge(
                    ASSET_FILE_ROW_GRID_CLASS_NAME,
                    LIST_ROW_CONTENT_CLASS_NAME,
                    LIST_ROW_HOVER_CLASS_NAME
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        handleOpenClick();
                    }
                }}
                role="presentation"
            >
                <div className={ASSET_FILE_ROW_AREA_CLASS_NAMES.name}>
                    <button
                        className={LIST_ROW_NAME_BUTTON_CLASS_NAME}
                        onClick={handleOpenClick}
                        title={file.description ?? undefined}
                        type="button"
                    >
                        {file.name}
                    </button>

                    {file.source === AssetFileSource.AiGenerated && (
                        <Badge
                            icon={<SparklesIcon className="size-3" />}
                            label="AI"
                            styleType="secondary-filled"
                            weight="semibold"
                        />
                    )}
                </div>

                <div
                    className={twMerge(
                        ASSET_FILE_ROW_AREA_CLASS_NAMES.size,
                        'truncate text-sm text-content-neutral-secondary tabular-nums'
                    )}
                >
                    {formatBytes(Number(file.sizeBytes))}
                </div>

                <div className={ASSET_FILE_ROW_AREA_CLASS_NAMES.tags} data-interactive>
                    <AssetFileTagList file={file} remainingTags={remainingTags} />
                </div>

                <div className={ASSET_FILE_ROW_AREA_CLASS_NAMES.date}>
                    <ListModifiedDate date={toAssetFileDate(file.lastModifiedDate)} />
                </div>

                <div className={ASSET_FILE_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                aria-label={`More actions for ${file.name}`}
                                icon={<EllipsisVerticalIcon />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end">
                            <DropdownMenuItem icon={<DownloadIcon />} label="Download" onClick={handleDownloadClick} />

                            <DropdownMenuItem
                                icon={<PencilIcon />}
                                label="Rename"
                                onClick={() => onRename(file.id, file.name)}
                            />

                            {file.publicLinkUrl ? (
                                <>
                                    <DropdownMenuItem
                                        icon={<LinkIcon />}
                                        label="Copy public link"
                                        onClick={handleCopyPublicLinkClick}
                                    />

                                    <DropdownMenuItem
                                        icon={<Link2OffIcon />}
                                        label="Disable public link"
                                        onClick={handleDisablePublicLinkClick}
                                    />
                                </>
                            ) : (
                                <DropdownMenuItem
                                    icon={<LinkIcon />}
                                    label="Enable public link"
                                    onClick={handleEnablePublicLinkClick}
                                />
                            )}

                            <DropdownMenuSeparator />

                            <DropdownMenuItem
                                icon={<Trash2Icon />}
                                label="Delete"
                                onClick={() => onDelete(file.id)}
                                variant="destructive"
                            />
                        </DropdownMenuContent>
                    </DropdownMenu>
                </div>
            </div>
        </li>
    );
};

export default AssetFileRow2;

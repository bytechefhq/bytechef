import {DownloadIcon, FileTextIcon, ImageIcon, XIcon} from 'lucide-react';

import {formatFileSize} from '../../shared/fileChecks';
import {ChatButton} from './ChatButton';
import {downloadChatFile} from './chatFiles';

import type {AddedFileI} from '../../shared/chat/addedFiles';
import type {ChatFileI} from '../../shared/chat/chatTypes';

const PICTURE_NAME = /\.(?:jpe?g|png|webp)$/i;

interface AddedFilesProps {
    files: AddedFileI[];
    isDisabled: boolean;
    onRemove: (file: AddedFileI) => void;
}

interface SentFilesProps {
    files: ChatFileI[];
    instanceId: string;
}

export const AddedFiles = ({files, isDisabled, onRemove}: AddedFilesProps) => (
    <ul aria-label="Files of this message" className="flex flex-col gap-1">
        {files.map((file) => {
            const {error, key, name, percent, size, storedFile} = file;

            const TypeIcon = PICTURE_NAME.test(name) ? ImageIcon : FileTextIcon;

            return (
                <li
                    className="flex min-w-0 items-center gap-2 rounded-md bg-surface-neutral-secondary py-1 pr-1 pl-2 text-xs"
                    key={key}
                >
                    <TypeIcon aria-hidden className="size-4 shrink-0" />

                    <span className="flex min-w-0 flex-1 flex-col">
                        <span className="truncate">{name}</span>

                        {error ? (
                            <span className="text-content-destructive-primary" role="alert">
                                {error}
                            </span>
                        ) : (
                            <span className="text-content-neutral-secondary">
                                {storedFile ? formatFileSize(size) : `Adding ${percent}%`}
                            </span>
                        )}
                    </span>

                    <ChatButton
                        aria-label={`Remove ${name}`}
                        disabled={isDisabled}
                        icon={<XIcon />}
                        onClick={() => onRemove(file)}
                        size="iconXs"
                        title="Remove"
                        variant="ghost"
                    />
                </li>
            );
        })}
    </ul>
);

export const SentFiles = ({files, instanceId}: SentFilesProps) => (
    <ul aria-label="Files" className="mt-2 flex flex-col gap-1">
        {files.map((file) => {
            const {id, name, size, type} = file;

            const TypeIcon = type === 'JPEG' || type === 'PNG' ? ImageIcon : FileTextIcon;

            return (
                <li key={id}>
                    <ChatButton
                        className="h-auto w-full min-w-0 justify-start px-2 py-1 text-left font-normal"
                        icon={<TypeIcon aria-hidden />}
                        onClick={() => downloadChatFile(instanceId, file)}
                        size="xs"
                        title="Download"
                        variant="outline"
                    >
                        <span className="min-w-0 flex-1 truncate">{name}</span>

                        <span className="shrink-0 text-content-neutral-secondary">{formatFileSize(size)}</span>

                        <DownloadIcon aria-label="Download" />
                    </ChatButton>
                </li>
            );
        })}
    </ul>
);

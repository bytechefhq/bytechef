import {type AddedFileI, type ChatFileI, formatFileSize} from '@bytechef/app/chat';
import {DownloadIcon, FileTextIcon, ImageIcon, XIcon} from 'lucide-react';

import {Button} from '@/components/ui/button';

const PICTURE_NAME = /\.(?:jpe?g|png|webp)$/i;

interface AddedFilesProps {
    files: AddedFileI[];
    isDisabled: boolean;
    onRemove: (key: number) => void;
}

interface SentFilesProps {
    files: ChatFileI[];
    onDownload: (file: ChatFileI) => void;
}

export function AddedFiles({files, isDisabled, onRemove}: AddedFilesProps) {
    return (
        <ul aria-label="Files of this message" className="flex flex-col gap-1">
            {files.map(({error, key, name, percent, size, storedFile}) => (
                <li className="flex min-w-0 items-center gap-2 rounded-md bg-muted py-1 pr-1 pl-2 text-xs" key={key}>
                    <FileIcon name={name} />

                    <span className="flex min-w-0 flex-1 flex-col">
                        <span className="truncate">{name}</span>

                        {error ? (
                            <span className="text-destructive" role="alert">
                                {error}
                            </span>
                        ) : (
                            <span className="text-muted-foreground">
                                {storedFile ? formatFileSize(size) : `Adding ${percent}%`}
                            </span>
                        )}
                    </span>

                    <Button
                        aria-label={`Remove ${name}`}
                        disabled={isDisabled}
                        onClick={() => onRemove(key)}
                        size="icon-xs"
                        title="Remove"
                        type="button"
                        variant="ghost"
                    >
                        <XIcon aria-hidden />
                    </Button>
                </li>
            ))}
        </ul>
    );
}

export function SentFiles({files, onDownload}: SentFilesProps) {
    return (
        <ul aria-label="Files" className="mt-2 flex flex-col gap-1">
            {files.map((file) => (
                <li key={file.id}>
                    <Button
                        className="w-full min-w-0 justify-start font-normal"
                        onClick={() => onDownload(file)}
                        size="sm"
                        title="Download"
                        type="button"
                        variant="outline"
                    >
                        <FileIcon name={file.name} />

                        <span className="min-w-0 flex-1 truncate text-left">{file.name}</span>

                        <span className="text-xs text-muted-foreground">{formatFileSize(file.size)}</span>

                        <DownloadIcon aria-label="Download" />
                    </Button>
                </li>
            ))}
        </ul>
    );
}

function FileIcon({name}: {name: string}) {
    const Icon = PICTURE_NAME.test(name) ? ImageIcon : FileTextIcon;

    return <Icon aria-hidden className="size-4 shrink-0" />;
}

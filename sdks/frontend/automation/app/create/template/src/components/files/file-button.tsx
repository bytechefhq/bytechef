import {downloadFile, type FileError, type RowId} from '@bytechef/app/files';
import {Children, type ComponentProps, isValidElement, type MouseEvent, type ReactNode, useRef, useState} from 'react';

import {Button} from '@/components/ui/button';

export interface FileButtonProps {
    children?: ReactNode;
    column: string;
    disabled?: boolean;
    rowId: RowId;
    tableKey: string;
    variant?: ComponentProps<typeof Button>['variant'];
}

const SIGN_IN_ADDRESS = '/auth/login?returnTo=/';

export function FileButton(props: FileButtonProps) {
    return <DownloadButton {...props} key={JSON.stringify([props.tableKey, props.column, props.rowId])} />;
}

function DownloadButton({children, column, disabled, rowId, tableKey, variant = 'secondary'}: FileButtonProps) {
    const [failure, setFailure] = useState<FileError>();
    const [isDownloading, setIsDownloading] = useState(false);

    const isDownloadingRef = useRef(false);

    const parts = joinTexts(children);

    const title = parts.every((part) => typeof part === 'string' || isIcon(part))
        ? parts.filter((part) => typeof part === 'string').join(' ')
        : undefined;

    const handleClick = async (event: MouseEvent) => {
        event.stopPropagation();

        if (isDownloadingRef.current) {
            return;
        }

        isDownloadingRef.current = true;

        setFailure(undefined);
        setIsDownloading(true);

        try {
            await downloadFile({column, rowId, tableKey});
        } catch (reason) {
            setFailure(reason as FileError);
        } finally {
            isDownloadingRef.current = false;

            setIsDownloading(false);
        }
    };

    return (
        <>
            <Button
                aria-busy={isDownloading || undefined}
                aria-disabled={isDownloading || undefined}
                className="max-w-full min-w-0 shrink overflow-hidden aria-disabled:opacity-50"
                disabled={disabled}
                onClick={handleClick}
                title={title || undefined}
                type="button"
                variant={variant}
            >
                {parts.map((part, index) =>
                    typeof part === 'string' ? (
                        <span className="truncate" key={index}>
                            {part}
                        </span>
                    ) : (
                        part
                    )
                )}
            </Button>

            {failure && (
                <small className="ms-2 text-sm text-destructive" role="alert">
                    {failure.message}

                    {failure.needsSignIn && (
                        <>
                            {' '}
                            <a
                                className="text-inherit underline decoration-current underline-offset-4"
                                href={SIGN_IN_ADDRESS}
                                onClick={(event) => event.stopPropagation()}
                                rel="noopener"
                                target="_blank"
                            >
                                Sign in
                            </a>
                        </>
                    )}
                </small>
            )}
        </>
    );
}

function isIcon(part: ReactNode) {
    return isValidElement<{children?: ReactNode}>(part) && (part.type === 'svg' || !part.props.children);
}

function joinTexts(children: ReactNode) {
    const parts: ReturnType<typeof Children.toArray> = [];

    for (const child of Children.toArray(children)) {
        const previousPart = parts.at(-1);

        if (typeof child !== 'string' && typeof child !== 'number') {
            parts.push(child);
        } else if (typeof previousPart === 'string') {
            parts[parts.length - 1] = previousPart + child;
        } else {
            parts.push(String(child));
        }
    }

    return parts;
}

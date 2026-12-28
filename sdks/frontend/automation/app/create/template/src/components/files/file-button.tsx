import {downloadFile, FileError, type RowId} from '@bytechef/app/files';
import {type ComponentProps, type MouseEvent, type ReactNode, useRef, useState} from 'react';

import {Button} from '@/components/ui/button';

export interface FileButtonProps {
    children?: ReactNode;
    column: string;
    disabled?: boolean;
    rowId: RowId;
    tableKey: string;
    variant?: ComponentProps<typeof Button>['variant'];
}

const SERVICE_FAILED_MESSAGE = "Files can't be reached right now. Please try again later.";
const SIGN_IN_ADDRESS = '/auth/login?returnTo=/';

export function FileButton(props: FileButtonProps) {
    return <DownloadButton {...props} key={JSON.stringify([props.tableKey, props.column, props.rowId])} />;
}

function DownloadButton({children, column, disabled, rowId, tableKey, variant = 'secondary'}: FileButtonProps) {
    const [failure, setFailure] = useState<FileError>();
    const [isDownloading, setIsDownloading] = useState(false);

    const isDownloadingRef = useRef(false);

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
            setFailure(reason instanceof FileError ? reason : new FileError(SERVICE_FAILED_MESSAGE, {canRetry: true}));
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
                className="aria-disabled:opacity-50"
                disabled={disabled}
                onClick={handleClick}
                type="button"
                variant={variant}
            >
                {children}
            </Button>

            {failure && (
                <small className="ms-2 text-sm text-destructive" role="alert">
                    {failure.message}

                    {failure.needsSignIn && (
                        <>
                            {' '}
                            <a
                                className="underline underline-offset-4"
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

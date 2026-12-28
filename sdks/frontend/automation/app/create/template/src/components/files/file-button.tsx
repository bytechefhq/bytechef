import {FileError, type RowId, saveFile} from '@bytechef/app/files';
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
    return <SavedFileButton {...props} key={JSON.stringify([props.tableKey, props.column, props.rowId])} />;
}

function SavedFileButton({children, column, disabled, rowId, tableKey, variant = 'secondary'}: FileButtonProps) {
    const [failure, setFailure] = useState<FileError>();
    const [isSaving, setIsSaving] = useState(false);

    const isSavingRef = useRef(false);

    const handleClick = async (event: MouseEvent) => {
        event.stopPropagation();

        if (isSavingRef.current) {
            return;
        }

        isSavingRef.current = true;

        setFailure(undefined);
        setIsSaving(true);

        try {
            await saveFile({column, rowId, tableKey});
        } catch (reason) {
            setFailure(reason instanceof FileError ? reason : new FileError(SERVICE_FAILED_MESSAGE, {canRetry: true}));
        } finally {
            isSavingRef.current = false;

            setIsSaving(false);
        }
    };

    return (
        <>
            <Button
                aria-busy={isSaving || undefined}
                aria-disabled={isSaving || undefined}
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

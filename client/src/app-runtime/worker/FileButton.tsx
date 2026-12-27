import {type MouseEvent, type ReactNode, useState} from 'react';

import {Button} from './components';

import type {FileEventDetailType, RowIdType, SavedFileDescriptionI} from './protocol';

export interface FileButtonProps {
    children?: ReactNode;
    column: string;
    disabled?: boolean;
    rowId: RowIdType;
    tableKey: string;
    variant?: 'danger' | 'ghost' | 'primary' | 'secondary';
}

export const FileButton = (props: FileButtonProps) => (
    <SavedFileButton {...props} key={JSON.stringify([props.tableKey, props.column, props.rowId])} />
);

const SavedFileButton = ({children, column, disabled, rowId, tableKey, variant = 'secondary'}: FileButtonProps) => {
    const [errorMessage, setErrorMessage] = useState('');
    const [isLoading, setIsLoading] = useState(false);

    const description: SavedFileDescriptionI = {column, rowId, tableKey};

    const handleFile = ({detail}: {detail: FileEventDetailType}) => {
        setErrorMessage(detail.state === 'failed' ? detail.message : '');
        setIsLoading(detail.state === 'busy');
    };

    const savedFileProps = {onFile: handleFile, savedFile: JSON.stringify(description)};

    return (
        <>
            <Button
                {...savedFileProps}
                aria-busy={isLoading || undefined}
                aria-disabled={isLoading || undefined}
                disabled={disabled}
                onClick={(event: MouseEvent) => event.stopPropagation()}
                variant={variant}
            >
                {children}
            </Button>

            {errorMessage && (
                <small className="app-field-error" role="alert">
                    {errorMessage}
                </small>
            )}
        </>
    );
};

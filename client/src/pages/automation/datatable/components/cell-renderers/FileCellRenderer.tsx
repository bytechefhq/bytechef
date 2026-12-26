import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import LoadingIcon from '@/components/LoadingIcon';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import {DownloadIcon, Trash2Icon} from 'lucide-react';

import {formatDataTableFile, formatDataTableFileSize} from '../../utils/formatDataTableFile';
import useFileCell from './hooks/useFileCell';

import type {FileCellRendererProps, GridRowType} from './types';

interface FileCellProps extends FileCellRendererProps {
    row: GridRowType;
    tabIndex: number;
}

export const FileCell = ({
    columnName,
    dataTableId,
    environmentId,
    onRemove,
    readOnly = false,
    row,
    tabIndex,
}: FileCellProps) => {
    const {
        file,
        fileButtonRef,
        handleOpenChange,
        handleRemoveCancel,
        handleRemoveClick,
        handleRemoveConfirm,
        handleSaveClick,
        isOpen,
        isRemoveDialogOpen,
        isSaving,
    } = useFileCell({columnName, dataTableId, environmentId, onRemove, row});

    if (!file) {
        return null;
    }

    const fileSize = formatDataTableFileSize(file);

    return (
        <div className="flex h-full w-full items-center">
            <Popover onOpenChange={handleOpenChange} open={isOpen}>
                <PopoverTrigger asChild>
                    <Button
                        className="max-w-full min-w-0 justify-start font-normal"
                        ref={fileButtonRef}
                        size="xs"
                        tabIndex={tabIndex}
                        variant="ghost"
                    >
                        <span className="truncate" title={file.name}>
                            {file.name}
                        </span>

                        {fileSize && <span className="shrink-0 text-muted-foreground">{fileSize}</span>}
                    </Button>
                </PopoverTrigger>

                <PopoverContent align="start" aria-label={formatDataTableFile(file)} className="flex w-40 flex-col p-1">
                    <Button
                        className="justify-start"
                        disabled={isSaving}
                        icon={isSaving ? <LoadingIcon className="mx-0" /> : <DownloadIcon />}
                        label="Save"
                        onClick={handleSaveClick}
                        size="sm"
                        variant="ghost"
                    />

                    {!readOnly && (
                        <Button
                            className="justify-start"
                            icon={<Trash2Icon />}
                            label="Remove"
                            onClick={handleRemoveClick}
                            size="sm"
                            variant="destructiveGhost"
                        />
                    )}
                </PopoverContent>
            </Popover>

            <AlertDialog
                confirmLabel="Remove"
                description={
                    <span className="break-words">
                        {`Are you sure you want to remove ${file.name}? This action cannot be undone.`}
                    </span>
                }
                onCancel={handleRemoveCancel}
                onConfirm={handleRemoveConfirm}
                open={isRemoveDialogOpen}
                title="Remove file"
            />
        </div>
    );
};

export const createFileCellRenderer = (fileCellRendererProps: FileCellRendererProps) => {
    return ({row, tabIndex}: {row: GridRowType; tabIndex: number}) => {
        if (row.id === '-1' || row.id === 'draft') {
            return null;
        }

        return <FileCell {...fileCellRendererProps} row={row} tabIndex={tabIndex} />;
    };
};

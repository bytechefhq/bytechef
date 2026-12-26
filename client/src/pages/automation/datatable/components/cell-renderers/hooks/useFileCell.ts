import {useEffect, useRef, useState} from 'react';
import {toast} from 'sonner';

import downloadDataTableFile from '../../../utils/downloadDataTableFile';

import type {RefObject} from 'react';

import type {FileCellRendererProps, FileValueI, GridRowType} from '../types';

interface UseFileCellProps extends Omit<FileCellRendererProps, 'readOnly'> {
    row: GridRowType;
}

interface UseFileCellI {
    file: FileValueI | null;
    fileButtonRef: RefObject<HTMLButtonElement | null>;
    handleRemoveCancel: () => void;
    handleRemoveClick: () => void;
    handleRemoveConfirm: () => void;
    handleSaveClick: () => Promise<void>;
    isOpen: boolean;
    isRemoveDialogOpen: boolean;
    setIsOpen: (isOpen: boolean) => void;
}

const toFileValue = (value: unknown): FileValueI | null =>
    typeof value === 'object' && value !== null && 'name' in value ? (value as FileValueI) : null;

export default function useFileCell({
    columnName,
    dataTableId,
    environmentId,
    onRemove,
    row,
}: UseFileCellProps): UseFileCellI {
    const [isOpen, setIsOpen] = useState(false);
    const [isRemoveDialogOpen, setIsRemoveDialogOpen] = useState(false);

    const fileButtonRef = useRef<HTMLButtonElement>(null);
    const gridCellRef = useRef<HTMLElement | null>(null);
    const isFocusReturnPendingRef = useRef(false);

    const file = toFileValue((row as Record<string, unknown>)[columnName]);
    const hasFile = file !== null;

    const handleRemoveCancel = () => {
        isFocusReturnPendingRef.current = true;

        setIsRemoveDialogOpen(false);
    };

    const handleRemoveClick = () => {
        setIsOpen(false);
        setIsRemoveDialogOpen(true);
    };

    const handleRemoveConfirm = () => {
        gridCellRef.current = fileButtonRef.current?.closest<HTMLElement>('[role="gridcell"]') ?? null;
        isFocusReturnPendingRef.current = true;

        setIsRemoveDialogOpen(false);

        onRemove(row.id, columnName);
    };

    const handleSaveClick = async () => {
        if (!file) {
            return;
        }

        setIsOpen(false);

        try {
            await downloadDataTableFile({
                columnName,
                dataTableId,
                environmentId,
                fileName: file.name,
                rowId: row.id,
            });
        } catch (error) {
            toast.error((error as Error).message);
        }
    };

    useEffect(() => {
        if (isRemoveDialogOpen || !isFocusReturnPendingRef.current) {
            return;
        }

        isFocusReturnPendingRef.current = false;

        fileButtonRef.current?.focus();
    }, [isRemoveDialogOpen]);

    useEffect(() => {
        if (hasFile || !gridCellRef.current) {
            return;
        }

        if (document.activeElement === document.body) {
            gridCellRef.current.focus();
        }

        gridCellRef.current = null;
    }, [hasFile]);

    return {
        file,
        fileButtonRef,
        handleRemoveCancel,
        handleRemoveClick,
        handleRemoveConfirm,
        handleSaveClick,
        isOpen,
        isRemoveDialogOpen,
        setIsOpen,
    };
}

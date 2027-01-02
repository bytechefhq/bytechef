import {GraphQlRequestError} from '@/shared/middleware/graphqlFetcher';
import {useEffect, useRef, useState} from 'react';
import {toast} from 'sonner';

import downloadDataTableFile from '../../../utils/downloadDataTableFile';
import {isDataTableFile} from '../../../utils/formatDataTableFile';

import type {RefObject} from 'react';

import type {FileCellRendererProps, FileValueI, GridRowType} from '../types';

interface UseFileCellProps extends Omit<FileCellRendererProps, 'readOnly'> {
    row: GridRowType;
}

interface UseFileCellI {
    file: FileValueI | null;
    fileButtonRef: RefObject<HTMLButtonElement | null>;
    handleOpenChange: (isOpen: boolean) => void;
    handleRemoveCancel: () => void;
    handleRemoveClick: () => void;
    handleRemoveConfirm: () => Promise<void>;
    handleSaveClick: () => Promise<void>;
    isOpen: boolean;
    isRemoveDialogOpen: boolean;
    isSaving: boolean;
}

type FileViewType = {fileId: string; name: 'popover' | 'removeDialog'};

const toFileValue = (value: unknown): FileValueI | null => (isDataTableFile(value) ? value : null);

export default function useFileCell({
    columnName,
    dataTableId,
    environmentId,
    onRemove,
    row,
}: UseFileCellProps): UseFileCellI {
    const [isSaving, setIsSaving] = useState(false);
    const [openView, setOpenView] = useState<FileViewType | null>(null);

    const fileButtonRef = useRef<HTMLButtonElement>(null);
    const gridCellRef = useRef<HTMLElement | null>(null);
    const wasRemoveDialogOpenRef = useRef(false);

    const file = toFileValue((row as Record<string, unknown>)[columnName]);
    const fileId = file?.id ?? null;
    const isViewOfFile = openView !== null && openView.fileId === fileId;
    const isOpen = isViewOfFile && openView.name === 'popover';
    const isRemoveDialogOpen = isViewOfFile && openView.name === 'removeDialog';

    if (openView !== null && !isViewOfFile) {
        setOpenView(null);
    }

    const showView = (name: FileViewType['name']) => {
        if (fileId === null) {
            return;
        }

        gridCellRef.current = fileButtonRef.current?.closest<HTMLElement>('[role="gridcell"]') ?? null;

        setOpenView({fileId, name});
    };

    const closeView = () => {
        gridCellRef.current = null;

        setOpenView(null);
    };

    const handleOpenChange = (nextIsOpen: boolean) => {
        if (nextIsOpen) {
            showView('popover');
        } else if (isOpen) {
            closeView();
        }
    };

    const handleRemoveCancel = () => {
        closeView();
    };

    const handleRemoveClick = () => {
        showView('removeDialog');
    };

    const handleRemoveConfirm = async () => {
        setOpenView(null);

        try {
            await onRemove(row.id, columnName);
        } catch (error) {
            gridCellRef.current = null;

            if (!(error instanceof GraphQlRequestError)) {
                toast.error('The file could not be removed. Please try again.');
            }
        }
    };

    const handleSaveClick = async () => {
        if (!file || isSaving) {
            return;
        }

        closeView();
        setIsSaving(true);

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
        } finally {
            setIsSaving(false);
        }
    };

    useEffect(() => {
        if (isRemoveDialogOpen) {
            wasRemoveDialogOpenRef.current = true;

            return;
        }

        if (!wasRemoveDialogOpenRef.current) {
            return;
        }

        wasRemoveDialogOpenRef.current = false;

        fileButtonRef.current?.focus();
    }, [isRemoveDialogOpen]);

    useEffect(() => {
        const gridCell = gridCellRef.current;

        gridCellRef.current = null;

        if (fileId === null && document.activeElement === document.body) {
            gridCell?.focus();
        }
    }, [fileId]);

    return {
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
    };
}

import {Dispatch, SetStateAction} from 'react';

export type GridRowType = {id: string} & Record<string, unknown>;

export type SummaryRowType = object;

export interface BooleanCellRendererProps {
    columnName: string;
    onToggle: (rowId: string, columnName: string, value: boolean) => void;
    readOnly?: boolean;
    setLocalRows: Dispatch<SetStateAction<GridRowType[]>>;
}

export interface FileCellRendererProps {
    columnName: string;
    dataTableId: string;
    environmentId: string;
    onRemove: (rowId: string, columnName: string) => Promise<void>;
    readOnly?: boolean;
}

export interface FileValueI {
    id: string;
    isPicture: boolean;
    name: string;
    size?: number | null;
    type: string;
}

export interface LinkValueI {
    externalId?: string | null;
    id: string;
    values?: Record<string, unknown> | null;
}

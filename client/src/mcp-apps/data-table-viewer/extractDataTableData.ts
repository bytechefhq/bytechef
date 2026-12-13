import {toOptionalString, toRecord} from '../shared/toRecord';

export interface DataTableRowI {
    rowId?: number | string;
    values: Record<string, unknown>;
}

export interface DataTableDataI {
    name?: string;
    rows: DataTableRowI[];
}

function toRow(value: unknown): DataTableRowI | undefined {
    const row = toRecord(value);

    if (!row) {
        return undefined;
    }

    const rowId = typeof row.rowId === 'number' || typeof row.rowId === 'string' ? row.rowId : undefined;

    return {rowId, values: toRecord(row.values) ?? {}};
}

export function extractDataTableData(structuredContent: unknown): DataTableDataI | undefined {
    const content = toRecord(structuredContent);

    if (!content || !Array.isArray(content.rows)) {
        return undefined;
    }

    const rows = content.rows.map(toRow).filter((row): row is DataTableRowI => row !== undefined);

    return {name: toOptionalString(content.name), rows};
}

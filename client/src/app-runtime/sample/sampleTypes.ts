import type {DecimalI} from './decimals';

export type SampleCellType = bigint | boolean | DecimalI | null | number | string;

export type SampleColumnTypeType = 'BOOLEAN' | 'DATE' | 'DATE_TIME' | 'FILE' | 'INTEGER' | 'LINK' | 'NUMBER' | 'STRING';

export type SampleOperationType = 'CREATE' | 'DELETE' | 'READ' | 'UPDATE';

export interface SampleLinkI {
    columns?: Record<string, SampleColumnTypeType> | null;
    labelColumn?: string | null;
    tableName: string;
}

export interface SampleTableI {
    columns: Record<string, SampleColumnTypeType>;
    key: string;
    links?: Record<string, SampleLinkI> | null;
    operations: SampleOperationType[];
    ownerColumn?: string | null;
    serverSetColumns?: string[] | null;
    tableName: string;
    writableColumns?: string[] | null;
}

export interface SampleUserI {
    id: number;
    login: string;
    name: string;
}

export interface SampleWorkflowI {
    key: string;
    name?: string | null;
    outputSchema?: string | null;
}

export interface SampleRowI {
    id: number;
    values: Record<string, unknown>;
}

import {AppDataTableOperation, AppNeedsFieldsFragment} from '@/shared/middleware/graphql';
import {toVisibleName} from '@/shared/util/visible-text-utils';

type TableNeedType = AppNeedsFieldsFragment['tables'][number];

const WRITE_OPERATIONS: string[] = [AppDataTableOperation.Create, AppDataTableOperation.Update];

export interface AppLinkTextI {
    text: string;
    warning: boolean;
}

export interface DescribeLinkOptionsI {
    blocksDeletes: boolean;
    column: string;
    columns: string[];
    labelColumn?: string | null;
    readable: boolean;
    tableName?: string;
    writable: boolean;
}

const joinNames = (names: string[]) =>
    names.length > 1 ? `${names.slice(0, -1).join(', ')} and ${names.at(-1)}` : names[0];

export const isLinkWritable = (
    {operations, writableColumns}: {operations: string[]; writableColumns: string[]},
    column: string
) =>
    operations.some((operation) => WRITE_OPERATIONS.includes(operation)) &&
    writableColumns.some((writableColumn) => writableColumn.toLowerCase() === column.toLowerCase());

export const describeLinkTexts = ({
    blocksDeletes,
    column,
    columns,
    labelColumn,
    readable,
    tableName,
    writable,
}: DescribeLinkOptionsI): AppLinkTextI[] => {
    const visibleColumn = toVisibleName(column);

    const shownColumns = (
        labelColumn ? [labelColumn, ...columns.filter((shownColumn) => shownColumn !== labelColumn)] : columns
    ).map(toVisibleName);

    const table = tableName ? `'${toVisibleName(tableName)}'` : `the table that the column '${visibleColumn}' links to`;

    const texts: AppLinkTextI[] = [];

    if (readable) {
        texts.push({
            text: `With each row, the app also shows ${joinNames(shownColumns) ?? 'columns'} of its entry in ${table}${tableName ? ` (column '${visibleColumn}')` : ''}.`,
            warning: false,
        });
    }

    if (writable) {
        texts.push({
            text: `Everyone who can use the app can search and see every entry in ${table}${shownColumns.length > 0 ? ` (${shownColumns.join(', ')})` : ''}, to choose one.`,
            warning: true,
        });
    }

    if (blocksDeletes) {
        texts.push({
            text: `An entry in ${table} that is in use can then no longer be deleted: not in this app, in other apps, in workflows or on the data table page.`,
            warning: true,
        });
    }

    return texts;
};

export const describeLink = (options: DescribeLinkOptionsI): string[] =>
    describeLinkTexts(options).map(({text}) => text);

export const describeMovedLinks = (columns: string[]): AppLinkTextI[] =>
    (columns.length > 0
        ? columns.map((column) => `The column '${toVisibleName(column)}'`)
        : ['A link column of this table']
    ).map((subject) => ({
        text: `${subject} no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first.`,
        warning: true,
    }));

export const getTableLinkTexts = (
    tableNeed: Pick<TableNeedType, 'links' | 'operations' | 'writableColumns'>
): AppLinkTextI[] =>
    tableNeed.links.flatMap(({column, columns, labelColumn, tableName}) =>
        describeLinkTexts({
            blocksDeletes: false,
            column,
            columns: columns.map(({name}) => name),
            labelColumn,
            readable: tableNeed.operations.includes(AppDataTableOperation.Read),
            tableName,
            writable: isLinkWritable(tableNeed, column),
        })
    );

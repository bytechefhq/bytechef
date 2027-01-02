import {toEnvironmentName} from '@/shared/constants';
import {AppDataTableOperation, AppNeedsFieldsFragment} from '@/shared/middleware/graphql';
import {toVisibleName} from '@/shared/util/visible-text-utils';

type TableNeedType = AppNeedsFieldsFragment['tables'][number];

const WRITE_OPERATIONS: string[] = [AppDataTableOperation.Create, AppDataTableOperation.Update];

export const OPEN_TABLE_SEARCHERS = 'Whoever the app lets in';

export const TABLE_SEARCHERS = 'Everyone who can use the app';

export interface AppLinkTextI {
    text: string;
    warning: boolean;
}

export const toDistinctTexts = (texts: AppLinkTextI[]): AppLinkTextI[] => [
    ...new Map(texts.map((linkText) => [linkText.text, linkText])).values(),
];

interface MovedLinkI {
    key: string;
    linkColumn: string;
}

export interface DescribeLinkOptionsI {
    blocksDeletes: boolean;
    column: string;
    columns: string[];
    isOpenToVisitors?: boolean;
    labelColumn?: string | null;
    readable: boolean;
    tableName?: string;
    writable: boolean;
}

export const joinNames = (names: string[]) =>
    names.length > 1 ? `${names.slice(0, -1).join(', ')} and ${names.at(-1)}` : names[0];

export const isColumnWritable = (
    {operations, writableColumns}: {operations: string[]; writableColumns: string[]},
    column: string
) =>
    operations.some((operation) => WRITE_OPERATIONS.includes(operation)) &&
    writableColumns.some((writableColumn) => writableColumn.toLowerCase() === column.toLowerCase());

export const describeLinkTexts = ({
    blocksDeletes,
    column,
    columns,
    isOpenToVisitors = false,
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
            text: `${isOpenToVisitors ? OPEN_TABLE_SEARCHERS : TABLE_SEARCHERS} can search and see every entry in ${table}${shownColumns.length > 0 ? ` (${shownColumns.join(', ')})` : ''}, to choose one.`,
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
    columns.map((column) => ({
        text: `The column '${toVisibleName(column)}' no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first.`,
        warning: true,
    }));

export const describeConfirmAgain = (environmentId: string, canManage: boolean): string =>
    `The app cannot use the table until ${
        canManage
            ? 'you confirm it again.'
            : `someone who may manage apps in ${toEnvironmentName(Number(environmentId))} confirms it again: a workspace admin there, or a member whose role includes APP_MANAGE there.`
    }`;

export const describeMovedTableLinks = (movedLinks: MovedLinkI[]): string[] =>
    [...new Set(movedLinks.map(({key}) => key))].map((tableKey) => {
        const linkColumns = movedLinks
            .filter(({key}) => key === tableKey)
            .map(({linkColumn}) => toVisibleName(linkColumn));

        return `Table "${toVisibleName(tableKey)}": the ${
            linkColumns.length > 1
                ? `columns ${joinNames(linkColumns)} no longer link to the confirmed tables.`
                : `column ${linkColumns[0]} no longer links to the confirmed table.`
        }`;
    });

export const getTableLinkTexts = (
    tableNeed: Pick<TableNeedType, 'links' | 'operations' | 'ownerColumn' | 'writableColumns'>,
    movedLinkColumns: string[] = [],
    isStandalone = false
): AppLinkTextI[] => {
    const movedColumnNames = new Set(movedLinkColumns.map((movedLinkColumn) => movedLinkColumn.toLowerCase()));

    return tableNeed.links
        .filter(({column}) => !movedColumnNames.has(column.toLowerCase()))
        .flatMap(({column, columns, labelColumn, tableName}) =>
            describeLinkTexts({
                blocksDeletes: false,
                column,
                columns: columns.map(({name}) => name),
                isOpenToVisitors: isStandalone && !tableNeed.ownerColumn,
                labelColumn,
                readable: tableNeed.operations.includes(AppDataTableOperation.Read),
                tableName,
                writable: isColumnWritable(tableNeed, column),
            })
        );
};

import {ColumnType, DataTablesQuery} from '@/shared/middleware/graphql';

import {AppTableNeedType, isReservedColumnName} from './appNeeds';

type DataTableType = DataTablesQuery['dataTables'][number];

export type AppLinkNeedType = AppTableNeedType['links'][number];

type LinkedColumnType = AppLinkNeedType['columns'][number];

const getLabelColumn = (columns: LinkedColumnType[], displayColumnName?: string | null) => {
    const textColumns = columns.filter(({type}) => type === ColumnType.String);

    return (textColumns.find(({name}) => name === displayColumnName) ?? textColumns[0])?.name ?? '';
};

export const getLinkableColumns = (dataTable: DataTableType): LinkedColumnType[] =>
    dataTable.columns
        .filter(({name, type}) => type !== ColumnType.File && type !== ColumnType.Link && !isReservedColumnName(name))
        .map(({name, type}) => ({name, type}));

export const toLinkNeeds = (dataTable: DataTableType, dataTables: DataTableType[]): AppLinkNeedType[] =>
    dataTable.columns.flatMap(({link, name: column, type}) => {
        const linkedDataTable = dataTables.find(({id}) => id === link?.targetDataTableId);

        if (type !== ColumnType.Link || !linkedDataTable || linkedDataTable.id === dataTable.id) {
            return [];
        }

        const linkableColumns = getLinkableColumns(linkedDataTable);
        const labelColumn = getLabelColumn(linkableColumns, link?.displayColumnName);

        return labelColumn
            ? [
                  {
                      column,
                      columns: linkableColumns.filter(({name}) => name === labelColumn),
                      labelColumn,
                      tableName: linkedDataTable.baseName,
                  },
              ]
            : [];
    });

export const withChosenColumns = (link: AppLinkNeedType, linkableColumns: LinkedColumnType[]): LinkedColumnType[] => [
    ...linkableColumns,
    ...link.columns.filter((column) => !linkableColumns.some(({name}) => name === column.name)),
];

interface ToggleLinkedColumnOptionsI {
    checked: boolean;
    columnName: string;
    displayColumnName?: string | null;
    link: AppLinkNeedType;
    linkableColumns: LinkedColumnType[];
}

export const toggleLinkedColumn = ({
    checked,
    columnName,
    displayColumnName,
    link,
    linkableColumns,
}: ToggleLinkedColumnOptionsI): AppLinkNeedType => {
    const columns = withChosenColumns(link, linkableColumns).filter(({name}) =>
        name === columnName ? checked : link.columns.some((column) => column.name === name)
    );

    const labelKept =
        columns.some(({name}) => name === link.labelColumn) && !(checked && columnName === displayColumnName);

    return {
        ...link,
        columns,
        labelColumn: labelKept ? link.labelColumn : getLabelColumn(columns, displayColumnName),
    };
};

export const removeLink = (need: AppTableNeedType, linkColumn: string): AppTableNeedType => ({
    ...need,
    columns: need.columns.filter(({name}) => name !== linkColumn),
    links: need.links.filter(({column}) => column !== linkColumn),
    serverSetValues: need.serverSetValues.filter(({column}) => column !== linkColumn),
    writableColumns: need.writableColumns.filter((writableColumn) => writableColumn !== linkColumn),
});

export const addLink = (need: AppTableNeedType, link: AppLinkNeedType): AppTableNeedType => ({
    ...need,
    columns: [...need.columns.filter(({name}) => name !== link.column), {name: link.column, type: ColumnType.Link}],
    links: [...need.links.filter(({column}) => column !== link.column), link],
});

const refreshLinks = (links: AppLinkNeedType[], dataTable: DataTableType, linkNeeds: AppLinkNeedType[]) =>
    links.flatMap((link) => {
        const columnLink = dataTable.columns.find(({name}) => name === link.column)?.link;

        if (columnLink?.targetDataTableName.toLowerCase() === link.tableName.toLowerCase()) {
            return [link];
        }

        return linkNeeds.filter(({column}) => column === link.column);
    });

export const hasFileColumn = (need: AppTableNeedType, columnName: string): boolean =>
    need.columns.some(({name, type}) => name === columnName && type === ColumnType.File);

export const chooseDataTable = (
    need: AppTableNeedType,
    dataTable: DataTableType,
    dataTables: DataTableType[],
    isStandalone: boolean
): AppTableNeedType => {
    const sameTable = need.tableName.toLowerCase() === dataTable.baseName.toLowerCase();
    const linkNeeds = toLinkNeeds(dataTable, dataTables);
    const links = sameTable ? refreshLinks(need.links, dataTable, linkNeeds) : linkNeeds;

    const isOffered = ({name, type}: DataTableType['columns'][number]) => {
        if (type === ColumnType.File) {
            return isStandalone || (sameTable && hasFileColumn(need, name));
        }

        return type !== ColumnType.Link || links.some(({column}) => column === name);
    };

    const columns = dataTable.columns.filter(isOffered).map(({name, type}) => ({name, type}));

    const columnNames = columns.map(({name}) => name);

    return {
        ...need,
        columns,
        links,
        ownerColumn: sameTable ? need.ownerColumn : null,
        serverSetValues: need.serverSetValues.filter(({column}) => columnNames.includes(column)),
        tableName: dataTable.baseName,
        writableColumns: sameTable
            ? need.writableColumns.filter((writableColumn) => columnNames.includes(writableColumn))
            : [],
    };
};

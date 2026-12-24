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
        .filter(({name, type}) => type !== ColumnType.Link && !isReservedColumnName(name))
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

    const labelSetElsewhere =
        link.labelColumn !== getLabelColumn(link.columns, displayColumnName) &&
        columns.some(({name}) => name === link.labelColumn);

    return {
        ...link,
        columns,
        labelColumn: labelSetElsewhere ? link.labelColumn : getLabelColumn(columns, displayColumnName),
    };
};

export const getMovedLinkColumns = (links: AppLinkNeedType[], dataTable: DataTableType | undefined): string[] => {
    if (links.length === 1) {
        return [links[0].column];
    }

    return links
        .filter(({column, tableName}) => {
            const linkedTableName = dataTable?.columns.find(({name}) => name === column)?.link?.targetDataTableName;

            return linkedTableName != null && linkedTableName.toLowerCase() !== tableName.toLowerCase();
        })
        .map(({column}) => column);
};

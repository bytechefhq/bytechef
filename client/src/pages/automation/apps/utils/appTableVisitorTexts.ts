import {
    AppDataTableOperation,
    AppHostingTarget,
    AppNeedsFieldsFragment,
    AppServerSetValueType,
    AppUserAuthMode,
    AppVersionsQuery,
    ColumnType,
} from '@/shared/middleware/graphql';
import {toVisibleName} from '@/shared/util/visible-text-utils';

import {
    AppLinkTextI,
    OPEN_TABLE_SEARCHERS,
    TABLE_SEARCHERS,
    isColumnWritable,
    joinNames,
    toDistinctTexts,
} from './appLinkTexts';

type TableNeedType = Pick<
    AppNeedsFieldsFragment['tables'][number],
    'columns' | 'operations' | 'ownerColumn' | 'serverSetValues' | 'writableColumns'
>;

const VISITOR_VERBS: [AppDataTableOperation, string][] = [
    [AppDataTableOperation.Read, 'see'],
    [AppDataTableOperation.Create, 'add'],
    [AppDataTableOperation.Update, 'change'],
    [AppDataTableOperation.Delete, 'delete'],
];

const SIGNED_IN_PEOPLE = 'Everyone who can sign in to the app';

export const TABLE_ADD_ROWS_SENTENCE = 'Whoever the app lets in can add rows to this table.';

export const TABLE_ADD_FILES_SENTENCE = "People can add a file to '{column}'. Files are not checked for viruses.";

export const TABLE_OPEN_FILES_SENTENCE = 'Whoever the app lets in can open these files.';

export const TABLE_OPEN_ROWS_SENTENCE = 'Whoever the app lets in can {verbs} these rows.';

export const TABLE_OWN_FILES_SENTENCE =
    'Through this use of the table, only the person whose row it is can open the file.';

export const TABLE_OWN_ROWS_OPENED_SENTENCE =
    'Version V{version} no longer keeps these rows apart by person. {people} can{time} {verbs} all rows, also those people saved as their own.';

export const TABLE_ROW_FILES_SENTENCE = 'Everyone who can see a row can also open its file.';

export const TABLE_SIGNED_IN_ONLY_OTHER_VERSION_SENTENCE =
    'In another version of the app, this table works only for people who are signed in.';

export const TABLE_SIGNED_IN_ONLY_SENTENCE = 'This table works only for people who are signed in.';

export const TABLE_SIGN_IN_OFF_OTHER_VERSION_SENTENCE =
    'Another version of the app needs sign-in for this table, which is switched off for this app.';

export const TABLE_SIGN_IN_OFF_SENTENCE = 'This table needs sign-in, which is switched off for this app.';

export const TABLE_SIGN_IN_OFF_CALLS_FAIL_SENTENCE =
    'This table needs sign-in, which is switched off for this app, so its calls will fail once the app is switched on.';

export const TABLE_VISITORS_LABEL = 'Who reaches the rows';

export interface TableVisitorContextI {
    isSignInOff?: boolean;
    isStandalone: boolean;
    isSwitchedOff?: boolean;
}

const getVisitorVerbs = (operations: AppDataTableOperation[]) =>
    VISITOR_VERBS.filter(([operation]) => operations.includes(operation)).map(([, verb]) => verb);

interface DescribeTableVisitorsOptionsI extends TableVisitorContextI {
    tableNeed: TableNeedType;
}

export const describeOpenRows = ({
    operations,
    ownerColumn,
}: Pick<TableNeedType, 'operations' | 'ownerColumn'>): string[] => {
    const verbs = getVisitorVerbs(operations);

    if (ownerColumn || verbs.length === 0) {
        return [];
    }

    return [
        verbs.length === 1 && verbs[0] === 'add'
            ? TABLE_ADD_ROWS_SENTENCE
            : TABLE_OPEN_ROWS_SENTENCE.replace('{verbs}', joinNames(verbs)),
    ];
};

export const dependsOnPerson = ({
    ownerColumn,
    serverSetValues,
}: Pick<TableNeedType, 'ownerColumn' | 'serverSetValues'>) =>
    !!ownerColumn || serverSetValues.some(({type}) => type === AppServerSetValueType.CallerId);

export const describeTableVisitors = ({
    isSignInOff,
    isStandalone,
    isSwitchedOff,
    tableNeed,
}: DescribeTableVisitorsOptionsI): string[] =>
    isStandalone
        ? [
              ...describeOpenRows(tableNeed),
              ...(isSignInOff && dependsOnPerson(tableNeed)
                  ? [isSwitchedOff ? TABLE_SIGN_IN_OFF_CALLS_FAIL_SENTENCE : TABLE_SIGN_IN_OFF_SENTENCE]
                  : []),
          ]
        : [];

export const getOpenFileTexts = (
    {columns, operations, ownerColumn}: Pick<TableNeedType, 'columns' | 'operations' | 'ownerColumn'>,
    isStandalone: boolean
): AppLinkTextI[] => {
    if (!operations.includes(AppDataTableOperation.Read) || !columns.some(({type}) => type === ColumnType.File)) {
        return [];
    }

    if (ownerColumn) {
        return [{text: TABLE_OWN_FILES_SENTENCE, warning: false}];
    }

    return [{text: isStandalone ? TABLE_OPEN_FILES_SENTENCE : TABLE_ROW_FILES_SENTENCE, warning: true}];
};

const getAddedFileTexts = (tableNeed: TableNeedType): AppLinkTextI[] =>
    tableNeed.columns
        .filter(({name, type}) => type === ColumnType.File && isColumnWritable(tableNeed, name))
        .map(({name}) => ({
            text: TABLE_ADD_FILES_SENTENCE.replace('{column}', () => toVisibleName(name)),
            warning: true,
        }));

export const getTableVisitorTexts = (options: DescribeTableVisitorsOptionsI): AppLinkTextI[] => [
    ...describeTableVisitors(options).map((text) => ({text, warning: true})),
    ...getOpenFileTexts(options.tableNeed, options.isStandalone),
    ...getAddedFileTexts(options.tableNeed),
];

export const getUsedTableVisitorTexts = (
    tableNeeds: TableNeedType[],
    visitorContext: TableVisitorContextI
): AppLinkTextI[] => {
    const opensFiles = tableNeeds.some((tableNeed) =>
        getOpenFileTexts(tableNeed, visitorContext.isStandalone).some(({warning}) => warning)
    );

    return toDistinctTexts(
        tableNeeds.flatMap((tableNeed) => getTableVisitorTexts({...visitorContext, tableNeed}))
    ).filter(({text}) => !opensFiles || text !== TABLE_OWN_FILES_SENTENCE);
};

type NeededTableType = AppVersionsQuery['appVersions'][number]['neededTables'][number];

export const getNeededTableSignInTexts = (
    {callerIdColumns, ownerColumn}: NeededTableType,
    visitorContext: TableVisitorContextI
): AppLinkTextI[] =>
    getTableVisitorTexts({
        ...visitorContext,
        tableNeed: {
            columns: [],
            operations: [],
            ownerColumn,
            serverSetValues: callerIdColumns.map((column) => ({
                column,
                type: AppServerSetValueType.CallerId,
                value: null,
            })),
            writableColumns: [],
        },
    });

interface DescribeOpenedOwnRowsOptionsI {
    hostingTarget: AppHostingTarget;
    isSwitchedOff: boolean;
    neededTable: NeededTableType;
    projectVersion: number;
    userAuthMode: AppUserAuthMode;
}

export const getOpenedOwnRowsTexts = ({
    hostingTarget,
    isSwitchedOff,
    neededTable: {callerIdColumns, operations, ownerColumn},
    projectVersion,
    userAuthMode,
}: DescribeOpenedOwnRowsOptionsI): AppLinkTextI[] => {
    const verbs = getVisitorVerbs(operations.filter((operation) => operation !== AppDataTableOperation.Create));

    if (ownerColumn || verbs.length === 0) {
        return [];
    }

    const needsSignIn = userAuthMode === AppUserAuthMode.Required || callerIdColumns.length > 0;

    const people =
        hostingTarget === AppHostingTarget.Bytechef
            ? TABLE_SEARCHERS
            : needsSignIn
              ? SIGNED_IN_PEOPLE
              : OPEN_TABLE_SEARCHERS;

    return [
        {
            text: TABLE_OWN_ROWS_OPENED_SENTENCE.replace('{version}', String(projectVersion))
                .replace('{people}', people)
                .replace('{time}', isSwitchedOff ? ', once the app is switched on,' : ' then')
                .replace('{verbs}', joinNames(verbs)),
            warning: true,
        },
    ];
};

export const toTableVisitorContext = ({
    hostingTarget,
    userAuthMode,
}: {
    hostingTarget: AppHostingTarget;
    userAuthMode: AppUserAuthMode;
}): TableVisitorContextI => ({
    isSignInOff: userAuthMode === AppUserAuthMode.None,
    isStandalone: hostingTarget !== AppHostingTarget.Bytechef,
});

interface DescribeMissingTableRightOptionsI {
    canEdit: boolean;
    canView: boolean;
    environmentName: string;
    operations: string[];
}

export const describeMissingTableRight = ({
    canEdit,
    canView,
    environmentName,
    operations,
}: DescribeMissingTableRightOptionsI): string | undefined => {
    if (!canView) {
        return `You need the right to see data tables in ${environmentName} to connect one to this app.`;
    }

    if (!canEdit && operations.some((operation) => operation !== AppDataTableOperation.Read)) {
        return `The app writes to this table, so you need the right to edit data tables in ${environmentName} to connect it.`;
    }

    return undefined;
};

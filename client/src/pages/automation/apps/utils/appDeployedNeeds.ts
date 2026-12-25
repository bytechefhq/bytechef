import {
    AppConfirmedNeedsQuery,
    AppMissingNeedsQuery,
    AppNeedKind,
    AppServerSetValueType,
    ColumnType,
} from '@/shared/middleware/graphql';

import {AppLinkTextI, describeMovedLinks, getTableLinkTexts} from './appLinkTexts';
import {AppNeedGroupType, AppNeedsType, AppTableNeedType, AppWorkflowNeedType} from './appNeeds';
import {TableVisitorContextI, getTableVisitorTexts} from './appTableVisitorTexts';

export type MissingAppNeedType = AppMissingNeedsQuery['appMissingNeeds'][number];

export const APP_NEED_KIND_GROUPS: Record<AppNeedKind, AppNeedGroupType> = {
    [AppNeedKind.ApiCollection]: 'apiCollections',
    [AppNeedKind.Connection]: 'connections',
    [AppNeedKind.Table]: 'tables',
    [AppNeedKind.Workflow]: 'workflows',
};

export const APP_NEED_KIND_LABELS: Record<AppNeedKind, string> = {
    [AppNeedKind.ApiCollection]: 'API collection',
    [AppNeedKind.Connection]: 'connection',
    [AppNeedKind.Table]: 'table',
    [AppNeedKind.Workflow]: 'workflow',
};

export const describeMissingAppNeed = ({key, kind}: {key: string; kind: AppNeedKind}): string =>
    `${APP_NEED_KIND_LABELS[kind]} "${key}"`;

type StoredNeedType = Record<string, unknown>;

const toStringList = (value: unknown): string[] => (Array.isArray(value) ? value.map(String) : []);

export const toRecord = (value: unknown): Record<string, unknown> =>
    value !== null && typeof value === 'object' && !Array.isArray(value) ? (value as Record<string, unknown>) : {};

const toColumns = (value: unknown): AppTableNeedType['columns'] =>
    Object.entries(toRecord(value)).map(([name, type]) => ({name, type: type as ColumnType}));

export interface ConfirmedAppNeedI {
    group: AppNeedGroupType;
    need: AppNeedsType[AppNeedGroupType][number];
}

export const fromConfirmedAppNeed = (kind: AppNeedKind, storedNeed: unknown): ConfirmedAppNeedI => {
    const need: StoredNeedType = toRecord(storedNeed);
    const group = APP_NEED_KIND_GROUPS[kind];

    if (group === 'tables') {
        return {
            group,
            need: {
                columns: toColumns(need.columns),
                key: '',
                links: Object.entries(toRecord(need.links)).map(([column, storedLink]) => {
                    const {columns, labelColumn, tableName} = toRecord(storedLink);

                    return {
                        column,
                        columns: toColumns(columns),
                        labelColumn: String(labelColumn ?? ''),
                        tableName: String(tableName ?? ''),
                    };
                }),
                operations: toStringList(need.operations) as AppNeedsType['tables'][number]['operations'],
                ownerColumn: (need.ownerColumn as string | null | undefined) ?? null,
                serverSetValues: Object.entries(toRecord(need.serverSetValues)).map(([column, serverSetValue]) => {
                    const {type, value} = toRecord(serverSetValue);

                    return {column, type: type as AppServerSetValueType, value: value ?? null};
                }),
                tableName: String(need.tableName ?? ''),
                writableColumns: toStringList(need.writableColumns),
            },
        };
    }

    if (group === 'connections') {
        return {
            group,
            need: {
                actionNames: toStringList(need.actionNames),
                componentName: String(need.componentName ?? ''),
                connectionVersion: Number(need.connectionVersion ?? 0),
                key: '',
                proxyAllowedMethods: toStringList(need.proxyAllowedMethods),
                proxyEnabled: Boolean(need.proxyEnabled),
                toolNames: toStringList(need.toolNames),
            },
        };
    }

    if (group === 'apiCollections') {
        return {
            group,
            need: {endpoints: toStringList(need.endpoints), key: '', name: String(need.name ?? '')},
        };
    }

    return {
        group,
        need: {
            inputSchema: (need.inputSchema as AppWorkflowNeedType['inputSchema']) ?? null,
            key: '',
            outputSchema: (need.outputSchema as AppWorkflowNeedType['outputSchema']) ?? null,
            projectUuid: String(need.projectUuid ?? ''),
            workflowUuid: String(need.workflowUuid ?? ''),
        },
    };
};

export const getMissingNeedLinkTexts = (
    {kind, linkColumn, need}: Pick<MissingAppNeedType, 'kind' | 'linkColumn' | 'need'>,
    isStandalone = false
): AppLinkTextI[] =>
    kind === AppNeedKind.Table
        ? [
              ...(linkColumn ? describeMovedLinks([linkColumn]) : []),
              ...getTableLinkTexts(fromConfirmedAppNeed(kind, need).need as AppTableNeedType, [], isStandalone),
          ]
        : [];

export const getMissingNeedVisitorTexts = (
    {kind, need}: Pick<MissingAppNeedType, 'kind' | 'need'>,
    visitorContext: TableVisitorContextI
): AppLinkTextI[] =>
    kind === AppNeedKind.Table
        ? getTableVisitorTexts({
              ...visitorContext,
              tableNeed: fromConfirmedAppNeed(kind, need).need as AppTableNeedType,
          })
        : [];

export const getUsedNeeds = ({
    liveNeeds,
    need,
}: Pick<AppConfirmedNeedsQuery['appConfirmedNeeds']['needs'][number], 'liveNeeds' | 'need'>): unknown[] =>
    liveNeeds.length > 0 ? liveNeeds : [need];

export interface TableVisitorsI {
    key: string;
    texts: AppLinkTextI[];
}

export const getConfirmedTableVisitors = (
    confirmedNeeds: AppConfirmedNeedsQuery['appConfirmedNeeds']['needs'],
    visitorContext: TableVisitorContextI
): TableVisitorsI[] => {
    const textsByKey = new Map<string, Map<string, AppLinkTextI>>();

    confirmedNeeds
        .filter(({kind}) => kind === AppNeedKind.Table)
        .flatMap(({key, liveNeeds, need}) => getUsedNeeds({liveNeeds, need}).map((usedNeed) => ({key, usedNeed})))
        .forEach(({key, usedNeed}) => {
            const texts = textsByKey.get(key) ?? new Map<string, AppLinkTextI>();
            const tableNeed = {kind: AppNeedKind.Table, linkColumn: null, need: usedNeed};

            [
                ...getMissingNeedVisitorTexts(tableNeed, visitorContext),
                ...getMissingNeedLinkTexts(tableNeed, visitorContext.isStandalone),
            ].forEach((tableText) => texts.set(tableText.text, tableText));

            textsByKey.set(key, texts);
        });

    return [...textsByKey]
        .map(([key, texts]) => ({key, texts: [...texts.values()]}))
        .filter(({texts}) => texts.length > 0);
};

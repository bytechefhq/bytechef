import {
    AppKind,
    AppNeedsFieldsFragment,
    AppNeedsInput,
    AppServerSetValueType,
    ColumnType,
} from '@/shared/middleware/graphql';

import {AppLinkTextI, getTableLinkTexts} from './appLinkTexts';
import {getTableVisitorTexts} from './appTableVisitorTexts';

export type AppNeedsType = AppNeedsFieldsFragment;

export type AppWorkflowNeedType = AppNeedsType['workflows'][number];

export type AppTableNeedType = AppNeedsType['tables'][number];

export type AppConnectionNeedType = AppNeedsType['connections'][number];

export type AppApiCollectionNeedType = AppNeedsType['apiCollections'][number];

export type AppAgentNeedType = AppNeedsType['agents'][number];

export type AppNeedGroupType = keyof AppNeedsType;

export const EMPTY_APP_NEEDS: AppNeedsType = {
    agents: [],
    apiCollections: [],
    connections: [],
    tables: [],
    workflows: [],
};

export const APP_NEED_GROUP_LABELS: Record<AppNeedGroupType, string> = {
    agents: 'Agent',
    apiCollections: 'API collection',
    connections: 'Connection',
    tables: 'Data table',
    workflows: 'Workflow',
};

export const APP_NEED_GROUPS: AppNeedGroupType[] = ['workflows', 'tables', 'connections', 'apiCollections', 'agents'];

export const APP_PROXY_METHODS = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD'];

const NEED_KEY_PATTERN = /^[a-z][a-z0-9_-]{0,63}$/;

const COLUMN_NAME_PATTERN = /^[a-z_][a-z0-9_]*$/;

const RESERVED_COLUMN_NAMES = ['external_id', 'id'];

const REFERENCE_COLUMN_TYPES: ColumnType[] = [ColumnType.File, ColumnType.Link];

const CALLER_ID_COLUMN_TYPES: ColumnType[] = [ColumnType.Number, ColumnType.String];

const NOW_COLUMN_TYPES: ColumnType[] = [ColumnType.Date, ColumnType.DateTime];

export const getAllowedNeedGroups = (kind: AppKind): AppNeedGroupType[] =>
    kind === AppKind.Bytechef ? ['workflows', 'tables', 'agents'] : APP_NEED_GROUPS;

const toFlatKey = (key: string) => key.replace(/[^A-Za-z0-9]+/g, '_').toUpperCase();

export const toColumnKey = (columnName: string) => columnName.toLowerCase();

export const isReservedColumnName = (columnName: string) => RESERVED_COLUMN_NAMES.includes(toColumnKey(columnName));

const checkKeys = (group: AppNeedGroupType, needs: Array<{key: string}>, errors: string[]) => {
    const keysByFlatKey = new Map<string, string>();

    for (const need of needs) {
        if (!NEED_KEY_PATTERN.test(need.key)) {
            errors.push(
                `${APP_NEED_GROUP_LABELS[group]} key '${need.key}' must start with a lowercase letter and contain only lowercase letters, digits, hyphens and underscores (max 64 characters).`
            );

            continue;
        }

        const flatKey = toFlatKey(need.key);
        const collidingKey = keysByFlatKey.get(flatKey);

        if (collidingKey !== undefined) {
            errors.push(
                `${APP_NEED_GROUP_LABELS[group]} keys '${collidingKey}' and '${need.key}' collide: both normalize to '${flatKey}'.`
            );
        } else {
            keysByFlatKey.set(flatKey, need.key);
        }
    }
};

const checkNames = (key: string, role: string, names: string[], errors: string[]) => {
    if (names.some((name) => !name.trim())) {
        errors.push(`'${key}' has an empty ${role}.`);
    }
};

const checkServerSetValue = (
    tableNeed: AppTableNeedType,
    serverSetValue: AppTableNeedType['serverSetValues'][number],
    columnType: ColumnType,
    errors: string[]
) => {
    const {type, value} = serverSetValue;

    const valid =
        type === AppServerSetValueType.Constant
            ? !REFERENCE_COLUMN_TYPES.includes(columnType) &&
              value !== null &&
              value !== undefined &&
              typeof value !== 'object'
            : type === AppServerSetValueType.Now
              ? (value === null || value === undefined) && NOW_COLUMN_TYPES.includes(columnType)
              : (value === null || value === undefined) && CALLER_ID_COLUMN_TYPES.includes(columnType);

    if (!valid) {
        errors.push(
            `Column '${serverSetValue.column}' of type ${columnType} cannot hold the server-set value ${type} in '${tableNeed.key}'.`
        );
    }
};

const checkColumnName = (tableName: string, columnName: string, errors: string[]) => {
    if (isReservedColumnName(columnName)) {
        errors.push(`Column '${columnName}' is a built-in column.`);
    } else if (!COLUMN_NAME_PATTERN.test(columnName)) {
        errors.push(
            `Column '${columnName}' of data table '${tableName}' must start with a lowercase letter or an underscore and contain only lowercase letters, digits and underscores.`
        );
    }
};

const checkLink = (tableNeed: AppTableNeedType, link: AppTableNeedType['links'][number], errors: string[]) => {
    const {column, columns, labelColumn, tableName} = link;

    if (!tableName.trim()) {
        errors.push(`The link column '${column}' needs a data table.`);

        return;
    }

    if (tableName.toLowerCase() === tableNeed.tableName.toLowerCase()) {
        errors.push(`The link column '${column}' links to its own data table '${tableNeed.tableName}'.`);
    }

    if (columns.length === 0) {
        errors.push(`The link column '${column}' lists no column of data table '${tableName}'.`);

        return;
    }

    for (const linkedColumn of columns) {
        checkColumnName(tableName, linkedColumn.name, errors);

        if (linkedColumn.type === ColumnType.Link) {
            errors.push(`The link column '${column}' lists '${linkedColumn.name}', which is a link column itself.`);
        }

        if (linkedColumn.type === ColumnType.File) {
            errors.push(
                `The link column '${column}' lists '${linkedColumn.name}', which is a file column. An app cannot show files of a linked table.`
            );
        }
    }

    if (!columns.some(({name, type}) => name === labelColumn && type === ColumnType.String)) {
        errors.push(
            labelColumn
                ? `The label column '${labelColumn}' of the link column '${column}' must be one of its listed text columns.`
                : `The link column '${column}' needs a text column of '${tableName}' as its label.`
        );
    }
};

const checkLinks = (tableNeed: AppTableNeedType, columnTypes: Map<string, ColumnType>, errors: string[]) => {
    const linkColumnKeys = new Set<string>();

    for (const link of tableNeed.links) {
        const columnKey = toColumnKey(link.column);

        if (columnTypes.get(columnKey) !== ColumnType.Link) {
            errors.push(
                `Column '${link.column}' has an entry in links, but is not a listed link column of data table '${tableNeed.tableName}'.`
            );
        } else if (linkColumnKeys.has(columnKey)) {
            errors.push(`The link column '${link.column}' has more than one entry in links.`);
        } else {
            checkLink(tableNeed, link, errors);
        }

        linkColumnKeys.add(columnKey);
    }

    for (const {name, type} of tableNeed.columns) {
        if (type === ColumnType.Link && !linkColumnKeys.has(toColumnKey(name))) {
            errors.push(`The link column '${name}' of data table '${tableNeed.tableName}' needs an entry in links.`);
        }
    }
};

const checkTableNeed = (tableNeed: AppTableNeedType, errors: string[]) => {
    const columnTypes = new Map<string, ColumnType>();

    for (const column of tableNeed.columns) {
        checkColumnName(tableNeed.tableName, column.name, errors);

        columnTypes.set(toColumnKey(column.name), column.type);
    }

    checkLinks(tableNeed, columnTypes, errors);

    if (!tableNeed.tableName.trim()) {
        errors.push(`'${tableNeed.key}' needs a data table.`);
    }

    if (tableNeed.operations.length === 0) {
        errors.push(`'${tableNeed.key}' needs at least one operation.`);
    }

    const ownerColumnKey = tableNeed.ownerColumn ? toColumnKey(tableNeed.ownerColumn) : undefined;

    if (ownerColumnKey && !columnTypes.has(ownerColumnKey)) {
        errors.push(`The owner column '${tableNeed.ownerColumn}' is not a column of '${tableNeed.tableName}'.`);
    } else if (ownerColumnKey && columnTypes.get(ownerColumnKey) === ColumnType.Link) {
        errors.push(`The owner column '${tableNeed.ownerColumn}' of '${tableNeed.tableName}' cannot be a link column.`);
    } else if (ownerColumnKey && columnTypes.get(ownerColumnKey) === ColumnType.File) {
        errors.push(`The owner column '${tableNeed.ownerColumn}' of '${tableNeed.tableName}' cannot be a file column.`);
    }

    const writableColumnKeys = new Set<string>();

    for (const writableColumn of tableNeed.writableColumns) {
        const columnKey = toColumnKey(writableColumn);

        if (!columnTypes.has(columnKey)) {
            errors.push(`Writable column '${writableColumn}' is not a column of '${tableNeed.tableName}'.`);
        } else if (writableColumnKeys.has(columnKey)) {
            errors.push(`Writable column '${writableColumn}' is listed more than once.`);
        } else if (columnKey === ownerColumnKey) {
            errors.push(`The owner column '${writableColumn}' cannot be writable.`);
        }

        writableColumnKeys.add(columnKey);
    }

    const serverSetColumnKeys = new Set<string>();

    for (const serverSetValue of tableNeed.serverSetValues) {
        const columnKey = toColumnKey(serverSetValue.column);
        const columnType = columnTypes.get(columnKey);

        if (columnType === undefined) {
            errors.push(`Server-set column '${serverSetValue.column}' is not a column of '${tableNeed.tableName}'.`);
        } else if (columnKey === ownerColumnKey) {
            errors.push(`The owner column '${serverSetValue.column}' cannot have a server-set value.`);
        } else if (writableColumnKeys.has(columnKey)) {
            errors.push(`Column '${serverSetValue.column}' cannot be both writable and have a server-set value.`);
        } else if (serverSetColumnKeys.has(columnKey)) {
            errors.push(`Column '${serverSetValue.column}' has more than one server-set value.`);
        } else {
            checkServerSetValue(tableNeed, serverSetValue, columnType, errors);
        }

        serverSetColumnKeys.add(columnKey);
    }
};

const getWrittenColumnKeys = (tableNeed: AppTableNeedType) =>
    new Set([
        ...tableNeed.writableColumns.map(toColumnKey),
        ...tableNeed.serverSetValues.map((serverSetValue) => toColumnKey(serverSetValue.column)),
    ]);

const checkOwnerColumnConflicts = (tableNeeds: AppTableNeedType[], errors: string[]) => {
    tableNeeds.forEach((tableNeed, index) => {
        const otherTableNeeds = tableNeeds
            .slice(0, index)
            .filter((otherTableNeed) => otherTableNeed.tableName.toLowerCase() === tableNeed.tableName.toLowerCase());

        for (const otherTableNeed of otherTableNeeds) {
            if (
                otherTableNeed.ownerColumn &&
                getWrittenColumnKeys(tableNeed).has(toColumnKey(otherTableNeed.ownerColumn))
            ) {
                errors.push(
                    `Column '${otherTableNeed.ownerColumn}' is the owner column of '${otherTableNeed.key}' and cannot be written or server-set by '${tableNeed.key}'.`
                );
            }

            if (tableNeed.ownerColumn && getWrittenColumnKeys(otherTableNeed).has(toColumnKey(tableNeed.ownerColumn))) {
                errors.push(
                    `The owner column '${tableNeed.ownerColumn}' of '${tableNeed.key}' is written or server-set by '${otherTableNeed.key}'.`
                );
            }
        }
    });
};

const checkLinkedOwnerColumns = (tableNeeds: AppTableNeedType[], errors: string[]) => {
    for (const tableNeed of tableNeeds) {
        for (const link of tableNeed.links) {
            const ownedTableNeed = tableNeeds.find(
                ({ownerColumn, tableName}) => ownerColumn && tableName.toLowerCase() === link.tableName.toLowerCase()
            );

            if (ownedTableNeed && ownedTableNeed.tableName.toLowerCase() !== tableNeed.tableName.toLowerCase()) {
                errors.push(
                    `The link column '${link.column}' of data table '${tableNeed.tableName}' links to a table of which '${ownedTableNeed.key}' shows only own rows.`
                );
            }
        }
    }
};

export const validateAppNeeds = (kind: AppKind, needs: AppNeedsType): string[] => {
    const errors: string[] = [];

    if (kind === AppKind.Bytechef && (needs.connections.length > 0 || needs.apiCollections.length > 0)) {
        errors.push('An app ByteChef runs cannot need connections or API collections.');
    }

    APP_NEED_GROUPS.forEach((group) => checkKeys(group, needs[group], errors));

    for (const workflowNeed of needs.workflows) {
        if (!workflowNeed.workflowUuid) {
            errors.push(`'${workflowNeed.key}' needs a workflow.`);
        }
    }

    for (const agentNeed of needs.agents) {
        if (!agentNeed.workflowUuid) {
            errors.push(`'${agentNeed.key}' needs an agent.`);
        }
    }

    needs.tables.forEach((tableNeed) => checkTableNeed(tableNeed, errors));

    checkOwnerColumnConflicts(needs.tables, errors);

    checkLinkedOwnerColumns(needs.tables, errors);

    for (const connectionNeed of needs.connections) {
        if (!connectionNeed.componentName.trim()) {
            errors.push(`Connection '${connectionNeed.key}' needs a component.`);
        }

        checkNames(connectionNeed.key, 'action', connectionNeed.actionNames, errors);
        checkNames(connectionNeed.key, 'tool', connectionNeed.toolNames, errors);

        if (connectionNeed.proxyAllowedMethods.some((method) => !APP_PROXY_METHODS.includes(method.toUpperCase()))) {
            errors.push(`'${connectionNeed.key}' has an unsupported proxy method.`);
        }
    }

    for (const apiCollectionNeed of needs.apiCollections) {
        if (!apiCollectionNeed.name.trim()) {
            errors.push(`API collection '${apiCollectionNeed.key}' needs a name.`);
        }

        checkNames(apiCollectionNeed.key, 'endpoint', apiCollectionNeed.endpoints, errors);
    }

    return errors;
};

export const toAppNeedsInput = (needs: AppNeedsType): AppNeedsInput => ({
    agents: needs.agents.map(({key, projectUuid, workflowUuid}) => ({key, projectUuid, workflowUuid})),
    apiCollections: needs.apiCollections.map(({endpoints, key, name}) => ({endpoints, key, name})),
    connections: needs.connections.map(
        ({actionNames, componentName, connectionVersion, key, proxyAllowedMethods, proxyEnabled, toolNames}) => ({
            actionNames,
            componentName,
            connectionVersion,
            key,
            proxyAllowedMethods: proxyEnabled ? proxyAllowedMethods : [],
            proxyEnabled,
            toolNames,
        })
    ),
    tables: needs.tables.map(
        ({columns, key, links, operations, ownerColumn, serverSetValues, tableName, writableColumns}) => ({
            columns: columns.map(({name, type}) => ({name, type})),
            key,
            links: links.map((link) => ({
                column: link.column,
                columns: link.columns.map(({name, type}) => ({name, type})),
                labelColumn: link.labelColumn,
                tableName: link.tableName,
            })),
            operations,
            ownerColumn,
            serverSetValues: serverSetValues.map(({column, type, value}) => ({column, type, value})),
            tableName,
            writableColumns,
        })
    ),
    workflows: needs.workflows.map(({inputSchema, key, outputSchema, projectUuid, workflowUuid}) => ({
        inputSchema,
        key,
        outputSchema,
        projectUuid,
        workflowUuid,
    })),
});

const formatList = (label: string, names: string[]) => (names.length > 0 ? `${label}: ${names.join(', ')}` : '');

export type AppWorkflowLabelResolverType = (
    workflowNeed: Pick<AppWorkflowNeedType, 'projectUuid' | 'workflowUuid'> & {label?: string | null}
) => string;

export interface DescribeAppNeedOptionsI {
    workflowLabel?: AppWorkflowLabelResolverType;
}

const defaultWorkflowLabel: AppWorkflowLabelResolverType = ({label, projectUuid, workflowUuid}) =>
    `${projectUuid} / ${label || workflowUuid}`;

const describeServerSetValue = ({column, type, value}: AppTableNeedType['serverSetValues'][number]) =>
    type === AppServerSetValueType.Constant ? `${column} (${type}: ${JSON.stringify(value)})` : `${column} (${type})`;

const describeColumns = (columns: AppTableNeedType['columns']) => columns.map(({name, type}) => `${name} (${type})`);

const describeLinkNeed = ({column, columns, labelColumn, tableName}: AppTableNeedType['links'][number]) =>
    `link ${column}: ${tableName} (${describeColumns(columns).join(', ')}), label: ${labelColumn}`;

export const describeAppNeed = (
    group: AppNeedGroupType,
    need: AppNeedsType[AppNeedGroupType][number],
    {workflowLabel = defaultWorkflowLabel}: DescribeAppNeedOptionsI = {}
): string[] => {
    if (group === 'workflows') {
        return [workflowLabel(need as AppWorkflowNeedType)];
    }

    if (group === 'agents') {
        return [workflowLabel(need as AppAgentNeedType)];
    }

    if (group === 'tables') {
        const tableNeed = need as AppTableNeedType;

        return [
            `table ${tableNeed.tableName}`,
            formatList('columns', describeColumns(tableNeed.columns)),
            ...tableNeed.links.map(describeLinkNeed),
            formatList('operations', tableNeed.operations),
            tableNeed.ownerColumn ? `owner column: ${tableNeed.ownerColumn}` : '',
            formatList('writable', tableNeed.writableColumns),
            formatList('set by the server', tableNeed.serverSetValues.map(describeServerSetValue)),
        ].filter(Boolean);
    }

    if (group === 'connections') {
        const connectionNeed = need as AppConnectionNeedType;

        return [
            `component ${connectionNeed.componentName} v${connectionNeed.connectionVersion}`,
            formatList('actions', connectionNeed.actionNames),
            formatList('tools', connectionNeed.toolNames),
            connectionNeed.proxyEnabled ? formatList('proxy', connectionNeed.proxyAllowedMethods) : '',
        ].filter(Boolean);
    }

    const apiCollectionNeed = need as AppApiCollectionNeedType;

    return [`collection ${apiCollectionNeed.name}`, formatList('endpoints', apiCollectionNeed.endpoints)].filter(
        Boolean
    );
};

const APP_NEED_FIELD_LABELS: {[GroupType in AppNeedGroupType]: Record<string, string>} = {
    agents: {projectUuid: 'project', workflowUuid: 'agent'},
    apiCollections: {endpoints: 'endpoints', name: 'API collection'},
    connections: {
        actionNames: 'actions',
        componentName: 'component',
        connectionVersion: 'connection version',
        proxyAllowedMethods: 'proxy methods',
        proxyEnabled: 'proxy',
        toolNames: 'tools',
    },
    tables: {
        columns: 'columns',
        links: 'linked columns',
        operations: 'operations',
        ownerColumn: 'owner column',
        serverSetValues: 'server-set values',
        tableName: 'data table',
        writableColumns: 'writable columns',
    },
    workflows: {
        inputSchema: 'input schema',
        outputSchema: 'output schema',
        projectUuid: 'project',
        workflowUuid: 'workflow',
    },
};

const toCanonicalValue = (value: unknown): unknown => {
    if (Array.isArray(value)) {
        return value.map(toCanonicalValue);
    }

    if (value !== null && typeof value === 'object') {
        return Object.fromEntries(
            Object.keys(value)
                .filter((key) => key !== '__typename')
                .sort()
                .map((key) => [key, toCanonicalValue((value as Record<string, unknown>)[key])])
        );
    }

    return value ?? null;
};

const toCanonicalJson = (value: unknown) => JSON.stringify(toCanonicalValue(value));

const getChangedFields = (
    group: AppNeedGroupType,
    previousNeed: AppNeedsType[AppNeedGroupType][number],
    currentNeed: AppNeedsType[AppNeedGroupType][number]
) =>
    Object.entries(APP_NEED_FIELD_LABELS[group]).flatMap(([field, label]) =>
        toCanonicalJson((previousNeed as Record<string, unknown>)[field]) ===
        toCanonicalJson((currentNeed as Record<string, unknown>)[field])
            ? []
            : [label]
    );

export type AppNeedChangeKindType = 'added' | 'changed' | 'removed';

export interface AppNeedChangeI {
    after?: string[];
    before?: string[];
    change: AppNeedChangeKindType;
    changedFields?: string[];
    group: AppNeedGroupType;
    key: string;
    linkTexts?: AppLinkTextI[];
    visitorTexts?: AppLinkTextI[];
}

export interface DiffAppNeedsOptionsI extends DescribeAppNeedOptionsI {
    isStandalone?: boolean;
}

const getTableTexts = (
    group: AppNeedGroupType,
    need: AppNeedsType[AppNeedGroupType][number],
    isStandalone: boolean
): Pick<AppNeedChangeI, 'linkTexts' | 'visitorTexts'> => {
    if (group !== 'tables') {
        return {};
    }

    const tableNeed = need as AppTableNeedType;

    const linkTexts = getTableLinkTexts(tableNeed, [], isStandalone);
    const visitorTexts = getTableVisitorTexts({isStandalone, tableNeed});

    return {...(linkTexts.length > 0 ? {linkTexts} : {}), ...(visitorTexts.length > 0 ? {visitorTexts} : {})};
};

export const diffAppNeeds = (
    before: AppNeedsType | null | undefined,
    after: AppNeedsType,
    {isStandalone = false, ...options}: DiffAppNeedsOptionsI = {}
): AppNeedChangeI[] => {
    const previousNeeds = before ?? EMPTY_APP_NEEDS;
    const changes: AppNeedChangeI[] = [];

    for (const group of APP_NEED_GROUPS) {
        const previousNeedsByKey = new Map<string, AppNeedsType[AppNeedGroupType][number]>(
            previousNeeds[group].map((need) => [need.key, need])
        );
        const currentKeys = new Set(after[group].map((need) => need.key));

        for (const need of after[group]) {
            const previousNeed = previousNeedsByKey.get(need.key);
            const description = describeAppNeed(group, need, options);

            if (previousNeed === undefined) {
                if (!need.key && !description.some(Boolean)) {
                    continue;
                }

                changes.push({
                    after: description,
                    change: 'added',
                    group,
                    key: need.key,
                    ...getTableTexts(group, need, isStandalone),
                });

                continue;
            }

            const changedFields = getChangedFields(group, previousNeed, need);

            if (changedFields.length > 0) {
                changes.push({
                    after: description,
                    before: describeAppNeed(group, previousNeed, options),
                    change: 'changed',
                    changedFields,
                    group,
                    key: need.key,
                    ...getTableTexts(group, need, isStandalone),
                });
            }
        }

        for (const previousNeed of previousNeeds[group]) {
            if (!currentKeys.has(previousNeed.key)) {
                changes.push({
                    before: describeAppNeed(group, previousNeed, options),
                    change: 'removed',
                    group,
                    key: previousNeed.key,
                });
            }
        }
    }

    return changes;
};

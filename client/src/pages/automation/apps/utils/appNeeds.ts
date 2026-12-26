import {
    AppKind,
    AppNeedsFieldsFragment,
    AppNeedsInput,
    AppServerSetValueType,
    ColumnType,
} from '@/shared/middleware/graphql';

export type AppNeedsType = AppNeedsFieldsFragment;

export type AppWorkflowNeedType = AppNeedsType['workflows'][number];

export type AppTableNeedType = AppNeedsType['tables'][number];

export type AppConnectionNeedType = AppNeedsType['connections'][number];

export type AppApiCollectionNeedType = AppNeedsType['apiCollections'][number];

export type AppNeedGroupType = keyof AppNeedsType;

export const EMPTY_APP_NEEDS: AppNeedsType = {apiCollections: [], connections: [], tables: [], workflows: []};

export const APP_NEED_GROUP_LABELS: Record<AppNeedGroupType, string> = {
    apiCollections: 'API collection',
    connections: 'Connection',
    tables: 'Data table',
    workflows: 'Workflow',
};

export const APP_NEED_GROUPS: AppNeedGroupType[] = ['workflows', 'tables', 'connections', 'apiCollections'];

export const APP_PROXY_METHODS = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD'];

const NEED_KEY_PATTERN = /^[a-z][a-z0-9_-]{0,63}$/;

const COLUMN_NAME_PATTERN = /^[a-z_][a-z0-9_]*$/;

const RESERVED_COLUMN_NAMES = ['external_id', 'id'];

const CALLER_ID_COLUMN_TYPES: ColumnType[] = [ColumnType.Number, ColumnType.String];

const NOW_COLUMN_TYPES: ColumnType[] = [ColumnType.Date, ColumnType.DateTime];

export const getAllowedNeedGroups = (kind: AppKind): AppNeedGroupType[] =>
    kind === AppKind.Bytechef ? ['workflows', 'tables'] : ['workflows', 'connections', 'apiCollections'];

const toFlatKey = (key: string) => key.replace(/[^A-Za-z0-9]+/g, '_').toUpperCase();

const toColumnKey = (columnName: string) => columnName.toLowerCase();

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
            ? value !== null && value !== undefined && typeof value !== 'object'
            : type === AppServerSetValueType.Now
              ? (value === null || value === undefined) && NOW_COLUMN_TYPES.includes(columnType)
              : (value === null || value === undefined) && CALLER_ID_COLUMN_TYPES.includes(columnType);

    if (!valid) {
        errors.push(
            `Column '${serverSetValue.column}' of type ${columnType} cannot hold the server-set value ${type} in '${tableNeed.key}'.`
        );
    }
};

const checkTableNeed = (tableNeed: AppTableNeedType, errors: string[]) => {
    const columnTypes = new Map<string, ColumnType>();

    for (const column of tableNeed.columns) {
        if (column.type === ColumnType.Link) {
            errors.push(
                `Data table '${tableNeed.tableName}' has the link column '${column.name}' and cannot be used by an app.`
            );
        } else if (RESERVED_COLUMN_NAMES.includes(toColumnKey(column.name))) {
            errors.push(`Column '${column.name}' is a built-in column.`);
        } else if (!COLUMN_NAME_PATTERN.test(column.name)) {
            errors.push(
                `Column '${column.name}' of data table '${tableNeed.tableName}' must start with a lowercase letter or an underscore and contain only lowercase letters, digits and underscores.`
            );
        }

        columnTypes.set(toColumnKey(column.name), column.type);
    }

    if (!tableNeed.tableName.trim()) {
        errors.push(`'${tableNeed.key}' needs a data table.`);
    }

    if (tableNeed.operations.length === 0) {
        errors.push(`'${tableNeed.key}' needs at least one operation.`);
    }

    const ownerColumnKey = tableNeed.ownerColumn ? toColumnKey(tableNeed.ownerColumn) : undefined;

    if (ownerColumnKey && !columnTypes.has(ownerColumnKey)) {
        errors.push(`The owner column '${tableNeed.ownerColumn}' is not a column of '${tableNeed.tableName}'.`);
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

export const validateAppNeeds = (kind: AppKind, needs: AppNeedsType): string[] => {
    const errors: string[] = [];

    if (kind === AppKind.Bytechef && (needs.connections.length > 0 || needs.apiCollections.length > 0)) {
        errors.push('An app ByteChef runs cannot need connections or API collections.');
    }

    if (kind === AppKind.Standalone && needs.tables.length > 0) {
        errors.push('An app that runs on its own host cannot need data tables.');
    }

    APP_NEED_GROUPS.forEach((group) => checkKeys(group, needs[group], errors));

    for (const workflowNeed of needs.workflows) {
        if (!workflowNeed.workflowUuid) {
            errors.push(`'${workflowNeed.key}' needs a workflow.`);
        }
    }

    needs.tables.forEach((tableNeed) => checkTableNeed(tableNeed, errors));

    checkOwnerColumnConflicts(needs.tables, errors);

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
        ({columns, key, operations, ownerColumn, serverSetValues, tableName, writableColumns}) => ({
            columns: columns.map(({name, type}) => ({name, type})),
            key,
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
    workflowNeed: Pick<AppWorkflowNeedType, 'projectUuid' | 'workflowUuid'>
) => string;

export interface DescribeAppNeedOptionsI {
    workflowLabel?: AppWorkflowLabelResolverType;
}

const defaultWorkflowLabel: AppWorkflowLabelResolverType = ({projectUuid, workflowUuid}) =>
    `${projectUuid} / ${workflowUuid}`;

const describeServerSetValue = ({column, type, value}: AppTableNeedType['serverSetValues'][number]) =>
    type === AppServerSetValueType.Constant ? `${column} (${type}: ${JSON.stringify(value)})` : `${column} (${type})`;

export const describeAppNeed = (
    group: AppNeedGroupType,
    need: AppNeedsType[AppNeedGroupType][number],
    {workflowLabel = defaultWorkflowLabel}: DescribeAppNeedOptionsI = {}
): string => {
    if (group === 'workflows') {
        return workflowLabel(need as AppWorkflowNeedType);
    }

    if (group === 'tables') {
        const tableNeed = need as AppTableNeedType;

        return [
            `table ${tableNeed.tableName}`,
            formatList(
                'columns',
                tableNeed.columns.map((column) => `${column.name} (${column.type})`)
            ),
            formatList('operations', tableNeed.operations),
            tableNeed.ownerColumn ? `owner column: ${tableNeed.ownerColumn}` : '',
            formatList('writable', tableNeed.writableColumns),
            formatList('set by the server', tableNeed.serverSetValues.map(describeServerSetValue)),
        ]
            .filter(Boolean)
            .join('; ');
    }

    if (group === 'connections') {
        const connectionNeed = need as AppConnectionNeedType;

        return [
            `component ${connectionNeed.componentName} v${connectionNeed.connectionVersion}`,
            formatList('actions', connectionNeed.actionNames),
            formatList('tools', connectionNeed.toolNames),
            connectionNeed.proxyEnabled ? formatList('proxy', connectionNeed.proxyAllowedMethods) : '',
        ]
            .filter(Boolean)
            .join('; ');
    }

    const apiCollectionNeed = need as AppApiCollectionNeedType;

    return [`collection ${apiCollectionNeed.name}`, formatList('endpoints', apiCollectionNeed.endpoints)]
        .filter(Boolean)
        .join('; ');
};

const APP_NEED_FIELD_LABELS: {[GroupType in AppNeedGroupType]: Record<string, string>} = {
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
    after?: string;
    before?: string;
    change: AppNeedChangeKindType;
    changedFields?: string[];
    group: AppNeedGroupType;
    key: string;
}

export const diffAppNeeds = (
    before: AppNeedsType | null | undefined,
    after: AppNeedsType,
    options: DescribeAppNeedOptionsI = {}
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
                changes.push({after: description, change: 'added', group, key: need.key});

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

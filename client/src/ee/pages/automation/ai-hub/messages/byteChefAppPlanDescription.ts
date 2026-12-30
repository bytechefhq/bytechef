import {type AppAgentAbilitiesType} from '@/pages/automation/apps/components/AppAgentAbilities';
import {
    APP_COLUMN_TYPE_LABELS,
    APP_DATA_TABLE_OPERATION_LABELS,
    APP_SERVER_SET_VALUE_TYPE_LABELS,
} from '@/pages/automation/apps/constants';
import {type AppLinkTextI, describeLinkTexts, isColumnWritable} from '@/pages/automation/apps/utils/appLinkTexts';
import {getTableVisitorTexts} from '@/pages/automation/apps/utils/appTableVisitorTexts';
import {AppDataTableOperation, AppServerSetValueType, ColumnType} from '@/shared/middleware/graphql';

import {
    type ByteChefAppPlanType,
    type PlannedAgentType,
    type PlannedTableType,
    type PlannedWorkflowType,
} from './toolApprovalArguments';

interface OpenPlanStepsI {
    planDeploymentOpen: boolean;
    planPublishOpen: boolean;
}

export const getOpenPlanStepsSentence = ({planDeploymentOpen, planPublishOpen}: OpenPlanStepsI) => {
    if (planPublishOpen && planDeploymentOpen) {
        return 'The assistant may still publish this project and deploy it in Development once without asking again, as long as the project holds only the planned workflows. If a workflow still needs a connection or a value, the deployment asks again.';
    }

    if (planPublishOpen) {
        return 'The assistant may still publish this project once without asking again, as long as the project holds only the planned workflows. The deployment in Development asks again.';
    }

    if (planDeploymentOpen) {
        return 'The assistant may still deploy this project in Development once without asking again, as long as the project holds only the planned workflows. If a workflow still needs a connection or a value, the deployment asks again.';
    }

    return undefined;
};

export type PlanChangeType = 'added' | 'removed';

export interface PlanItemI {
    change?: PlanChangeType;
    id: string;
    text: string;
}

export interface PlanFieldI {
    compared: boolean;
    emptyText?: string;
    items: PlanItemI[];
    label: string;
}

export type PlanEntryStateType = 'existing' | 'missing' | 'new';

export interface PlanEntryI {
    abilities?: AppAgentAbilitiesType;
    abilitiesFailed?: boolean;
    change?: PlanChangeType;
    fields: PlanFieldI[];
    key: string;
    state: PlanEntryStateType;
    texts?: AppLinkTextI[];
}

export interface PlanDescriptionI {
    agents: PlanEntryI[];
    fields: PlanFieldI[];
    tables: PlanEntryI[];
    workflows: PlanEntryI[];
}

export interface PlanLinkI {
    blocksDeletes?: boolean;
    column: string;
    columns: string[];
    key: string;
    labelColumn: string;
    tableName: string;
    writable?: boolean;
}

export interface PlanAgentI {
    abilities?: AppAgentAbilitiesType;
    key: string;
    label?: string;
    projectName?: string | null;
}

export interface PlanNamesI {
    abilitiesFailed?: boolean;
    abilitiesShown?: boolean;
    agents?: PlanAgentI[];
    builtWorkflowKeys?: string[];
    builtWorkflowUuids?: Record<string, string>;
    fileColumnNames?: Record<string, string[]>;
    links?: PlanLinkI[];
    problems?: string[];
    tableNames?: Record<string, string>;
    triggeredWorkflowNames?: Record<string, string[]>;
    workflowNames?: Record<string, string>;
}

const toItems = (texts: Array<string | null | undefined>): PlanItemI[] =>
    texts.flatMap((text) => (text == null ? [] : [{id: text, text}]));

const toField = (label: string, items: PlanItemI[], emptyText?: string): PlanFieldI => ({
    compared: true,
    emptyText,
    items,
    label,
});

export const toContextField = (label: string, text: string): PlanFieldI => ({
    compared: false,
    items: [{id: text, text}],
    label,
});

const getName = <NameType>(names: Record<string, NameType> | undefined, key: string) =>
    names && Object.hasOwn(names, key) ? names[key] : undefined;

export const isPlannedWorkflow = ({projectDeploymentId, workflowUuid}: PlannedWorkflowType) =>
    workflowUuid == null && projectDeploymentId == null;

const describeTableName = ({dataTableId, key, newTableName}: PlannedTableType, names: PlanNamesI): PlanItemI[] => {
    const items = toItems([newTableName]);

    if (dataTableId == null) {
        return items;
    }

    const tableName = getName(names.tableNames, key);

    return [
        {
            id: `id:${dataTableId}`,
            text: tableName ? `${tableName} (data table ${dataTableId})` : `Data table ${dataTableId}`,
        },
        ...items,
    ];
};

const describeServerSetValues = ({serverSetValues}: PlannedTableType) =>
    toItems(
        Object.entries(serverSetValues).map(([column, {type, value}]) => {
            const typeLabel = APP_SERVER_SET_VALUE_TYPE_LABELS[type].toLowerCase();

            if (type === AppServerSetValueType.Constant) {
                return `${column}: ${value == null ? 'no value' : JSON.stringify(value)}`;
            }

            return value == null ? `${column}: ${typeLabel}` : `${column}: ${typeLabel} ${JSON.stringify(value)}`;
        })
    );

interface TableLinkI {
    blocksDeletes: boolean;
    column: string;
    columns: string[];
    dataTableId?: string | null;
    labelColumn?: string | null;
    tableKey?: string | null;
    tableName?: string;
    writable: boolean;
}

const sameColumn = (first: string, second: string) => first.toLowerCase() === second.toLowerCase();

const getTableLinks = (table: PlannedTableType, tables: PlannedTableType[], names: PlanNamesI): TableLinkI[] => {
    const reviewedLinks = (names.links ?? []).filter((link) => link.key === table.key);

    const linkColumns = [
        ...Object.keys(table.links),
        ...table.newColumns.filter(({linkTo, type}) => linkTo || type === ColumnType.Link).map(({name}) => name),
        ...reviewedLinks.map(({column}) => column),
    ].filter((column, index, columns) => columns.findIndex((other) => sameColumn(other, column)) === index);

    return linkColumns.map((column) => {
        const [, plannedLink] = Object.entries(table.links).find(([name]) => sameColumn(name, column)) ?? [];
        const linkTo = table.newColumns.find(({name}) => sameColumn(name, column))?.linkTo;
        const reviewedLink = reviewedLinks.find((link) => sameColumn(link.column, column));

        const targetTable = tables.find(({key}) => linkTo?.tableKey != null && key === linkTo.tableKey);
        const dataTableId = linkTo ? (linkTo.dataTableId ?? targetTable?.dataTableId) : plannedLink?.dataTableId;

        return {
            blocksDeletes: reviewedLink?.blocksDeletes ?? (table.dataTableId == null && dataTableId != null),
            column,
            columns: reviewedLink?.columns ?? plannedLink?.columns ?? [],
            dataTableId,
            labelColumn: reviewedLink?.labelColumn ?? plannedLink?.labelColumn,
            tableKey: linkTo?.tableKey,
            tableName: reviewedLink?.tableName,
            writable: reviewedLink?.writable ?? isColumnWritable(table, column),
        };
    });
};

const describeLinkTarget = ({dataTableId, tableKey, tableName}: TableLinkI) => {
    if (tableName) {
        return dataTableId == null ? `'${tableName}'` : `'${tableName}' (data table ${dataTableId})`;
    }

    if (dataTableId != null) {
        return `data table ${dataTableId}`;
    }

    return tableKey ? `the planned table '${tableKey}'` : 'another table';
};

const describeLinkItems = (link: TableLinkI): PlanItemI[] => {
    const {column, columns, dataTableId, labelColumn, tableKey, tableName} = link;

    const columnId = column.toLowerCase();
    const targetId = dataTableId ?? tableKey ?? tableName?.toLowerCase() ?? '';

    return [
        {id: `${columnId}:table:${targetId}`, text: `${column}: links to ${describeLinkTarget(link)}`},
        ...columns.map((linkedColumn) => ({
            id: `${columnId}:column:${linkedColumn.toLowerCase()}`,
            text: `${column}: ${linkedColumn}`,
        })),
        ...(labelColumn
            ? [{id: `${columnId}:label:${labelColumn.toLowerCase()}`, text: `${column}: ${labelColumn} is the label`}]
            : []),
    ];
};

const getFileColumns = (table: PlannedTableType, names: PlanNamesI): string[] =>
    [
        ...(getName(names.fileColumnNames, table.key) ?? []),
        ...table.newColumns.filter(({type}) => type === ColumnType.File).map(({name}) => name),
    ].filter((column, index, columns) => columns.findIndex((other) => sameColumn(other, column)) === index);

const describeFileTexts = (
    {operations, ownerColumn, writableColumns}: PlannedTableType,
    fileColumns: string[]
): AppLinkTextI[] =>
    getTableVisitorTexts({
        isStandalone: false,
        tableNeed: {
            columns: fileColumns.map((name) => ({name, type: ColumnType.File})),
            operations,
            ownerColumn: ownerColumn ?? null,
            serverSetValues: [],
            writableColumns,
        },
    });

const toTypedText = (column: string, type: ColumnType) => `${column} (${APP_COLUMN_TYPE_LABELS[type]})`;

const describeTable = (table: PlannedTableType, tables: PlannedTableType[], names: PlanNamesI): PlanEntryI => {
    const triggeredWorkflowNames =
        names.triggeredWorkflowNames && Object.hasOwn(names.triggeredWorkflowNames, table.key)
            ? names.triggeredWorkflowNames[table.key]
            : [];

    const links = getTableLinks(table, tables, names);

    const fileColumns = getFileColumns(table, names);

    const toColumnItems = (columns: string[]): PlanItemI[] =>
        columns.map((column) => ({
            id: column,
            text: fileColumns.some((fileColumn) => sameColumn(fileColumn, column))
                ? toTypedText(column, ColumnType.File)
                : column,
        }));

    const newColumns: PlanItemI[] = table.newColumns.map(({name, type}) => ({
        id: `${name} (${type})`,
        text: toTypedText(name, type),
    }));

    return {
        fields: [
            toField('Table', describeTableName(table, names), 'No name'),
            toField(
                'Operations',
                toItems(table.operations.map((operation) => APP_DATA_TABLE_OPERATION_LABELS[operation])),
                'None'
            ),
            ...(table.dataTableId == null || newColumns.length > 0
                ? [toField('New columns, all readable', newColumns, 'None')]
                : []),
            ...(table.dataTableId != null || table.columns.length > 0
                ? [toField('Readable columns', toColumnItems(table.columns), 'None')]
                : []),
            ...(links.length > 0 ? [toField('Linked columns', links.flatMap(describeLinkItems), 'None')] : []),
            toField(
                'Owner column',
                toItems([table.ownerColumn]),
                'None, so the operations reach the rows of all people'
            ),
            toField('Writable columns', toColumnItems(table.writableColumns), 'None'),
            toField('Set by the server', describeServerSetValues(table), 'None'),
            ...(triggeredWorkflowNames.length > 0
                ? [{...toField('A write starts', toItems(triggeredWorkflowNames)), compared: false}]
                : []),
        ],
        key: table.key,
        state: table.dataTableId == null ? 'new' : 'existing',
        texts: [
            ...links.flatMap((link) =>
                describeLinkTexts({...link, readable: table.operations.includes(AppDataTableOperation.Read)})
            ),
            ...describeFileTexts(table, fileColumns),
        ],
    };
};

const getWorkflowState = (workflow: PlannedWorkflowType, built: boolean, missing: boolean): PlanEntryStateType => {
    if (!built) {
        return isPlannedWorkflow(workflow) ? 'new' : 'existing';
    }

    return missing ? 'missing' : 'existing';
};

const describeProjectDeployment = (projectDeploymentId: string | null | undefined): PlanFieldI[] =>
    projectDeploymentId == null
        ? []
        : [
              toField('Project deployment', [
                  {id: projectDeploymentId, text: `${projectDeploymentId}, in another project`},
              ]),
          ];

const describeAgent = (
    {key, projectDeploymentId, workflowUuid}: PlannedAgentType,
    {abilitiesFailed, abilitiesShown, agents}: PlanNamesI
): PlanEntryI => {
    const agent = agents?.find((currentAgent) => currentAgent.key === key);

    const agentName = agent?.label || agent?.abilities?.label || workflowUuid;

    const projectText = projectDeploymentId == null ? 'this project' : agent?.projectName || 'another project';

    return {
        abilities: abilitiesShown ? agent?.abilities : undefined,
        abilitiesFailed,
        fields: [
            toField('Agent', [{id: workflowUuid, text: `${agentName} (${projectText})`}]),
            ...describeProjectDeployment(projectDeploymentId),
        ],
        key,
        state: 'existing',
    };
};

const describeWorkflow = (workflow: PlannedWorkflowType, names: PlanNamesI): PlanEntryI => {
    const {key, projectDeploymentId, purpose} = workflow;

    const workflowName = getName(names.workflowNames, key);

    const built = isPlannedWorkflow(workflow) && !!names.builtWorkflowKeys?.includes(key);

    const workflowUuid = built ? getName(names.builtWorkflowUuids, key) : workflow.workflowUuid;

    const state = getWorkflowState(workflow, built, workflowName === undefined && !names.problems?.length);

    return {
        fields: [
            toField('Purpose', toItems([purpose]), 'Not given'),
            ...(state === 'new'
                ? []
                : [
                      toField(
                          'Workflow',
                          workflowUuid == null
                              ? []
                              : [
                                    {
                                        id: workflowUuid,
                                        text: workflowName ? `${workflowName} (${workflowUuid})` : workflowUuid,
                                    },
                                ],
                          built ? 'Built for this app' : 'Not given'
                      ),
                  ]),
            ...describeProjectDeployment(projectDeploymentId),
        ],
        key,
        state,
    };
};

export const describePlan = (plan: ByteChefAppPlanType, names: PlanNamesI = {}): PlanDescriptionI => ({
    agents: plan.agents.map((agent) => describeAgent(agent, names)),
    fields: [
        toField('Name', toItems([plan.name])),
        toField('Description', toItems([plan.description]), 'None'),
        toField('Screens', toItems(plan.screens), 'None'),
    ],
    tables: plan.tables.map((table) => describeTable(table, plan.tables, names)),
    workflows: plan.workflows.map((workflow) => describeWorkflow(workflow, names)),
});

const compareFields = (before: PlanFieldI[], after: PlanFieldI[]): PlanFieldI[] => {
    const labels = [...new Set([...after, ...before].map((field) => field.label))];

    return labels.map((label) => {
        const beforeField = before.find((field) => field.label === label);
        const afterField = after.find((field) => field.label === label);
        const field = (afterField ?? beforeField)!;

        if (!field.compared) {
            return field;
        }

        const beforeIds = new Set(beforeField?.items.map((item) => item.id));
        const afterIds = new Set(afterField?.items.map((item) => item.id));

        return {
            ...field,
            items: [
                ...(afterField?.items ?? []).map((item) =>
                    beforeIds.has(item.id) ? item : {...item, change: 'added' as const}
                ),
                ...(beforeField?.items ?? [])
                    .filter((item) => !afterIds.has(item.id))
                    .map((item) => ({...item, change: 'removed' as const})),
            ],
        };
    });
};

const compareEntries = (before: PlanEntryI[], after: PlanEntryI[]): PlanEntryI[] => [
    ...after.map((entry) => {
        const beforeEntry = before.find((currentEntry) => currentEntry.key === entry.key);

        return beforeEntry
            ? {...entry, fields: compareFields(beforeEntry.fields, entry.fields)}
            : {...entry, change: 'added' as const};
    }),
    ...before
        .filter((entry) => !after.some((currentEntry) => currentEntry.key === entry.key))
        .map((entry) => ({...entry, change: 'removed' as const, texts: []})),
];

export const comparePlans = (before: PlanDescriptionI, after: PlanDescriptionI): PlanDescriptionI => ({
    agents: compareEntries(before.agents, after.agents),
    fields: compareFields(before.fields, after.fields),
    tables: compareEntries(before.tables, after.tables),
    workflows: compareEntries(before.workflows, after.workflows),
});

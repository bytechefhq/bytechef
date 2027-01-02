import Button from '@/components/Button/Button';
import ComboBox from '@/components/ComboBox/ComboBox';
import {Input} from '@/components/Input/Input';
import PageLoader from '@/components/PageLoader';
import Switch from '@/components/Switch/Switch';
import {Checkbox} from '@/components/ui/checkbox';
import {Label} from '@/components/ui/label';
import {useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import AppAgentAbilities from '@/pages/automation/apps/components/AppAgentAbilities';
import AppLinkTexts from '@/pages/automation/apps/components/AppLinkTexts';
import AppNeedChangeList from '@/pages/automation/apps/components/AppNeedChangeList';
import AppNeedsProposalNotice from '@/pages/automation/apps/components/AppNeedsProposalNotice';
import {APP_DATA_TABLE_OPERATIONS, APP_DATA_TABLE_OPERATION_LABELS} from '@/pages/automation/apps/constants';
import useAppAgents from '@/pages/automation/apps/hooks/useAppAgents';
import useAppWorkflowNames, {AppWorkflowItemI} from '@/pages/automation/apps/hooks/useAppWorkflowNames';
import {isAppNeedsChangedError} from '@/pages/automation/apps/utils/appErrors';
import {
    AppLinkNeedType,
    addLink,
    chooseDataTable,
    getLinkableColumns,
    getMissingColumns,
    getUnsavedColumnNames,
    removeColumn,
    removeLink,
    toLinkNeeds,
    toggleLinkedColumn,
    withChosenColumns,
} from '@/pages/automation/apps/utils/appLinkNeeds';
import {getTableLinkTexts} from '@/pages/automation/apps/utils/appLinkTexts';
import {
    APP_NEED_GROUP_LABELS,
    APP_PROXY_METHODS,
    AppAgentNeedType,
    AppApiCollectionNeedType,
    AppConnectionNeedType,
    AppNeedGroupType,
    AppNeedsType,
    AppTableNeedType,
    AppWorkflowNeedType,
    EMPTY_APP_NEEDS,
    diffAppNeeds,
    getAllowedNeedGroups,
    toAppNeedsInput,
    toColumnKey,
    validateAppNeeds,
} from '@/pages/automation/apps/utils/appNeeds';
import {TABLE_VISITORS_LABEL, getTableVisitorTexts} from '@/pages/automation/apps/utils/appTableVisitorTexts';
import invalidateAppDraftQueries from '@/pages/automation/apps/utils/invalidateAppDraftQueries';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {
    AppDataTableOperation,
    AppKind,
    ColumnType,
    DataTablesQuery,
    WorkspaceAppAgentsQuery,
    useAiAgentsQuery,
    useAppComponentOperationsQuery,
    useAppDraftQuery,
    useAppPreviewQuery,
    useDataTablesQuery,
    useUpdateAppNeedsMutation,
    useWorkspaceAppAgentsQuery,
} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {toVisibleName} from '@/shared/util/visible-text-utils';
import {useQueryClient} from '@tanstack/react-query';
import {PlusIcon, TrashIcon, XIcon} from 'lucide-react';
import {ReactNode, useEffect, useMemo, useRef, useState} from 'react';

const ADD_NEED_LABELS: Record<AppNeedGroupType, string> = {
    agents: 'Add agent',
    apiCollections: 'Add API collection',
    connections: 'Add connection',
    tables: 'Add data table',
    workflows: 'Add workflow',
};

const NEW_NEEDS: {[GroupType in AppNeedGroupType]: AppNeedsType[GroupType][number]} = {
    agents: {key: '', label: null, projectUuid: '', workflowUuid: ''},
    apiCollections: {endpoints: [], key: '', name: ''},
    connections: {
        actionNames: [],
        componentName: '',
        connectionVersion: 1,
        key: '',
        proxyAllowedMethods: [],
        proxyEnabled: false,
        toolNames: [],
    },
    tables: {
        columns: [],
        key: '',
        links: [],
        operations: [],
        ownerColumn: null,
        serverSetValues: [],
        tableName: '',
        writableColumns: [],
    },
    workflows: {inputSchema: null, key: '', outputSchema: null, projectUuid: '', workflowUuid: ''},
};

const toggleValue = (values: string[], value: string, checked: boolean) =>
    checked ? [...values, value] : values.filter((existingValue) => existingValue !== value);

interface CheckboxFieldProps {
    ariaLabel?: string;
    checked: boolean;
    id: string;
    label: string;
    onCheckedChange: (checked: boolean) => void;
}

const CheckboxField = ({ariaLabel, checked, id, label, onCheckedChange}: CheckboxFieldProps) => (
    <div className="flex items-center gap-2">
        <Checkbox
            aria-label={ariaLabel}
            checked={checked}
            id={id}
            onCheckedChange={(nextChecked) => onCheckedChange(nextChecked === true)}
        />

        <Label className="min-w-0 font-normal break-words" htmlFor={id}>
            {label}
        </Label>
    </div>
);

interface NeedFieldsetProps {
    autoFocus: boolean;
    children: ReactNode;
    needKey: string;
    onKeyChange: (key: string) => void;
    onRemove: () => void;
}

const NeedFieldset = ({autoFocus, children, needKey, onKeyChange, onRemove}: NeedFieldsetProps) => (
    <li className="space-y-3 rounded-md border border-stroke-neutral-secondary p-3">
        <div className="flex items-end gap-2">
            <fieldset className="flex-1 space-y-1 border-0 p-0">
                <Label>Key</Label>

                <Input
                    aria-label="Key"
                    autoFocus={autoFocus}
                    onChange={(event) => onKeyChange(event.target.value)}
                    value={needKey}
                />
            </fieldset>

            <Button aria-label="Remove need" icon={<TrashIcon />} onClick={onRemove} size="icon" variant="ghost" />
        </div>

        {children}
    </li>
);

interface NeedEditorProps<NeedType> {
    idPrefix: string;
    need: NeedType;
    onChange: (need: NeedType) => void;
    workspaceId: string;
}

interface LinkNeedEditorProps {
    dataTable?: DataTablesQuery['dataTables'][number];
    dataTables: DataTablesQuery['dataTables'];
    idPrefix: string;
    isStandalone: boolean;
    link: AppLinkNeedType;
    onChange: (link: AppLinkNeedType) => void;
    onUsedChange: (used: boolean) => void;
    tableNeed: AppTableNeedType;
    used: boolean;
}

const LinkNeedEditor = ({
    dataTable,
    dataTables,
    idPrefix,
    isStandalone,
    link,
    onChange,
    onUsedChange,
    tableNeed,
    used,
}: LinkNeedEditorProps) => {
    const columnLink = dataTable?.columns.find((column) => column.name === link.column)?.link;

    const moved = columnLink != null && columnLink.targetDataTableName.toLowerCase() !== link.tableName.toLowerCase();

    const linkedDataTable = moved ? undefined : dataTables.find(({id}) => id === columnLink?.targetDataTableId);

    const linkableColumns = linkedDataTable ? getLinkableColumns(linkedDataTable) : [];

    const visibleColumn = toVisibleName(link.column);

    return (
        <div className="space-y-1">
            <CheckboxField
                ariaLabel={`Use link ${visibleColumn}`}
                checked={used}
                id={`${idPrefix}-use-link-${link.column}`}
                label={`${visibleColumn}: ${toVisibleName(link.tableName)}`}
                onCheckedChange={onUsedChange}
            />

            {used && (
                <div className="space-y-1 pl-6">
                    <div className="flex flex-wrap gap-4">
                        {withChosenColumns(link, linkableColumns).map(({name}) => (
                            <CheckboxField
                                ariaLabel={`Linked ${visibleColumn} ${toVisibleName(name)}`}
                                checked={link.columns.some((column) => column.name === name)}
                                id={`${idPrefix}-link-${link.column}-${name}`}
                                key={name}
                                label={toVisibleName(name)}
                                onCheckedChange={(checked) =>
                                    onChange(
                                        toggleLinkedColumn({
                                            checked,
                                            columnName: name,
                                            displayColumnName: columnLink?.displayColumnName,
                                            link,
                                            linkableColumns,
                                        })
                                    )
                                }
                            />
                        ))}
                    </div>

                    {link.labelColumn && (
                        <p className="text-sm break-words text-content-neutral-secondary">
                            {`Label: ${toVisibleName(link.labelColumn)}`}
                        </p>
                    )}

                    {moved && (
                        <p className="text-sm break-words text-content-warning-primary">
                            {`The column '${visibleColumn}' now links to '${toVisibleName(columnLink.targetDataTableName)}'. Choose the data table again to use it.`}
                        </p>
                    )}

                    <AppLinkTexts texts={getTableLinkTexts({...tableNeed, links: [link]}, [], isStandalone)} />
                </div>
            )}
        </div>
    );
};

interface TableNeedEditorProps extends NeedEditorProps<AppTableNeedType> {
    isStandalone: boolean;
    savedNeed?: AppTableNeedType;
}

const TableNeedEditor = ({idPrefix, isStandalone, need, onChange, savedNeed, workspaceId}: TableNeedEditorProps) => {
    const nextFocusIdRef = useRef<string | undefined>(undefined);

    const {data} = useDataTablesQuery({environmentId: String(DEVELOPMENT_ENVIRONMENT), workspaceId});

    const dataTables = useMemo(() => data?.dataTables ?? [], [data]);

    const dataTableItems = useMemo(
        () => dataTables.map((dataTable) => ({label: dataTable.baseName, value: dataTable.baseName})),
        [dataTables]
    );

    const needDataTable = dataTables.find(
        (dataTable) => dataTable.baseName.toLowerCase() === need.tableName.toLowerCase()
    );

    const links = [
        ...need.links,
        ...(needDataTable ? toLinkNeeds(needDataTable, dataTables) : []).filter(
            (linkNeed) => !need.links.some(({column}) => column === linkNeed.column)
        ),
    ];

    const missingColumns = needDataTable ? getMissingColumns(need, needDataTable) : [];

    const unsavedColumnNames = getUnsavedColumnNames(need, savedNeed);

    const unusableLinkColumns = (needDataTable?.columns ?? []).filter(
        ({name, type}) => type === ColumnType.Link && !links.some(({column}) => column === name)
    );

    const tableGroupId = `${idPrefix}-table`;
    const columnsGroupId = `${idPrefix}-columns`;

    const getAddButtonId = (columnName: string) => `${idPrefix}-add-${toColumnKey(columnName)}`;

    const getWritableId = (columnName: string) => `${idPrefix}-writable-${columnName}`;

    useEffect(() => {
        if (!nextFocusIdRef.current) {
            return;
        }

        const nextFocusElement = [nextFocusIdRef.current, columnsGroupId, tableGroupId]
            .map((id) => document.getElementById(id))
            .find((element) => element !== null);

        nextFocusIdRef.current = undefined;

        nextFocusElement?.focus();
    }, [columnsGroupId, need, tableGroupId]);

    return (
        <>
            <fieldset className="space-y-1 border-0 p-0" id={tableGroupId} tabIndex={-1}>
                <Label>Data table</Label>

                <ComboBox
                    aria-label="Data table"
                    items={dataTableItems}
                    onChange={(item) => {
                        const dataTable = dataTables.find((table) => table.baseName === item?.value);

                        if (dataTable) {
                            onChange(chooseDataTable(need, dataTable, dataTables));
                        }
                    }}
                    value={need.tableName || undefined}
                />
            </fieldset>

            <fieldset className="space-y-1 border-0 p-0">
                <legend className="text-sm font-medium">Operations</legend>

                <div className="flex flex-wrap gap-4">
                    {APP_DATA_TABLE_OPERATIONS.map((operation) => (
                        <CheckboxField
                            checked={need.operations.includes(operation)}
                            id={`${idPrefix}-operation-${operation}`}
                            key={operation}
                            label={APP_DATA_TABLE_OPERATION_LABELS[operation]}
                            onCheckedChange={(checked) =>
                                onChange({
                                    ...need,
                                    operations: APP_DATA_TABLE_OPERATIONS.filter((tableOperation) =>
                                        tableOperation === operation
                                            ? checked
                                            : need.operations.includes(tableOperation)
                                    ),
                                })
                            }
                        />
                    ))}
                </div>
            </fieldset>

            {need.columns.length > 0 && (
                <fieldset className="space-y-1 border-0 p-0" id={columnsGroupId} tabIndex={-1}>
                    <legend className="text-sm font-medium">Columns the app can write</legend>

                    <div className="flex flex-wrap gap-4">
                        {need.columns.map((column) => (
                            <div className="flex min-w-0 items-center gap-1" key={column.name}>
                                <CheckboxField
                                    ariaLabel={`Writable ${column.name}`}
                                    checked={need.writableColumns.includes(column.name)}
                                    id={getWritableId(column.name)}
                                    label={column.name}
                                    onCheckedChange={(checked) =>
                                        onChange({
                                            ...need,
                                            writableColumns: toggleValue(need.writableColumns, column.name, checked),
                                        })
                                    }
                                />

                                {unsavedColumnNames.includes(column.name) && (
                                    <Button
                                        aria-label={`Remove ${toVisibleName(column.name)}`}
                                        icon={<XIcon />}
                                        onClick={() => {
                                            nextFocusIdRef.current = getAddButtonId(column.name);

                                            onChange(removeColumn(need, column.name));
                                        }}
                                        size="iconXs"
                                        variant="ghost"
                                    />
                                )}
                            </div>
                        ))}
                    </div>

                    {need.operations.includes(AppDataTableOperation.Read) && (
                        <p className="text-sm text-content-neutral-secondary">The app can read all of these columns.</p>
                    )}
                </fieldset>
            )}

            {missingColumns.length > 0 && (
                <fieldset className="space-y-1 border-0 p-0">
                    <legend className="text-sm font-medium">Columns the app does not have</legend>

                    <div className="flex flex-wrap gap-2">
                        {missingColumns.map((column) => (
                            <Button
                                icon={<PlusIcon />}
                                id={getAddButtonId(column.name)}
                                key={column.name}
                                label={`Add ${toVisibleName(column.name)}`}
                                onClick={() => {
                                    nextFocusIdRef.current = getWritableId(column.name);

                                    onChange({...need, columns: [...need.columns, column]});
                                }}
                                size="sm"
                                variant="outline"
                            />
                        ))}
                    </div>

                    <p className="text-sm text-content-neutral-secondary">
                        Choosing the data table again adds all of them.
                    </p>
                </fieldset>
            )}

            {links.length > 0 && (
                <fieldset className="space-y-2 border-0 p-0">
                    <legend className="text-sm font-medium">Linked columns</legend>

                    {links.map((link) => (
                        <LinkNeedEditor
                            dataTable={needDataTable}
                            dataTables={dataTables}
                            idPrefix={idPrefix}
                            isStandalone={isStandalone}
                            key={link.column}
                            link={link}
                            onChange={(changedLink) =>
                                onChange({
                                    ...need,
                                    links: need.links.map((currentLink) =>
                                        currentLink === link ? changedLink : currentLink
                                    ),
                                })
                            }
                            onUsedChange={(used) =>
                                onChange(used ? addLink(need, link) : removeLink(need, link.column))
                            }
                            tableNeed={need}
                            used={need.links.includes(link)}
                        />
                    ))}
                </fieldset>
            )}

            {unusableLinkColumns.length > 0 && (
                <p className="text-sm break-words text-content-neutral-secondary">
                    {`Link columns of the data table that an app cannot use: ${unusableLinkColumns.map(({name}) => toVisibleName(name)).join(', ')}`}
                </p>
            )}

            {need.columns.length > 0 && (
                <fieldset className="max-w-sm space-y-1 border-0 p-0">
                    <Label>Owner column</Label>

                    <ComboBox
                        aria-label="Owner column"
                        items={[
                            {label: 'None', value: ''},
                            ...need.columns
                                .filter(({type}) => type !== ColumnType.File && type !== ColumnType.Link)
                                .map((column) => ({label: column.name, value: column.name})),
                        ]}
                        onChange={(item) => onChange({...need, ownerColumn: item?.value || null})}
                        value={need.ownerColumn ?? ''}
                    />
                </fieldset>
            )}

            {need.serverSetValues.length > 0 && (
                <p className="text-sm text-content-neutral-secondary">
                    {`Set by the server: ${need.serverSetValues.map((serverSetValue) => serverSetValue.column).join(', ')}`}
                </p>
            )}

            <AppLinkTexts
                ariaLabel={TABLE_VISITORS_LABEL}
                texts={getTableVisitorTexts({isStandalone, tableNeed: need})}
            />
        </>
    );
};

interface WorkflowNeedEditorProps extends Omit<NeedEditorProps<AppWorkflowNeedType>, 'workspaceId'> {
    workflowItems: AppWorkflowItemI[];
    workflowName: string;
}

const WorkflowNeedEditor = ({need, onChange, workflowItems, workflowName}: WorkflowNeedEditorProps) => {
    const listed = !need.workflowUuid || workflowItems.some(({value}) => value === need.workflowUuid);

    const items = listed
        ? workflowItems
        : [...workflowItems, {label: workflowName, projectUuid: need.projectUuid, value: need.workflowUuid}];

    return (
        <fieldset className="space-y-1 border-0 p-0">
            <Label>Workflow</Label>

            <ComboBox
                aria-label="Workflow"
                items={items}
                onChange={(item) => {
                    if (item) {
                        onChange({
                            ...need,
                            ...(item.value === need.workflowUuid ? {} : {inputSchema: null, outputSchema: null}),
                            projectUuid: item.projectUuid as string,
                            workflowUuid: item.value,
                        });
                    }
                }}
                value={need.workflowUuid || undefined}
            />
        </fieldset>
    );
};

const NO_AGENTS_TEXT = 'There is no agent you can use. Create one under Agents first.';

interface AppAgentItemI {
    [key: string]: string;
    agentLabel: string;
    label: string;
    projectUuid: string;
    value: string;
}

type WorkspaceAgentType = WorkspaceAppAgentsQuery['workspaceAppAgents'][number];

const getAgentName = ({label, projectName}: WorkspaceAgentType) => `${projectName} / ${label}`;

const getCollidingAgentNames = (workspaceAgents: WorkspaceAgentType[]) =>
    new Set(
        workspaceAgents
            .filter((workspaceAgent) =>
                workspaceAgents.some(
                    (otherAgent) =>
                        otherAgent.workflowUuid !== workspaceAgent.workflowUuid &&
                        getAgentName(otherAgent) === getAgentName(workspaceAgent)
                )
            )
            .map(getAgentName)
    );

const describeLastModified = (lastModifiedDate: string) => {
    const date = new Date(lastModifiedDate);

    return `modified at ${date.toLocaleDateString()} ${date.toLocaleTimeString()}`;
};

interface AgentNeedEditorProps {
    agentItems: AppAgentItemI[];
    agentLabel: string;
    loading: boolean;
    need: AppAgentNeedType;
    onChange: (need: AppAgentNeedType) => void;
    onOpen: () => void;
}

const AgentNeedEditor = ({agentItems, agentLabel, loading, need, onChange, onOpen}: AgentNeedEditorProps) => {
    const listed = !need.workflowUuid || agentItems.some(({value}) => value === need.workflowUuid);

    const items = listed
        ? agentItems
        : [
              ...agentItems,
              {
                  agentLabel: need.label ?? '',
                  label: agentLabel,
                  projectUuid: need.projectUuid,
                  value: need.workflowUuid,
              },
          ];

    return (
        <fieldset className="space-y-1 border-0 p-0">
            <Label>Agent</Label>

            <ComboBox
                aria-label="Agent"
                emptyMessage={loading ? 'Loading…' : NO_AGENTS_TEXT}
                items={items}
                onChange={(item) => {
                    if (item) {
                        onChange({
                            ...need,
                            label: item.agentLabel as string,
                            projectUuid: item.projectUuid as string,
                            workflowUuid: item.value,
                        });
                    }
                }}
                onOpen={onOpen}
                value={need.workflowUuid || undefined}
            />
        </fieldset>
    );
};

const ConnectionNeedEditor = ({idPrefix, need, onChange, workspaceId}: NeedEditorProps<AppConnectionNeedType>) => {
    const {data: connections} = useGetWorkspaceConnectionsQuery({
        environmentId: DEVELOPMENT_ENVIRONMENT,
        id: Number(workspaceId),
    });

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({connectionDefinitions: true});

    const componentVersion = Math.max(
        0,
        ...(componentDefinitions ?? [])
            .filter((componentDefinition) => componentDefinition.name === need.componentName)
            .map((componentDefinition) => componentDefinition.version)
    );

    const {data: operationsData} = useAppComponentOperationsQuery(
        {componentName: need.componentName, componentVersion},
        {enabled: !!need.componentName && componentVersion > 0}
    );

    const connectionItems = useMemo(
        () =>
            (connections ?? []).map((connection) => ({
                componentName: connection.componentName,
                connectionVersion: connection.connectionVersion,
                label: `${connection.name} (${connection.componentName})`,
                value: String(connection.id),
            })),
        [connections]
    );

    const selectedConnection = connectionItems.find(
        (item) => item.componentName === need.componentName && item.connectionVersion === need.connectionVersion
    );

    const actionNames = operationsData?.appComponentOperations.actionNames ?? [];
    const toolNames = operationsData?.appComponentOperations.toolNames ?? [];

    return (
        <>
            <fieldset className="space-y-1 border-0 p-0">
                <Label>Connection</Label>

                <ComboBox
                    aria-label="Connection"
                    items={connectionItems}
                    onChange={(item) => {
                        if (item) {
                            onChange({
                                ...need,
                                actionNames: [],
                                componentName: item.componentName as string,
                                connectionVersion: item.connectionVersion as number,
                                toolNames: [],
                            });
                        }
                    }}
                    value={selectedConnection?.value}
                />
            </fieldset>

            {actionNames.length > 0 && (
                <fieldset className="space-y-1 border-0 p-0">
                    <legend className="text-sm font-medium">Actions</legend>

                    <div className="flex flex-wrap gap-4">
                        {actionNames.map((actionName) => (
                            <CheckboxField
                                ariaLabel={`Action ${actionName}`}
                                checked={need.actionNames.includes(actionName)}
                                id={`${idPrefix}-action-${actionName}`}
                                key={actionName}
                                label={actionName}
                                onCheckedChange={(checked) =>
                                    onChange({...need, actionNames: toggleValue(need.actionNames, actionName, checked)})
                                }
                            />
                        ))}
                    </div>
                </fieldset>
            )}

            {toolNames.length > 0 && (
                <fieldset className="space-y-1 border-0 p-0">
                    <legend className="text-sm font-medium">Tools</legend>

                    <div className="flex flex-wrap gap-4">
                        {toolNames.map((toolName) => (
                            <CheckboxField
                                ariaLabel={`Tool ${toolName}`}
                                checked={need.toolNames.includes(toolName)}
                                id={`${idPrefix}-tool-${toolName}`}
                                key={toolName}
                                label={toolName}
                                onCheckedChange={(checked) =>
                                    onChange({...need, toolNames: toggleValue(need.toolNames, toolName, checked)})
                                }
                            />
                        ))}
                    </div>
                </fieldset>
            )}

            <Switch
                checked={need.proxyEnabled}
                label="Let the app call the API of the connection through ByteChef"
                onCheckedChange={(checked) => onChange({...need, proxyEnabled: checked})}
            />

            {need.proxyEnabled && (
                <fieldset className="space-y-1 border-0 p-0">
                    <legend className="text-sm font-medium">Allowed methods</legend>

                    <div className="flex flex-wrap gap-4">
                        {APP_PROXY_METHODS.map((method) => (
                            <CheckboxField
                                ariaLabel={`Method ${method}`}
                                checked={need.proxyAllowedMethods.includes(method)}
                                id={`${idPrefix}-method-${method}`}
                                key={method}
                                label={method}
                                onCheckedChange={(checked) =>
                                    onChange({
                                        ...need,
                                        proxyAllowedMethods: APP_PROXY_METHODS.filter((proxyMethod) =>
                                            proxyMethod === method
                                                ? checked
                                                : need.proxyAllowedMethods.includes(proxyMethod)
                                        ),
                                    })
                                }
                            />
                        ))}
                    </div>
                </fieldset>
            )}
        </>
    );
};

const ApiCollectionNeedEditor = ({
    idPrefix,
    need,
    onChange,
    workspaceId,
}: NeedEditorProps<AppApiCollectionNeedType>) => {
    const {data: apiCollections} = useGetApiCollectionsQuery({
        environmentId: DEVELOPMENT_ENVIRONMENT,
        id: Number(workspaceId),
    });

    const apiCollectionItems = useMemo(
        () => (apiCollections ?? []).map((apiCollection) => ({label: apiCollection.name, value: apiCollection.name})),
        [apiCollections]
    );

    const endpointNames = useMemo(
        () =>
            (apiCollections ?? [])
                .find((apiCollection) => apiCollection.name === need.name)
                ?.endpoints?.flatMap((endpoint) => (endpoint.name ? [endpoint.name] : [])) ?? [],
        [apiCollections, need.name]
    );

    return (
        <>
            <fieldset className="space-y-1 border-0 p-0">
                <Label>API collection</Label>

                <ComboBox
                    aria-label="API collection"
                    items={apiCollectionItems}
                    onChange={(item) => {
                        if (item) {
                            onChange({...need, endpoints: [], name: item.value});
                        }
                    }}
                    value={need.name || undefined}
                />
            </fieldset>

            {endpointNames.length > 0 && (
                <fieldset className="space-y-1 border-0 p-0">
                    <legend className="text-sm font-medium">Endpoints</legend>

                    <div className="flex flex-wrap gap-4">
                        {endpointNames.map((endpointName) => (
                            <CheckboxField
                                ariaLabel={`Endpoint ${endpointName}`}
                                checked={need.endpoints.includes(endpointName)}
                                id={`${idPrefix}-endpoint-${endpointName}`}
                                key={endpointName}
                                label={endpointName}
                                onCheckedChange={(checked) =>
                                    onChange({...need, endpoints: toggleValue(need.endpoints, endpointName, checked)})
                                }
                            />
                        ))}
                    </div>
                </fieldset>
            )}
        </>
    );
};

interface AppNeedsEditorProps {
    app: {id: string; kind: AppKind; projectId: string; workspaceId: string};
}

const AppNeedsEditor = ({app}: AppNeedsEditorProps) => {
    const [addedNeed, setAddedNeed] = useState<{group: AppNeedGroupType; index: number} | undefined>();
    const [agentPickerOpened, setAgentPickerOpened] = useState(false);
    const [editedNeeds, setEditedNeeds] = useState<AppNeedsType | undefined>();
    const [errors, setErrors] = useState<string[]>([]);
    const [editedNeedsSha256, setEditedNeedsSha256] = useState<string | undefined>();
    const [needsChanged, setNeedsChanged] = useState(false);
    const [editedSavedTables, setEditedSavedTables] = useState<(AppTableNeedType | undefined)[] | undefined>();
    const [saved, setSaved] = useState(false);
    const [shownProposalDate, setShownProposalDate] = useState<string | null | undefined>();

    const savedTextRef = useRef<HTMLParagraphElement | null>(null);

    const queryClient = useQueryClient();

    const {data, error, isLoading} = useAppDraftQuery({appId: app.id});

    const {appAgents, failed, getAbilities, loaded} = useAppAgents({appId: app.id, editedAgents: editedNeeds?.agents});

    const {workflowItems, workflowLabel} = useAppWorkflowNames(app.workspaceId, true, appAgents);

    const {data: workspaceAgentsData, isLoading: workspaceAgentsLoading} = useWorkspaceAppAgentsQuery(
        {workspaceId: app.workspaceId},
        {enabled: agentPickerOpened}
    );

    const workspaceAgents = useMemo(() => workspaceAgentsData?.workspaceAppAgents ?? [], [workspaceAgentsData]);

    const collidingAgentNames = useMemo(() => getCollidingAgentNames(workspaceAgents), [workspaceAgents]);

    const {data: aiAgentsData} = useAiAgentsQuery(
        {workspaceId: app.workspaceId},
        {enabled: collidingAgentNames.size > 0}
    );

    const {data: previewData} = useAppPreviewQuery({appId: app.id}, {enabled: saved});

    const proposalDate = data?.appDraft.proposal ? String(data.appDraft.proposal.proposedDate) : null;

    if (data && shownProposalDate === undefined) {
        setShownProposalDate(proposalDate);
    }

    const missingPreviewNeeds = previewData?.appPreview.missingNeeds ?? [];

    const clearEdits = () => {
        setAddedNeed(undefined);
        setEditedNeeds(undefined);
        setEditedNeedsSha256(undefined);
        setEditedSavedTables(undefined);
        setErrors([]);
        setNeedsChanged(false);
    };

    const updateAppNeedsMutation = useUpdateAppNeedsMutation({
        onError: (updateError) => {
            if (isAppNeedsChangedError(updateError)) {
                setNeedsChanged(true);

                void invalidateAppDraftQueries(queryClient);
            }
        },
        onSuccess: () => {
            clearEdits();
            setSaved(true);

            void invalidateAppDraftQueries(queryClient);
        },
    });

    const draftNeeds = data?.appDraft.needs;

    const acceptedNeeds = data?.appDraft.acceptedNeeds;

    const needs = editedNeeds ?? draftNeeds ?? EMPTY_APP_NEEDS;

    const savedTables = editedSavedTables ?? draftNeeds?.tables ?? [];

    const savable = !!editedNeeds || data?.appDraft.needsAccepted === false;

    const isStandalone = app.kind === AppKind.Standalone;

    const savedChanges = useMemo(
        () => (savable ? diffAppNeeds(acceptedNeeds, needs, {isStandalone, workflowLabel}) : []),
        [acceptedNeeds, isStandalone, needs, savable, workflowLabel]
    );

    const allowedGroups = getAllowedNeedGroups(app.kind);

    const agentItems = useMemo<AppAgentItemI[]>(
        () =>
            [
                ...new Map(
                    workspaceAgents.map((workspaceAgent) => {
                        const {label, projectUuid, workflowUuid} = workspaceAgent;

                        const agentName = getAgentName(workspaceAgent);

                        const lastModifiedDate = collidingAgentNames.has(agentName)
                            ? aiAgentsData?.aiAgents?.find((aiAgent) => aiAgent?.projectWorkflowUuid === workflowUuid)
                                  ?.lastModifiedDate
                            : undefined;

                        return [
                            workflowUuid,
                            {
                                agentLabel: label,
                                label: lastModifiedDate
                                    ? `${agentName} (${describeLastModified(lastModifiedDate)})`
                                    : agentName,
                                projectUuid,
                                value: workflowUuid,
                            },
                        ];
                    })
                ).values(),
            ].sort((first, second) => first.label.localeCompare(second.label)),
        [aiAgentsData, collidingAgentNames, workspaceAgents]
    );

    const startEditing = () => {
        setSaved(false);

        if (!editedNeeds) {
            setEditedNeedsSha256(data?.appDraft.needsWithSchemasSha256);
            setNeedsChanged(false);
        }
    };

    const updateNeed = <GroupType extends AppNeedGroupType>(
        group: GroupType,
        index: number,
        need?: AppNeedsType[GroupType][number]
    ) => {
        const groupNeeds = [...needs[group]] as AppNeedsType[GroupType][number][];

        if (need) {
            groupNeeds[index] = need;
        } else {
            groupNeeds.splice(index, 1);
        }

        startEditing();
        setEditedNeeds({...needs, [group]: groupNeeds});
        setEditedSavedTables(
            group === 'tables' && !need ? savedTables.filter((_, tableIndex) => tableIndex !== index) : savedTables
        );
    };

    const addNeed = (group: AppNeedGroupType) => {
        setAddedNeed({group, index: needs[group].length});
        startEditing();
        setEditedNeeds({...needs, [group]: [...needs[group], NEW_NEEDS[group]]});
        setEditedSavedTables(savedTables);
    };

    const saveNeeds = () => {
        const validationErrors = validateAppNeeds(app.kind, needs);

        setErrors(validationErrors);

        if (proposalDate !== null && proposalDate !== shownProposalDate) {
            setNeedsChanged(true);
            setShownProposalDate(proposalDate);

            return;
        }

        if (validationErrors.length === 0) {
            setNeedsChanged(false);

            updateAppNeedsMutation.mutate({
                appId: app.id,
                expectedNeedsSha256: editedNeeds ? editedNeedsSha256 : data?.appDraft.needsWithSchemasSha256,
                needs: toAppNeedsInput(needs),
            });
        }
    };

    const renderNeedEditor = (group: AppNeedGroupType, need: AppNeedsType[AppNeedGroupType][number], index: number) => {
        const idPrefix = `app-need-${group}-${index}`;

        const onChange = (changedNeed: AppNeedsType[AppNeedGroupType][number]) => updateNeed(group, index, changedNeed);

        if (group === 'tables') {
            return (
                <TableNeedEditor
                    idPrefix={idPrefix}
                    isStandalone={isStandalone}
                    need={need as AppTableNeedType}
                    onChange={onChange}
                    savedNeed={savedTables[index]}
                    workspaceId={app.workspaceId}
                />
            );
        }

        if (group === 'workflows') {
            const abilities = getAbilities(need as AppWorkflowNeedType);

            return (
                <>
                    <WorkflowNeedEditor
                        idPrefix={idPrefix}
                        need={need as AppWorkflowNeedType}
                        onChange={onChange}
                        workflowItems={workflowItems}
                        workflowName={workflowLabel(need as AppWorkflowNeedType)}
                    />

                    {abilities && <AppAgentAbilities abilities={abilities} />}
                </>
            );
        }

        if (group === 'agents') {
            const abilities = getAbilities(need as AppAgentNeedType);

            return (
                <>
                    <AgentNeedEditor
                        agentItems={agentItems}
                        agentLabel={workflowLabel(need as AppAgentNeedType)}
                        loading={workspaceAgentsLoading}
                        need={need as AppAgentNeedType}
                        onChange={onChange}
                        onOpen={() => setAgentPickerOpened(true)}
                    />

                    {abilities || failed || loaded || !(need as AppAgentNeedType).workflowUuid ? (
                        <AppAgentAbilities abilities={abilities} failed={failed} />
                    ) : (
                        <p className="text-sm text-content-neutral-secondary">Loading…</p>
                    )}
                </>
            );
        }

        if (group === 'connections') {
            return (
                <ConnectionNeedEditor
                    idPrefix={idPrefix}
                    need={need as AppConnectionNeedType}
                    onChange={onChange}
                    workspaceId={app.workspaceId}
                />
            );
        }

        return (
            <ApiCollectionNeedEditor
                idPrefix={idPrefix}
                need={need as AppApiCollectionNeedType}
                onChange={onChange}
                workspaceId={app.workspaceId}
            />
        );
    };

    useEffect(() => {
        if (saved) {
            savedTextRef.current?.focus();
        }
    }, [saved]);

    useEffect(() => {
        const savedText = savedTextRef.current;

        if (saved && savedText && document.activeElement === savedText) {
            savedText.scrollIntoView({block: 'center'});
        }
    }, [appAgents, data, saved]);

    return (
        <PageLoader errors={[error as Error | null]} loading={isLoading}>
            <div className="flex flex-col gap-6">
                <p className="text-sm text-content-neutral-secondary">
                    Needs say what the app asks of ByteChef. Saving accepts the needs: the preview uses them at once,
                    and the next publish of the project publishes them.
                </p>

                {data && (
                    <AppNeedsProposalNotice
                        appDraft={data.appDraft}
                        onDiscarded={() => {
                            clearEdits();
                            setSaved(false);
                        }}
                        unsavedChanges={!!editedNeeds}
                    />
                )}

                {allowedGroups.map((group) => (
                    <section aria-label={APP_NEED_GROUP_LABELS[group]} className="space-y-2" key={group}>
                        <h2 className="text-sm font-semibold">{`${APP_NEED_GROUP_LABELS[group]} needs`}</h2>

                        {needs[group].length === 0 && <p className="text-sm text-content-neutral-secondary">None.</p>}

                        <ul className="space-y-2">
                            {needs[group].map((need, index) => (
                                <NeedFieldset
                                    autoFocus={addedNeed?.group === group && addedNeed.index === index}
                                    key={index}
                                    needKey={need.key}
                                    onKeyChange={(key) => updateNeed(group, index, {...need, key})}
                                    onRemove={() => updateNeed(group, index)}
                                >
                                    {renderNeedEditor(group, need, index)}
                                </NeedFieldset>
                            ))}
                        </ul>

                        {group === 'agents' && isStandalone && needs.agents.length > 0 && (
                            <p className="text-sm text-content-neutral-secondary">
                                The app shows the chat with its own code. The README of @bytechef/app explains how.
                            </p>
                        )}

                        <Button label={ADD_NEED_LABELS[group]} onClick={() => addNeed(group)} variant="outline" />
                    </section>
                ))}

                {errors.length > 0 && (
                    <ul className="space-y-1 text-sm text-content-destructive" role="alert">
                        {errors.map((message, index) => (
                            <li className="break-words" key={`${index}:${message}`}>
                                {toVisibleName(message)}
                            </li>
                        ))}
                    </ul>
                )}

                {needsChanged && (
                    <div
                        className="space-y-2 rounded-md border border-stroke-destructive-secondary p-3 text-sm"
                        role="alert"
                    >
                        <p>
                            {editedNeeds
                                ? 'The needs changed since you started to edit them, so nothing was saved. Your changes are still here.'
                                : 'The needs changed since they were shown, so nothing was saved. Review them again.'}
                        </p>

                        {editedNeeds && (
                            <Button
                                label="Drop my changes and show the current needs"
                                onClick={clearEdits}
                                variant="outline"
                            />
                        )}
                    </div>
                )}

                {savable && (
                    <section aria-label="What saving accepts" className="space-y-2">
                        <h2 className="text-sm font-semibold">What saving accepts</h2>

                        {savedChanges.length > 0 ? (
                            <AppNeedChangeList changes={savedChanges} />
                        ) : (
                            <p className="text-sm text-content-neutral-secondary">
                                {acceptedNeeds
                                    ? 'The edited needs are the ones accepted now.'
                                    : 'The app needs nothing from ByteChef.'}
                            </p>
                        )}
                    </section>
                )}

                {saved && (
                    <p
                        className="text-sm text-content-neutral-secondary outline-none"
                        ref={savedTextRef}
                        role="status"
                        tabIndex={-1}
                    >
                        The needs are saved and accepted.
                        {missingPreviewNeeds.length > 0 &&
                            ` The preview still misses ${missingPreviewNeeds.map(toVisibleName).join(', ')}. Choose what fills them on the app's Preview tab.`}
                    </p>
                )}

                <div className="flex justify-end gap-2">
                    {editedNeeds && <Button label="Discard changes" onClick={clearEdits} variant="outline" />}

                    <Button
                        disabled={!savable || updateAppNeedsMutation.isPending}
                        label="Save and accept needs"
                        onClick={saveNeeds}
                    />
                </div>
            </div>
        </PageLoader>
    );
};

export default AppNeedsEditor;

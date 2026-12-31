import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogContent,
    type DialogContentSizeType,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Form, FormControl, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import {ClusterElementProvider} from '@/pages/platform/workflow-editor/components/properties/ClusterElementContext';
import Properties from '@/pages/platform/workflow-editor/components/properties/Properties';
import {WorkflowMockProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ConnectionDialog from '@/shared/components/connection/ConnectionDialog';
import {Connection} from '@/shared/middleware/automation/configuration';
import {useClusterElementDefinitionQuery} from '@/shared/middleware/graphql';
import {ComponentOperationType} from '@/shared/middleware/graphql-types';
import {useCreateConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {
    ConnectionKeys,
    useGetConnectionTagsQuery,
    useGetWorkspaceConnectionsQuery,
} from '@/shared/queries/automation/connections.queries';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {useGetTriggerDefinitionQuery} from '@/shared/queries/platform/triggerDefinitions.queries';
import useFormDisplayConditions from '@/shared/queries/platform/useFormDisplayConditions';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {PropertyAllType} from '@/shared/types';
import {PlusIcon} from 'lucide-react';
import {type ReactNode, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useForm} from 'react-hook-form';

import keepEditedValues from './utils/keepEditedValues';

export interface ComponentConfigDialogTargetI {
    clusterElementName: string;
    componentName: string;
    componentVersion: number;
    description?: string | null;
    kind?: 'CLUSTER_ELEMENT' | 'TRIGGER';
    title?: string | null;
}

export interface ComponentConfigDialogInitialValuesI {
    connectionId?: string | null;
    parameters?: Record<string, unknown> | null;
}

export interface ComponentConfigDialogValuesI {
    connectionId: string | null;
    parameters: Record<string, unknown>;
}

interface ComponentConfigPropertiesPropsI {
    connectionId?: number;
    onChange: (parameters: Record<string, unknown>) => void;
    parameters: Record<string, unknown>;
}

interface ComponentConfigDialogPropsI {
    callerOffered?: boolean;
    connectionFilter?: (connection: Connection) => boolean;
    connectionPrefillValue?: string;
    connectionRequired?: boolean;
    onClose: () => void;
    onSubmit: (values: ComponentConfigDialogValuesI) => Promise<void> | void;
    open: boolean;
    pending?: boolean;
    submitLabel?: string;
    picker?: ReactNode;
    excludedPropertyNames?: string[];
    hideFromAi?: boolean;
    renderProperties?: (props: ComponentConfigPropertiesPropsI) => ReactNode;
    target: ComponentConfigDialogTargetI | null;
    title?: string;
    description?: string;
    initialValues?: ComponentConfigDialogInitialValuesI;
    selectionKey?: string;
    size?: DialogContentSizeType;
    workspaceId: number;
}

const ComponentConfigDialog = ({
    callerOffered,
    connectionFilter,
    connectionPrefillValue,
    connectionRequired,
    description,
    excludedPropertyNames,
    hideFromAi,
    initialValues,
    onClose,
    onSubmit,
    open,
    pending,
    picker,
    renderProperties,
    selectionKey,
    size = 'md',
    submitLabel,
    target,
    title,
    workspaceId,
}: ComponentConfigDialogPropsI) => {
    const [activeTab, setActiveTab] = useState<'connection' | 'properties'>('connection');
    const [showCreateConnection, setShowCreateConnection] = useState(false);

    const {
        connections,
        connectionsLoading,
        form,
        handleConnectionCreate,
        handleFormSubmit,
        handleParametersChange,
        properties,
        propertiesLoading,
    } = useComponentConfigForm({
        connectionFilter,
        excludedPropertyNames,
        initialValues,
        onSubmit,
        propertiesEnabled: !renderProperties,
        selectionKey,
        target,
        workspaceId,
    });

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({connectionDefinitions: true});

    const {data: targetComponentDefinition} = useGetComponentDefinitionQuery(
        {
            componentName: target?.componentName ?? '',
            componentVersion: target?.componentVersion ?? 1,
        },
        target != null
    );

    const connectionTagsQueryResult = useGetConnectionTagsQuery();

    const formValues = form.watch();

    const connectionDefined = !targetComponentDefinition || !!targetComponentDefinition.connection;
    const targetComponentTitle = targetComponentDefinition?.title || target?.componentName || 'this component';

    const {displayConditions: formDisplayConditions} = useFormDisplayConditions({
        componentName: target?.componentName,
        componentVersion: target?.componentVersion,
        enabled: target != null && !renderProperties,
        operationName: target?.clusterElementName,
        operationType:
            target?.kind === 'TRIGGER' ? ComponentOperationType.Trigger : ComponentOperationType.ClusterElement,
        parameters: formValues.parameters ?? {},
    });

    const loadingDefinition = propertiesLoading || (connectionDefined && connectionsLoading);

    const submitDisabled =
        pending ||
        target == null ||
        loadingDefinition ||
        ((connectionRequired || connections.length > 1) && !formValues.connectionId);
    const resolvedTitle = title ?? `Configure ${target?.title || target?.clusterElementName || 'tool'}`;
    const resolvedDescription =
        description ??
        target?.description ??
        'Set the connection, if one is needed, and the parameters that stay the same every time.';
    const resolvedSubmitLabel = submitLabel ?? 'Save';
    const submitInProgressLabel = `${resolvedSubmitLabel.replace(/e?$/, '')}ing…`;

    const propertiesPanel = renderProperties ? (
        renderProperties({
            connectionId: formValues.connectionId ? Number(formValues.connectionId) : undefined,
            onChange: handleParametersChange,
            parameters: formValues.parameters ?? {},
        })
    ) : propertiesLoading ? (
        <p className="text-sm text-muted-foreground">Loading properties…</p>
    ) : properties.length > 0 ? (
        <fieldset className="space-y-4 border-0 p-0">
            {target && (
                <ClusterElementProvider
                    value={{
                        callerOffered,
                        clusterElementName: target.clusterElementName,
                        componentName: target.componentName,
                        componentVersion: target.componentVersion,
                        connectionId: formValues.connectionId != null ? Number(formValues.connectionId) : undefined,
                        connectionRequired: targetComponentDefinition?.connectionRequired,
                        inputParameters: (formValues.parameters as Record<string, unknown>) ?? {},
                        mcpComponentId: '',
                    }}
                >
                    <Properties
                        control={form.control}
                        controlPath="parameters"
                        formDisplayConditions={formDisplayConditions}
                        formState={form.formState}
                        hideFromAi={hideFromAi}
                        properties={properties}
                        toolsMode
                    />
                </ClusterElementProvider>
            )}
        </fieldset>
    ) : (
        <p className="text-sm text-muted-foreground">No configurable parameters.</p>
    );

    return (
        <WorkflowMockProvider>
            <Dialog onOpenChange={(nextOpen) => !nextOpen && onClose()} open={open}>
                <DialogContent size={size}>
                    <DialogMain>
                        <DialogHeader description={resolvedDescription} title={resolvedTitle} />

                        <Form {...form}>
                            <form
                                className="flex min-h-0 flex-1 flex-col"
                                onSubmit={form.handleSubmit(handleFormSubmit)}
                            >
                                <DialogBody>
                                    {picker && <fieldset className="mb-4 space-y-4 border-0 p-0">{picker}</fieldset>}

                                    {picker && target == null ? (
                                        <p className="text-sm text-muted-foreground">
                                            Make a selection above to set its connection and properties.
                                        </p>
                                    ) : !connectionDefined ? (
                                        <div className="min-h-0 flex-1 space-y-4 overflow-y-auto pr-1">
                                            {propertiesPanel}
                                        </div>
                                    ) : (
                                        <Tabs
                                            className="flex min-h-0 flex-1 flex-col"
                                            onValueChange={(value) =>
                                                setActiveTab(value as 'connection' | 'properties')
                                            }
                                            value={activeTab}
                                        >
                                            <TabsList className="mb-3 grid w-full grid-cols-2">
                                                <TabsTrigger value="connection">Connection</TabsTrigger>

                                                <TabsTrigger value="properties">Properties</TabsTrigger>
                                            </TabsList>

                                            <TabsContent
                                                className="min-h-0 flex-1 space-y-4 overflow-y-auto pr-1"
                                                value="connection"
                                            >
                                                <FormField
                                                    control={form.control}
                                                    name="connectionId"
                                                    render={({field}) => (
                                                        <FormItem>
                                                            <FormLabel>Connection</FormLabel>

                                                            <div className="flex items-center gap-2">
                                                                <FormControl>
                                                                    <Select
                                                                        disabled={
                                                                            connectionsLoading ||
                                                                            connections.length === 0
                                                                        }
                                                                        onValueChange={field.onChange}
                                                                        value={field.value ?? ''}
                                                                    >
                                                                        <SelectTrigger className="flex-1">
                                                                            <SelectValue
                                                                                placeholder={
                                                                                    connections.length === 0
                                                                                        ? 'No connections available'
                                                                                        : 'Select a connection'
                                                                                }
                                                                            />
                                                                        </SelectTrigger>

                                                                        <SelectContent>
                                                                            {connections.map((connection) => (
                                                                                <SelectItem
                                                                                    key={connection.id}
                                                                                    value={String(connection.id)}
                                                                                >
                                                                                    {connection.name}
                                                                                </SelectItem>
                                                                            ))}
                                                                        </SelectContent>
                                                                    </Select>
                                                                </FormControl>

                                                                {targetComponentDefinition && componentDefinitions && (
                                                                    <Tooltip>
                                                                        <TooltipTrigger asChild>
                                                                            <Button
                                                                                aria-label="Create new connection"
                                                                                icon={<PlusIcon />}
                                                                                onClick={() =>
                                                                                    setShowCreateConnection(true)
                                                                                }
                                                                                size="icon"
                                                                                type="button"
                                                                                variant="outline"
                                                                            />
                                                                        </TooltipTrigger>

                                                                        <TooltipContent>
                                                                            Create new connection
                                                                        </TooltipContent>
                                                                    </Tooltip>
                                                                )}
                                                            </div>

                                                            <FormMessage />

                                                            <p className="text-xs text-muted-foreground">
                                                                {connections.length === 0
                                                                    ? `No ${targetComponentTitle} connections yet. Create one to use it here.`
                                                                    : connections.length === 1
                                                                      ? 'Pre-selected; only one connection available for this component.'
                                                                      : `Pick the ${targetComponentTitle} connection to use.`}
                                                            </p>
                                                        </FormItem>
                                                    )}
                                                />

                                                {showCreateConnection &&
                                                    componentDefinitions &&
                                                    targetComponentDefinition && (
                                                        <ConnectionDialog
                                                            componentDefinition={targetComponentDefinition}
                                                            componentDefinitions={componentDefinitions}
                                                            connectionTagsQueryKey={ConnectionKeys.connectionTags}
                                                            connectionsQueryKey={ConnectionKeys.connections}
                                                            initialPrefillValue={connectionPrefillValue}
                                                            onClose={() => setShowCreateConnection(false)}
                                                            onConnectionCreate={(newId) => {
                                                                handleConnectionCreate(newId);

                                                                setShowCreateConnection(false);
                                                            }}
                                                            useCreateConnectionMutation={useCreateConnectionMutation}
                                                            useGetConnectionTagsQuery={() => connectionTagsQueryResult}
                                                        />
                                                    )}
                                            </TabsContent>

                                            <TabsContent
                                                className="min-h-0 flex-1 space-y-4 overflow-y-auto pr-1"
                                                value="properties"
                                            >
                                                {propertiesPanel}
                                            </TabsContent>
                                        </Tabs>
                                    )}
                                </DialogBody>

                                <DialogFooter>
                                    <Button label="Cancel" onClick={onClose} type="button" variant="outline" />

                                    <Button
                                        disabled={submitDisabled}
                                        label={pending ? submitInProgressLabel : resolvedSubmitLabel}
                                        type="submit"
                                    />
                                </DialogFooter>
                            </form>
                        </Form>
                    </DialogMain>
                </DialogContent>
            </Dialog>
        </WorkflowMockProvider>
    );
};

export default ComponentConfigDialog;

interface UseComponentConfigFormPropsI {
    connectionFilter?: (connection: Connection) => boolean;
    excludedPropertyNames?: string[];
    initialValues?: ComponentConfigDialogInitialValuesI;
    onSubmit: (values: ComponentConfigDialogValuesI) => Promise<void> | void;
    propertiesEnabled: boolean;
    selectionKey?: string;
    target: ComponentConfigDialogTargetI | null;
    workspaceId: number;
}

function resolveDefaultValue(property: PropertyAllType): unknown {
    const propertyRecord = property as unknown as Record<string, unknown>;

    return (
        propertyRecord.defaultValue ??
        propertyRecord.integerDefaultValue ??
        propertyRecord.numberDefaultValue ??
        propertyRecord.booleanDefaultValue ??
        propertyRecord.arrayDefaultValue ??
        propertyRecord.objectDefaultValue ??
        propertyRecord.dateDefaultValue ??
        propertyRecord.dateTimeDefaultValue ??
        propertyRecord.timeDefaultValue
    );
}

function useComponentConfigForm({
    connectionFilter,
    excludedPropertyNames,
    initialValues,
    onSubmit,
    propertiesEnabled,
    selectionKey,
    target,
    workspaceId,
}: UseComponentConfigFormPropsI) {
    const [createdConnection, setCreatedConnection] = useState<{id: string; selectionKey?: string} | null>(null);

    const lastDefaultsRef = useRef<{connectionId?: string; parameters: Record<string, unknown>}>({parameters: {}});
    const lastResetKeyRef = useRef<string | undefined>(undefined);
    const lastTargetKeyRef = useRef<string | null>(null);

    const environmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const isTriggerTarget = target?.kind === 'TRIGGER';

    const {data: clusterElementDefinition, isLoading: clusterElementLoading} = useClusterElementDefinitionQuery(
        {
            clusterElementName: target?.clusterElementName ?? '',
            componentName: target?.componentName ?? '',
            componentVersion: target?.componentVersion ?? 1,
        },
        {enabled: propertiesEnabled && target != null && !isTriggerTarget}
    );

    const {data: triggerDefinition, isLoading: triggerLoading} = useGetTriggerDefinitionQuery(
        {
            componentName: target?.componentName ?? '',
            componentVersion: target?.componentVersion ?? 1,
            triggerName: target?.clusterElementName ?? '',
        },
        propertiesEnabled && target != null && isTriggerTarget
    );

    const propertiesLoading = isTriggerTarget ? triggerLoading : clusterElementLoading;

    const {data: componentConnections, isLoading: connectionsLoading} = useGetWorkspaceConnectionsQuery(
        {
            componentName: target?.componentName ?? '',
            environmentId: environmentId ?? undefined,
            id: workspaceId,
        },
        target != null
    );

    const connections = useMemo(() => {
        if (!connectionFilter) {
            return componentConnections;
        }

        const createdConnectionId =
            createdConnection?.selectionKey === selectionKey ? createdConnection?.id : undefined;

        return componentConnections?.filter(
            (connection) => connectionFilter(connection) || String(connection.id) === createdConnectionId
        );
    }, [componentConnections, connectionFilter, createdConnection, selectionKey]);

    const excludedPropertyNamesKey = (excludedPropertyNames ?? []).join(',');

    const properties = useMemo(() => {
        if (!propertiesEnabled) {
            return [];
        }

        const definedProperties = isTriggerTarget
            ? ((triggerDefinition?.properties ?? []) as unknown as PropertyAllType[])
            : ((clusterElementDefinition?.clusterElementDefinition?.properties ?? []) as unknown as PropertyAllType[]);

        const targetProperties = definedProperties.filter(
            (property) => !property.hidden || resolveDefaultValue(property) != null
        );

        if (!excludedPropertyNamesKey) {
            return targetProperties;
        }

        const excluded = new Set(excludedPropertyNamesKey.split(','));

        return targetProperties.filter((property) => !property.name || !excluded.has(property.name));
    }, [clusterElementDefinition, excludedPropertyNamesKey, isTriggerTarget, propertiesEnabled, triggerDefinition]);

    const defaultParameters = useMemo(() => {
        const seeded: Record<string, unknown> = {};

        for (const property of properties) {
            const resolvedDefault = resolveDefaultValue(property);

            if (property.name && resolvedDefault !== undefined && resolvedDefault !== null) {
                seeded[property.name] = resolvedDefault;
            }
        }

        return seeded;
    }, [properties]);

    const defaultConnectionId = useMemo(() => {
        if (initialValues?.connectionId != null) {
            return initialValues.connectionId;
        }

        if (!connections || connections.length !== 1) {
            return undefined;
        }

        return connections[0]?.id != null ? String(connections[0].id) : undefined;
    }, [connections, initialValues?.connectionId]);

    const mergedDefaultParameters = useMemo(() => {
        const merged = initialValues?.parameters
            ? {...defaultParameters, ...initialValues.parameters}
            : defaultParameters;

        if (!excludedPropertyNamesKey) {
            return merged;
        }

        const excluded = new Set(excludedPropertyNamesKey.split(','));

        return Object.fromEntries(Object.entries(merged).filter(([name]) => !excluded.has(name)));
    }, [defaultParameters, excludedPropertyNamesKey, initialValues?.parameters]);

    const form = useForm<{
        connectionId?: string;
        parameters: Record<string, unknown>;
    }>({
        defaultValues: {
            connectionId: defaultConnectionId,
            parameters: mergedDefaultParameters,
        },
    });

    const targetKey = JSON.stringify([
        target?.kind,
        target?.componentName,
        target?.componentVersion,
        target?.clusterElementName,
        propertiesLoading,
        selectionKey,
    ]);

    const resetKey = JSON.stringify([targetKey, initialValues ?? null]);

    useEffect(() => {
        if (lastResetKeyRef.current === resetKey) {
            return;
        }

        const previousDefaults = lastDefaultsRef.current;
        const isSameTarget = lastTargetKeyRef.current === targetKey;

        lastDefaultsRef.current = {connectionId: defaultConnectionId, parameters: mergedDefaultParameters};
        lastResetKeyRef.current = resetKey;
        lastTargetKeyRef.current = targetKey;

        const {connectionId, parameters} = form.getValues();

        const isConnectionEdited = isSameTarget && !!connectionId && connectionId !== previousDefaults.connectionId;

        form.reset({
            connectionId: isConnectionEdited ? connectionId : defaultConnectionId,
            parameters: isSameTarget
                ? keepEditedValues({
                      currentValues: parameters ?? {},
                      nextDefaults: mergedDefaultParameters,
                      previousDefaults: previousDefaults.parameters,
                  })
                : mergedDefaultParameters,
        });
    }, [defaultConnectionId, form, mergedDefaultParameters, resetKey, targetKey]);

    useEffect(() => {
        if (defaultConnectionId === undefined || form.getValues('connectionId')) {
            return;
        }

        form.setValue('connectionId', defaultConnectionId);
    }, [defaultConnectionId, form]);

    const handleConnectionCreate = (connectionId: number) => {
        setCreatedConnection({id: String(connectionId), selectionKey});

        form.setValue('connectionId', String(connectionId));
    };

    const handleParametersChange = useCallback(
        (parameters: Record<string, unknown>) => form.setValue('parameters', parameters, {shouldDirty: true}),
        [form]
    );

    const sanitize = (record: Record<string, unknown>): Record<string, unknown> =>
        Object.fromEntries(
            Object.entries(record).map(([key, value]) => {
                if (value === '') {
                    return [key, null];
                }

                if (value && typeof value === 'object' && !Array.isArray(value)) {
                    return [key, sanitize(value as Record<string, unknown>)];
                }

                return [key, value];
            })
        );

    const handleFormSubmit = async (values: {connectionId?: string; parameters: Record<string, unknown>}) => {
        if (target == null) {
            return;
        }

        await onSubmit({
            connectionId: values.connectionId ? values.connectionId : null,
            parameters: sanitize(values.parameters ?? {}),
        });
    };

    return {
        connections: connections ?? [],
        connectionsLoading,
        form,
        handleConnectionCreate,
        handleFormSubmit,
        handleParametersChange,
        properties,
        propertiesLoading,
    };
}

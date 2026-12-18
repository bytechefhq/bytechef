import useReloadOnStoredChange from '@/pages/automation/data-syncs/hooks/useReloadOnStoredChange';
import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import {elementKindKey, findElement} from '@/pages/automation/data-syncs/utils/dataSyncElements';
import invalidateDataSyncQueries from '@/pages/automation/data-syncs/utils/invalidateDataSyncQueries';
import {getDataSyncSaveScope} from '@/pages/automation/data-syncs/utils/savePendingDataSyncChanges';
import {updateCachedDataSyncElement} from '@/pages/automation/data-syncs/utils/updateCachedDataSync';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {convertNameToSnakeCase} from '@/pages/platform/cluster-element-editor/utils/clusterElementsUtils';
import useDebouncedSave, {flushPendingSaves} from '@/shared/hooks/useDebouncedSave';
import {
    ClusterElementDefinitionDocument,
    type ClusterElementDefinitionQuery,
    type ClusterElementDefinitionQueryVariables,
    ComponentOperationType,
    DataSync,
    type DataSyncElement,
    DataSyncElementKind,
    useClusterElementDefinitionQuery,
    useSetDataSyncElementMutation,
    useUpdateDataSyncElementMutation,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import useFormDisplayConditions from '@/shared/queries/platform/useFormDisplayConditions';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {PropertyAllType} from '@/shared/types';
import {hashKey, useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useForm} from 'react-hook-form';
import {toast} from 'sonner';

interface UseDataSyncElementStepProps {
    dataSync: Pick<DataSync, 'elements' | 'id'>;
    kind: DataSyncElementKind;
}

interface ElementFormValuesI {
    connectionId: string | null;
    parameters: Record<string, unknown>;
}

type StoredElementType = Pick<DataSyncElement, 'connectionId' | 'parameters'>;

const toFormValues = (element: StoredElementType | undefined): ElementFormValuesI => ({
    connectionId: element?.connectionId != null ? String(element.connectionId) : null,
    parameters: (element?.parameters ?? {}) as Record<string, unknown>,
});

export function defaultParametersOf(properties: PropertyAllType[]): Record<string, unknown> {
    const seeded: Record<string, unknown> = {};

    for (const property of properties) {
        const propertyRecord = property as unknown as Record<string, unknown>;

        const resolvedDefault =
            propertyRecord.defaultValue ??
            propertyRecord.integerDefaultValue ??
            propertyRecord.numberDefaultValue ??
            propertyRecord.booleanDefaultValue ??
            propertyRecord.arrayDefaultValue ??
            propertyRecord.objectDefaultValue;

        if (property.name && resolvedDefault !== undefined && resolvedDefault !== null) {
            seeded[property.name] = resolvedDefault;
        }
    }

    return seeded;
}

function serializeFormValues(
    {connectionId, parameters}: ElementFormValuesI,
    defaultParameters: Record<string, unknown>
): string {
    const filledParameters = Object.entries({...defaultParameters, ...parameters}).filter(
        ([, value]) => value != null && value !== ''
    );

    return hashKey([connectionId, Object.fromEntries(filledParameters)]);
}

export default function useDataSyncElementStep({dataSync, kind}: UseDataSyncElementStepProps) {
    const element = findElement(dataSync, kind);

    const [autoSelectedComponentName, setAutoSelectedComponentName] = useState('');
    const [reloadCount, setReloadCount] = useState(0);
    const [selectedComponentName, setSelectedComponentName] = useState<string>(element?.componentName ?? '');
    const [selectedOperationName, setSelectedOperationName] = useState<string>(element?.operationName ?? '');

    const lastSeededValuesRef = useRef<string>('');
    const operationRequestRef = useRef(0);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const forgetDataSyncSave = useDataSyncSaveStateStore((state) => state.forgetDataSyncSave);
    const replaceDataSyncSave = useDataSyncSaveStateStore((state) => state.replaceDataSyncSave);
    const trackDataSyncSave = useDataSyncSaveStateStore((state) => state.trackDataSyncSave);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const queryClient = useQueryClient();

    const clusterElementTypeKey = convertNameToSnakeCase(elementKindKey(kind));

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        clusterElementDefinitions: true,
    });

    const candidateDefinitions = useMemo(
        () =>
            (componentDefinitions ?? []).filter(
                (definition) => (definition.clusterElementsCount?.[clusterElementTypeKey] ?? 0) > 0
            ),
        [clusterElementTypeKey, componentDefinitions]
    );

    const selectedDefinitionVersion =
        element && element.componentName === selectedComponentName
            ? element.componentVersion
            : (candidateDefinitions.find((definition) => definition.name === selectedComponentName)?.version ?? 1);

    const {data: selectedComponentDefinition} = useGetComponentDefinitionQuery(
        {componentName: selectedComponentName, componentVersion: selectedDefinitionVersion},
        !!selectedComponentName
    );

    const hasConnection = selectedComponentDefinition?.connection !== undefined;

    const connectionRequired = selectedComponentDefinition?.connectionRequired;

    const operations = useMemo(
        () =>
            (selectedComponentDefinition?.clusterElements ?? []).filter(
                (clusterElement) => clusterElement.type === clusterElementTypeKey
            ),
        [clusterElementTypeKey, selectedComponentDefinition?.clusterElements]
    );

    const {data: clusterElementDefinitionData} = useClusterElementDefinitionQuery(
        {
            clusterElementName: selectedOperationName,
            componentName: selectedComponentName,
            componentVersion: selectedDefinitionVersion,
        },
        {enabled: !!selectedComponentName && !!selectedOperationName}
    );

    const properties = useMemo(
        () =>
            (clusterElementDefinitionData?.clusterElementDefinition?.properties ?? []) as unknown as PropertyAllType[],
        [clusterElementDefinitionData]
    );

    const {data: connections} = useGetWorkspaceConnectionsQuery(
        {
            componentName: element?.componentName ?? '',
            environmentId: currentEnvironmentId ?? undefined,
            id: currentWorkspaceId!,
        },
        !!element && currentWorkspaceId != null
    );

    const form = useForm<ElementFormValuesI>({
        defaultValues: toFormValues(element),
    });

    const formValues = form.watch();

    const defaultParameters = useMemo(() => defaultParametersOf(properties), [properties]);

    useReloadOnStoredChange({
        dataSyncId: dataSync.id,
        formValue: serializeFormValues(
            {connectionId: formValues.connectionId, parameters: formValues.parameters ?? {}},
            defaultParameters
        ),
        onReload: () => setReloadCount((count) => count + 1),
        storedValue: serializeFormValues(toFormValues(element), defaultParameters),
        target: kind,
    });

    const {displayConditions: formDisplayConditions} = useFormDisplayConditions({
        componentName: element?.componentName,
        componentVersion: element?.componentVersion,
        enabled: !!element,
        operationName: element?.operationName,
        operationType: ComponentOperationType.ClusterElement,
        parameters: formValues.parameters ?? {},
    });

    const setElementMutation = useSetDataSyncElementMutation({
        onSuccess: () => invalidateDataSyncQueries(queryClient),
        scope: getDataSyncSaveScope(dataSync.id),
    });

    const updateElementMutation = useUpdateDataSyncElementMutation({
        onSettled: () => invalidateDataSyncQueries(queryClient),
        scope: getDataSyncSaveScope(dataSync.id),
    });

    const handleComponentChange = useCallback((componentName: string) => {
        operationRequestRef.current += 1;

        setAutoSelectedComponentName('');
        setSelectedComponentName(componentName);
        setSelectedOperationName('');
    }, []);

    const handleOperationChange = useCallback(
        (operationName: string) => {
            const previousOperationName = selectedOperationName;

            operationRequestRef.current += 1;

            const operationRequest = operationRequestRef.current;

            setSelectedOperationName(operationName);

            const clusterElementDefinitionVariables: ClusterElementDefinitionQueryVariables = {
                clusterElementName: operationName,
                componentName: selectedComponentName,
                componentVersion: selectedDefinitionVersion,
            };

            queryClient
                .fetchQuery({
                    queryFn: fetcher<ClusterElementDefinitionQuery, ClusterElementDefinitionQueryVariables>(
                        ClusterElementDefinitionDocument,
                        clusterElementDefinitionVariables
                    ),
                    queryKey: ['clusterElementDefinition', clusterElementDefinitionVariables],
                })
                .then((definition) => {
                    if (operationRequest !== operationRequestRef.current) {
                        return;
                    }

                    const operationReplaced =
                        element?.componentName !== selectedComponentName ||
                        element?.componentVersion !== selectedDefinitionVersion ||
                        element?.operationName !== operationName;

                    flushPendingSaves();

                    const setElement = () =>
                        setElementMutation.mutateAsync(
                            {
                                input: {
                                    componentName: selectedComponentName,
                                    componentVersion: selectedDefinitionVersion,
                                    connectionId: null,
                                    dataSyncId: dataSync.id,
                                    kind,
                                    operationName,
                                    parameters: defaultParametersOf(
                                        (definition.clusterElementDefinition?.properties ??
                                            []) as unknown as PropertyAllType[]
                                    ),
                                },
                            },
                            {
                                onError: () => {
                                    if (operationRequest === operationRequestRef.current) {
                                        setSelectedOperationName(previousOperationName);
                                    }
                                },
                                onSuccess: (data) => {
                                    form.reset({
                                        connectionId: null,
                                        parameters: (data.setDataSyncElement.parameters ?? {}) as Record<
                                            string,
                                            unknown
                                        >,
                                    });
                                },
                            }
                        );

                    replaceDataSyncSave(dataSync.id, kind, async () => {
                        await setElement();

                        if (operationReplaced) {
                            forgetDataSyncSave(dataSync.id, 'mapping');
                        }
                    });
                })
                .catch(() => {
                    if (operationRequest !== operationRequestRef.current) {
                        return;
                    }

                    setSelectedOperationName(previousOperationName);

                    toast.error('Failed to load the operation schema.');
                });
        },
        [
            dataSync.id,
            element?.componentName,
            element?.componentVersion,
            element?.operationName,
            forgetDataSyncSave,
            form,
            kind,
            queryClient,
            replaceDataSyncSave,
            selectedComponentName,
            selectedDefinitionVersion,
            selectedOperationName,
            setElementMutation,
        ]
    );

    const onlyOperationName = operations.length === 1 ? operations[0].name : undefined;
    const operationSelectVisible =
        operations.length > 1 ||
        (!!onlyOperationName && !selectedOperationName && autoSelectedComponentName === selectedComponentName);

    const handleConnectionChange = useCallback(
        (connectionId: string | null) => {
            form.setValue('connectionId', connectionId, {shouldDirty: true});
        },
        [form]
    );

    const candidateValuesToSave = element
        ? {
              connectionId: formValues.connectionId,
              id: element.id,
              parameters: formValues.parameters ?? {},
          }
        : null;

    useDebouncedSave(candidateValuesToSave, (values) => {
        const serializedValues = JSON.stringify(values);

        if (!values || serializedValues === lastSeededValuesRef.current) {
            return;
        }

        lastSeededValuesRef.current = serializedValues;

        updateCachedDataSyncElement(queryClient, dataSync.id, values.id, {
            connectionId: values.connectionId,
            parameters: values.parameters,
        });

        trackDataSyncSave(dataSync.id, kind, () => updateElementMutation.mutateAsync({input: values}));
    });

    const seedForm = (storedElement: DataSyncElement) => {
        const {connectionId, parameters} = toFormValues(storedElement);

        form.reset({connectionId, parameters});

        lastSeededValuesRef.current = JSON.stringify({connectionId, id: storedElement.id, parameters});
    };

    useEffect(() => {
        if (!element) {
            setSelectedComponentName('');
            setSelectedOperationName('');

            form.reset({connectionId: null, parameters: {}});

            lastSeededValuesRef.current = '';

            return;
        }

        setSelectedComponentName(element.componentName);
        setSelectedOperationName(element.operationName);

        seedForm(element);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [element?.id, element?.componentName, element?.operationName]);

    useEffect(() => {
        if (element && reloadCount > 0) {
            seedForm(element);
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [reloadCount]);

    useEffect(() => {
        if (!onlyOperationName || selectedOperationName || autoSelectedComponentName === selectedComponentName) {
            return;
        }

        setAutoSelectedComponentName(selectedComponentName);

        handleOperationChange(onlyOperationName);
    }, [
        autoSelectedComponentName,
        handleOperationChange,
        onlyOperationName,
        selectedComponentName,
        selectedOperationName,
    ]);

    return {
        candidateDefinitions,
        connectionRequired,
        connections: connections ?? [],
        element,
        form,
        formDisplayConditions,
        handleComponentChange,
        handleConnectionChange,
        handleOperationChange,
        hasConnection,
        operationSelectVisible,
        operations,
        properties,
        selectedComponentName,
        selectedOperationName,
    };
}

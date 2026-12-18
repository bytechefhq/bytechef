import useReloadOnStoredChange from '@/pages/automation/data-syncs/hooks/useReloadOnStoredChange';
import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import {
    DATA_SYNC_TASK_NODE_NAME,
    PROCESSOR_COMPONENT_NAME,
    PROCESSOR_COMPONENT_VERSION,
    PROCESSOR_OPERATION_NAME,
    elementNodeName,
    findElement,
} from '@/pages/automation/data-syncs/utils/dataSyncElements';
import invalidateDataSyncQueries from '@/pages/automation/data-syncs/utils/invalidateDataSyncQueries';
import {getDataSyncSaveScope} from '@/pages/automation/data-syncs/utils/savePendingDataSyncChanges';
import {updateCachedDataSyncElement} from '@/pages/automation/data-syncs/utils/updateCachedDataSync';
import useDebouncedSave from '@/shared/hooks/useDebouncedSave';
import {
    DataSync,
    DataSyncElementKind,
    useSetDataSyncElementMutation,
    useUpdateDataSyncElementMutation,
} from '@/shared/middleware/graphql';
import {WorkflowNodeOptionApi} from '@/shared/middleware/platform/configuration';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {hashKey, useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {toast} from 'sonner';

export interface FieldMappingI {
    defaultValue?: string;
    destinationField: string;
    sourceField: string;
}

interface FieldOptionI {
    label: string;
    value: string;
}

function toFieldMappings(parameters: unknown): FieldMappingI[] {
    const {mappings} = (parameters ?? {}) as {mappings?: Partial<FieldMappingI>[]};

    return (mappings ?? []).map((mapping) => ({
        ...(mapping.defaultValue == null ? {} : {defaultValue: mapping.defaultValue}),
        destinationField: mapping.destinationField ?? '',
        sourceField: mapping.sourceField ?? '',
    }));
}

const isCompleteMapping = (mapping: FieldMappingI) => !!mapping.sourceField && !!mapping.destinationField;

const serializeMappings = (parameters: unknown) =>
    JSON.stringify(toFieldMappings(parameters).filter(isCompleteMapping));

interface UseDataSyncMappingProps {
    dataSync: Pick<DataSync, 'draftWorkflowId' | 'elements' | 'id'>;
}

export default function useDataSyncMapping({dataSync}: UseDataSyncMappingProps) {
    const processor = findElement(dataSync, DataSyncElementKind.Processor);

    const [mappings, setMappings] = useState<FieldMappingI[]>(() => toFieldMappings(processor?.parameters));
    const [processorCreationFailed, setProcessorCreationFailed] = useState(false);
    const [sourceOptions, setSourceOptions] = useState<FieldOptionI[]>([]);
    const [destinationOptions, setDestinationOptions] = useState<FieldOptionI[]>([]);
    const [autoMapping, setAutoMapping] = useState(false);
    const [optionsLoading, setOptionsLoading] = useState(!!processor);
    const [optionsLoadFailed, setOptionsLoadFailed] = useState(false);

    const processorCreationRequestedRef = useRef(false);
    const lastProcessorIdRef = useRef(processor?.id);
    const reloadedMappingsRef = useRef<string | null>(null);

    if (processor?.id !== lastProcessorIdRef.current) {
        lastProcessorIdRef.current = processor?.id;

        setMappings(toFieldMappings(processor?.parameters));

        if (processor) {
            setOptionsLoading(true);
        } else {
            processorCreationRequestedRef.current = false;
        }
    }

    const storedMappings = serializeMappings(processor?.parameters);

    useReloadOnStoredChange({
        dataSyncId: dataSync.id,
        formValue: serializeMappings({mappings}),
        onReload: () => {
            setMappings((current) => [
                ...toFieldMappings(processor?.parameters).filter(isCompleteMapping),
                ...current.filter((mapping) => !isCompleteMapping(mapping)),
            ]);

            reloadedMappingsRef.current = storedMappings;
        },
        storedValue: storedMappings,
        target: 'mapping',
    });

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const queryClient = useQueryClient();
    const trackDataSyncSave = useDataSyncSaveStateStore((state) => state.trackDataSyncSave);

    const source = findElement(dataSync, DataSyncElementKind.Source);
    const destination = findElement(dataSync, DataSyncElementKind.Destination);

    const hasSourceAndDestination = !!source && !!destination;

    const storedSides = hashKey([source, destination]);

    const setElementMutation = useSetDataSyncElementMutation({
        onSuccess: () => invalidateDataSyncQueries(queryClient),
        scope: getDataSyncSaveScope(dataSync.id),
    });

    const updateElementMutation = useUpdateDataSyncElementMutation({
        onSettled: () => invalidateDataSyncQueries(queryClient),
        scope: getDataSyncSaveScope(dataSync.id),
    });

    const loadOptions = useCallback(
        async (propertyName: string): Promise<FieldOptionI[]> => {
            const options = await new WorkflowNodeOptionApi().getClusterElementNodeOptions({
                clusterElementType: 'PROCESSOR',
                clusterElementWorkflowNodeName: elementNodeName(DataSyncElementKind.Processor),
                environmentId: currentEnvironmentId,
                id: dataSync.draftWorkflowId,
                propertyName,
                workflowNodeName: DATA_SYNC_TASK_NODE_NAME,
            });

            return options
                .filter((option) => option.value != null && option.value !== '')
                .map((option) => ({label: String(option.label ?? option.value), value: String(option.value)}));
        },
        [currentEnvironmentId, dataSync.draftWorkflowId]
    );

    const handleAutoMap = useCallback(async () => {
        setAutoMapping(true);

        try {
            const [sourceFields, destinationFields] = await Promise.all([
                loadOptions('mappings[0].sourceField'),
                loadOptions('mappings[0].destinationField'),
            ]);

            const destinationValues = new Set(destinationFields.map((option) => option.value));

            const matched = sourceFields
                .filter((option) => destinationValues.has(option.value))
                .map((option) => ({destinationField: option.value, sourceField: option.value}));

            if (matched.length === 0) {
                toast.info('No matching fields found between source and destination');

                return;
            }

            setMappings((current) =>
                matched.map(
                    (match) =>
                        current.find(
                            (mapping) =>
                                mapping.sourceField === match.sourceField &&
                                mapping.destinationField === match.destinationField
                        ) ?? match
                )
            );
        } catch {
            toast.error('Auto-map failed');
        } finally {
            setAutoMapping(false);
        }
    }, [loadOptions]);

    const handleAddMapping = useCallback(
        () => setMappings((current) => [...current, {destinationField: '', sourceField: ''}]),
        []
    );

    const handleRemoveMapping = useCallback(
        (index: number) => setMappings((current) => current.filter((_, mappingIndex) => mappingIndex !== index)),
        []
    );

    const handleMappingChange = useCallback(
        (index: number, patch: Partial<FieldMappingI>) =>
            setMappings((current) =>
                current.map((mapping, mappingIndex) => (mappingIndex === index ? {...mapping, ...patch} : mapping))
            ),
        []
    );

    const valuesToSave = useMemo(
        () =>
            processor
                ? {
                      connectionId: null,
                      id: processor.id,
                      parameters: {
                          mappings: mappings.filter(isCompleteMapping),
                      },
                  }
                : null,
        [mappings, processor]
    );

    useDebouncedSave(valuesToSave, (values) => {
        if (values) {
            if (serializeMappings(values.parameters) === reloadedMappingsRef.current) {
                return;
            }

            reloadedMappingsRef.current = null;

            updateCachedDataSyncElement(queryClient, dataSync.id, values.id, {
                connectionId: values.connectionId,
                parameters: values.parameters,
            });

            trackDataSyncSave(dataSync.id, 'mapping', () => updateElementMutation.mutateAsync({input: values}));
        }
    });

    const {mutate: setElement} = setElementMutation;

    const createProcessor = useCallback(() => {
        processorCreationRequestedRef.current = true;

        setProcessorCreationFailed(false);

        setElement(
            {
                input: {
                    componentName: PROCESSOR_COMPONENT_NAME,
                    componentVersion: PROCESSOR_COMPONENT_VERSION,
                    connectionId: null,
                    dataSyncId: dataSync.id,
                    kind: DataSyncElementKind.Processor,
                    operationName: PROCESSOR_OPERATION_NAME,
                    parameters: {mappings: []},
                },
            },
            {
                onError: () => setProcessorCreationFailed(true),
            }
        );
    }, [dataSync.id, setElement]);

    useEffect(() => {
        if (processor || !hasSourceAndDestination || processorCreationRequestedRef.current) {
            return;
        }

        createProcessor();
    }, [createProcessor, hasSourceAndDestination, processor]);

    useEffect(() => {
        if (!processor) {
            return;
        }

        let cancelled = false;

        setOptionsLoading(true);
        setOptionsLoadFailed(false);

        Promise.all([loadOptions('mappings[0].sourceField'), loadOptions('mappings[0].destinationField')])
            .then(([sourceFields, destinationFields]) => {
                if (!cancelled) {
                    setSourceOptions(sourceFields);
                    setDestinationOptions(destinationFields);
                }
            })
            .catch(() => {
                if (!cancelled) {
                    setOptionsLoadFailed(true);

                    toast.error('Could not load the source and destination fields');
                }
            })
            .finally(() => {
                if (!cancelled) {
                    setOptionsLoading(false);
                }
            });

        return () => {
            cancelled = true;
        };
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [loadOptions, processor?.id, storedSides]);

    return {
        autoMapping,
        createProcessor,
        destinationOptions,
        handleAddMapping,
        handleAutoMap,
        handleMappingChange,
        handleRemoveMapping,
        hasSourceAndDestination,
        mappings,
        optionsLoadFailed,
        optionsLoading,
        processor,
        processorCreationFailed,
        sourceOptions,
    };
}

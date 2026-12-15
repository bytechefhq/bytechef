import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Label} from '@/components/ui/label';
import {RadioGroup, RadioGroupItem} from '@/components/ui/radio-group';
import AgentScheduleFrequencyFields from '@/pages/automation/agents/components/detail/AgentScheduleFrequencyFields';
import {
    AgentScheduleCadenceI,
    SCHEDULE_FREQUENCY_KINDS,
    SCHEDULE_FREQUENCY_LABELS,
    ScheduleFrequencyKindType,
    fromCadenceParameters,
    toCadenceParameters,
    toCronExpression,
    validateAgentScheduleCadence,
} from '@/pages/automation/agents/utils/agentScheduleCron';
import useReloadOnStoredChange from '@/pages/automation/data-syncs/hooks/useReloadOnStoredChange';
import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import invalidateDataSyncQueries from '@/pages/automation/data-syncs/utils/invalidateDataSyncQueries';
import {getDataSyncSaveScope} from '@/pages/automation/data-syncs/utils/savePendingDataSyncChanges';
import updateCachedDataSync from '@/pages/automation/data-syncs/utils/updateCachedDataSync';
import useDebouncedSave from '@/shared/hooks/useDebouncedSave';
import {DataSync, DataSyncTriggerType, useUpdateDataSyncTriggerMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useMemo, useRef, useState} from 'react';

interface DataSyncTriggerStepProps {
    dataSync: Pick<DataSync, 'id' | 'triggerParameters' | 'triggerType'>;
}

const DEFAULT_CADENCE: AgentScheduleCadenceI = {frequencyKind: 'DAILY', timeOfDay: '09:00'};

const DEFAULT_TIMEZONE = 'UTC';

const toScheduleParameters = (cadence: AgentScheduleCadenceI, timezone: string) => ({
    ...toCadenceParameters(cadence),
    expression: toCronExpression(cadence),
    timezone,
});

const serializeTrigger = (triggerType: DataSyncTriggerType, parameters: Record<string, unknown>) =>
    triggerType === DataSyncTriggerType.Schedule
        ? JSON.stringify({
              cadence: fromCadenceParameters(parameters),
              timezone: String(parameters.timezone ?? DEFAULT_TIMEZONE),
              triggerType,
          })
        : JSON.stringify({triggerType});

export default function DataSyncTriggerStep({dataSync}: DataSyncTriggerStepProps) {
    const storedParameters = (dataSync.triggerParameters ?? {}) as Record<string, unknown>;

    const [cadence, setCadence] = useState<AgentScheduleCadenceI>(
        dataSync.triggerType === DataSyncTriggerType.Schedule
            ? fromCadenceParameters(storedParameters)
            : DEFAULT_CADENCE
    );
    const [timezone, setTimezone] = useState<string>(String(storedParameters.timezone ?? DEFAULT_TIMEZONE));
    const [triggerType, setTriggerType] = useState<DataSyncTriggerType>(dataSync.triggerType);

    const lastImmediateWriteRef = useRef<string>('');

    useReloadOnStoredChange({
        dataSyncId: dataSync.id,
        formValue: serializeTrigger(triggerType, {...toCadenceParameters(cadence), timezone}),
        onReload: () => {
            setTriggerType(dataSync.triggerType);

            if (dataSync.triggerType !== DataSyncTriggerType.Schedule) {
                return;
            }

            const storedCadence = fromCadenceParameters(storedParameters);
            const storedTimezone = String(storedParameters.timezone ?? DEFAULT_TIMEZONE);

            setCadence(storedCadence);
            setTimezone(storedTimezone);

            lastImmediateWriteRef.current = JSON.stringify(toScheduleParameters(storedCadence, storedTimezone));
        },
        storedValue: serializeTrigger(dataSync.triggerType, storedParameters),
        target: 'trigger',
    });

    const setDataSyncSaveTargetInvalid = useDataSyncSaveStateStore((state) => state.setDataSyncSaveTargetInvalid);
    const trackDataSyncSave = useDataSyncSaveStateStore((state) => state.trackDataSyncSave);

    const queryClient = useQueryClient();

    const updateTriggerMutation = useUpdateDataSyncTriggerMutation({
        onSettled: () => invalidateDataSyncQueries(queryClient),
        scope: getDataSyncSaveScope(dataSync.id),
    });

    const saveTrigger = (nextTriggerType: DataSyncTriggerType, triggerParameters: Record<string, unknown> | null) => {
        updateCachedDataSync(queryClient, dataSync.id, (cachedDataSync) => ({
            ...cachedDataSync,
            triggerParameters,
            triggerType: nextTriggerType,
        }));

        trackDataSyncSave(dataSync.id, 'trigger', () =>
            updateTriggerMutation.mutateAsync({
                input: {id: dataSync.id, triggerParameters, triggerType: nextTriggerType},
            })
        );
    };

    const timezones = useMemo(
        () => Array.from(new Set([DEFAULT_TIMEZONE, timezone, ...Intl.supportedValuesOf('timeZone')])),
        [timezone]
    );

    const cadenceErrors = useMemo(() => validateAgentScheduleCadence(cadence), [cadence]);

    const candidateScheduleToSave = useMemo(() => {
        if (triggerType !== DataSyncTriggerType.Schedule || Object.keys(cadenceErrors).length > 0) {
            return null;
        }

        return toScheduleParameters(cadence, timezone);
    }, [cadence, cadenceErrors, timezone, triggerType]);

    useDebouncedSave(candidateScheduleToSave, (triggerParameters) => {
        const serializedTriggerParameters = JSON.stringify(triggerParameters);

        if (!triggerParameters || serializedTriggerParameters === lastImmediateWriteRef.current) {
            return;
        }

        lastImmediateWriteRef.current = serializedTriggerParameters;

        saveTrigger(DataSyncTriggerType.Schedule, triggerParameters);
    });

    const handleTriggerTypeChange = (value: string) => {
        const nextTriggerType = value as DataSyncTriggerType;

        setTriggerType(nextTriggerType);

        if (nextTriggerType === DataSyncTriggerType.Manual) {
            saveTrigger(DataSyncTriggerType.Manual, null);

            return;
        }

        if (Object.keys(cadenceErrors).length > 0) {
            return;
        }

        const scheduleParameters = toScheduleParameters(cadence, timezone);

        lastImmediateWriteRef.current = JSON.stringify(scheduleParameters);

        saveTrigger(DataSyncTriggerType.Schedule, scheduleParameters);
    };

    const scheduleInvalid = triggerType === DataSyncTriggerType.Schedule && Object.keys(cadenceErrors).length > 0;

    useEffect(() => {
        setDataSyncSaveTargetInvalid(dataSync.id, 'trigger', scheduleInvalid);
    }, [dataSync.id, scheduleInvalid, setDataSyncSaveTargetInvalid]);

    return (
        <div className="space-y-6 py-4">
            <div>
                <h2 className="text-lg font-semibold">Trigger</h2>

                <p className="mt-1 text-sm text-muted-foreground">
                    Run the sync on demand from its deployment, or on a schedule.
                </p>
            </div>

            <RadioGroup onValueChange={handleTriggerTypeChange} value={triggerType}>
                <div className="flex items-center gap-2">
                    <RadioGroupItem id="data-sync-trigger-manual" value={DataSyncTriggerType.Manual} />

                    <Label htmlFor="data-sync-trigger-manual">Manual</Label>
                </div>

                <div className="flex items-center gap-2">
                    <RadioGroupItem id="data-sync-trigger-schedule" value={DataSyncTriggerType.Schedule} />

                    <Label htmlFor="data-sync-trigger-schedule">Scheduled</Label>
                </div>
            </RadioGroup>

            {triggerType === DataSyncTriggerType.Schedule && (
                <fieldset className="space-y-4 border-0 p-0">
                    <div className="flex flex-col gap-2">
                        <Label htmlFor="data-sync-frequency">Frequency</Label>

                        <Select
                            onValueChange={(value) =>
                                setCadence({frequencyKind: value as ScheduleFrequencyKindType, timeOfDay: '09:00'})
                            }
                            value={cadence.frequencyKind}
                        >
                            <SelectTrigger id="data-sync-frequency">
                                <SelectValue />
                            </SelectTrigger>

                            <SelectContent>
                                {SCHEDULE_FREQUENCY_KINDS.map((kind) => (
                                    <SelectItem key={kind} value={kind}>
                                        {SCHEDULE_FREQUENCY_LABELS[kind]}
                                    </SelectItem>
                                ))}
                            </SelectContent>
                        </Select>
                    </div>

                    <AgentScheduleFrequencyFields cadence={cadence} errors={cadenceErrors} onChange={setCadence} />

                    <div className="flex flex-col gap-2">
                        <Label htmlFor="data-sync-timezone">Timezone</Label>

                        <Select onValueChange={setTimezone} value={timezone}>
                            <SelectTrigger id="data-sync-timezone">
                                <SelectValue placeholder="Choose a timezone…" />
                            </SelectTrigger>

                            <SelectContent>
                                {timezones.map((zone) => (
                                    <SelectItem key={zone} value={zone}>
                                        {zone}
                                    </SelectItem>
                                ))}
                            </SelectContent>
                        </Select>
                    </div>
                </fieldset>
            )}
        </div>
    );
}

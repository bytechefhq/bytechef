import useDataSyncElementSummary, {SummaryRowI} from '@/pages/automation/data-syncs/hooks/useDataSyncElementSummary';
import {findElement} from '@/pages/automation/data-syncs/utils/dataSyncElements';
import {describeTrigger} from '@/pages/automation/data-syncs/utils/dataSyncTrigger';
import {DataSync, type DataSyncElement, DataSyncElementKind, DataSyncTriggerType} from '@/shared/middleware/graphql';
import {ReactNode, useMemo} from 'react';

interface DataSyncSummaryStepProps {
    dataSync: DataSync;
}

interface SummarySectionProps {
    children: ReactNode;
    title: string;
}

interface SummaryRowsProps {
    rows: SummaryRowI[];
}

interface ElementSummaryProps {
    element: DataSyncElement;
}

const NotConfigured = () => <p className="text-sm text-muted-foreground">Not configured yet.</p>;

const SummarySection = ({children, title}: SummarySectionProps) => (
    <section aria-label={title} className="space-y-3 rounded-md border border-stroke-neutral-secondary p-4">
        <h3 className="text-sm font-semibold">{title}</h3>

        {children}
    </section>
);

const SummaryRows = ({rows}: SummaryRowsProps) => (
    <dl className="grid grid-cols-[minmax(0,1fr)_minmax(0,3fr)] gap-x-4 gap-y-2 text-sm">
        {rows.map(({label, value}, index) => (
            <div className="contents" key={`${label}_${index}`}>
                <dt className="text-muted-foreground">{label}</dt>

                <dd className="break-words">{value}</dd>
            </div>
        ))}
    </dl>
);

const ElementSummary = ({element}: ElementSummaryProps) => {
    const rows = useDataSyncElementSummary(element);

    return <SummaryRows rows={rows} />;
};

export default function DataSyncSummaryStep({dataSync}: DataSyncSummaryStepProps) {
    const destination = findElement(dataSync, DataSyncElementKind.Destination);
    const processor = findElement(dataSync, DataSyncElementKind.Processor);
    const source = findElement(dataSync, DataSyncElementKind.Source);

    const mappings = useMemo(() => {
        const {mappings: storedMappings} = (processor?.parameters ?? {}) as {
            mappings?: {destinationField?: string; sourceField?: string}[];
        };

        return (storedMappings ?? []).filter(({destinationField, sourceField}) => destinationField && sourceField);
    }, [processor]);

    const triggerRows = useMemo(() => {
        const triggerParameters = (dataSync.triggerParameters ?? {}) as Record<string, unknown>;

        const rows: SummaryRowI[] = [{label: 'Runs', value: describeTrigger(dataSync.triggerType, triggerParameters)}];

        if (dataSync.triggerType === DataSyncTriggerType.Schedule) {
            rows.push({label: 'Timezone', value: String(triggerParameters.timezone ?? 'UTC')});
        }

        return rows;
    }, [dataSync.triggerParameters, dataSync.triggerType]);

    return (
        <div className="space-y-6 py-4">
            <div>
                <h2 className="text-lg font-semibold">Summary</h2>

                <p className="mt-1 text-sm text-muted-foreground">
                    How this sync is configured. Select a step above to change it.
                </p>
            </div>

            <SummarySection title="Trigger">
                <SummaryRows rows={triggerRows} />
            </SummarySection>

            <SummarySection title="Source">
                {source ? <ElementSummary element={source} key={source.id} /> : <NotConfigured />}
            </SummarySection>

            <SummarySection title="Destination">
                {destination ? <ElementSummary element={destination} key={destination.id} /> : <NotConfigured />}
            </SummarySection>

            <SummarySection title="Mapping">
                {!processor && <NotConfigured />}

                {processor && mappings.length === 0 && (
                    <p className="text-sm text-muted-foreground">
                        No fields mapped: all source fields are copied as they are.
                    </p>
                )}

                {mappings.length > 0 && (
                    <ul className="space-y-2 text-sm">
                        {mappings.map(({destinationField, sourceField}, index) => (
                            <li className="break-words" key={index}>
                                {sourceField}

                                <span className="text-muted-foreground"> to </span>

                                {destinationField}
                            </li>
                        ))}
                    </ul>
                )}
            </SummarySection>
        </div>
    );
}

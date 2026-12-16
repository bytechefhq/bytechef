import {
    DataSyncTestResultI,
    describeTestResult,
    formatTestDuration,
} from '@/pages/automation/data-syncs/utils/getDataSyncTestResult';
import {AlertCircleIcon, CheckCircle2Icon} from 'lucide-react';

interface DataSyncTestResultProps {
    result: DataSyncTestResultI;
}

export default function DataSyncTestResult({result}: DataSyncTestResultProps) {
    const {durationMs, startedAt, status} = result;

    const completed = status === 'COMPLETED';

    return (
        <section
            aria-label="Test result"
            className="space-y-4 rounded-md border border-stroke-neutral-secondary p-4 text-sm"
        >
            <div className="flex items-start gap-3">
                {completed ? (
                    <CheckCircle2Icon className="size-5 shrink-0 text-content-success-primary" />
                ) : (
                    <AlertCircleIcon className="size-5 shrink-0 text-destructive" />
                )}

                <div>
                    <p className="font-semibold">{completed ? 'Sync completed' : "Sync didn't finish"}</p>

                    <p className="mt-1 text-muted-foreground">{describeTestResult(result)}</p>
                </div>
            </div>

            <dl className="grid grid-cols-[max-content_minmax(0,1fr)] gap-x-6 gap-y-2 pl-8">
                {startedAt && (
                    <>
                        <dt className="text-muted-foreground">Last tested</dt>

                        <dd>{startedAt.toLocaleString(undefined, {dateStyle: 'medium', timeStyle: 'short'})}</dd>
                    </>
                )}

                {durationMs != null && (
                    <>
                        <dt className="text-muted-foreground">Duration</dt>

                        <dd>{formatTestDuration(durationMs)}</dd>
                    </>
                )}
            </dl>
        </section>
    );
}

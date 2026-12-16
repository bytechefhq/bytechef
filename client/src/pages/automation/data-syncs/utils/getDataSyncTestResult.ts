export interface DataSyncTestResultI {
    durationMs?: number;
    recordsRead?: number;
    recordsWritten?: number;
    startedAt?: Date;
    status: string;
}

const ZONE_SUFFIX = /(Z|[+-]\d{2}:?\d{2})$/;

function toServerDate(value: unknown): Date | undefined {
    if (typeof value !== 'string') {
        return undefined;
    }

    const date = new Date(ZONE_SUFFIX.test(value) ? value : `${value}Z`);

    return Number.isNaN(date.getTime()) ? undefined : date;
}

const toCount = (value: unknown) => (value == null || Number.isNaN(Number(value)) ? undefined : Number(value));

export function getDataSyncTestResult(sampleOutput: unknown): DataSyncTestResultI | undefined {
    const {endTime, recordsRead, recordsWritten, startTime, status} = (sampleOutput ?? {}) as Record<string, unknown>;

    if (typeof status !== 'string') {
        return undefined;
    }

    const endedAt = toServerDate(endTime);
    const startedAt = toServerDate(startTime);

    return {
        durationMs: endedAt && startedAt ? endedAt.getTime() - startedAt.getTime() : undefined,
        recordsRead: toCount(recordsRead),
        recordsWritten: toCount(recordsWritten),
        startedAt,
        status,
    };
}

export function describeTestResult({recordsRead, recordsWritten, status}: DataSyncTestResultI): string {
    if (status !== 'COMPLETED') {
        return 'The sync stopped before it finished. Some records may not have been copied.';
    }

    if (recordsRead == null || recordsWritten == null) {
        return 'The source was read and its records were written to the destination.';
    }

    if (recordsRead === 0) {
        return 'The source returned no records, so nothing was copied.';
    }

    const recordsLabel = recordsRead === 1 ? 'record' : 'records';

    return recordsRead === recordsWritten
        ? `${recordsWritten.toLocaleString()} ${recordsLabel} copied from the source to the destination.`
        : `${recordsWritten.toLocaleString()} of ${recordsRead.toLocaleString()} ${recordsLabel} copied from the source to the destination.`;
}

export function formatTestDuration(durationMs: number): string {
    if (durationMs < 1000) {
        return 'Less than a second';
    }

    const totalSeconds = Math.round(durationMs / 1000);
    const minutes = Math.floor(totalSeconds / 60);
    const seconds = totalSeconds % 60;

    return minutes > 0 ? `${minutes} min ${seconds} s` : `${seconds} s`;
}

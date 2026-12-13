export interface TimelineSpanI {
    offsetPercent: number;
    widthPercent: number;
}

export function toEpochMillis(date: string | undefined): number | undefined {
    if (!date) {
        return undefined;
    }

    const epochMillis = Date.parse(date);

    return Number.isNaN(epochMillis) ? undefined : epochMillis;
}

export function getDurationMillis(startDate?: string, endDate?: string): number | undefined {
    const start = toEpochMillis(startDate);
    const end = toEpochMillis(endDate);

    if (start === undefined || end === undefined || end < start) {
        return undefined;
    }

    return end - start;
}

export function formatDuration(durationMillis: number | undefined): string | undefined {
    if (durationMillis === undefined) {
        return undefined;
    }

    if (durationMillis < 1000) {
        return `${durationMillis} ms`;
    }

    const totalSeconds = durationMillis / 1000;

    if (totalSeconds < 60) {
        return `${totalSeconds.toFixed(1)} s`;
    }

    const minutes = Math.floor(totalSeconds / 60);
    const seconds = Math.round(totalSeconds % 60);

    return `${minutes} min ${seconds} s`;
}

export function getTimelineSpan(
    jobStartMillis: number | undefined,
    jobEndMillis: number | undefined,
    startDate?: string,
    endDate?: string
): TimelineSpanI | undefined {
    const start = toEpochMillis(startDate);

    if (jobStartMillis === undefined || jobEndMillis === undefined || start === undefined) {
        return undefined;
    }

    const jobDuration = Math.max(jobEndMillis - jobStartMillis, 1);
    const end = toEpochMillis(endDate) ?? jobEndMillis;

    const offsetPercent = Math.min(Math.max(((start - jobStartMillis) / jobDuration) * 100, 0), 100);
    const widthPercent = Math.min(Math.max(((end - start) / jobDuration) * 100, 1), 100 - offsetPercent);

    return {offsetPercent, widthPercent: Math.max(widthPercent, 0)};
}

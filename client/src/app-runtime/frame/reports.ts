import {createRateLimit} from './budgets';

const MAXIMUM_REPORTS = 10;
const WINDOW_LENGTH = 60_000;

export const cutText = (text: string, maximumLength: number) =>
    text.length > maximumLength ? `${text.slice(0, maximumLength - 3)}...` : text;

export function createReportFilter(maximum = MAXIMUM_REPORTS) {
    const takeReport = createRateLimit(maximum, WINDOW_LENGTH);

    const reportTimes = new Map<string, number>();

    return (reportKey: string) => {
        const now = performance.now();

        for (const [knownKey, time] of reportTimes) {
            if (now - time > WINDOW_LENGTH) {
                reportTimes.delete(knownKey);
            }
        }

        if (reportTimes.has(reportKey) || !takeReport()) {
            return false;
        }

        reportTimes.set(reportKey, now);

        return true;
    };
}

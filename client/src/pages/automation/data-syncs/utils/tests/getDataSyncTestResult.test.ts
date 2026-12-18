import {
    describeTestResult,
    formatTestDuration,
    getDataSyncTestResult,
} from '@/pages/automation/data-syncs/utils/getDataSyncTestResult';
import {describe, expect, it} from 'vitest';

describe('getDataSyncTestResult', () => {
    it('returns nothing for a sync that was never tested', () => {
        expect(getDataSyncTestResult(undefined)).toBeUndefined();
        expect(getDataSyncTestResult({})).toBeUndefined();
    });

    it('reads the server times, which carry no zone, as UTC', () => {
        const result = getDataSyncTestResult({
            endTime: '2026-12-16T07:00:02',
            startTime: '2026-12-16T07:00:00',
            status: 'COMPLETED',
        });

        expect(result?.startedAt?.toISOString()).toBe('2026-12-16T07:00:00.000Z');
        expect(result?.durationMs).toBe(2000);
    });
});

describe('describeTestResult', () => {
    it('describes how many records were copied', () => {
        expect(describeTestResult({recordsRead: 1, recordsWritten: 1, status: 'COMPLETED'})).toContain(
            '1 record copied'
        );
        expect(describeTestResult({recordsRead: 5, recordsWritten: 3, status: 'COMPLETED'})).toContain(
            '3 of 5 records copied'
        );
        expect(describeTestResult({recordsRead: 0, recordsWritten: 0, status: 'COMPLETED'})).toContain('no records');
    });

    it('names no count for a result stored without one', () => {
        expect(describeTestResult({status: 'COMPLETED'})).not.toMatch(/\d/);
    });

    it('does not claim success for an unfinished run', () => {
        expect(describeTestResult({recordsRead: 5, recordsWritten: 5, status: 'STOPPED'})).toContain('stopped');
    });
});

describe('formatTestDuration', () => {
    it('uses the largest fitting unit', () => {
        expect(formatTestDuration(182)).toBe('Less than a second');
        expect(formatTestDuration(2182)).toBe('2 s');
        expect(formatTestDuration(125000)).toBe('2 min 5 s');
    });
});

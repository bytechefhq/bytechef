import {UNCLAIMED_INTENT_LIFETIME_MS, useCommandIntentStore} from '@/shared/command-bar/useCommandIntentStore';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

describe('useCommandIntentStore', () => {
    beforeEach(() => {
        vi.useFakeTimers();
        useCommandIntentStore.getState().reset();
    });

    afterEach(() => {
        vi.useRealTimers();

        vi.restoreAllMocks();
    });

    it('returns the intent to the matching claimant', () => {
        useCommandIntentStore.getState().publish('project.create', {id: 7}, '/automation/projects');

        expect(useCommandIntentStore.getState().claim('project.create')).toEqual({
            key: 'project.create',
            pathname: '/automation/projects',
            payload: {id: 7},
        });
    });

    it('returns undefined to a non-matching claimant and leaves the intent pending', () => {
        useCommandIntentStore.getState().publish('project.create');

        expect(useCommandIntentStore.getState().claim('dataTable.create')).toBeUndefined();
        expect(useCommandIntentStore.getState().intent).toBeDefined();
    });

    it('clears the intent synchronously so a second claimant finds nothing', () => {
        useCommandIntentStore.getState().publish('project.create');

        useCommandIntentStore.getState().claim('project.create');

        expect(useCommandIntentStore.getState().claim('project.create')).toBeUndefined();
    });

    it('warns when an intent goes unclaimed', () => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});

        useCommandIntentStore.getState().publish('project.create');

        vi.advanceTimersByTime(UNCLAIMED_INTENT_LIFETIME_MS);

        expect(warn).toHaveBeenCalledWith(expect.stringContaining('project.create'));
    });

    it('does not warn when the intent was claimed in time', () => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});

        useCommandIntentStore.getState().publish('project.create');
        useCommandIntentStore.getState().claim('project.create');

        vi.advanceTimersByTime(UNCLAIMED_INTENT_LIFETIME_MS);

        expect(warn).not.toHaveBeenCalled();
    });

    it('expires the intent once its lifetime elapses, so it is gone from state', () => {
        useCommandIntentStore.getState().publish('project.create');

        vi.advanceTimersByTime(UNCLAIMED_INTENT_LIFETIME_MS);

        expect(useCommandIntentStore.getState().intent).toBeUndefined();
    });

    it('returns undefined to a claim attempted after the intent has expired', () => {
        useCommandIntentStore.getState().publish('project.create');

        vi.advanceTimersByTime(UNCLAIMED_INTENT_LIFETIME_MS);

        expect(useCommandIntentStore.getState().claim('project.create')).toBeUndefined();
    });

    it('replaces a pending intent and restarts the lifetime on republish', () => {
        useCommandIntentStore.getState().publish('project.create');

        vi.advanceTimersByTime(UNCLAIMED_INTENT_LIFETIME_MS - 1);

        useCommandIntentStore.getState().publish('dataTable.create');

        vi.advanceTimersByTime(UNCLAIMED_INTENT_LIFETIME_MS - 1);

        expect(useCommandIntentStore.getState().intent?.key).toBe('dataTable.create');

        vi.advanceTimersByTime(1);

        expect(useCommandIntentStore.getState().intent).toBeUndefined();
    });

    it('cancels the expiry warning on reset', () => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});

        useCommandIntentStore.getState().publish('project.create');
        useCommandIntentStore.getState().reset();

        vi.advanceTimersByTime(UNCLAIMED_INTENT_LIFETIME_MS);

        expect(useCommandIntentStore.getState().intent).toBeUndefined();
        expect(warn).not.toHaveBeenCalled();
    });

    it('discards the intent when the user leaves its target page', () => {
        useCommandIntentStore.getState().publish('project.create', undefined, '/automation/projects');

        useCommandIntentStore.getState().discardUnlessAt('/automation/connections');

        expect(useCommandIntentStore.getState().intent).toBeUndefined();
    });

    it('keeps the intent on its target page and below it', () => {
        useCommandIntentStore.getState().publish('project.create', undefined, '/automation/projects');

        useCommandIntentStore.getState().discardUnlessAt('/automation/projects');
        useCommandIntentStore.getState().discardUnlessAt('/automation/projects/3');

        expect(useCommandIntentStore.getState().intent?.key).toBe('project.create');
    });

    it('does not treat a sibling path with the same prefix as the target page', () => {
        useCommandIntentStore.getState().publish('project.create', undefined, '/automation/projects');

        useCommandIntentStore.getState().discardUnlessAt('/automation/projects-archive');

        expect(useCommandIntentStore.getState().intent).toBeUndefined();
    });

    it('keeps an intent that has no target page wherever the user goes', () => {
        useCommandIntentStore.getState().publish('project.create');

        useCommandIntentStore.getState().discardUnlessAt('/automation/connections');

        expect(useCommandIntentStore.getState().intent?.key).toBe('project.create');
    });
});

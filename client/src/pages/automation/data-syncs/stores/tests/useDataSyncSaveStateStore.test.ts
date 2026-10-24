import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import savePendingDataSyncChanges from '@/pages/automation/data-syncs/utils/savePendingDataSyncChanges';
import {QueryClient} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const getTargets = () => useDataSyncSaveStateStore.getState().targets;

const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

describe('useDataSyncSaveStateStore', () => {
    beforeEach(() => {
        useDataSyncSaveStateStore.getState().clearDataSyncSaveTargets();
    });

    it('forgets a target once its save succeeds', async () => {
        useDataSyncSaveStateStore.getState().trackDataSyncSave('10', 'source', () => Promise.resolve());

        expect(getTargets()['10:source'].status).toBe('saving');

        await settle();

        expect(getTargets()).toEqual({});
    });

    it('keeps a refused save and sends it again on retry', async () => {
        const send = vi.fn().mockRejectedValueOnce(new Error('refused')).mockResolvedValue(undefined);

        useDataSyncSaveStateStore.getState().trackDataSyncSave('10', 'source', send);

        await settle();

        expect(getTargets()['10:source'].status).toBe('failed');

        useDataSyncSaveStateStore.getState().retryFailedDataSyncSaves('10');

        await settle();

        expect(send).toHaveBeenCalledTimes(2);
        expect(getTargets()).toEqual({});
    });

    it('drops an older save that fails after a newer one for the same target', async () => {
        let refuseOlder: (error: Error) => void = () => undefined;

        const older = vi.fn(
            () =>
                new Promise((_resolve, reject) => {
                    refuseOlder = reject;
                })
        );
        const newer = vi.fn().mockResolvedValue(undefined);

        useDataSyncSaveStateStore.getState().trackDataSyncSave('10', 'source', older);
        useDataSyncSaveStateStore.getState().trackDataSyncSave('10', 'source', newer);

        await settle();

        refuseOlder(new Error('refused'));

        await settle();

        expect(getTargets()).toEqual({});

        useDataSyncSaveStateStore.getState().retryFailedDataSyncSaves('10');

        expect(older).toHaveBeenCalledTimes(1);
    });

    it('sends the replaced save again when its replacement is refused', async () => {
        const refusedEdit = vi.fn().mockRejectedValueOnce(new Error('refused')).mockResolvedValue(undefined);

        useDataSyncSaveStateStore.getState().trackDataSyncSave('10', 'source', refusedEdit);

        await settle();

        useDataSyncSaveStateStore
            .getState()
            .replaceDataSyncSave('10', 'source', () => Promise.reject(new Error('refused')));

        await settle();

        expect(refusedEdit).toHaveBeenCalledTimes(2);
        expect(getTargets()).toEqual({});
    });

    it('keeps a refused save while the form is invalid and after it is corrected', async () => {
        const send = vi.fn().mockRejectedValue(new Error('refused'));

        useDataSyncSaveStateStore.getState().trackDataSyncSave('10', 'trigger', send);

        await settle();

        useDataSyncSaveStateStore.getState().setDataSyncSaveTargetInvalid('10', 'trigger', true);
        useDataSyncSaveStateStore.getState().setDataSyncSaveTargetInvalid('10', 'trigger', false);

        await expect(savePendingDataSyncChanges(new QueryClient(), '10')).resolves.toBe(false);

        expect(send).toHaveBeenCalledTimes(2);
    });

    it('refuses to report the changes saved while a form is invalid', async () => {
        useDataSyncSaveStateStore.getState().setDataSyncSaveTargetInvalid('10', 'trigger', true);

        await expect(savePendingDataSyncChanges(new QueryClient(), '10')).resolves.toBe(false);
        await expect(savePendingDataSyncChanges(new QueryClient(), '11')).resolves.toBe(true);

        useDataSyncSaveStateStore.getState().setDataSyncSaveTargetInvalid('10', 'trigger', false);

        await expect(savePendingDataSyncChanges(new QueryClient(), '10')).resolves.toBe(true);
    });
});

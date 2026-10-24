import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import {flushPendingSaves} from '@/shared/hooks/useDebouncedSave';
import {type Mutation, type QueryClient} from '@tanstack/react-query';

const DATA_SYNC_SAVE_MUTATION_KEYS = new Set(['setDataSyncElement', 'updateDataSyncElement', 'updateDataSyncTrigger']);

export const getDataSyncSaveScope = (dataSyncId: string) => ({id: `dataSyncSave:${dataSyncId}`});

const getSaveTargets = (dataSyncId: string) =>
    Object.values(useDataSyncSaveStateStore.getState().targets).filter(
        (saveTarget) => saveTarget.dataSyncId === dataSyncId
    );

export default function savePendingDataSyncChanges(queryClient: QueryClient, dataSyncId: string): Promise<boolean> {
    const {id: scopeId} = getDataSyncSaveScope(dataSyncId);

    const isDataSyncSave = (mutation: Mutation<unknown, Error, unknown, unknown>) =>
        mutation.options.scope?.id === scopeId &&
        DATA_SYNC_SAVE_MUTATION_KEYS.has(String(mutation.options.mutationKey?.[0]));

    flushPendingSaves();

    useDataSyncSaveStateStore.getState().retryFailedDataSyncSaves(dataSyncId);

    const mutationCache = queryClient.getMutationCache();

    const saves = mutationCache.findAll({predicate: isDataSyncSave, status: 'pending'});

    return new Promise((resolve) => {
        const resolveWhenSettled = () => {
            const saveTargets = getSaveTargets(dataSyncId);

            if (
                saves.some((save) => save.state.status === 'pending') ||
                saveTargets.some((saveTarget) => saveTarget.status === 'saving')
            ) {
                return;
            }

            unsubscribeFromMutations();
            unsubscribeFromSaveState();

            resolve(saveTargets.length === 0 && saves.every((save) => save.state.status === 'success'));
        };

        const unsubscribeFromMutations = mutationCache.subscribe(resolveWhenSettled);
        const unsubscribeFromSaveState = useDataSyncSaveStateStore.subscribe(resolveWhenSettled);

        resolveWhenSettled();
    });
}

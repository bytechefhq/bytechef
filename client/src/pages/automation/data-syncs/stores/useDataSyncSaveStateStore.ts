import {create} from 'zustand';

export type DataSyncSaveStatusType = 'failed' | 'invalid' | 'saving';

interface DataSyncSaveTargetI {
    dataSyncId: string;
    retry?: () => void;
    status: DataSyncSaveStatusType;
    token: number;
}

interface DataSyncSaveStateI {
    clearDataSyncSaveTargets: () => void;
    forgetDataSyncSave: (dataSyncId: string, target: string) => void;
    replaceDataSyncSave: (dataSyncId: string, target: string, send: () => Promise<unknown>) => void;
    retryFailedDataSyncSaves: (dataSyncId: string) => void;
    setDataSyncSaveTargetInvalid: (dataSyncId: string, target: string, invalid: boolean) => void;
    targets: Record<string, DataSyncSaveTargetI>;
    trackDataSyncSave: (dataSyncId: string, target: string, send: () => Promise<unknown>) => void;
}

let lastToken = 0;

export const getDataSyncSaveTargetKey = (dataSyncId: string, target: string) => `${dataSyncId}:${target}`;

const withoutTarget = (targets: Record<string, DataSyncSaveTargetI>, key: string) =>
    Object.fromEntries(Object.entries(targets).filter(([targetEntryKey]) => targetEntryKey !== key));

export const useDataSyncSaveStateStore = create<DataSyncSaveStateI>()((set, get) => {
    const removeTarget = (key: string) => set((state) => ({targets: withoutTarget(state.targets, key)}));

    const startSave = (
        dataSyncId: string,
        target: string,
        send: () => Promise<unknown>,
        retry: () => void,
        onRefused: (key: string, saveTarget: DataSyncSaveTargetI) => void
    ) => {
        const key = getDataSyncSaveTargetKey(dataSyncId, target);

        lastToken += 1;

        const saveTarget: DataSyncSaveTargetI = {dataSyncId, retry, status: 'saving', token: lastToken};

        set((state) => ({targets: {...state.targets, [key]: saveTarget}}));

        const isCurrent = () => get().targets[key]?.token === saveTarget.token;

        void send().then(
            () => {
                if (isCurrent()) {
                    removeTarget(key);
                }
            },
            () => {
                if (isCurrent()) {
                    onRefused(key, saveTarget);
                }
            }
        );
    };

    return {
        clearDataSyncSaveTargets: () => set({targets: {}}),

        forgetDataSyncSave: (dataSyncId, target) => removeTarget(getDataSyncSaveTargetKey(dataSyncId, target)),

        replaceDataSyncSave: (dataSyncId, target, send) => {
            const replacedSaveTarget = get().targets[getDataSyncSaveTargetKey(dataSyncId, target)];

            startSave(
                dataSyncId,
                target,
                send,
                () => get().replaceDataSyncSave(dataSyncId, target, send),
                (key) => {
                    removeTarget(key);

                    replacedSaveTarget?.retry?.();
                }
            );
        },

        retryFailedDataSyncSaves: (dataSyncId) =>
            Object.values(get().targets)
                .filter((saveTarget) => saveTarget.dataSyncId === dataSyncId && saveTarget.status === 'failed')
                .forEach((saveTarget) => saveTarget.retry?.()),

        setDataSyncSaveTargetInvalid: (dataSyncId, target, invalid) => {
            const key = getDataSyncSaveTargetKey(dataSyncId, `${target}:validity`);

            if (!invalid) {
                removeTarget(key);

                return;
            }

            lastToken += 1;

            const saveTarget: DataSyncSaveTargetI = {dataSyncId, status: 'invalid', token: lastToken};

            set((state) => ({targets: {...state.targets, [key]: saveTarget}}));
        },

        targets: {},

        trackDataSyncSave: (dataSyncId, target, send) =>
            startSave(
                dataSyncId,
                target,
                send,
                () => get().trackDataSyncSave(dataSyncId, target, send),
                (key, saveTarget) =>
                    set((state) => ({targets: {...state.targets, [key]: {...saveTarget, status: 'failed'}}}))
            ),
    };
});

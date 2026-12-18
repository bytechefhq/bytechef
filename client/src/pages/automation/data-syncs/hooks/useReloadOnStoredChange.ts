import {
    getDataSyncSaveTargetKey,
    useDataSyncSaveStateStore,
} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import {useRef} from 'react';

interface UseReloadOnStoredChangeProps {
    dataSyncId: string;
    formValue: string;
    onReload: () => void;
    storedValue: string;
    target: string;
}

export default function useReloadOnStoredChange({
    dataSyncId,
    formValue,
    onReload,
    storedValue,
    target,
}: UseReloadOnStoredChangeProps) {
    const matchedStoredValueRef = useRef(storedValue);

    const saveOutstanding = useDataSyncSaveStateStore(
        (state) => getDataSyncSaveTargetKey(dataSyncId, target) in state.targets
    );

    if (storedValue === matchedStoredValueRef.current) {
        return;
    }

    if (storedValue === formValue) {
        matchedStoredValueRef.current = storedValue;

        return;
    }

    if (formValue === matchedStoredValueRef.current && !saveOutstanding) {
        matchedStoredValueRef.current = storedValue;

        onReload();
    }
}

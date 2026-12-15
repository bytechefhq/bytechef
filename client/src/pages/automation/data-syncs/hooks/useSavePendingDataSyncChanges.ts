import savePendingDataSyncChanges from '@/pages/automation/data-syncs/utils/savePendingDataSyncChanges';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback} from 'react';
import {toast} from 'sonner';

const useSavePendingDataSyncChanges = (dataSyncId: string) => {
    const queryClient = useQueryClient();

    return useCallback(async () => {
        const saved = await savePendingDataSyncChanges(queryClient, dataSyncId);

        if (!saved) {
            toast.error("Your latest changes couldn't be saved, so the project wasn't published.");
        }

        return saved;
    }, [dataSyncId, queryClient]);
};

export default useSavePendingDataSyncChanges;

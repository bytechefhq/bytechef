import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import useListItemDetailsSheet from '@/shared/components/list-item-details-sheet/hooks/useListItemDetailsSheet';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useMemo} from 'react';

interface UseAssetFileCopilotPropsI {
    assetFileId: string;
    environmentId?: number;
    onOpenChange: (open: boolean) => void;
}

const useAssetFileCopilot = ({assetFileId, environmentId, onOpenChange}: UseAssetFileCopilotPropsI) => {
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const queryClient = useQueryClient();

    const copilotParameters = useMemo(() => ({assetFileId}), [assetFileId]);

    useEffect(() => {
        return registerPostTurn(Source.ASSET_FILE, () => {
            void queryClient.invalidateQueries({queryKey: ['GetAssetFiles']});
            void queryClient.invalidateQueries({queryKey: ['GetAssetFile']});
            void queryClient.invalidateQueries({queryKey: ['GetAssetFileTextContent']});
            void queryClient.invalidateQueries({queryKey: ['GetAssetFileVersions']});
        });
    }, [queryClient, registerPostTurn]);

    return useListItemDetailsSheet({
        copilotEnvironmentId: environmentId,
        copilotParameters,
        copilotSource: Source.ASSET_FILE,
        onOpenChange,
    });
};

export default useAssetFileCopilot;

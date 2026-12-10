import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

export type ClusterElementsViewModeType = 'box' | 'dialog';

interface ClusterElementsViewModeStateI {
    clusterElementsViewMode: ClusterElementsViewModeType;
    setClusterElementsViewMode: (clusterElementsViewMode: ClusterElementsViewModeType) => void;
}

const useClusterElementsViewModeStore = create<ClusterElementsViewModeStateI>()(
    devtools((set) => ({
        clusterElementsViewMode: 'box' as ClusterElementsViewModeType,

        setClusterElementsViewMode: (clusterElementsViewMode: ClusterElementsViewModeType) =>
            set({clusterElementsViewMode}),
    }))
);

export default useClusterElementsViewModeStore;

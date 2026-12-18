import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

interface LeftSidebarStateI {
    leftSidebarOpen: boolean;
    setLeftSidebarOpen: (leftSidebarOpen: boolean) => void;
}

const useIntegrationsLeftSidebarStore = create<LeftSidebarStateI>()(
    devtools((set) => ({
        leftSidebarOpen: false,
        setLeftSidebarOpen: (leftSidebarOpen) =>
            set(() => ({
                leftSidebarOpen,
            })),
    }))
);

export default useIntegrationsLeftSidebarStore;

import {create} from 'zustand';

type SkillsViewType = 'detail' | 'empty' | 'list';

interface SkillsHeaderInfoI {
    subtitle?: string;
    title?: string;
}

const SKILLS_HEADER_INFO: Record<SkillsViewType, SkillsHeaderInfoI> = {
    detail: {},
    empty: {},
    list: {title: 'Skills'},
};

interface AiSkillsStoreI {
    closeSkillDetail: () => void;
    composerCreatedSkillId: string | null;
    openSkillDetail: (id: string, name: string) => void;
    searchQuery: string;
    selectedSkillId: string | null;
    setComposerCreatedSkillId: (composerCreatedSkillId: string | null) => void;
    setSearchQuery: (query: string) => void;
    setSkillsPanelOpen: (open: boolean) => void;
    setSkillsView: (view: SkillsViewType) => void;
    skillsHeaderInfo: SkillsHeaderInfoI;
    skillsPanelOpen: boolean;
    skillsView: SkillsViewType;
}

export const useAiSkillsStore = create<AiSkillsStoreI>(() => ({
    closeSkillDetail: () => {
        useAiSkillsStore.setState({
            selectedSkillId: null,
            skillsHeaderInfo: SKILLS_HEADER_INFO.list,
            skillsView: 'list',
        });
    },
    composerCreatedSkillId: null,
    openSkillDetail: (id: string, name: string) => {
        useAiSkillsStore.setState({
            selectedSkillId: id,
            skillsHeaderInfo: {title: name},
            skillsPanelOpen: true,
            skillsView: 'detail',
        });
    },
    searchQuery: '',
    selectedSkillId: null,
    setComposerCreatedSkillId: (composerCreatedSkillId: string | null) => {
        useAiSkillsStore.setState({composerCreatedSkillId});
    },
    setSearchQuery: (query: string) => {
        useAiSkillsStore.setState({searchQuery: query});
    },
    setSkillsPanelOpen: (open: boolean) => {
        useAiSkillsStore.setState({skillsPanelOpen: open});
    },
    setSkillsView: (view: SkillsViewType) => {
        useAiSkillsStore.setState({
            selectedSkillId: view === 'detail' ? useAiSkillsStore.getState().selectedSkillId : null,
            skillsHeaderInfo: SKILLS_HEADER_INFO[view],
            skillsView: view,
        });
    },
    skillsHeaderInfo: SKILLS_HEADER_INFO.empty,
    skillsPanelOpen: false,
    skillsView: 'empty',
}));

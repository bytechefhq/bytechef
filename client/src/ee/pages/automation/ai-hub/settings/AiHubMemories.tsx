import Memories from '@/pages/automation/ai/memories/Memories';
import Memories2 from '@/pages/automation/ai/memories2/Memories2';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';

const AiHubMemories = () => {
    const isFeatureFlagEnabled = useFeatureFlagsStore();

    const MemoriesComponent = isFeatureFlagEnabled('ff-7980') ? Memories2 : Memories;

    return <MemoriesComponent owner="user" tabbed />;
};

export default AiHubMemories;

import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';

const useKnowledgeBasesListPath = () =>
    useFeatureFlagsStore()('ff-7980') ? '/automation/knowledge-bases2' : '/automation/knowledge-bases';

export default useKnowledgeBasesListPath;

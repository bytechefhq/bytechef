import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';

const useIntegrationsListPath = () =>
    useFeatureFlagsStore()('ff-7980') ? '/embedded/integrations2' : '/embedded/integrations';

export default useIntegrationsListPath;

import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';

const useDataTablesListPath = () =>
    useFeatureFlagsStore()('ff-7980') ? '/automation/datatables2' : '/automation/datatables';

export default useDataTablesListPath;

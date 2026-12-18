import {useDialogSteps} from '@/components/Dialog';
import ListSearchInput from '@/shared/components/list2/ListSearchInput';

interface WorkflowsStepFilterInputProps {
    filterQuery: string;
    hidden?: boolean;
    onFilterQueryChange: (filterQuery: string) => void;
}

const WorkflowsStepFilterInput = ({filterQuery, hidden, onFilterQueryChange}: WorkflowsStepFilterInputProps) => {
    const {currentStep} = useDialogSteps();

    if (currentStep.id !== 'workflows' || hidden) {
        return null;
    }

    return (
        <ListSearchInput
            onSearchTextChange={onFilterQueryChange}
            searchLabel="Filter workflows"
            searchPlaceholder="Filter workflows"
            searchText={filterQuery}
            shortcutHint={false}
        />
    );
};

export default WorkflowsStepFilterInput;

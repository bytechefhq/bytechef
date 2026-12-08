import {useDialogSteps} from '@/components/Dialog';
import {Input} from '@/components/Input/Input';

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
        <Input
            aria-label="Filter workflows"
            className="h-8 w-44 sm:w-56"
            onChange={(event) => onFilterQueryChange(event.target.value)}
            placeholder="Filter workflows"
            type="search"
            value={filterQuery}
        />
    );
};

export default WorkflowsStepFilterInput;

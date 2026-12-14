import Button from '@/components/Button/Button';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {twMerge} from 'tailwind-merge';

interface ExecutionListErrorProps {
    message: string;
    onRetry: () => void;
}

const ExecutionListError = ({message, onRetry}: ExecutionListErrorProps) => (
    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME, 'items-center gap-3 py-12')}>
        <p className="text-sm text-content-destructive-primary">{message}</p>

        <Button label="Retry" onClick={onRetry} size="sm" variant="outline" />
    </div>
);

export default ExecutionListError;

import Button from '@/components/Button/Button';
import {Loader2Icon, RefreshCwIcon} from 'lucide-react';

interface TemplateRetryButtonProps {
    isFetching: boolean;
    onRetry: () => void;
}

const TemplateRetryButton = ({isFetching, onRetry}: TemplateRetryButtonProps) => (
    <Button
        disabled={isFetching}
        icon={isFetching ? <Loader2Icon className="animate-spin" /> : <RefreshCwIcon />}
        label={isFetching ? 'Trying again…' : 'Try again'}
        onClick={onRetry}
        variant="outline"
    />
);

export default TemplateRetryButton;

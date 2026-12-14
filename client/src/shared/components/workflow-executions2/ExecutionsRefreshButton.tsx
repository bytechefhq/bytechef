import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {RefreshCwIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

interface ExecutionsRefreshButtonProps {
    fetching: boolean;
    label: string;
    onRefresh: () => void;
}

const ExecutionsRefreshButton = ({fetching, label, onRefresh}: ExecutionsRefreshButtonProps) => (
    <Tooltip>
        <TooltipTrigger asChild>
            <Button
                aria-label={label}
                disabled={fetching}
                icon={<RefreshCwIcon className={twMerge(fetching && 'animate-spin')} />}
                onClick={onRefresh}
                size="icon"
                variant="ghost"
            />
        </TooltipTrigger>

        <TooltipContent>Refresh</TooltipContent>
    </Tooltip>
);

export default ExecutionsRefreshButton;

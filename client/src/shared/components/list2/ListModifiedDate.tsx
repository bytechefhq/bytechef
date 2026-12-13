import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {format} from 'date-fns';

interface ListModifiedDateProps {
    date?: Date;
}

const ListModifiedDate = ({date}: ListModifiedDateProps) => {
    if (!date) {
        return <span className="text-sm text-content-neutral-secondary">-</span>;
    }

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <span
                    className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                    data-interactive
                >
                    <span className="sr-only">Modified </span>

                    {format(date, 'MMM d, yyyy')}
                </span>
            </TooltipTrigger>

            <TooltipContent>{`Modified ${format(date, "MMM d, yyyy 'at' h:mm a")}`}</TooltipContent>
        </Tooltip>
    );
};

export default ListModifiedDate;

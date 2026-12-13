import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {format} from 'date-fns';

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface ListDateCellProps {
    className?: string;
    date?: Date;
    emptyText?: string;
    label: string;
}

const ListDateCell = ({className, date, emptyText = 'Unknown', label}: ListDateCellProps) => {
    const labelPrefix = <span className="@4xl/list2:sr-only">{`${label} `}</span>;

    return (
        <div className={className}>
            {date ? (
                <Tooltip>
                    <TooltipTrigger asChild>
                        <span
                            className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                            data-interactive
                        >
                            {labelPrefix}

                            {format(date, DATE_FORMAT)}
                        </span>
                    </TooltipTrigger>

                    <TooltipContent>{`${label} ${format(date, DATE_TIME_FORMAT)}`}</TooltipContent>
                </Tooltip>
            ) : (
                <span className="text-sm whitespace-nowrap text-content-neutral-secondary">
                    {labelPrefix}

                    {emptyText}
                </span>
            )}
        </div>
    );
};

export default ListDateCell;

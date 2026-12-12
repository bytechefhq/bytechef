import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {format} from 'date-fns';

import {INTEGRATION_ROW_AREA_CLASS_NAMES} from './integrationRowGrid';

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface IntegrationRowDateCellProps {
    date?: Date;
    dateLabel: string;
}

const IntegrationRowDateCell = ({date, dateLabel}: IntegrationRowDateCellProps) => (
    <div className={INTEGRATION_ROW_AREA_CLASS_NAMES.date}>
        {date ? (
            <Tooltip>
                <TooltipTrigger asChild>
                    <span
                        className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                        data-interactive
                    >
                        <span className="sr-only">{dateLabel} </span>

                        {format(date, DATE_FORMAT)}
                    </span>
                </TooltipTrigger>

                <TooltipContent>{`${dateLabel} ${format(date, DATE_TIME_FORMAT)}`}</TooltipContent>
            </Tooltip>
        ) : (
            <span className="text-sm text-content-neutral-secondary">—</span>
        )}
    </div>
);

export default IntegrationRowDateCell;

import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';

interface DataTableListItemTooltipProps {
    lastModifiedDate?: number | null;
}

const DataTableListItemTooltip = ({lastModifiedDate}: DataTableListItemTooltipProps) => {
    const formattedLastModifiedDate = lastModifiedDate ? new Date(lastModifiedDate).toLocaleString() : null;

    return (
        <Tooltip>
            <TooltipTrigger>
                <div className="flex items-center text-sm text-muted-foreground sm:mt-0">
                    <span className="text-xs">
                        {formattedLastModifiedDate ? `Modified at ${formattedLastModifiedDate}` : 'No modifications'}
                    </span>
                </div>
            </TooltipTrigger>

            <TooltipContent>{formattedLastModifiedDate ?? 'Modified Date'}</TooltipContent>
        </Tooltip>
    );
};

export default DataTableListItemTooltip;

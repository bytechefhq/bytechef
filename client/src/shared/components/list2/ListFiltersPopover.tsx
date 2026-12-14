import Button from '@/components/Button/Button';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import {ListFilterIcon} from 'lucide-react';
import {type ReactNode} from 'react';

interface ListFiltersPopoverProps {
    activeFilterCount: number;
    children: ReactNode;
    label: string;
    onResetFilters: () => void;
}

const ListFiltersPopover = ({activeFilterCount, children, label, onResetFilters}: ListFiltersPopoverProps) => (
    <Popover>
        <PopoverTrigger asChild>
            <Button
                aria-label={activeFilterCount > 0 ? `${label}, ${activeFilterCount} applied` : label}
                icon={<ListFilterIcon />}
                size="sm"
                variant="outline"
            >
                Filters
                {activeFilterCount > 0 && (
                    <span className="rounded-full bg-surface-brand-primary px-1.5 text-xs leading-5 font-semibold text-content-onsurface-primary tabular-nums">
                        {activeFilterCount}
                    </span>
                )}
            </Button>
        </PopoverTrigger>

        <PopoverContent align="end" aria-label={label} className="w-80 p-0" role="dialog">
            <fieldset className="max-h-[70vh] space-y-4 overflow-y-auto border-0 p-4">{children}</fieldset>

            {activeFilterCount > 0 && (
                <div className="flex justify-end border-t border-stroke-neutral-secondary px-4 py-2">
                    <Button label="Clear all" onClick={onResetFilters} size="sm" variant="ghost" />
                </div>
            )}
        </PopoverContent>
    </Popover>
);

export default ListFiltersPopover;

import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Input} from '@/components/Input/Input';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {SORT_OPTIONS} from '@/shared/constants';
import {CheckIcon, ListFilterIcon, SearchIcon} from 'lucide-react';
import {forwardRef} from 'react';

interface WorkflowsListFilterProps {
    setSearchValue: (value: string) => void;
    searchPlaceholder?: string;
    searchValue: string;
    sortBy: string;
    setSortBy: (value: string) => void;
    sortOptions?: {label: string; value: string}[];
    sortTooltip?: string;
}

const WorkflowsListFilter = forwardRef<HTMLInputElement, WorkflowsListFilterProps>(
    (
        {
            searchPlaceholder = 'Search workflows',
            searchValue,
            setSearchValue,
            setSortBy,
            sortBy,
            sortOptions = SORT_OPTIONS,
            sortTooltip = 'Sort workflows',
        },
        ref
    ) => {
        return (
            <div className="flex items-center gap-2">
                <div className="relative flex w-full rounded-md bg-background align-middle">
                    <SearchIcon className="absolute top-2.5 left-3 size-4 text-muted-foreground" />

                    <Input
                        className="border-stroke-neutral-secondary py-1.5 pl-8 shadow-none"
                        onChange={(event) => setSearchValue(event.target.value)}
                        placeholder={searchPlaceholder}
                        ref={ref}
                        value={searchValue}
                    />
                </div>

                <DropdownMenu>
                    <Tooltip>
                        <DropdownMenuTrigger asChild>
                            <TooltipTrigger asChild>
                                <Button
                                    aria-label="Sort by"
                                    className="data-[state=open]:border-stroke-brand-secondary data-[state=open]:bg-surface-brand-secondary data-[state=open]:text-content-brand-primary"
                                    icon={<ListFilterIcon />}
                                    size="icon"
                                    variant="outline"
                                />
                            </TooltipTrigger>
                        </DropdownMenuTrigger>

                        <TooltipContent side="left">{sortTooltip}</TooltipContent>
                    </Tooltip>

                    <DropdownMenuContent align="end">
                        {sortOptions.map((option) => (
                            <DropdownMenuItem
                                className="justify-between"
                                key={option.value}
                                onClick={() => setSortBy(option.value)}
                            >
                                {option.label}

                                {sortBy === option.value && <CheckIcon className="size-4" />}
                            </DropdownMenuItem>
                        ))}
                    </DropdownMenuContent>
                </DropdownMenu>
            </div>
        );
    }
);

WorkflowsListFilter.displayName = 'WorkflowsListFilter';

export default WorkflowsListFilter;

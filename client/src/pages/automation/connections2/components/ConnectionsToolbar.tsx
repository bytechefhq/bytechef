import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuRadioGroup,
    DropdownMenuRadioItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Input} from '@/components/Input/Input';
import {ArrowDownIcon, ArrowUpIcon, LayersIcon, SearchIcon} from 'lucide-react';
import {ToggleGroup as ToggleGroupPrimitive} from 'radix-ui';
import {type Ref} from 'react';
import {twMerge} from 'tailwind-merge';

import {
    CONNECTION_SORT_KEYS,
    CONNECTION_STATUS_FILTERS,
    type ConnectionSortI,
    type ConnectionSortKeyType,
    type ConnectionStatusFilterType,
    DEFAULT_SORT_DIRECTIONS,
    type SortDirectionType,
    parseStatusFilter,
} from '../utils/connectionStatus';

const STATUS_FILTER_LABELS: Record<ConnectionStatusFilterType, string> = {
    all: 'All',
    attention: 'Needs attention',
    inUse: 'In use',
    unused: 'Unused',
};

export const SORT_KEY_LABELS: Record<ConnectionSortKeyType, string> = {
    created: 'Created',
    name: 'Name',
    status: 'Status',
    tags: 'Tags',
};

/** How each direction reads for a column: dates by age, everything else alphabetically or by status. */
export const getSortDirectionLabel = (key: ConnectionSortKeyType, direction: SortDirectionType) => {
    if (key === 'created') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    if (key === 'status') {
        return direction === 'asc' ? 'In use first' : 'Unused first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

interface ConnectionsToolbarProps {
    counts: Record<ConnectionStatusFilterType, number>;
    groupByApp: boolean;
    onGroupByAppChange: (groupByApp: boolean) => void;
    onSearchTextChange: (searchText: string) => void;
    onSortChange: (sort: ConnectionSortI) => void;
    onStatusFilterChange: (statusFilter: ConnectionStatusFilterType) => void;
    searchInputRef: Ref<HTMLInputElement>;
    searchText: string;
    sort: ConnectionSortI;
    statusFilter: ConnectionStatusFilterType;
}

const ConnectionsToolbar = ({
    counts,
    groupByApp,
    onGroupByAppChange,
    onSearchTextChange,
    onSortChange,
    onStatusFilterChange,
    searchInputRef,
    searchText,
    sort,
    statusFilter,
}: ConnectionsToolbarProps) => {
    // "Needs attention" exists only while something needs attention, or while it is the selected filter, so the
    // selection never disappears from under the user after the last broken connection is fixed.
    const visibleStatusFilters = CONNECTION_STATUS_FILTERS.filter(
        (filter) => filter !== 'attention' || counts.attention > 0 || statusFilter === 'attention'
    );

    return (
        <div className="flex flex-wrap items-center gap-x-2 gap-y-3">
            <ToggleGroupPrimitive.Root
                aria-label="Filter by status"
                className="flex flex-wrap items-center gap-1.5"
                onValueChange={(value) => {
                    if (value) {
                        onStatusFilterChange(parseStatusFilter(value));
                    }
                }}
                type="single"
                value={statusFilter}
            >
                {visibleStatusFilters.map((filter) => {
                    // Needs attention looks like every other chip; only its count is red, so the page states the
                    // problem once, on the rows, instead of shouting it from the toolbar too.
                    const isAttention = filter === 'attention' && counts.attention > 0;

                    return (
                        <ToggleGroupPrimitive.Item
                            className={twMerge(
                                'group/chip inline-flex h-7 items-center gap-1.5 rounded-full border border-stroke-neutral-secondary px-3 text-sm font-medium text-content-neutral-secondary transition-colors hover:border-stroke-brand-secondary hover:bg-surface-brand-secondary hover:text-content-brand-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                                'data-[state=on]:border-stroke-brand-primary data-[state=on]:bg-surface-brand-primary data-[state=on]:text-content-onbrand data-[state=on]:hover:bg-surface-brand-primary-hover'
                            )}
                            key={filter}
                            value={filter}
                        >
                            {STATUS_FILTER_LABELS[filter]}

                            <span
                                className={twMerge(
                                    'tabular-nums',
                                    isAttention &&
                                        'font-semibold text-content-destructive-primary group-data-[state=on]/chip:text-content-onbrand'
                                )}
                            >
                                {counts[filter]}
                            </span>
                        </ToggleGroupPrimitive.Item>
                    );
                })}
            </ToggleGroupPrimitive.Root>

            <Button
                aria-pressed={groupByApp}
                className={twMerge(
                    groupByApp &&
                        'bg-surface-brand-secondary text-content-brand-primary hover:bg-surface-brand-secondary hover:text-content-brand-primary'
                )}
                icon={<LayersIcon />}
                label="Group by app"
                onClick={() => onGroupByAppChange(!groupByApp)}
                size="sm"
                variant="ghost"
            />

            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    <Button
                        aria-label={`Sort: ${SORT_KEY_LABELS[sort.key]}, ${getSortDirectionLabel(sort.key, sort.direction)}`}
                        className="@4xl/connections:hidden"
                        icon={sort.direction === 'asc' ? <ArrowUpIcon /> : <ArrowDownIcon />}
                        label={`Sort: ${SORT_KEY_LABELS[sort.key]}`}
                        size="sm"
                        variant="ghost"
                    />
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end">
                    <DropdownMenuRadioGroup
                        onValueChange={(value) => {
                            const key = value as ConnectionSortKeyType;

                            onSortChange({
                                direction: key === sort.key ? sort.direction : DEFAULT_SORT_DIRECTIONS[key],
                                key,
                            });
                        }}
                        value={sort.key}
                    >
                        {CONNECTION_SORT_KEYS.map((key) => (
                            <DropdownMenuRadioItem key={key} label={SORT_KEY_LABELS[key]} value={key} />
                        ))}
                    </DropdownMenuRadioGroup>

                    <DropdownMenuSeparator />

                    <DropdownMenuRadioGroup
                        onValueChange={(value) => onSortChange({direction: value as SortDirectionType, key: sort.key})}
                        value={sort.direction}
                    >
                        {(['asc', 'desc'] as SortDirectionType[]).map((direction) => (
                            <DropdownMenuRadioItem
                                key={direction}
                                label={getSortDirectionLabel(sort.key, direction)}
                                value={direction}
                            />
                        ))}
                    </DropdownMenuRadioGroup>
                </DropdownMenuContent>
            </DropdownMenu>

            <div className="relative order-first w-full @xl/connections:order-none @xl/connections:ml-auto @xl/connections:w-56">
                <SearchIcon
                    aria-hidden="true"
                    className="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-content-neutral-secondary"
                />

                <Input
                    aria-label="Search connections by name"
                    className="h-8 w-full pr-8 pl-8 [&::-webkit-search-cancel-button]:hidden"
                    onChange={(event) => onSearchTextChange(event.target.value)}
                    onKeyDown={(event) => {
                        if (event.key === 'Escape' && searchText) {
                            event.stopPropagation();

                            onSearchTextChange('');
                        }
                    }}
                    placeholder="Search connections"
                    ref={searchInputRef}
                    type="search"
                    value={searchText}
                />

                {searchText ? (
                    <Button
                        aria-label="Clear search"
                        className="absolute top-1/2 right-1 -translate-y-1/2"
                        label="Clear"
                        onClick={() => onSearchTextChange('')}
                        size="xxs"
                        variant="ghost"
                    />
                ) : (
                    <kbd className="pointer-events-none absolute top-1/2 right-2 hidden -translate-y-1/2 rounded border border-stroke-neutral-secondary px-1.5 font-sans text-xs text-content-neutral-secondary sm:block">
                        /
                    </kbd>
                )}
            </div>
        </div>
    );
};

export default ConnectionsToolbar;

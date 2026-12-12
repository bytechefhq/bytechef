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

import {type ListSortI, type SortDirectionType} from './listSort';

/**
 * The container every redesigned list lays out in. Tailwind only generates classes it finds as literal text, so the
 * name is fixed and every list uses `@xs/list2`, `@xl/list2` and `@4xl/list2` variants.
 */
export const LIST_CONTAINER_CLASS_NAME = '@container/list2';

interface ListToolbarProps<FilterType extends string, SortKeyType extends string> {
    /** The filter that only shows while something matches it (or while it is selected); its count is red. */
    attentionFilter?: FilterType;
    counts: Record<FilterType, number>;
    defaultSortDirections: Record<SortKeyType, SortDirectionType>;
    filterLabels: Record<FilterType, string>;
    filters: FilterType[];
    groupLabel: string;
    grouped: boolean;
    onFilterChange: (filter: FilterType) => void;
    onGroupedChange: (grouped: boolean) => void;
    onSearchTextChange: (searchText: string) => void;
    onSortChange: (sort: ListSortI<SortKeyType>) => void;
    searchInputRef: Ref<HTMLInputElement>;
    searchLabel: string;
    searchPlaceholder: string;
    searchText: string;
    sort: ListSortI<SortKeyType>;
    sortDirectionLabel: (key: SortKeyType, direction: SortDirectionType) => string;
    sortKeyLabels: Record<SortKeyType, string>;
    sortKeys: SortKeyType[];
    statusFilter: FilterType;
}

const ListToolbar = <FilterType extends string, SortKeyType extends string>({
    attentionFilter,
    counts,
    defaultSortDirections,
    filterLabels,
    filters,
    groupLabel,
    grouped,
    onFilterChange,
    onGroupedChange,
    onSearchTextChange,
    onSortChange,
    searchInputRef,
    searchLabel,
    searchPlaceholder,
    searchText,
    sort,
    sortDirectionLabel,
    sortKeyLabels,
    sortKeys,
    statusFilter,
}: ListToolbarProps<FilterType, SortKeyType>) => {
    const visibleFilters = filters.filter(
        (filter) => filter !== attentionFilter || counts[filter] > 0 || statusFilter === filter
    );

    return (
        <div className="flex flex-wrap items-center gap-x-2 gap-y-3">
            <ToggleGroupPrimitive.Root
                aria-label="Filter by status"
                className="flex flex-wrap items-center gap-1.5"
                onValueChange={(value) => {
                    if (value && filters.includes(value as FilterType)) {
                        onFilterChange(value as FilterType);
                    }
                }}
                type="single"
                value={statusFilter}
            >
                {visibleFilters.map((filter) => {
                    const isAttention = filter === attentionFilter && counts[filter] > 0;

                    return (
                        <ToggleGroupPrimitive.Item
                            className={twMerge(
                                'group/chip inline-flex h-7 items-center gap-1.5 rounded-full border border-stroke-neutral-secondary px-3 text-sm font-medium text-content-neutral-secondary transition-colors hover:border-stroke-brand-secondary hover:bg-surface-brand-secondary hover:text-content-brand-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                                'data-[state=on]:border-stroke-brand-primary data-[state=on]:bg-surface-brand-primary data-[state=on]:text-content-onbrand data-[state=on]:hover:bg-surface-brand-primary-hover'
                            )}
                            key={filter}
                            value={filter}
                        >
                            {filterLabels[filter]}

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
                aria-pressed={grouped}
                className={twMerge(
                    grouped &&
                        'bg-surface-brand-secondary text-content-brand-primary hover:bg-surface-brand-secondary hover:text-content-brand-primary'
                )}
                icon={<LayersIcon />}
                label={groupLabel}
                onClick={() => onGroupedChange(!grouped)}
                size="sm"
                variant="ghost"
            />

            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    <Button
                        aria-label={`Sort: ${sortKeyLabels[sort.key]}, ${sortDirectionLabel(sort.key, sort.direction)}`}
                        className="@4xl/list2:hidden"
                        icon={sort.direction === 'asc' ? <ArrowUpIcon /> : <ArrowDownIcon />}
                        label={`Sort: ${sortKeyLabels[sort.key]}`}
                        size="sm"
                        variant="ghost"
                    />
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end">
                    <DropdownMenuRadioGroup
                        onValueChange={(value) => {
                            const key = value as SortKeyType;

                            onSortChange({
                                direction: key === sort.key ? sort.direction : defaultSortDirections[key],
                                key,
                            });
                        }}
                        value={sort.key}
                    >
                        {sortKeys.map((key) => (
                            <DropdownMenuRadioItem key={key} label={sortKeyLabels[key]} value={key} />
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
                                label={sortDirectionLabel(sort.key, direction)}
                                value={direction}
                            />
                        ))}
                    </DropdownMenuRadioGroup>
                </DropdownMenuContent>
            </DropdownMenu>

            <div className="relative order-first w-full @xl/list2:order-none @xl/list2:ml-auto @xl/list2:w-56">
                <SearchIcon
                    aria-hidden="true"
                    className="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-content-neutral-secondary"
                />

                <Input
                    aria-label={searchLabel}
                    className="h-8 w-full pr-8 pl-8 [&::-webkit-search-cancel-button]:hidden"
                    onChange={(event) => onSearchTextChange(event.target.value)}
                    onKeyDown={(event) => {
                        if (event.key === 'Escape' && searchText) {
                            event.stopPropagation();

                            onSearchTextChange('');
                        }
                    }}
                    placeholder={searchPlaceholder}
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

export default ListToolbar;

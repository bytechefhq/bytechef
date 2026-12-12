import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuCheckboxItem,
    DropdownMenuContent,
    DropdownMenuLabel,
    DropdownMenuRadioGroup,
    DropdownMenuRadioItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Input} from '@/components/Input/Input';
import {ArrowDownIcon, ArrowUpDownIcon, ArrowUpIcon, ListFilterIcon, SearchIcon} from 'lucide-react';
import {type Ref} from 'react';
import {twMerge} from 'tailwind-merge';

import {type ListSortI, type SortDirectionType} from './listSort';

export const LIST_CONTAINER_CLASS_NAME = '@container/list2';

export const LIST_BODY_CLASS_NAME = 'flex w-full flex-col gap-3 self-start px-4 pt-1 pb-6 3xl:mx-auto 3xl:w-4/5';

interface ListToolbarProps<FilterType extends string, SortKeyType extends string> {
    attentionFilter?: FilterType;
    counts: Record<FilterType, number>;
    defaultSortDirections: Record<SortKeyType, SortDirectionType>;
    filterLabels: Record<FilterType, string>;
    filters: FilterType[];
    groupLabel?: string;
    grouped?: boolean;
    onFilterChange: (filter: FilterType) => void;
    onGroupedChange?: (grouped: boolean) => void;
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

    const attentionCount = attentionFilter ? counts[attentionFilter] : 0;

    const filterApplied = statusFilter !== filters[0];

    const sortOnly = filters.length < 2;

    const buttonLabel = sortOnly
        ? `Sort by ${sortKeyLabels[sort.key]}, ${sortDirectionLabel(sort.key, sort.direction)}`
        : `Filter and sort, showing ${filterLabels[statusFilter]}${attentionCount > 0 ? `, ${attentionCount} need attention` : ''}`;

    return (
        <div className="flex min-w-0 items-center gap-2">
            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    <Button
                        aria-label={buttonLabel}
                        className={twMerge(
                            'relative shrink-0',
                            filterApplied &&
                                'border-stroke-brand-secondary bg-surface-brand-secondary text-content-brand-primary hover:bg-surface-brand-secondary hover:text-content-brand-primary'
                        )}
                        icon={sortOnly ? <ArrowUpDownIcon /> : <ListFilterIcon />}
                        size="sm"
                        variant="outline"
                    >
                        {sortOnly ? sortKeyLabels[sort.key] : filterLabels[statusFilter]}

                        {attentionCount > 0 && statusFilter !== attentionFilter && (
                            <span
                                aria-hidden="true"
                                className="absolute -top-0.5 -right-0.5 size-2 rounded-full bg-content-destructive-primary"
                            />
                        )}
                    </Button>
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end" className="w-60">
                    {!sortOnly && (
                        <>
                            <DropdownMenuLabel className="text-xs text-content-neutral-secondary">
                                Status
                            </DropdownMenuLabel>

                            <DropdownMenuRadioGroup
                                onValueChange={(value) => {
                                    if (filters.includes(value as FilterType)) {
                                        onFilterChange(value as FilterType);
                                    }
                                }}
                                value={statusFilter}
                            >
                                {visibleFilters.map((filter) => (
                                    <DropdownMenuRadioItem key={filter} value={filter}>
                                        <span className="flex-1">{filterLabels[filter]}</span>

                                        <span
                                            className={twMerge(
                                                'text-content-neutral-secondary tabular-nums',
                                                filter === attentionFilter &&
                                                    counts[filter] > 0 &&
                                                    'font-semibold text-content-destructive-primary'
                                            )}
                                        >
                                            {counts[filter]}
                                        </span>
                                    </DropdownMenuRadioItem>
                                ))}
                            </DropdownMenuRadioGroup>

                            {groupLabel && (
                                <>
                                    <DropdownMenuSeparator />

                                    <DropdownMenuCheckboxItem
                                        checked={grouped}
                                        onCheckedChange={(checked) => onGroupedChange?.(checked)}
                                    >
                                        {groupLabel}
                                    </DropdownMenuCheckboxItem>
                                </>
                            )}

                            <DropdownMenuSeparator />
                        </>
                    )}

                    <DropdownMenuLabel className="text-xs text-content-neutral-secondary">Sort by</DropdownMenuLabel>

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
                                icon={direction === 'asc' ? <ArrowUpIcon /> : <ArrowDownIcon />}
                                key={direction}
                                label={sortDirectionLabel(sort.key, direction)}
                                value={direction}
                            />
                        ))}
                    </DropdownMenuRadioGroup>
                </DropdownMenuContent>
            </DropdownMenu>

            <div
                className={twMerge(
                    'group/search relative w-8 min-w-0 shrink-0 transition-[width] duration-200 focus-within:w-48 sm:focus-within:w-64',
                    searchText && 'w-48 sm:w-64'
                )}
            >
                <SearchIcon
                    aria-hidden="true"
                    className="pointer-events-none absolute top-1/2 left-2 size-4 -translate-y-1/2 text-content-neutral-secondary"
                />

                <Input
                    aria-label={searchLabel}
                    className={twMerge(
                        'h-8 w-full cursor-pointer pr-0 pl-8 text-ellipsis placeholder:text-transparent focus:cursor-text focus:pr-8 focus:placeholder:text-content-neutral-secondary [&::-webkit-search-cancel-button]:hidden',
                        searchText && 'cursor-text pr-8'
                    )}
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
                    <kbd className="pointer-events-none absolute top-1/2 right-2 hidden -translate-y-1/2 rounded border border-stroke-neutral-secondary px-1.5 font-sans text-xs text-content-neutral-secondary sm:group-focus-within/search:block">
                        /
                    </kbd>
                )}
            </div>
        </div>
    );
};

export default ListToolbar;

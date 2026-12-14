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
import {ArrowDownIcon, ArrowUpDownIcon, ArrowUpIcon, ListFilterIcon} from 'lucide-react';
import {type Ref} from 'react';
import {twMerge} from 'tailwind-merge';

import ListSearchInput from './ListSearchInput';
import {type ListSortI, type SortDirectionType} from './listSort';

export const LIST_CONTAINER_CLASS_NAME = '@container/list2';

export const LIST_BODY_CLASS_NAME = 'flex w-full flex-col gap-3 self-start px-4 pt-1 pb-6 3xl:mx-auto 3xl:w-4/5';

export const LIST_GROUP_HEADER_CLASS_NAME =
    'flex min-h-10 items-center border-b border-stroke-neutral-secondary bg-surface-neutral-secondary/60 py-1.5 pr-3 pl-12';

export interface ListToolbarProps<FilterType extends string, SortKeyType extends string> {
    attentionFilter?: FilterType;
    counts: Record<FilterType, number>;
    defaultSortDirections: Record<SortKeyType, SortDirectionType>;
    filterGroupLabel?: string;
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
    filterGroupLabel = 'Status',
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
                                {filterGroupLabel}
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

            <ListSearchInput
                onSearchTextChange={onSearchTextChange}
                searchInputRef={searchInputRef}
                searchLabel={searchLabel}
                searchPlaceholder={searchPlaceholder}
                searchText={searchText}
            />
        </div>
    );
};

export default ListToolbar;

import {FolderIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {groupProjectsByCategory} from '../utils/projectStatus';

interface CategoryGroupedRowsProps<EntryType extends {category?: {id?: number; name?: string}}> {
    entries: EntryType[];
    grouped: boolean;
    label: string;
    renderRow: (entry: EntryType) => ReactNode;
    rowGridClassName: string;
    viewTransitionNamePrefix: string;
}

const CategoryGroupedRows = <EntryType extends {category?: {id?: number; name?: string}}>({
    entries,
    grouped,
    label,
    renderRow,
    rowGridClassName,
    viewTransitionNamePrefix,
}: CategoryGroupedRowsProps<EntryType>) => {
    if (!grouped) {
        return <ul aria-label={label}>{entries.map(renderRow)}</ul>;
    }

    return (
        <ul>
            {groupProjectsByCategory(entries).map((categoryGroup) => (
                <li
                    className="border-b border-stroke-neutral-secondary last:border-b-0"
                    key={categoryGroup.categoryId ?? 'none'}
                >
                    <h3
                        className={twMerge(
                            rowGridClassName,
                            'min-h-10 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary/60 py-1.5'
                        )}
                        style={{
                            viewTransitionName: `${viewTransitionNamePrefix}-category-${categoryGroup.categoryId ?? 'none'}`,
                        }}
                    >
                        <span className="col-[2/-1] flex min-w-0 items-center gap-2">
                            <FolderIcon
                                aria-hidden="true"
                                className="size-4 flex-none text-content-neutral-secondary"
                            />

                            <span className="truncate text-sm font-semibold text-content-neutral-primary">
                                {categoryGroup.categoryName}
                            </span>

                            <span className="text-xs text-content-neutral-secondary tabular-nums">
                                {categoryGroup.projects.length}
                            </span>
                        </span>
                    </h3>

                    <ul aria-label={categoryGroup.categoryName}>{categoryGroup.projects.map(renderRow)}</ul>
                </li>
            ))}
        </ul>
    );
};

export default CategoryGroupedRows;

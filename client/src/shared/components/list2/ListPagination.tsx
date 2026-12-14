import Button from '@/components/Button/Button';
import {ChevronLeftIcon, ChevronRightIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

interface ListPaginationProps {
    label: string;
    onNextPage: () => void;
    onPreviousPage: () => void;
    page: number;
    pageSize?: number;
    totalElements?: number;
    totalPages: number;
}

const ListPagination = ({
    label,
    onNextPage,
    onPreviousPage,
    page,
    pageSize,
    totalElements,
    totalPages,
}: ListPaginationProps) => {
    const showRange = !!pageSize && totalElements !== undefined;

    return (
        <nav aria-label={label} className="flex items-center gap-2">
            {showRange && (
                <span className="flex-1 text-sm text-content-neutral-secondary tabular-nums">
                    {`Showing ${Math.min(page * pageSize + 1, totalElements)} to ${Math.min((page + 1) * pageSize, totalElements)} of ${totalElements} results`}
                </span>
            )}

            {totalPages > 1 && (
                <>
                    <span
                        className={twMerge(
                            'text-sm text-content-neutral-secondary tabular-nums',
                            !showRange && 'ml-auto'
                        )}
                    >{`Page ${page + 1} of ${totalPages}`}</span>

                    <Button
                        disabled={page === 0}
                        icon={<ChevronLeftIcon />}
                        label="Previous"
                        onClick={onPreviousPage}
                        size="sm"
                        variant="outline"
                    />

                    <Button disabled={page + 1 >= totalPages} onClick={onNextPage} size="sm" variant="outline">
                        Next
                        <ChevronRightIcon />
                    </Button>
                </>
            )}
        </nav>
    );
};

export default ListPagination;

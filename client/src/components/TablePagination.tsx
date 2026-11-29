import {
    Pagination,
    PaginationContent,
    PaginationItem,
    PaginationLink,
    PaginationNext,
    PaginationPrevious,
} from '@/components/ui/pagination';
import {useCallback} from 'react';

const visiblePageButtonCount = 6;

interface TablePaginationProps {
    pageNumber: number;
    pageSize: number;
    totalElements: number;
    totalPages: number;
    onClick: (pageNumber: number) => void;
}

const TablePagination = ({onClick, pageNumber, pageSize, totalElements, totalPages}: TablePaginationProps) => {
    const renderPageLinks = useCallback(() => {
        if (totalPages === 0) {
            return null;
        }

        let numberOfButtons = totalPages < visiblePageButtonCount ? totalPages : visiblePageButtonCount;

        const pageIndices = [pageNumber];
        numberOfButtons--;

        for (let itemIndex = 0; itemIndex < numberOfButtons; itemIndex++) {
            const pageNumberBefore = pageIndices[0] - 1;
            const pageNumberAfter = pageIndices[pageIndices.length - 1] + 1;

            if (pageNumberBefore >= 0 && (itemIndex < numberOfButtons / 2 || pageNumberAfter > totalPages - 1)) {
                pageIndices.unshift(pageNumberBefore);
            } else {
                pageIndices.push(pageNumberAfter);
            }
        }

        return pageIndices.map((pageIndexToMap) => (
            <PaginationItem key={`pagination_item_${pageIndexToMap}`}>
                <PaginationLink
                    href="#"
                    isActive={pageIndexToMap === pageNumber}
                    onClick={(event) => {
                        event.preventDefault();

                        onClick(pageIndexToMap);
                    }}
                >
                    {pageIndexToMap + 1}
                </PaginationLink>
            </PaginationItem>
        ));
    }, [pageNumber, totalPages, onClick]);

    const paginationStart = pageNumber * pageSize + 1;
    const paginationEnd = Math.min(totalElements, (pageNumber + 1) * pageSize);

    return (
        <Pagination className="w-full">
            <PaginationContent className="w-full">
                <p className="flex-1 px-4 py-2.5 text-sm text-content-neutral-secondary">
                    Showing {paginationStart} to {paginationEnd} of {totalElements} results
                </p>

                {totalPages > 1 && (
                    <>
                        {pageNumber > 0 && (
                            <PaginationItem>
                                <PaginationPrevious
                                    href="#"
                                    onClick={(event) => {
                                        event.preventDefault();

                                        onClick(pageNumber - 1);
                                    }}
                                />
                            </PaginationItem>
                        )}

                        {renderPageLinks()}

                        {pageNumber < totalPages - 1 && (
                            <PaginationItem>
                                <PaginationNext
                                    href="#"
                                    onClick={(event) => {
                                        event.preventDefault();

                                        if (pageNumber < totalPages - 1) {
                                            onClick(pageNumber + 1);
                                        }
                                    }}
                                />
                            </PaginationItem>
                        )}
                    </>
                )}
            </PaginationContent>
        </Pagination>
    );
};

export default TablePagination;

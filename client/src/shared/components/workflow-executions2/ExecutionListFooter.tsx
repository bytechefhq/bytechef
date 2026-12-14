import ListFooter from '@/shared/components/list2/ListFooter';
import ListPagination from '@/shared/components/list2/ListPagination';

interface ExecutionPageI {
    size?: number;
    totalElements?: number;
    totalPages?: number;
}

interface ExecutionListFooterProps {
    executionPage?: ExecutionPageI;
    onPageChange: (pageNumber: number) => void;
    pageNumber: number;
}

const ExecutionListFooter = ({executionPage, onPageChange, pageNumber}: ExecutionListFooterProps) => {
    if (!executionPage?.totalPages) {
        return null;
    }

    return (
        <ListFooter>
            <ListPagination
                label="Execution pages"
                onNextPage={() => onPageChange(pageNumber + 1)}
                onPreviousPage={() => onPageChange(pageNumber - 1)}
                page={pageNumber}
                pageSize={executionPage.size}
                totalElements={executionPage.totalElements}
                totalPages={executionPage.totalPages}
            />
        </ListFooter>
    );
};

export default ExecutionListFooter;

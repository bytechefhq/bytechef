import Button from '@/components/Button/Button';
import {ChevronLeftIcon, ChevronRightIcon} from 'lucide-react';

interface AuditEventsPagination2Props {
    onNextPage: () => void;
    onPreviousPage: () => void;
    page: number;
    totalPages: number;
}

const AuditEventsPagination2 = ({onNextPage, onPreviousPage, page, totalPages}: AuditEventsPagination2Props) => (
    <nav aria-label="Audit events pages" className="flex items-center justify-end gap-2">
        <span className="text-sm text-content-neutral-secondary tabular-nums">{`Page ${page + 1} of ${totalPages}`}</span>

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
    </nav>
);

export default AuditEventsPagination2;

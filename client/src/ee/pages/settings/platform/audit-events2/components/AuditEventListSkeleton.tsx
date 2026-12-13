import {Skeleton} from '@/components/ui/skeleton';
import {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {
    LIST_COLUMN_HEADER_ROW_CLASS_NAME,
    ListSkeletonText,
    ListTableSkeleton,
} from '@/shared/components/list2/ListTable';
import {twMerge} from 'tailwind-merge';

import {AUDIT_EVENT_ROW_AREA_CLASS_NAMES, AUDIT_EVENT_ROW_GRID_CLASS_NAME} from './auditEventRowGrid';

export const AuditEventListColumnHeader = () => (
    <div className={twMerge(AUDIT_EVENT_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
        <span className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.eventType, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Event Type
        </span>

        <span className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.principal, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Principal
        </span>

        <span className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.platform, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Platform
        </span>

        <span className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.result, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Result
        </span>

        <span className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.date, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>Date</span>
    </div>
);

const AuditEventListSkeleton = () => (
    <ListTableSkeleton
        columnHeader={<AuditEventListColumnHeader />}
        label="Loading audit events"
        renderSkeletonRow={() => (
            <>
                <ListSkeletonText className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.eventType, 'w-40')} />

                <ListSkeletonText className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.principal, 'w-36')} />

                <ListSkeletonText className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.platform, 'w-20')} />

                <Skeleton className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.result, 'h-5 w-16 rounded-full')} />

                <ListSkeletonText className={twMerge(AUDIT_EVENT_ROW_AREA_CLASS_NAMES.date, 'w-32')} />
            </>
        )}
        rowGridClassName={AUDIT_EVENT_ROW_GRID_CLASS_NAME}
    />
);

export default AuditEventListSkeleton;

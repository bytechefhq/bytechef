import {Skeleton} from '@/components/ui/skeleton';
import {ListSkeletonText, ListTableSkeleton} from '@/shared/components/list2/ListTable';
import {twMerge} from 'tailwind-merge';

import ExecutionListColumnHeader, {type ExecutionListColumnLabelsI} from './ExecutionListColumnHeader';
import {EXECUTION_ROW_AREA_CLASS_NAMES, EXECUTION_ROW_GRID_CLASS_NAME} from './executionRowGrid';

const ExecutionListSkeleton = (columnLabels: ExecutionListColumnLabelsI) => (
    <ListTableSkeleton
        columnHeader={<ExecutionListColumnHeader {...columnLabels} />}
        label="Loading executions"
        renderSkeletonRow={() => (
            <>
                <Skeleton className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.status, 'h-5 w-20 rounded-full')} />

                <ListSkeletonText className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.name, 'w-40')} />

                <ListSkeletonText className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.context, 'w-28')} />

                <ListSkeletonText className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.detail, 'w-28')} />

                <ListSkeletonText className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.version, 'w-8')} />

                <ListSkeletonText className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.duration, 'w-12')} />

                <ListSkeletonText className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.date, 'w-32')} />
            </>
        )}
        rowGridClassName={EXECUTION_ROW_GRID_CLASS_NAME}
    />
);

export default ExecutionListSkeleton;

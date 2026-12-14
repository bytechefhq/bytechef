import {Skeleton} from '@/components/ui/skeleton';
import {ListSkeletonText, ListTableSkeleton} from '@/shared/components/list2/ListTable';
import {twMerge} from 'tailwind-merge';

import ExternalInvocationListColumnHeader from './ExternalInvocationListColumnHeader';
import {type ExternalInvocationListItemI} from './externalInvocationListColumns';
import {
    EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES,
    getExternalInvocationRowGridClassName,
} from './externalInvocationRowGrid';
import useExternalInvocationListTable from './useExternalInvocationListTable';

const EMPTY_ITEMS: ExternalInvocationListItemI[] = [];

interface ExternalInvocationListSkeletonProps {
    showConnectedUser?: boolean;
}

const ExternalInvocationListSkeleton = ({showConnectedUser = false}: ExternalInvocationListSkeletonProps) => {
    const externalInvocationListTable = useExternalInvocationListTable({items: EMPTY_ITEMS, showConnectedUser});

    return (
        <ListTableSkeleton
            columnHeader={
                <ExternalInvocationListColumnHeader
                    showConnectedUser={showConnectedUser}
                    table={externalInvocationListTable}
                />
            }
            label="Loading external invocations"
            renderSkeletonRow={() => (
                <>
                    <Skeleton className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.type, 'size-4')} />

                    <Skeleton
                        className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.status, 'h-5 w-20 rounded-full')}
                    />

                    <ListSkeletonText className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.name, 'w-40')} />

                    <ListSkeletonText className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.server, 'w-28')} />

                    {showConnectedUser && (
                        <ListSkeletonText className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.user, 'w-24')} />
                    )}

                    <ListSkeletonText className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.target, 'w-36')} />

                    <ListSkeletonText className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.duration, 'w-12')} />

                    <ListSkeletonText className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.date, 'w-32')} />
                </>
            )}
            rowGridClassName={getExternalInvocationRowGridClassName(showConnectedUser)}
        />
    );
};

export default ExternalInvocationListSkeleton;

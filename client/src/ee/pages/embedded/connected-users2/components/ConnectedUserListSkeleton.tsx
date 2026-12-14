import {Skeleton} from '@/components/ui/skeleton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {twMerge} from 'tailwind-merge';

import useConnectedUserListTable from '../hooks/useConnectedUserListTable';
import ConnectedUserListColumnHeader from './ConnectedUserListColumnHeader';
import {type ConnectedUserListItemI} from './connectedUserListColumns';
import {CONNECTED_USER_ROW_AREA_CLASS_NAMES, CONNECTED_USER_ROW_GRID_CLASS_NAME} from './connectedUserRowGrid';

const SKELETON_ROW_COUNT = 8;

const EMPTY_ITEMS: ConnectedUserListItemI[] = [];

const ConnectedUserListSkeleton = () => {
    const connectedUserListTable = useConnectedUserListTable(EMPTY_ITEMS);

    return (
        <div
            aria-busy="true"
            aria-label="Loading connected users"
            className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
        >
            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                <ConnectedUserListColumnHeader table={connectedUserListTable} />

                {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                    <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                        <div className={twMerge(CONNECTED_USER_ROW_GRID_CLASS_NAME, 'min-h-14 py-2')}>
                            <Skeleton className={twMerge(CONNECTED_USER_ROW_AREA_CLASS_NAMES.check, 'size-4')} />

                            <div className={twMerge(CONNECTED_USER_ROW_AREA_CLASS_NAMES.name, 'flex flex-col gap-1')}>
                                <Skeleton className="h-4 w-36" />

                                <Skeleton className="h-3 w-48" />
                            </div>

                            <Skeleton
                                className={twMerge(CONNECTED_USER_ROW_AREA_CLASS_NAMES.integrations, 'h-5 w-16')}
                            />

                            <Skeleton className={twMerge(CONNECTED_USER_ROW_AREA_CLASS_NAMES.status, 'h-4 w-20')} />

                            <Skeleton className={twMerge(CONNECTED_USER_ROW_AREA_CLASS_NAMES.date, 'h-4 w-20')} />

                            <span className={twMerge(CONNECTED_USER_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                        </div>
                    </div>
                ))}
            </div>
        </div>
    );
};

export default ConnectedUserListSkeleton;

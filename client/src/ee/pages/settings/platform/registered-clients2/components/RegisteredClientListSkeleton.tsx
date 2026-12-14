import {ListSkeletonText, ListTableSkeleton} from '@/shared/components/list2/ListTable';
import {twMerge} from 'tailwind-merge';

import useRegisteredClientListTable from '../hooks/useRegisteredClientListTable';
import {
    REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES,
    REGISTERED_CLIENT_ROW_GRID_CLASS_NAME,
    type RegisteredClientListItemI,
} from '../utils/registeredClientList';
import RegisteredClientListColumnHeader from './RegisteredClientListColumnHeader';

const SKELETON_ITEMS: RegisteredClientListItemI[] = [];

const RegisteredClientListSkeleton = () => {
    const registeredClientListTable = useRegisteredClientListTable({items: SKELETON_ITEMS});

    return (
        <ListTableSkeleton
            columnHeader={<RegisteredClientListColumnHeader table={registeredClientListTable} />}
            label="Loading OAuth2 clients"
            renderSkeletonRow={() => (
                <>
                    <span className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.expand, 'size-6')} />

                    <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.name, 'w-40')} />

                    <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.clientId, 'w-32')} />

                    <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.scopes, 'w-24')} />

                    <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.issued, 'w-20')} />

                    <ListSkeletonText className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.grants, 'w-14')} />

                    <span className={twMerge(REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                </>
            )}
            rowGridClassName={REGISTERED_CLIENT_ROW_GRID_CLASS_NAME}
        />
    );
};

export default RegisteredClientListSkeleton;

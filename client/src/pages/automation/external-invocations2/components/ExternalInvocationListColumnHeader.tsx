import {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME} from '@/shared/components/list2/ListTable';
import {twMerge} from 'tailwind-merge';

import {
    EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES,
    getExternalInvocationRowGridClassName,
} from './externalInvocationRowGrid';

const ExternalInvocationListColumnHeader = ({showConnectedUser}: {showConnectedUser: boolean}) => (
    <div
        className={twMerge(getExternalInvocationRowGridClassName(showConnectedUser), LIST_COLUMN_HEADER_ROW_CLASS_NAME)}
    >
        <span className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.status, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Status
        </span>

        <span className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.name, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Name
        </span>

        <span className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.server, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Server
        </span>

        {showConnectedUser && (
            <span
                className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.user, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            >
                Connected user
            </span>
        )}

        <span className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.target, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Target
        </span>

        <span
            className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.duration, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
        >
            Duration
        </span>

        <span className={twMerge(EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.date, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Date
        </span>
    </div>
);

export default ExternalInvocationListColumnHeader;

import {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_COLUMN_HEADER_ROW_CLASS_NAME} from '@/shared/components/list2/ListTable';
import {twMerge} from 'tailwind-merge';

import {EXECUTION_ROW_AREA_CLASS_NAMES, EXECUTION_ROW_GRID_CLASS_NAME} from './executionRowGrid';

export interface ExecutionListColumnLabelsI {
    contextLabel: string;
    detailLabel: string;
    nameLabel?: string;
}

const ExecutionListColumnHeader = ({contextLabel, detailLabel, nameLabel = 'Workflow'}: ExecutionListColumnLabelsI) => (
    <div className={twMerge(EXECUTION_ROW_GRID_CLASS_NAME, LIST_COLUMN_HEADER_ROW_CLASS_NAME)}>
        <span className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.status, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Status
        </span>

        <span className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.name, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            {nameLabel}
        </span>

        <span className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.context, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            {contextLabel}
        </span>

        <span className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.detail, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            {detailLabel}
        </span>

        <span className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.version, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Version
        </span>

        <span className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.duration, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Duration
        </span>

        <span className={twMerge(EXECUTION_ROW_AREA_CLASS_NAMES.date, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}>
            Started
        </span>
    </div>
);

export default ExecutionListColumnHeader;

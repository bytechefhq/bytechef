import {type ListStatusChipOptionI} from '@/shared/components/list2/ListStatusChips';

export const EXECUTION_STATUS_CHIP_OPTIONS: ListStatusChipOptionI[] = [
    {label: 'All'},
    {label: 'Running', value: 'STARTED'},
    {label: 'Waiting', value: 'WAITING'},
    {label: 'Completed', value: 'COMPLETED'},
    {label: 'Failed', value: 'FAILED'},
    {label: 'Stopped', value: 'STOPPED'},
];

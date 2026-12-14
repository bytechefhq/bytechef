import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {InvocationTypeCell} from '@/pages/automation/external-invocations/components/ExternalInvocationsTable';
import {
    type ExternalInvocationLogItemType,
    STATUS_STYLE_TYPES,
} from '@/pages/automation/external-invocations/utils/externalInvocationLabels';
import {type ListDataTableFeaturesType} from '@/shared/components/list2/ListDataTable';
import {LIST_ROW_NAME_BUTTON_CLASS_NAME} from '@/shared/components/list2/ListTable';
import {createColumnHelper} from '@tanstack/react-table';
import {format} from 'date-fns';
import {type ReactNode} from 'react';

const DATE_FORMAT = 'MMM d, h:mm:ss a';

const FULL_DATE_FORMAT = "EEEE, MMM d, yyyy 'at' h:mm:ss a";

export interface ExternalInvocationListItemI {
    connectedUser: string;
    createdDate?: Date;
    duration?: string;
    externalInvocationLog: ExternalInvocationLogItemType;
    id: string;
    menu?: ReactNode;
    name: string;
    onSelect: () => void;
    serverLabel: string;
    status: string;
    target: string;
}

const columnHelper = createColumnHelper<ListDataTableFeaturesType, ExternalInvocationListItemI>();

const typeColumn = columnHelper.display({
    cell: ({row}) => <InvocationTypeCell externalInvocationLog={row.original.externalInvocationLog} />,
    id: 'type',
});

const statusColumn = columnHelper.accessor('status', {
    cell: (info) => (
        <Badge
            className="border-transparent uppercase"
            label={info.getValue()}
            styleType={STATUS_STYLE_TYPES[info.getValue()] || 'secondary-filled'}
            weight="semibold"
        />
    ),
    header: 'Status',
});

const nameColumn = columnHelper.accessor('name', {
    cell: ({row}) => (
        <button
            className={LIST_ROW_NAME_BUTTON_CLASS_NAME}
            onClick={row.original.onSelect}
            title={row.original.name}
            type="button"
        >
            {row.original.name}
        </button>
    ),
    header: 'Name',
});

const serverColumn = columnHelper.accessor('serverLabel', {
    cell: (info) => <span title={info.getValue()}>{info.getValue()}</span>,
    header: 'Server',
    id: 'server',
});

const userColumn = columnHelper.accessor('connectedUser', {
    cell: (info) => info.getValue(),
    header: 'Connected user',
    id: 'user',
});

const targetColumn = columnHelper.accessor('target', {
    cell: (info) => <span title={info.getValue()}>{info.getValue()}</span>,
    header: 'Target',
});

const durationColumn = columnHelper.accessor('duration', {cell: (info) => info.getValue(), header: 'Duration'});

const dateColumn = columnHelper.accessor('createdDate', {
    cell: (info) => {
        const createdDate = info.getValue();

        if (!createdDate) {
            return null;
        }

        return (
            <Tooltip>
                <TooltipTrigger asChild>
                    <time
                        className="text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                        dateTime={createdDate.toISOString()}
                    >
                        {format(createdDate, DATE_FORMAT)}
                    </time>
                </TooltipTrigger>

                <TooltipContent>{format(createdDate, FULL_DATE_FORMAT)}</TooltipContent>
            </Tooltip>
        );
    },
    header: 'Date',
    id: 'date',
});

const menuColumn = columnHelper.display({cell: ({row}) => row.original.menu, id: 'menu'});

export const getExternalInvocationListColumns = (showConnectedUser: boolean) =>
    showConnectedUser
        ? columnHelper.columns([
              typeColumn,
              statusColumn,
              nameColumn,
              serverColumn,
              userColumn,
              targetColumn,
              durationColumn,
              dateColumn,
              menuColumn,
          ])
        : columnHelper.columns([
              typeColumn,
              statusColumn,
              nameColumn,
              serverColumn,
              targetColumn,
              durationColumn,
              dateColumn,
              menuColumn,
          ]);

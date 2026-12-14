import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Checkbox} from '@/components/ui/checkbox';
import {ComponentDefinitionBasic} from '@/ee/shared/middleware/embedded/configuration';
import {ConnectedUser, CredentialStatus} from '@/ee/shared/middleware/embedded/connected-user';
import {type ListDataTableFeaturesType} from '@/shared/components/list2/ListDataTable';
import {type HeaderContext, createColumnHelper} from '@tanstack/react-table';
import {format} from 'date-fns';
import {ComponentIcon} from 'lucide-react';
import {createContext, useContext} from 'react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

import {useConnectedUserRowActions} from '../hooks/useConnectedUserRowActions';
import {CONNECTED_USER_CREDENTIAL_STATUS_LABELS} from '../utils/connectedUsersSearchParams';

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

export interface ConnectedUserListItemI {
    connectedUser: ConnectedUser;
    displayName: string;
    id: string;
    onOpen: () => void;
    onSelectedChange: (selected: boolean) => void;
    selected: boolean;
}

export interface ConnectedUserListContextI {
    componentDefinitions?: ComponentDefinitionBasic[];
    onSelectAllChange?: (selected: boolean) => void;
}

export const ConnectedUserListContext = createContext<ConnectedUserListContextI>({});

interface ConnectedUserListCellProps {
    item: ConnectedUserListItemI;
}

const ConnectedUserSelectAllHeader = ({
    table,
}: HeaderContext<ListDataTableFeaturesType, ConnectedUserListItemI, unknown>) => {
    const {onSelectAllChange} = useContext(ConnectedUserListContext);

    if (!onSelectAllChange) {
        return null;
    }

    const rows = table.getRowModel().rows;

    const selectedCount = rows.filter((row) => row.original.selected).length;

    return (
        <Checkbox
            aria-label="Select all"
            checked={
                rows.length > 0 && selectedCount === rows.length ? true : selectedCount > 0 ? 'indeterminate' : false
            }
            onCheckedChange={(checked) => onSelectAllChange(checked === true)}
        />
    );
};

const ConnectedUserIntegrationsCell = ({connectedUser}: {connectedUser: ConnectedUser}) => {
    const {componentDefinitions} = useContext(ConnectedUserListContext);

    const componentNames = Array.from(
        new Set(
            (connectedUser.integrationInstances ?? [])
                .map((integrationInstance) => integrationInstance.componentName)
                .filter((componentName): componentName is string => !!componentName)
        )
    );

    return (
        <>
            {componentNames.map((componentName) => {
                const componentDefinition = componentDefinitions?.find(
                    (componentDefinition) => componentDefinition.name === componentName
                );

                const componentTitle = componentDefinition?.title || componentName;

                return (
                    <Tooltip key={componentName}>
                        <TooltipTrigger asChild>
                            <span aria-label={componentTitle} data-interactive role="img">
                                {componentDefinition?.icon ? (
                                    <InlineSVG className="size-5 shrink-0" src={componentDefinition.icon} />
                                ) : (
                                    <ComponentIcon className="size-5 shrink-0 text-content-neutral-secondary" />
                                )}
                            </span>
                        </TooltipTrigger>

                        <TooltipContent>{componentTitle}</TooltipContent>
                    </Tooltip>
                );
            })}
        </>
    );
};

const ConnectedUserNameCell = ({item}: ConnectedUserListCellProps) => {
    const {connectedUser, displayName, onOpen} = item;

    const secondaryLine = connectedUser.name
        ? [connectedUser.externalId, connectedUser.email].filter(Boolean).join(' · ')
        : connectedUser.email;

    return (
        <>
            <span className="flex min-w-0 items-center gap-2">
                <button
                    className={twMerge(
                        'min-w-0 truncate rounded-sm text-left text-sm font-medium underline-offset-4 group-hover/list-row:underline focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                        !connectedUser.enabled && 'text-content-neutral-secondary'
                    )}
                    onClick={onOpen}
                    type="button"
                >
                    {displayName}
                </button>

                {!connectedUser.enabled && (
                    <Badge className="shrink-0" label="Disabled" styleType="secondary-filled" weight="semibold" />
                )}
            </span>

            {secondaryLine && <span className="truncate text-xs text-content-neutral-secondary">{secondaryLine}</span>}
        </>
    );
};

const ConnectedUserStatusCell = ({connectedUser}: {connectedUser: ConnectedUser}) => {
    const integrationInstances = connectedUser.integrationInstances ?? [];

    const credentialStatus =
        integrationInstances.length === 0
            ? undefined
            : integrationInstances.some(
                    (integrationInstance) => integrationInstance.credentialStatus === CredentialStatus.Invalid
                )
              ? CredentialStatus.Invalid
              : CredentialStatus.Valid;

    return (
        <>
            <span
                aria-hidden="true"
                className={twMerge(
                    'size-2 shrink-0 rounded-full',
                    credentialStatus === CredentialStatus.Valid && 'bg-success',
                    credentialStatus === CredentialStatus.Invalid && 'bg-destructive',
                    !credentialStatus && 'bg-stroke-neutral-tertiary'
                )}
            />

            <span
                className={twMerge(
                    'whitespace-nowrap',
                    credentialStatus === CredentialStatus.Invalid
                        ? 'text-content-destructive-primary'
                        : 'text-content-neutral-secondary'
                )}
            >
                {credentialStatus ? CONNECTED_USER_CREDENTIAL_STATUS_LABELS[credentialStatus] : 'No integrations'}
            </span>
        </>
    );
};

const ConnectedUserCreatedDateCell = ({createdDate}: {createdDate?: Date}) => {
    if (!createdDate) {
        return null;
    }

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <span className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums">
                    <span className="sr-only">Created </span>

                    {format(createdDate, DATE_FORMAT)}
                </span>
            </TooltipTrigger>

            <TooltipContent>{`Created ${format(createdDate, DATE_TIME_FORMAT)}`}</TooltipContent>
        </Tooltip>
    );
};

const ConnectedUserMenuCell = ({item}: ConnectedUserListCellProps) => {
    const {dialogs, menu} = useConnectedUserRowActions(item.connectedUser, item.displayName, item.onOpen);

    return (
        <>
            {menu}

            {dialogs}
        </>
    );
};

const columnHelper = createColumnHelper<ListDataTableFeaturesType, ConnectedUserListItemI>();

export const CONNECTED_USER_LIST_COLUMNS = columnHelper.columns([
    columnHelper.display({
        cell: ({row}) => (
            <Checkbox
                aria-label={`Select ${row.original.displayName}`}
                checked={row.original.selected}
                onCheckedChange={(checked) => row.original.onSelectedChange(checked === true)}
            />
        ),
        header: ConnectedUserSelectAllHeader,
        id: 'check',
    }),
    columnHelper.accessor('displayName', {
        cell: ({row}) => <ConnectedUserNameCell item={row.original} />,
        header: 'Connected user',
        id: 'name',
    }),
    columnHelper.display({
        cell: ({row}) => <ConnectedUserIntegrationsCell connectedUser={row.original.connectedUser} />,
        header: 'Integrations',
        id: 'integrations',
    }),
    columnHelper.display({
        cell: ({row}) => <ConnectedUserStatusCell connectedUser={row.original.connectedUser} />,
        header: 'Connections',
        id: 'status',
    }),
    columnHelper.accessor((item) => item.connectedUser.createdDate, {
        cell: (info) => <ConnectedUserCreatedDateCell createdDate={info.getValue()} />,
        header: 'Created',
        id: 'date',
    }),
    columnHelper.display({cell: ({row}) => <ConnectedUserMenuCell item={row.original} />, id: 'menu'}),
]);

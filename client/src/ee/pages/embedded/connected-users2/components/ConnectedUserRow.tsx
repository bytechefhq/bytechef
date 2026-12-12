import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Checkbox} from '@/components/ui/checkbox';
import {ComponentDefinitionBasic} from '@/ee/shared/middleware/embedded/configuration';
import {ConnectedUser, CredentialStatus} from '@/ee/shared/middleware/embedded/connected-user';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {format} from 'date-fns';
import {ComponentIcon} from 'lucide-react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

import {useConnectedUserRowActions} from '../hooks/useConnectedUserRowActions';
import {CONNECTED_USER_CREDENTIAL_STATUS_LABELS} from '../utils/connectedUsersSearchParams';
import {CONNECTED_USER_ROW_AREA_CLASS_NAMES, CONNECTED_USER_ROW_GRID_CLASS_NAME} from './connectedUserRowGrid';

const INTERACTIVE_SELECTORS = [
    ...ROW_INTERACTIVE_SELECTORS,
    '[role="dialog"]',
    '[role="alertdialog"]',
    '[role="menu"]',
];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface ConnectedUserRowProps {
    componentDefinitions?: ComponentDefinitionBasic[];
    connectedUser: ConnectedUser;
    onOpen: () => void;
    onSelectedChange: (selected: boolean) => void;
    selected: boolean;
}

const ConnectedUserRow = ({
    componentDefinitions,
    connectedUser,
    onOpen,
    onSelectedChange,
    selected,
}: ConnectedUserRowProps) => {
    const displayName = connectedUser.name || connectedUser.externalId;

    const {dialogs, menu} = useConnectedUserRowActions(connectedUser, displayName, onOpen);

    const integrationInstances = connectedUser.integrationInstances ?? [];

    const componentNames = Array.from(
        new Set(
            integrationInstances
                .map((integrationInstance) => integrationInstance.componentName)
                .filter((componentName): componentName is string => !!componentName)
        )
    );

    const credentialStatus =
        integrationInstances.length === 0
            ? undefined
            : integrationInstances.some(
                    (integrationInstance) => integrationInstance.credentialStatus === CredentialStatus.Invalid
                )
              ? CredentialStatus.Invalid
              : CredentialStatus.Valid;

    const secondaryLine = connectedUser.name
        ? [connectedUser.externalId, connectedUser.email].filter(Boolean).join(' · ')
        : connectedUser.email;

    return (
        <li
            className="group/list-row border-b border-stroke-neutral-secondary bg-background last:border-b-0"
            data-connected-user-id={connectedUser.id}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <div
                className={twMerge(
                    CONNECTED_USER_ROW_GRID_CLASS_NAME,
                    'min-h-14 cursor-pointer py-2 transition-colors hover:bg-surface-neutral-primary-hover',
                    selected && 'bg-surface-neutral-primary-hover'
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        onOpen();
                    }
                }}
                role="presentation"
            >
                <div className={CONNECTED_USER_ROW_AREA_CLASS_NAMES.check}>
                    <Checkbox
                        aria-label={`Select ${displayName}`}
                        checked={selected}
                        onCheckedChange={(checked) => onSelectedChange(checked === true)}
                    />
                </div>

                <div className={twMerge(CONNECTED_USER_ROW_AREA_CLASS_NAMES.name, 'flex flex-col')}>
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
                            <Badge
                                className="shrink-0"
                                label="Disabled"
                                styleType="secondary-filled"
                                weight="semibold"
                            />
                        )}
                    </span>

                    {secondaryLine && (
                        <span className="truncate text-xs text-content-neutral-secondary">{secondaryLine}</span>
                    )}
                </div>

                <div className={CONNECTED_USER_ROW_AREA_CLASS_NAMES.integrations}>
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
                </div>

                <div className={twMerge(CONNECTED_USER_ROW_AREA_CLASS_NAMES.status, 'gap-1.5 text-sm')}>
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
                        {credentialStatus
                            ? CONNECTED_USER_CREDENTIAL_STATUS_LABELS[credentialStatus]
                            : 'No integrations'}
                    </span>
                </div>

                <div className={CONNECTED_USER_ROW_AREA_CLASS_NAMES.date}>
                    {connectedUser.createdDate && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums">
                                    <span className="sr-only">Created </span>

                                    {format(connectedUser.createdDate, DATE_FORMAT)}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>{`Created ${format(connectedUser.createdDate, DATE_TIME_FORMAT)}`}</TooltipContent>
                        </Tooltip>
                    )}
                </div>

                <div className={CONNECTED_USER_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    {menu}
                </div>
            </div>

            {dialogs}
        </li>
    );
};

export default ConnectedUserRow;

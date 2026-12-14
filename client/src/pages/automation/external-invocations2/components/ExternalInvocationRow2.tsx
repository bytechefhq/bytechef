import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import ExternalInvocationsDropdownMenu from '@/pages/automation/external-invocations/components/ExternalInvocationsDropdownMenu';
import {InvocationTypeCell} from '@/pages/automation/external-invocations/components/ExternalInvocationsTable';
import {
    type ExternalInvocationLogItemType,
    STATUS_STYLE_TYPES,
    targetLabel,
} from '@/pages/automation/external-invocations/utils/externalInvocationLabels';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import formatExecutionDuration from '@/shared/components/workflow-executions2/formatExecutionDuration';
import {format} from 'date-fns';
import {twMerge} from 'tailwind-merge';

import {
    EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES,
    getExternalInvocationRowGridClassName,
} from './externalInvocationRowGrid';

const DATE_FORMAT = 'MMM d, h:mm:ss a';

const FULL_DATE_FORMAT = "EEEE, MMM d, yyyy 'at' h:mm:ss a";

interface ExternalInvocationRow2Props {
    externalInvocationLog: ExternalInvocationLogItemType;
    onOpen: () => void;
    onViewJob?: (jobId: number) => void;
    serverLabel: string;
    showConnectedUser: boolean;
    viewable: boolean;
}

const ExternalInvocationRow2 = ({
    externalInvocationLog,
    onOpen,
    onViewJob,
    serverLabel,
    showConnectedUser,
    viewable,
}: ExternalInvocationRow2Props) => {
    const createdDate =
        externalInvocationLog.createdDate != null ? new Date(Number(externalInvocationLog.createdDate)) : undefined;

    const name = externalInvocationLog.invocationName || targetLabel(externalInvocationLog);

    return (
        <li className={LIST_ROW_CLASS_NAME}>
            <div
                className={twMerge(
                    getExternalInvocationRowGridClassName(showConnectedUser),
                    LIST_ROW_CONTENT_CLASS_NAME,
                    LIST_ROW_HOVER_CLASS_NAME
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event)) {
                        onOpen();
                    }
                }}
                role="presentation"
            >
                <div className={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.type}>
                    <InvocationTypeCell externalInvocationLog={externalInvocationLog} />
                </div>

                <div className={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.status}>
                    <Badge
                        className="border-transparent uppercase"
                        label={externalInvocationLog.status}
                        styleType={STATUS_STYLE_TYPES[externalInvocationLog.status] || 'secondary-filled'}
                        weight="semibold"
                    />
                </div>

                <div className={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.name}>
                    <button className={LIST_ROW_NAME_BUTTON_CLASS_NAME} onClick={onOpen} title={name} type="button">
                        {name}
                    </button>
                </div>

                <div className={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.server} title={serverLabel}>
                    {serverLabel}
                </div>

                {showConnectedUser && (
                    <div className={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.user}>
                        {externalInvocationLog.externalUserId || externalInvocationLog.connectedUserId || '—'}
                    </div>
                )}

                <div
                    className={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.target}
                    title={targetLabel(externalInvocationLog)}
                >
                    {targetLabel(externalInvocationLog)}
                </div>

                <div className={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.duration}>
                    {createdDate &&
                        formatExecutionDuration({
                            endDate: new Date(createdDate.getTime() + externalInvocationLog.durationMs),
                            startDate: createdDate,
                        })}
                </div>

                <div className={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.date}>
                    {createdDate && (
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
                    )}
                </div>

                <div className={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES.menu}>
                    {viewable && onViewJob && (
                        <ExternalInvocationsDropdownMenu
                            jobId={externalInvocationLog.jobId}
                            onViewJob={onViewJob}
                            status={externalInvocationLog.status}
                        />
                    )}
                </div>
            </div>
        </li>
    );
};

export default ExternalInvocationRow2;

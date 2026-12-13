import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AuditEventOutcomeBadge from '@/ee/pages/settings/platform/audit-events/components/AuditEventOutcomeBadge';
import {AUDIT_EVENT_PLATFORMS} from '@/ee/pages/settings/platform/audit-events/constants';
import {AuditEventItemType} from '@/ee/pages/settings/platform/audit-events/types';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {format} from 'date-fns';
import {twMerge} from 'tailwind-merge';

import {AUDIT_EVENT_ROW_AREA_CLASS_NAMES, AUDIT_EVENT_ROW_GRID_CLASS_NAME} from './auditEventRowGrid';

const DATE_FORMAT = 'MMM d, yyyy h:mm a';

const FULL_DATE_FORMAT = "EEEE, MMM d, yyyy 'at' h:mm:ss a";

interface AuditEventRow2Props {
    auditEvent: AuditEventItemType;
    onSelect: (auditEvent: AuditEventItemType) => void;
}

const AuditEventRow2 = ({auditEvent, onSelect}: AuditEventRow2Props) => {
    const eventDate = new Date(auditEvent.eventDate);

    const platformLabel = AUDIT_EVENT_PLATFORMS.find((platform) => platform.value === auditEvent.platform)?.label;

    return (
        <li
            className={LIST_ROW_CLASS_NAME}
            data-audit-event-id={auditEvent.id}
            {...listRowAttributes(`audit-event-${auditEvent.id}`)}
        >
            <div
                className={twMerge(
                    AUDIT_EVENT_ROW_GRID_CLASS_NAME,
                    LIST_ROW_CONTENT_CLASS_NAME,
                    LIST_ROW_HOVER_CLASS_NAME
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event)) {
                        onSelect(auditEvent);
                    }
                }}
                role="presentation"
            >
                <div className={AUDIT_EVENT_ROW_AREA_CLASS_NAMES.eventType}>
                    <button
                        className={LIST_ROW_NAME_BUTTON_CLASS_NAME}
                        onClick={() => onSelect(auditEvent)}
                        title={auditEvent.eventType}
                        type="button"
                    >
                        {auditEvent.eventType}
                    </button>
                </div>

                <div
                    className={twMerge(
                        AUDIT_EVENT_ROW_AREA_CLASS_NAMES.principal,
                        'truncate text-sm text-content-neutral-secondary'
                    )}
                    title={auditEvent.principal}
                >
                    {auditEvent.principal}
                </div>

                <div
                    className={twMerge(
                        AUDIT_EVENT_ROW_AREA_CLASS_NAMES.platform,
                        'truncate text-sm text-content-neutral-secondary'
                    )}
                >
                    {platformLabel || '—'}
                </div>

                <div className={AUDIT_EVENT_ROW_AREA_CLASS_NAMES.result}>
                    <AuditEventOutcomeBadge outcome={auditEvent.outcome} />
                </div>

                <div className={AUDIT_EVENT_ROW_AREA_CLASS_NAMES.date}>
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <time
                                className="text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                dateTime={eventDate.toISOString()}
                            >
                                {format(eventDate, DATE_FORMAT)}
                            </time>
                        </TooltipTrigger>

                        <TooltipContent>{format(eventDate, FULL_DATE_FORMAT)}</TooltipContent>
                    </Tooltip>
                </div>
            </div>
        </li>
    );
};

export default AuditEventRow2;

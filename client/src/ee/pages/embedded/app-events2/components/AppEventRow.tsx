import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {useAppEventListItemActions} from '@/ee/pages/embedded/app-events/components/useAppEventListItemActions';
import {AppEvent} from '@/ee/shared/middleware/embedded/configuration';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {format} from 'date-fns';
import {twMerge} from 'tailwind-merge';

import {APP_EVENT_ROW_AREA_CLASS_NAMES, APP_EVENT_ROW_GRID_CLASS_NAME} from './appEventRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]', 'textarea'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface AppEventRowProps {
    appEvent: AppEvent;
    fieldCount?: number;
    lastModifiedDate?: Date;
}

const AppEventRow = ({appEvent, fieldCount, lastModifiedDate}: AppEventRowProps) => {
    const {dialogs, menu, openEditDialog} = useAppEventListItemActions(appEvent);

    return (
        <li
            aria-label={appEvent.name}
            className="group/list-row border-b border-stroke-neutral-secondary bg-background last:border-b-0"
            data-app-event-id={appEvent.id}
            data-app-event-name={appEvent.name}
            style={{viewTransitionName: `app-event-${appEvent.id}`}}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <div
                className={twMerge(
                    APP_EVENT_ROW_GRID_CLASS_NAME,
                    'min-h-12 cursor-pointer py-2 transition-colors hover:bg-surface-neutral-primary-hover @4xl/list2:py-1.5'
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        openEditDialog();
                    }
                }}
                role="presentation"
            >
                <div className={twMerge(APP_EVENT_ROW_AREA_CLASS_NAMES.name, 'flex min-w-0 items-center gap-2')}>
                    <button
                        className="min-w-0 truncate rounded-sm text-left text-sm font-medium underline-offset-4 group-hover/list-row:underline focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
                        onClick={openEditDialog}
                        type="button"
                    >
                        {appEvent.name}
                    </button>
                </div>

                <div
                    className={twMerge(
                        APP_EVENT_ROW_AREA_CLASS_NAMES.fields,
                        'truncate text-sm text-content-neutral-secondary tabular-nums'
                    )}
                >
                    {fieldCount === undefined ? '—' : `${fieldCount} ${fieldCount === 1 ? 'field' : 'fields'}`}
                </div>

                <div className={APP_EVENT_ROW_AREA_CLASS_NAMES.date}>
                    {lastModifiedDate ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span
                                    className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                    data-interactive
                                >
                                    <span className="sr-only">Modified </span>

                                    {format(lastModifiedDate, DATE_FORMAT)}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>
                                {`Modified ${format(lastModifiedDate, DATE_TIME_FORMAT)}`}

                                {appEvent.lastModifiedBy && ` by ${appEvent.lastModifiedBy}`}
                            </TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-sm text-content-neutral-secondary">—</span>
                    )}
                </div>

                <div className={APP_EVENT_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    {menu}
                </div>
            </div>

            {dialogs}
        </li>
    );
};

export default AppEventRow;

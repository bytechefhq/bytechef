import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {AppEvent} from '@/ee/shared/middleware/embedded/configuration';

import {useAppEventListItemActions} from './useAppEventListItemActions';

interface AppEventListItemProps {
    appEvent: AppEvent;
}

const AppEventListItem = ({appEvent}: AppEventListItemProps) => {
    const {dialogs, menu} = useAppEventListItemActions(appEvent);

    return (
        <li
            className="relative mb-2 flex items-center justify-between rounded border border-border/50 px-3 py-1 hover:bg-surface-neutral-primary-hover"
            key={appEvent.id}
        >
            <div className="flex-1">
                <span className="text-base">{appEvent.name}</span>
            </div>

            <div className="flex justify-end gap-x-6 [&>:last-child]:-ml-3">
                {appEvent.createdDate && (
                    <Tooltip>
                        <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                            <span>
                                {`${appEvent.createdDate?.toLocaleDateString()} ${appEvent.createdDate?.toLocaleTimeString()}`}
                            </span>
                        </TooltipTrigger>

                        <TooltipContent>Created Date</TooltipContent>
                    </Tooltip>
                )}

                {menu}
            </div>

            {dialogs}
        </li>
    );
};

export default AppEventListItem;

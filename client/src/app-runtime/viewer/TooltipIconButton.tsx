import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';

import type {ComponentProps, FocusEvent, ReactElement} from 'react';

interface TooltipIconButtonProps extends Omit<ComponentProps<'button'>, 'children'> {
    icon: ReactElement;
    label: string;
    tooltip?: string;
}

const keepClosedWithoutKeyboard = (event: FocusEvent) => {
    if (!event.target.matches(':focus-visible')) {
        event.preventDefault();
    }
};

export const TooltipIconButton = ({icon, label, tooltip = label, ...props}: TooltipIconButtonProps) => (
    <Tooltip>
        <TooltipTrigger asChild>
            <span className="inline-flex" onFocus={keepClosedWithoutKeyboard}>
                <Button aria-label={label} icon={icon} size="iconSm" type="button" variant="ghost" {...props} />
            </span>
        </TooltipTrigger>

        <TooltipContent>{tooltip}</TooltipContent>
    </Tooltip>
);

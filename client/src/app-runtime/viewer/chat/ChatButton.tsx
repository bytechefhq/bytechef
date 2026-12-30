import Button from '@/components/Button/Button';
import {type ComponentProps, type MouseEvent, useContext} from 'react';

import {EarlyInputGuardContext} from './earlyInputGuardContext';

export type ChatButtonPropsType = Omit<ComponentProps<typeof Button>, 'onClick'> & {onClick: () => void};

export const ChatButton = ({onClick, ...props}: ChatButtonPropsType) => {
    const guard = useContext(EarlyInputGuardContext);

    const click = (event: MouseEvent) => {
        if (guard && !guard.refuseEarlyInput(event)) {
            onClick();
        }
    };

    return (
        <Button
            {...(props as ComponentProps<typeof Button>)}
            onClick={click}
            onKeyDown={guard?.ignoreKeys}
            onKeyUp={guard?.ignoreKeys}
            type="button"
        />
    );
};

// eslint-disable-next-line @typescript-eslint/no-restricted-imports
import {
    AlertDialog,
    AlertDialogAction,
    AlertDialogCancel,
    AlertDialogContent,
    AlertDialogDescription,
    AlertDialogFooter,
    AlertDialogHeader,
    AlertDialogTitle,
} from '@/components/ui/alert-dialog';
import {type MouseEvent, useId} from 'react';

import {useEarlyInputGuard} from './useEarlyInputGuard';

interface LinkDialogProps {
    address: URL;
    onClose: () => void;
    onCloseAutoFocus: () => void;
    onOpen: () => void;
}

export const LinkDialog = ({address, onClose, onCloseAutoFocus, onOpen}: LinkDialogProps) => {
    const {hasMouseMoved, ignoreKeys, isTooEarly} = useEarlyInputGuard();
    const targetId = useId();

    const {hostname, href, protocol} = address;

    const cancel = (event: MouseEvent) => {
        if (isTooEarly(event)) {
            event.preventDefault();
        }
    };

    const open = (event: MouseEvent) => {
        if (isTooEarly(event) || !hasMouseMoved()) {
            event.preventDefault();
        } else {
            onOpen();
        }
    };

    return (
        <AlertDialog onOpenChange={(isOpen) => !isOpen && onClose()} open>
            <AlertDialogContent
                aria-describedby={targetId}
                className="max-h-full overflow-y-auto"
                onCloseAutoFocus={onCloseAutoFocus}
                onKeyDown={ignoreKeys}
                onKeyUp={ignoreKeys}
            >
                <AlertDialogHeader>
                    <AlertDialogTitle>
                        {protocol === 'mailto:'
                            ? 'Open this address outside the app?'
                            : 'Open this page outside the app?'}
                    </AlertDialogTitle>

                    <AlertDialogDescription>
                        An app can put data into an address. Open it only if you expect it.
                    </AlertDialogDescription>
                </AlertDialogHeader>

                {hostname && (
                    <strong className="max-h-40 overflow-y-auto font-semibold break-all" id={targetId}>
                        {hostname}
                    </strong>
                )}

                <div
                    aria-label="Address"
                    className="max-h-40 overflow-y-auto rounded-md border border-stroke-neutral-secondary p-2 text-sm break-all"
                    role="region"
                    tabIndex={0}
                >
                    <span id={hostname ? undefined : targetId}>{href}</span>
                </div>

                <AlertDialogFooter>
                    <AlertDialogCancel onClick={cancel}>Cancel</AlertDialogCancel>

                    <AlertDialogAction onClick={open}>Open</AlertDialogAction>
                </AlertDialogFooter>
            </AlertDialogContent>
        </AlertDialog>
    );
};

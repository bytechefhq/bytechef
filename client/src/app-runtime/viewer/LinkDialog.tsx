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
import {type MouseEvent, useId, useLayoutEffect, useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {useEarlyInputGuard} from './useEarlyInputGuard';

interface LinkDialogProps {
    address: URL;
    onClose: () => void;
    onCloseAutoFocus: () => void;
    onOpen: () => void;
}

const FADE_IN_CLASS = 'duration-200';
const FADE_IN_TIME = 200;

const REFUSED_OPEN_MESSAGE = 'Move the pointer or wait a moment, then choose Open again.';
const REPEATED_REFUSED_OPEN_MESSAGE = `${REFUSED_OPEN_MESSAGE}\u00a0`;

export const LinkDialog = ({address, onClose, onCloseAutoFocus, onOpen}: LinkDialogProps) => {
    const [refusedOpenCount, setRefusedOpenCount] = useState(0);

    const cancelButtonRef = useRef<HTMLButtonElement>(null);

    const {hasMouseMoved, ignoreKeys, refuseEarlyInput} = useEarlyInputGuard(FADE_IN_TIME);
    const targetId = useId();

    const {hostname, href, protocol} = address;

    const refusedOpenMessage = refusedOpenCount % 2 === 0 ? REPEATED_REFUSED_OPEN_MESSAGE : REFUSED_OPEN_MESSAGE;

    const cancel = (event: MouseEvent) => {
        if (refuseEarlyInput(event)) {
            event.preventDefault();
        }
    };

    const open = (event: MouseEvent) => {
        if (refuseEarlyInput(event) || !hasMouseMoved()) {
            event.preventDefault();

            setRefusedOpenCount((count) => count + 1);
        } else {
            onOpen();
        }
    };

    useLayoutEffect(() => {
        let timeoutId: ReturnType<typeof setTimeout> | undefined;

        const takeFocusBack = () => {
            clearTimeout(timeoutId);

            timeoutId = setTimeout(() => {
                if (document.activeElement instanceof HTMLIFrameElement) {
                    cancelButtonRef.current?.focus();
                }
            });
        };

        window.addEventListener('blur', takeFocusBack);

        return () => {
            clearTimeout(timeoutId);

            window.removeEventListener('blur', takeFocusBack);
        };
    }, []);

    return (
        <AlertDialog onOpenChange={(isOpen) => !isOpen && onClose()} open>
            <AlertDialogContent
                aria-describedby={targetId}
                className={twMerge('max-h-full overflow-y-auto', FADE_IN_CLASS)}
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

                <div className="grid text-sm">
                    <span aria-hidden className="invisible col-start-1 row-start-1">
                        {REPEATED_REFUSED_OPEN_MESSAGE}
                    </span>

                    <p className="col-start-1 row-start-1" role="status">
                        {refusedOpenCount > 0 && refusedOpenMessage}
                    </p>
                </div>

                <AlertDialogFooter>
                    <AlertDialogCancel onClick={cancel} ref={cancelButtonRef}>
                        Cancel
                    </AlertDialogCancel>

                    <AlertDialogAction onClick={open}>Open</AlertDialogAction>
                </AlertDialogFooter>
            </AlertDialogContent>
        </AlertDialog>
    );
};

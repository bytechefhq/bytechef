import ErrorBoundary from '@/shared/error/ErrorBoundary';
import {type ComponentProps, Suspense, lazy, useEffect} from 'react';
import {toast} from 'sonner';

import type ConnectionDialog from '@/shared/components/connection/ConnectionDialog';

const loadConnectionDialog = () => import('@/shared/components/connection/ConnectionDialog');

/**
 * The connection dialog and everything it pulls in is a 525 kB chunk (129 kB gzipped) that the list needs only once
 * a dialog opens, so it loads on first use instead of with the page.
 */
const LazyLoadedConnectionDialog = lazy(loadConnectionDialog);

/**
 * Starts loading the dialog when the user is about to open it (hover, focus or an opened menu), so it opens at once. A
 * failure is left to the dialog itself to report, once the user actually opens it.
 */
export const preloadConnectionDialog = () => {
    loadConnectionDialog().catch(() => undefined);
};

type ConnectionDialogPropsType = ComponentProps<typeof ConnectionDialog>;

interface ConnectionDialogLoadFailedProps {
    onClose?: () => void;
}

/** Reports the failed load and closes, so the page stays as it was instead of showing an error in a dialog's place. */
const ConnectionDialogLoadFailed = ({onClose}: ConnectionDialogLoadFailedProps) => {
    useEffect(() => {
        toast.error('The connection dialog could not be loaded. Reload the page and try again.');

        onClose?.();
        // Once per failure: the boundary renders this when the load fails, and the parent unmounts it on close.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    return null;
};

/**
 * Renders the connection dialog once its chunk has loaded. The chunk can fail to load (a deploy removed it from under
 * an open page, or the network dropped), and without the boundary that error would replace the whole page with the
 * route's error page.
 */
const LazyConnectionDialog = (props: ConnectionDialogPropsType) => (
    <ErrorBoundary fallback={<ConnectionDialogLoadFailed onClose={props.onClose} />}>
        <Suspense fallback={null}>
            <LazyLoadedConnectionDialog {...props} />
        </Suspense>
    </ErrorBoundary>
);

export default LazyConnectionDialog;

declare module 'react-reconciler' {
    type ErrorHandlerType = (error: unknown) => void;

    export interface ReconcilerI {
        createContainer(
            container: unknown,
            tag: number,
            hydrationCallbacks: null,
            isStrictMode: boolean,
            concurrentUpdatesByDefaultOverride: null,
            identifierPrefix: string,
            onUncaughtError: ErrorHandlerType,
            onCaughtError: ErrorHandlerType,
            onRecoverableError: ErrorHandlerType,
            onDefaultTransitionIndicator: () => void
        ): unknown;
        flushSyncWork(): void;
        updateContainer(element: import('react').ReactNode, root: unknown, parentComponent: null, callback: null): void;
    }

    export default function createReconciler(hostConfig: Record<string, unknown>): ReconcilerI;
}

declare module 'react-reconciler/constants' {
    export const ConcurrentRoot: number;
    export const DefaultEventPriority: number;
    export const DiscreteEventPriority: number;
    export const NoEventPriority: number;
}

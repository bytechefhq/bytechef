const RETURN_ENVIRONMENT_ID_KEY = 'returnEnvironmentId';

type LocationStateType = Record<string, unknown>;

const toLocationState = (state: unknown): LocationStateType =>
    state != null && typeof state === 'object' && !Array.isArray(state) ? (state as LocationStateType) : {};

export const getReturnEnvironmentId = (state: unknown): number | undefined => {
    const returnEnvironmentId = toLocationState(state)[RETURN_ENVIRONMENT_ID_KEY];

    return typeof returnEnvironmentId === 'number' ? returnEnvironmentId : undefined;
};

export const withReturnEnvironmentId = (state: unknown, returnEnvironmentId: number): LocationStateType => ({
    ...toLocationState(state),
    [RETURN_ENVIRONMENT_ID_KEY]: returnEnvironmentId,
});

export const withoutReturnEnvironmentId = (state: unknown): LocationStateType | null => {
    const remainingState = Object.fromEntries(
        Object.entries(toLocationState(state)).filter(([key]) => key !== RETURN_ENVIRONMENT_ID_KEY)
    );

    return Object.keys(remainingState).length > 0 ? remainingState : null;
};

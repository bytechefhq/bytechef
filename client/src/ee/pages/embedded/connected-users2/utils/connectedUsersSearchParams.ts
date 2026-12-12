import {CredentialStatus} from '@/ee/shared/middleware/embedded/connected-user';

export const CONNECTED_USER_CREDENTIAL_STATUS_LABELS: Record<CredentialStatus, string> = {
    [CredentialStatus.Invalid]: 'Needs reconnect',
    [CredentialStatus.Valid]: 'Connected',
};

const CREDENTIAL_STATUSES = [CredentialStatus.Valid, CredentialStatus.Invalid];

const parsePositiveInteger = (value: string | null) => {
    const number = Number(value);

    return value && Number.isInteger(number) && number > 0 ? number : undefined;
};

const parseDate = (value: string | null) => {
    const time = Number(value);

    return value && Number.isFinite(time) ? new Date(time) : undefined;
};

export const parseConnectedUsersSearchParams = (searchParams: URLSearchParams) => ({
    createDateFrom: parseDate(searchParams.get('createDateFrom')),
    createDateTo: parseDate(searchParams.get('createDateTo')),
    credentialStatus: CREDENTIAL_STATUSES.find((status) => status === searchParams.get('credentialStatus')),
    integrationId: parsePositiveInteger(searchParams.get('integrationId')),
    pageNumber: parsePositiveInteger(searchParams.get('pageNumber')),
    search: searchParams.get('search') || undefined,
});

export const withConnectedUsersFilter = (
    searchParams: URLSearchParams,
    changes: Record<string, string | undefined>
) => {
    const nextSearchParams = new URLSearchParams(searchParams);

    for (const [key, value] of Object.entries(changes)) {
        if (value) {
            nextSearchParams.set(key, value);
        } else {
            nextSearchParams.delete(key);
        }
    }

    nextSearchParams.delete('pageNumber');

    return nextSearchParams;
};

export const toConnectedUsersFilterLink = (
    searchParams: URLSearchParams,
    changes: Record<string, string | undefined>
) => {
    const query = withConnectedUsersFilter(searchParams, changes).toString();

    return query ? `?${query}` : '?';
};

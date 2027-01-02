export type UserStatusType = 'active' | 'deactivated' | 'pending';

interface UserActivationI {
    activated?: boolean | null;
    activationPending?: boolean | null;
}

export const USER_STATUS_LABELS: Record<UserStatusType, string> = {
    active: 'Active',
    deactivated: 'Deactivated',
    pending: 'Pending',
};

export const getUserStatus = ({activated, activationPending}: UserActivationI): UserStatusType => {
    if (activated) {
        return 'active';
    }

    return activationPending ? 'pending' : 'deactivated';
};

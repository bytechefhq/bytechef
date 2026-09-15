interface LabeledMemberI {
    user?: {email?: string | null} | null;
    userId: string;
}

export const getMemberLabel = ({user, userId}: LabeledMemberI): string => user?.email || `user ${userId}`;

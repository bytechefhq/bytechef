export type EmailChangeFailureType = 'emailUsed' | 'failed' | 'notFound';

const EMAIL_ALREADY_USED_ERROR_KEY = 101;
const EMAIL_CHANGE_NOT_FOUND_ERROR_KEY = 116;

export const getEmailChangeFailure = async (response: Response): Promise<EmailChangeFailureType> => {
    const error = await response.json().catch(() => undefined);

    if (error?.entityClass === 'AdminUserDTO' && error.errorKey === EMAIL_CHANGE_NOT_FOUND_ERROR_KEY) {
        return 'notFound';
    }

    if (error?.entityClass === 'User' && error.errorKey === EMAIL_ALREADY_USED_ERROR_KEY) {
        return 'emailUsed';
    }

    return 'failed';
};

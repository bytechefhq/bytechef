interface SocialLoginErrorI {
    error: string;
    registerLink?: boolean;
}

const DEFAULT_SOCIAL_LOGIN_ERROR: SocialLoginErrorI = {
    error: 'Failed to sign in with social provider. Please try again or use email/password.',
};

const SOCIAL_LOGIN_ERRORS = new Map<string, SocialLoginErrorI>([
    [
        'account_not_found',
        {
            error: 'No ByteChef account exists for this email. Register first, or ask your administrator for an invitation.',
            registerLink: true,
        },
    ],
    [
        'email_not_verified',
        {
            error: 'Your Google or GitHub account has no verified email address. Verify it there and try again.',
        },
    ],
    [
        'organization_exists',
        {
            error: 'This ByteChef installation already has an organization. Ask its administrator for an invitation.',
        },
    ],
    [
        'sign_up_disabled',
        {
            error: 'Registration is turned off. Ask your administrator for an invitation.',
        },
    ],
]);

export const getSocialLoginError = (reason: string | null): SocialLoginErrorI =>
    SOCIAL_LOGIN_ERRORS.get(reason ?? '') ?? DEFAULT_SOCIAL_LOGIN_ERROR;

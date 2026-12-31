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
        'account_not_linked',
        {
            error: 'An account with this email already exists. Sign in the way you did before, or reset your password.',
        },
    ],
    [
        'email_not_verified',
        {
            error: 'Your Google or GitHub account has no verified email address. Verify it there and try again.',
        },
    ],
    [
        'email_unavailable',
        {
            error: 'GitHub did not return your email address. Please try again in a few minutes.',
        },
    ],
    [
        'organization_exists',
        {
            error: 'This ByteChef installation already has an organization. Ask its administrator for an invitation.',
        },
    ],
    [
        'registration_busy',
        {
            error: 'Too many people are registering right now. Please try again in a few minutes.',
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

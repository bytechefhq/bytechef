const DEFAULT_LINK_ERROR = 'Failed to link your account. Please try again.';

const LINK_ERRORS = new Map<string, string>([
    ['account_already_linked', 'Your account is already linked to a provider. Unlink it first.'],
    ['cancelled', 'You cancelled linking your account.'],
    ['identity_already_linked', 'That Google or GitHub account is already linked to another ByteChef account.'],
    ['link_expired', 'The request to link your account expired. Please try again.'],
    ['link_not_allowed', 'Your organization manages how you sign in, so you cannot link another provider.'],
    ['registration_busy', 'ByteChef is busy right now. Please try again in a few minutes.'],
]);

export const LINKED = 'linked';

export const UNLINKABLE_PROVIDERS = new Set(['GITHUB', 'GOOGLE']);

export const getLinkError = (reason: string): string => LINK_ERRORS.get(reason) ?? DEFAULT_LINK_ERROR;

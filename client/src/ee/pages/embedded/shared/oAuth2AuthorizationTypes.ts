import {AuthorizationType} from '@/shared/middleware/platform/configuration';

const OAUTH2_AUTHORIZATION_TYPES = new Set<string>([
    AuthorizationType.Oauth2AuthorizationCode,
    AuthorizationType.Oauth2AuthorizationCodePkce,
    AuthorizationType.Oauth2ImplicitCode,
]);

const OAUTH2_APP_CREDENTIAL_PARAMETER_NAMES = new Set<string>(['clientId', 'clientSecret']);

export const isOAuth2AuthorizationType = (authorizationType?: string): boolean =>
    !!authorizationType && OAUTH2_AUTHORIZATION_TYPES.has(authorizationType);

export const isOAuth2AppCredentialParameter = (authorizationType?: string, parameterName?: string): boolean =>
    isOAuth2AuthorizationType(authorizationType) &&
    !!parameterName &&
    OAUTH2_APP_CREDENTIAL_PARAMETER_NAMES.has(parameterName);

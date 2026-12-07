import {AuthorizationType} from '@/shared/middleware/platform/configuration';

const OAUTH2_AUTHORIZATION_TYPES = new Set<string>([
    AuthorizationType.Oauth2AuthorizationCode,
    AuthorizationType.Oauth2AuthorizationCodePkce,
    AuthorizationType.Oauth2ImplicitCode,
]);

export const isOAuth2AuthorizationType = (authorizationType?: string): boolean =>
    !!authorizationType && OAUTH2_AUTHORIZATION_TYPES.has(authorizationType);

export const connectedUserEntersAuthorizationFields = (authorizationType?: string): boolean =>
    !authorizationType?.includes('OAUTH2');

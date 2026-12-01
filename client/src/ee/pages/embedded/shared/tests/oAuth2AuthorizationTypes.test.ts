import {describe, expect, it} from 'vitest';

import {isOAuth2AppCredentialParameter, isOAuth2AuthorizationType} from '../oAuth2AuthorizationTypes';

describe('isOAuth2AuthorizationType', () => {
    it.each(['OAUTH2_AUTHORIZATION_CODE', 'OAUTH2_AUTHORIZATION_CODE_PKCE', 'OAUTH2_IMPLICIT_CODE'])(
        'treats %s as an OAuth2 authorization whose app credentials the configuration owns',
        (authorizationType) => {
            expect(isOAuth2AuthorizationType(authorizationType)).toBe(true);
        }
    );

    it.each(['API_KEY', 'BASIC_AUTH', 'OAUTH2_CLIENT_CREDENTIALS', 'OAUTH2_RESOURCE_OWNER_PASSWORD', undefined])(
        'does not treat %s as one',
        (authorizationType) => {
            expect(isOAuth2AuthorizationType(authorizationType)).toBe(false);
        }
    );
});

describe('isOAuth2AppCredentialParameter', () => {
    it.each(['clientId', 'clientSecret'])(
        'treats %s of an OAuth2 authorization as an app credential',
        (parameterName) => {
            expect(isOAuth2AppCredentialParameter('OAUTH2_AUTHORIZATION_CODE', parameterName)).toBe(true);
        }
    );

    it.each(['shopName', 'subdomain', 'tenantId', 'signingSecret', undefined])(
        'leaves the account field %s of an OAuth2 authorization to the connected user',
        (parameterName) => {
            expect(isOAuth2AppCredentialParameter('OAUTH2_AUTHORIZATION_CODE', parameterName)).toBe(false);
        }
    );

    it('does not treat clientId of a non-OAuth2 authorization as an app credential', () => {
        expect(isOAuth2AppCredentialParameter('OAUTH2_CLIENT_CREDENTIALS', 'clientId')).toBe(false);
    });
});

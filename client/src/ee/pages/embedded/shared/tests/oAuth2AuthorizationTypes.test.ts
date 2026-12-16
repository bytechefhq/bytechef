import {describe, expect, it} from 'vitest';

import {connectedUserEntersAuthorizationFields, isOAuth2AuthorizationType} from '../oAuth2AuthorizationTypes';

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

describe('connectedUserEntersAuthorizationFields', () => {
    it.each([
        'OAUTH2_AUTHORIZATION_CODE',
        'OAUTH2_AUTHORIZATION_CODE_PKCE',
        'OAUTH2_CLIENT_CREDENTIALS',
        'OAUTH2_IMPLICIT_CODE',
        'OAUTH2_RESOURCE_OWNER_PASSWORD',
    ])('leaves the %s authorization fields to the configuration', (authorizationType) => {
        expect(connectedUserEntersAuthorizationFields(authorizationType)).toBe(false);
    });

    it.each(['API_KEY', 'BASIC_AUTH', 'BEARER_TOKEN', 'CUSTOM', undefined])(
        'lets the connected user enter the %s authorization fields',
        (authorizationType) => {
            expect(connectedUserEntersAuthorizationFields(authorizationType)).toBe(true);
        }
    );
});

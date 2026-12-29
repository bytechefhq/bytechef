import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {afterEach, describe, expect, it, vi} from 'vitest';

const ACTUATOR_INFO = {
    ai: {copilot: {enabled: 'false'}},
    analytics: {enabled: 'false', postHog: {}},
    helpHub: {commandBar: {}, enabled: 'false'},
};

const mockActuatorInfo = (info: Record<string, unknown>) =>
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response(JSON.stringify(info), {status: 200}));

describe('applicationInfoStore', () => {
    afterEach(() => {
        vi.restoreAllMocks();
    });

    describe('initial state', () => {
        it('exposes a fully-shaped ai object before getApplicationInfo resolves', () => {
            const {ai} = applicationInfoStore.getState();

            expect(ai.copilot.enabled).toBe(false);
            expect(ai.hub.enabled).toBe(false);
            expect(ai.knowledgeBase.enabled).toBe(false);
        });

        it('defaults asset files to enabled before getApplicationInfo resolves', () => {
            expect(applicationInfoStore.getInitialState().assetFile.enabled).toBe(true);
        });

        it('defaults custom component Java uploads to enabled before getApplicationInfo resolves', () => {
            const {component} = applicationInfoStore.getState();

            expect(component.customComponent.javaEnabled).toBe(true);
        });

        it('starts without docs URLs before getApplicationInfo resolves', () => {
            expect(applicationInfoStore.getInitialState().docs).toEqual({
                changelogUrl: undefined,
                communitySupportUrl: undefined,
                documentationUrl: undefined,
                reportBugUrl: undefined,
            });
        });
    });

    describe('getApplicationInfo', () => {
        it('reads whether the organization can be deleted and for how long its data is kept', async () => {
            mockActuatorInfo({
                ...ACTUATOR_INFO,
                tenant: {deletion: {enabled: 'true', gracePeriodSeconds: '1209600'}},
            });

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().tenant).toEqual({
                deletion: {enabled: true, gracePeriodSeconds: 1209600},
            });
        });

        it('does not offer the deletion of the organization when the server says nothing about it', async () => {
            mockActuatorInfo(ACTUATOR_INFO);

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().tenant).toEqual({
                deletion: {enabled: false, gracePeriodSeconds: 0},
            });
        });

        it('maps the docs URLs from the actuator info', async () => {
            mockActuatorInfo({
                ...ACTUATOR_INFO,
                docs: {
                    changelogUrl: 'https://changelog.example.com',
                    communitySupportUrl: 'https://community.example.com',
                    documentationUrl: 'https://docs.example.com',
                    reportBugUrl: 'https://bugs.example.com',
                },
            });

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().docs).toEqual({
                changelogUrl: 'https://changelog.example.com',
                communitySupportUrl: 'https://community.example.com',
                documentationUrl: 'https://docs.example.com',
                reportBugUrl: 'https://bugs.example.com',
            });
        });

        it('maps a disabled part of the platform from the actuator info', async () => {
            mockActuatorInfo({...ACTUATOR_INFO, platformType: {automationEnabled: true, embeddedEnabled: false}});

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().platformType).toEqual({
                automationEnabled: true,
                embeddedEnabled: false,
            });
        });

        it('keeps both parts enabled when the actuator info does not report them', async () => {
            mockActuatorInfo(ACTUATOR_INFO);

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().platformType).toEqual({
                automationEnabled: true,
                embeddedEnabled: true,
            });
        });

        it('shares the in-flight request between concurrent callers', async () => {
            const fetchSpy = mockActuatorInfo({...ACTUATOR_INFO, application: {edition: 'EE'}});

            const firstRequest = applicationInfoStore.getState().getApplicationInfo();
            const secondRequest = applicationInfoStore.getState().getApplicationInfo();

            expect(secondRequest).toBe(firstRequest);

            await Promise.all([firstRequest, secondRequest]);

            expect(fetchSpy).toHaveBeenCalledTimes(1);
            expect(applicationInfoStore.getState().application).toEqual({edition: 'EE'});
        });

        it('starts a new request once the previous one has settled', async () => {
            const fetchSpy = vi
                .spyOn(globalThis, 'fetch')
                .mockImplementation(() => Promise.resolve(new Response(JSON.stringify(ACTUATOR_INFO), {status: 200})));

            await applicationInfoStore.getState().getApplicationInfo();
            await applicationInfoStore.getState().getApplicationInfo();

            expect(fetchSpy).toHaveBeenCalledTimes(2);
        });

        it('parses authorizationServer enabled from actuator info', async () => {
            mockActuatorInfo({...ACTUATOR_INFO, oauth2: {authorizationServer: {enabled: 'true'}}});

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().oauth2.authorizationServer.enabled).toBe(true);
        });

        it('defaults authorizationServer to false when the field is missing', async () => {
            mockActuatorInfo(ACTUATOR_INFO);

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().oauth2.authorizationServer.enabled).toBe(false);
        });

        it('parses an external resource server issuer from actuator info', async () => {
            mockActuatorInfo({...ACTUATOR_INFO, oauth2: {resourceServer: {externalIssuer: 'true'}}});

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().oauth2.resourceServer.externalIssuer).toBe(true);
        });

        it('defaults the external resource server issuer to false when the field is missing', async () => {
            mockActuatorInfo(ACTUATOR_INFO);

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().oauth2.resourceServer.externalIssuer).toBe(false);
        });

        it('turns script connection injection off only when the actuator info says false', async () => {
            mockActuatorInfo({...ACTUATOR_INFO, script: {injectConnections: 'false'}});

            const {getApplicationInfo} = applicationInfoStore.getState();

            await getApplicationInfo();

            const {script} = applicationInfoStore.getState();

            expect(script.injectConnections).toBe(false);
        });

        it('keeps script connection injection on when the field is missing', async () => {
            mockActuatorInfo(ACTUATOR_INFO);

            const {getApplicationInfo} = applicationInfoStore.getState();

            await getApplicationInfo();

            const {script} = applicationInfoStore.getState();

            expect(script.injectConnections).toBe(true);
        });

        it('turns workflow templates and the MCP server catalog off when the actuator info says false', async () => {
            mockActuatorInfo({
                ...ACTUATOR_INFO,
                mcpServerCatalog: {enabled: 'false'},
                workflowTemplates: {enabled: 'false'},
            });

            await applicationInfoStore.getState().getApplicationInfo();

            const {mcpServerCatalog, workflowTemplates} = applicationInfoStore.getState();

            expect(mcpServerCatalog.enabled).toBe(false);
            expect(workflowTemplates.enabled).toBe(false);
        });

        it('keeps workflow templates and the MCP server catalog on when the fields are missing', async () => {
            mockActuatorInfo(ACTUATOR_INFO);

            await applicationInfoStore.getState().getApplicationInfo();

            const {mcpServerCatalog, workflowTemplates} = applicationInfoStore.getState();

            expect(mcpServerCatalog.enabled).toBe(true);
            expect(workflowTemplates.enabled).toBe(true);
        });

        it('turns asset files off when the actuator info says false', async () => {
            mockActuatorInfo({...ACTUATOR_INFO, assetFile: {enabled: 'false'}});

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().assetFile.enabled).toBe(false);
        });

        it('keeps asset files on when the actuator info says true', async () => {
            mockActuatorInfo({...ACTUATOR_INFO, assetFile: {enabled: 'true'}});

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().assetFile.enabled).toBe(true);
        });

        it('keeps asset files on when the field is missing', async () => {
            mockActuatorInfo(ACTUATOR_INFO);

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().assetFile.enabled).toBe(true);
        });

        it('leaves blank or missing docs URLs undefined', async () => {
            mockActuatorInfo({
                ...ACTUATOR_INFO,
                docs: {changelogUrl: '', documentationUrl: 'https://docs.example.com'},
            });

            await applicationInfoStore.getState().getApplicationInfo();

            expect(applicationInfoStore.getState().docs).toEqual({
                changelogUrl: undefined,
                communitySupportUrl: undefined,
                documentationUrl: 'https://docs.example.com',
                reportBugUrl: undefined,
            });
        });
    });

    describe('ai.hub.enabled', () => {
        const loadAi = async (ai: Record<string, unknown>) => {
            mockActuatorInfo({...ACTUATOR_INFO, ai});

            await applicationInfoStore.getState().getApplicationInfo();

            return applicationInfoStore.getState().ai;
        };

        it('is true when the hub flag and copilot are both on', async () => {
            const ai = await loadAi({copilot: {enabled: 'true'}, hub: {enabled: 'true'}});

            expect(ai.hub.enabled).toBe(true);
        });

        it('is false when the hub flag is on and copilot is off', async () => {
            const ai = await loadAi({copilot: {enabled: 'false'}, hub: {enabled: 'true'}});

            expect(ai.hub.enabled).toBe(false);
        });

        it('is false when the hub flag is off and copilot is on', async () => {
            const ai = await loadAi({copilot: {enabled: 'true'}, hub: {enabled: 'false'}});

            expect(ai.hub.enabled).toBe(false);
        });

        it('is false when the hub flag is absent', async () => {
            const ai = await loadAi({copilot: {enabled: 'true'}});

            expect(ai.hub.enabled).toBe(false);
        });
    });
});

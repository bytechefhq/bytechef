import {createStore, useStore} from 'zustand';
import {devtools} from 'zustand/middleware';

import type {ExtractState} from 'zustand/vanilla';

export enum EditionType {
    CE = 'CE',
    EE = 'EE',
}

export interface ApplicationInfoI {
    ai: {
        copilot: {
            enabled: boolean;
        };
        hub: {
            enabled: boolean;
        };
        knowledgeBase: {
            enabled: boolean;
        };
    };
    analytics: {
        enabled: boolean;
        postHog: {
            apiKey: string | undefined;
            host: string | undefined;
            uiHost?: string;
        };
    };
    application: {
        edition: EditionType;
    } | null;
    assetFile: {
        enabled: boolean;
    };
    audit: {
        enabled: boolean;
    };
    billing: {
        customerPortalUrl: string | undefined;
        enabled: boolean;
    };
    embedded: {
        allowedParentOrigins: string[];
    } | null;
    component: {
        customComponent: {
            javaEnabled: boolean;
        };
    };
    docs: {
        changelogUrl: string | undefined;
        communitySupportUrl: string | undefined;
        documentationUrl: string | undefined;
        reportBugUrl: string | undefined;
    };
    featureFlags: Record<string, boolean>;
    helpHub: {
        commandBar: {
            orgId: string | undefined;
        };
        enabled: boolean;
    };
    loading: boolean;
    mcpServerCatalog: {
        enabled: boolean;
    };
    oauth2: {
        authorizationServer: {
            enabled: boolean;
        };
        resourceServer: {
            externalIssuer: boolean;
        };
    };
    platformType: {
        automationEnabled: boolean;
        embeddedEnabled: boolean;
    };
    script: {
        injectConnections: boolean;
    };
    signUp: {
        activationRequired: boolean;
        enabled: boolean;
    };
    socialLogin: {
        enabled: boolean;
    };
    tenant: {
        deletion: {
            enabled: boolean;
            gracePeriodSeconds: number;
        };
    };
    templatesSubmissionForm: {
        projects: string | undefined;
        workflows: string | undefined;
    };
    userGuiding: {
        containerId: string | undefined;
        enabled: boolean;
    };
    workflow: {
        codeWorkflow: {
            javaEnabled: boolean;
        };
    };
    workflowTemplates: {
        enabled: boolean;
    };

    getApplicationInfo: () => Promise<void>;
}

const toAllowedParentOrigins = (value: unknown): string[] =>
    Array.isArray(value) ? value.filter((origin): origin is string => typeof origin === 'string') : [];

const fetchGetActuatorInfo = async (): Promise<Response> => {
    return await fetch('/actuator/info', {
        method: 'GET',
    }).then((response) => response);
};

let applicationInfoRequest: Promise<void> | undefined;

export const applicationInfoStore = createStore<ApplicationInfoI>()(
    devtools(
        (set) => {
            const loadApplicationInfo = async () => {
                set((state) => ({
                    ...state,
                    loading: true,
                }));

                const response = await fetchGetActuatorInfo();

                if (response.status === 200) {
                    const json = await response.json();

                    set((state) => ({
                        ...state,
                        ai: {
                            copilot: {
                                enabled: json.ai.copilot.enabled === 'true',
                            },
                            hub: {
                                enabled: json.ai.hub?.enabled === 'true' && json.ai.copilot.enabled === 'true',
                            },
                            knowledgeBase: {
                                enabled: json.ai.knowledgeBase?.enabled === 'true',
                            },
                        },
                        analytics: {
                            enabled: json.analytics.enabled === 'true',
                            postHog: json.analytics.postHog,
                        },
                        application: json.application,
                        assetFile: {
                            enabled: json.assetFile?.enabled !== 'false',
                        },
                        audit: {
                            enabled: json.audit?.enabled === 'true',
                        },
                        billing: {
                            customerPortalUrl: json.billing?.customerPortalUrl || undefined,
                            enabled: json.billing?.enabled === 'true',
                        },
                        component: {
                            customComponent: {
                                javaEnabled: json.component?.customComponent?.javaEnabled !== 'false',
                            },
                        },
                        docs: {
                            changelogUrl: json.docs?.changelogUrl || undefined,
                            communitySupportUrl: json.docs?.communitySupportUrl || undefined,
                            documentationUrl: json.docs?.documentationUrl || undefined,
                            reportBugUrl: json.docs?.reportBugUrl || undefined,
                        },
                        embedded: {
                            allowedParentOrigins: toAllowedParentOrigins(json.embedded?.allowedParentOrigins),
                        },
                        featureFlags: json.featureFlags,
                        helpHub: {
                            commandBar: json.helpHub.commandBar,
                            enabled: json.helpHub.enabled === 'true',
                        },
                        loading: false,
                        mcpServerCatalog: {
                            enabled: json.mcpServerCatalog?.enabled !== 'false',
                        },
                        oauth2: {
                            authorizationServer: {
                                enabled: json.oauth2?.authorizationServer?.enabled === 'true',
                            },
                            resourceServer: {
                                externalIssuer: json.oauth2?.resourceServer?.externalIssuer === 'true',
                            },
                        },
                        platformType: {
                            automationEnabled: json.platformType?.automationEnabled !== false,
                            embeddedEnabled: json.platformType?.embeddedEnabled !== false,
                        },
                        script: {
                            injectConnections: json.script?.injectConnections !== 'false',
                        },
                        signUp: {
                            activationRequired: json.signUp?.activationRequired === 'true',
                            enabled: json.signUp?.enabled === 'true',
                        },
                        socialLogin: {
                            enabled: json.socialLogin?.enabled === 'true',
                        },
                        templatesSubmissionForm: json.templatesSubmissionForm,
                        tenant: {
                            deletion: {
                                enabled: json.tenant?.deletion?.enabled === 'true',
                                gracePeriodSeconds: Number(json.tenant?.deletion?.gracePeriodSeconds) || 0,
                            },
                        },
                        userGuiding: {
                            containerId: json.userGuiding?.containerId,
                            enabled: json.userGuiding?.enabled === 'true',
                        },
                        workflow: {
                            codeWorkflow: {
                                javaEnabled: json.workflow?.codeWorkflow?.javaEnabled !== 'false',
                            },
                        },
                        workflowTemplates: {
                            enabled: json.workflowTemplates?.enabled !== 'false',
                        },
                    }));
                }
            };

            return {
                ai: {
                    copilot: {
                        enabled: false,
                    },
                    hub: {
                        enabled: false,
                    },
                    knowledgeBase: {
                        enabled: false,
                    },
                },
                analytics: {
                    enabled: false,
                    postHog: {
                        apiKey: undefined,
                        host: undefined,
                    },
                },
                application: null,
                assetFile: {
                    enabled: true,
                },
                audit: {
                    enabled: false,
                },
                billing: {
                    customerPortalUrl: undefined,
                    enabled: false,
                },
                component: {
                    customComponent: {
                        javaEnabled: true,
                    },
                },
                docs: {
                    changelogUrl: undefined,
                    communitySupportUrl: undefined,
                    documentationUrl: undefined,
                    reportBugUrl: undefined,
                },
                embedded: null,
                featureFlags: {},

                getApplicationInfo: () => {
                    if (applicationInfoRequest) {
                        return applicationInfoRequest;
                    }

                    const request = loadApplicationInfo().finally(() => {
                        if (applicationInfoRequest === request) {
                            applicationInfoRequest = undefined;
                        }
                    });

                    applicationInfoRequest = request;

                    return request;
                },
                helpHub: {
                    commandBar: {
                        orgId: undefined,
                    },
                    enabled: true,
                },
                loading: false,
                mcpServerCatalog: {
                    enabled: true,
                },
                oauth2: {
                    authorizationServer: {
                        enabled: false,
                    },
                    resourceServer: {
                        externalIssuer: false,
                    },
                },
                platformType: {
                    automationEnabled: true,
                    embeddedEnabled: true,
                },
                script: {
                    injectConnections: true,
                },
                signUp: {
                    activationRequired: false,
                    enabled: true,
                },
                socialLogin: {
                    enabled: false,
                },
                templatesSubmissionForm: {
                    projects: undefined,
                    workflows: undefined,
                },
                tenant: {
                    deletion: {
                        enabled: false,
                        gracePeriodSeconds: 0,
                    },
                },
                userGuiding: {
                    containerId: undefined,
                    enabled: false,
                },
                workflow: {
                    codeWorkflow: {
                        javaEnabled: true,
                    },
                },
                workflowTemplates: {
                    enabled: true,
                },
            };
        },
        {
            name: 'application-info',
        }
    )
);

export function useApplicationInfoStore<U>(selector: (state: ExtractState<typeof applicationInfoStore>) => U): U {
    return useStore(applicationInfoStore, selector);
}

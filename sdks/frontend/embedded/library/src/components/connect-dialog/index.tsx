import ConnectDialog from './ConnectDialog';
import {createApiClient} from '../shared/apiClient';
import {type FormEvent, type MouseEvent, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {createRoot} from 'react-dom/client';
import useOAuth2 from './useOAuth2';
import {
    CodePayloadI,
    FormSubmitHandler,
    FormType,
    IntegrationInstanceType,
    IntegrationInstanceWorkflowType,
    IntegrationType,
    IntegrationWorkflowType,
    MapObjectFieldsType,
    McpIntegrationInstanceToolType,
    McpToolType,
    MergedMcpToolType,
    MergedWorkflowType,
    PropertyType,
    RegisterFormSubmitFunction,
    TokenPayloadI,
    WorkflowInputType,
} from './types';
import {decodeJwtSubject, mergeWorkflowInputs, normalizeInputType} from './utils';
import useExecuteAction from './useExecuteAction';

const OAUTH2_TYPES = ['OAUTH2_AUTHORIZATION_CODE', 'OAUTH2_AUTHORIZATION_CODE_PKCE'];

const SAVE_ERROR_MESSAGE = 'Could not save the connection. Please try again.';
const SAVED_NOT_LOADED_MESSAGE =
    'The connection was saved, but it could not be loaded. Close this dialog and reopen it.';
const OAUTH2_ERROR_MESSAGE = 'Could not authorize the connection. Please try again.';

interface ValidationRuleType {
    required: boolean;
    requiredMessage?: string;
}

interface ConnectionDialogHookReturnType {
    closeDialog: () => void;
    openDialog: () => void;
}

function debounce<T extends (...args: unknown[]) => unknown>(fn: T, delay: number): (...args: Parameters<T>) => void {
    let timeoutId: ReturnType<typeof setTimeout> | null = null;

    return function (this: unknown, ...args: Parameters<T>) {
        if (timeoutId) {
            clearTimeout(timeoutId);
        }

        timeoutId = setTimeout(() => {
            fn.apply(this, args);

            timeoutId = null;
        }, delay);
    };
}

interface UseConnectDialogBaseProps {
    baseUrl?: string;
    environment?: string;
    integrationId: string;
    integrationInstanceId?: string;
    jwtToken: string;
    mapObjectFields?: MapObjectFieldsType;
    mode?: 'dark' | 'light';
    onClose?: () => void;
    toolsOnly?: boolean;
}

interface FullModePropsI {
    connectionOnly?: false;
    newConnection?: boolean;
    onConnected?: (integrationInstanceId: number, connectionId: number | undefined) => void;
    onReauthorized?: never;
    reauthorizeConnectionId?: never;
}

interface ConnectionOnlyModePropsI {
    connectionOnly: true;
    newConnection?: boolean;
    onConnected?: (integrationInstanceId: number, connectionId: number | undefined) => void;
    onReauthorized?: never;
    reauthorizeConnectionId?: never;
}

interface ReauthorizeModePropsI {
    connectionOnly?: false;
    newConnection?: never;
    onConnected?: never;
    onReauthorized?: (connectionId: number) => void;
    reauthorizeConnectionId: number;
}

export type UseConnectDialogProps = UseConnectDialogBaseProps &
    (FullModePropsI | ConnectionOnlyModePropsI | ReauthorizeModePropsI);

export default function useConnectDialog({
    baseUrl = 'https://app.bytechef.io',
    connectionOnly,
    environment = 'PRODUCTION',
    integrationId,
    integrationInstanceId,
    jwtToken,
    mapObjectFields,
    mode,
    newConnection,
    onClose,
    onConnected,
    onReauthorized,
    reauthorizeConnectionId,
    toolsOnly = false,
}: UseConnectDialogProps): ConnectionDialogHookReturnType {
    const [integration, setIntegration] = useState<IntegrationType | undefined>(undefined);
    const [isOpen, setIsOpen] = useState(false);
    const [formValues, setFormValues] = useState<Record<string, string>>({});
    const [formErrors, setFormErrors] = useState<Record<string, {message: string}>>({});
    const [enabledOverrides, setEnabledOverrides] = useState<Record<string, boolean | undefined>>({});
    const [inputOverrides, setInputOverrides] = useState<Record<string, Record<string, unknown>>>({});
    const [mcpToolEnabledOverrides, setMcpToolEnabledOverrides] = useState<Record<number, boolean | undefined>>({});
    const [mcpWorkflowEnabledOverrides, setMcpWorkflowEnabledOverrides] = useState<Record<string, boolean | undefined>>(
        {}
    );
    const [mcpWorkflowInputOverrides, setMcpWorkflowInputOverrides] = useState<Record<string, Record<string, unknown>>>(
        {}
    );
    const [isLoading, setIsLoading] = useState(false);
    const [reauthorizingInstance, setReauthorizingInstance] = useState<IntegrationInstanceType | undefined>(undefined);
    const [saveError, setSaveError] = useState<string | undefined>(undefined);
    const [accountName, setAccountName] = useState('');
    const [workflowsView, setWorkflowsView] = useState(!!integrationInstanceId);
    const [currentIntegrationInstanceId, setCurrentIntegrationInstanceId] = useState<number | undefined>(
        integrationInstanceId ? Number(integrationInstanceId) : undefined
    );

    const inputRefs = useRef<Record<string, HTMLInputElement>>({});
    const portalContainerRef = useRef<HTMLElement | null>(null);
    const rootRef = useRef<ReturnType<typeof createRoot> | null>(null);
    const formSubmitRef = useRef<FormSubmitHandler | null>(null);

    const {fetch} = useMemo(() => createApiClient(baseUrl, environment, jwtToken), [baseUrl, environment, jwtToken]);

    const externalUserId = useMemo(() => decodeJwtSubject(jwtToken), [jwtToken]);

    const executeActionFn = useExecuteAction(fetch, externalUserId, currentIntegrationInstanceId);
    // Only expose the action executor once its prerequisites exist; otherwise `FieldMappingField` would mount and
    // fetch empty object types/fields (the executor resolves to `[]`) and never recover until the dialog reopens.
    const executeAction = externalUserId && currentIntegrationInstanceId ? executeActionFn : undefined;

    // Merge integration workflows with instance workflows to get complete workflow data, because the backend is incomplete
    const mergedWorkflows: MergedWorkflowType[] = useMemo(() => {
        const currentInstance = integration?.integrationInstances?.find(
            (instance: IntegrationInstanceType) => instance.id === currentIntegrationInstanceId
        );

        const availableWorkflows = currentInstance?.availableWorkflows ?? integration?.workflows;

        if (!availableWorkflows) {
            return [];
        }

        return availableWorkflows.map((workflow) => {
            const instanceWorkflow = currentInstance?.workflows?.find(
                (currentWorkflow) => currentWorkflow.workflowUuid === workflow.workflowUuid
            );

            const serverEnabled = instanceWorkflow?.enabled ?? workflow.enabled ?? false;

            const effectiveEnabled = enabledOverrides[workflow.workflowUuid] ?? serverEnabled;

            const workflowInputOverrides = inputOverrides[workflow.workflowUuid];

            return {
                ...workflow,
                enabled: effectiveEnabled,
                inputs: Array.isArray(workflow.inputs)
                    ? workflow.inputs.map((input: WorkflowInputType) => {
                          const isGroupInput = input.componentReference?.group != null;

                          const overrideValue = workflowInputOverrides?.[input.name];
                          const serverValue = (instanceWorkflow?.inputs as Record<string, unknown> | undefined)?.[
                              input.name
                          ];

                          return {
                              ...input,
                              type: normalizeInputType(input.type),
                              value: overrideValue ?? serverValue ?? (isGroupInput ? {} : ''),
                          };
                      })
                    : [],
                staticWebhookUrl: instanceWorkflow?.staticWebhookUrl,
            } as MergedWorkflowType;
        });
    }, [integration, currentIntegrationInstanceId, enabledOverrides, inputOverrides]);

    const mergedMcpTools: MergedMcpToolType[] = useMemo(() => {
        if (!integration?.mcpTools) {
            return [];
        }

        const currentInstance = integration.integrationInstances?.find(
            (instance: IntegrationInstanceType) => instance.id === currentIntegrationInstanceId
        );

        return integration.mcpTools.map((mcpTool: McpToolType) => {
            const instanceTool = currentInstance?.mcpTools?.find(
                (currentTool: McpIntegrationInstanceToolType) => currentTool.mcpToolId === mcpTool.id
            );

            const serverEnabled = instanceTool?.enabled ?? mcpTool.enabled ?? false;

            const effectiveEnabled = mcpToolEnabledOverrides[mcpTool.id] ?? serverEnabled;

            return {
                ...mcpTool,
                enabled: effectiveEnabled,
            } as MergedMcpToolType;
        });
    }, [integration, currentIntegrationInstanceId, mcpToolEnabledOverrides]);

    const mergedMcpWorkflows: MergedWorkflowType[] = useMemo(() => {
        if (!integration?.mcpWorkflows) {
            return [];
        }

        const currentInstance = integration.integrationInstances?.find(
            (instance: IntegrationInstanceType) => instance.id === currentIntegrationInstanceId
        );

        return integration.mcpWorkflows.map((workflow: IntegrationWorkflowType) => {
            const instanceWorkflow = currentInstance?.mcpWorkflows?.find(
                (currentWorkflow: IntegrationInstanceWorkflowType) =>
                    currentWorkflow.workflowUuid === workflow.workflowUuid
            );

            const serverEnabled = instanceWorkflow?.enabled ?? workflow.enabled ?? false;

            const effectiveEnabled = mcpWorkflowEnabledOverrides[workflow.workflowUuid] ?? serverEnabled;

            const workflowInputOverrides = mcpWorkflowInputOverrides[workflow.workflowUuid];

            return {
                ...workflow,
                enabled: effectiveEnabled,
                inputs: Array.isArray(workflow.inputs)
                    ? workflow.inputs.map((input: WorkflowInputType) => {
                          const isGroupInput = input.componentReference?.group != null;

                          const overrideValue = workflowInputOverrides?.[input.name];
                          const serverValue = (instanceWorkflow?.inputs as Record<string, unknown> | undefined)?.[
                              input.name
                          ];

                          return {
                              ...input,
                              type: normalizeInputType(input.type),
                              value: overrideValue ?? serverValue ?? (isGroupInput ? {} : ''),
                          };
                      })
                    : [],
            } as MergedWorkflowType;
        });
    }, [integration, currentIntegrationInstanceId, mcpWorkflowEnabledOverrides, mcpWorkflowInputOverrides]);

    const registerFormSubmit = useCallback<RegisterFormSubmitFunction>((submitFn) => {
        formSubmitRef.current = submitFn;
    }, []);

    const finishAndClose = useCallback(() => {
        setWorkflowsView(false);
        setIsOpen(false);

        onClose?.();
    }, [onClose]);

    const reauthorizeTargetConnectionId = reauthorizeConnectionId ?? reauthorizingInstance?.connectionId;

    const existingInstance: IntegrationInstanceType | undefined =
        reauthorizingInstance ??
        integration?.integrationInstances?.find((instance: IntegrationInstanceType) =>
            reauthorizeConnectionId !== undefined
                ? instance.connectionId === reauthorizeConnectionId
                : instance.id === currentIntegrationInstanceId
        );

    const activeConnectionConfig = existingInstance?.connectionConfig ?? integration?.connectionConfig;

    /**
     * Saves the connection and resolves with what to run once the save is done (host callbacks, closing the dialog), so
     * a failing host callback is never reported as a failed save.
     */
    const persistConnection = useCallback(
        async (parameters: object): Promise<(() => void) | undefined> => {
            if (reauthorizeTargetConnectionId !== undefined) {
                await fetch(`/api/embedded/v1/connections/${reauthorizeTargetConnectionId}/reauthorize`, {
                    method: 'POST',
                    body: {parameters},
                });

                return () => {
                    try {
                        if (reauthorizingInstance) {
                            onConnected?.(reauthorizingInstance.id, reauthorizeTargetConnectionId);
                        } else {
                            onReauthorized?.(reauthorizeTargetConnectionId);
                        }
                    } catch (error) {
                        console.error('The connection callback failed:', error);
                    } finally {
                        finishAndClose();
                    }
                };
            }

            const newIntegrationInstanceId: number = await fetch(
                `/api/embedded/v1/integrations/${integrationId}/instances`,
                {
                    method: 'POST',
                    body: {
                        connection: {
                            ...(newConnection && accountName.trim() ? {name: accountName.trim()} : {}),
                            parameters,
                        },
                    },
                }
            );

            let integrationData: IntegrationType;

            try {
                integrationData = await fetch(`/api/embedded/v1/integrations/${integrationId}`);
            } catch (error) {
                console.error('Saved the connection but failed to reload the integration:', error);

                setSaveError(SAVED_NOT_LOADED_MESSAGE);

                return undefined;
            }

            let createdInstance = integrationData.integrationInstances?.find(
                (instance) => instance.id === newIntegrationInstanceId
            );

            if (!createdInstance && integrationData.integrationInstances?.length) {
                console.warn(
                    `Integration instance ${newIntegrationInstanceId} was not returned; using the first instance instead.`
                );

                createdInstance = integrationData.integrationInstances[0];
            }

            if (connectionOnly) {
                return () => {
                    try {
                        if (createdInstance) {
                            onConnected?.(createdInstance.id, createdInstance.connectionId);
                        }
                    } catch (error) {
                        console.error('The onConnected callback failed:', error);
                    } finally {
                        finishAndClose();
                    }
                };
            }

            if (createdInstance) {
                setCurrentIntegrationInstanceId(createdInstance.id);
            }

            setIntegration(integrationData);
            setWorkflowsView(true);

            return () => {
                try {
                    if (createdInstance) {
                        onConnected?.(createdInstance.id, createdInstance.connectionId);
                    }
                } catch (error) {
                    console.error('The onConnected callback failed:', error);
                }
            };
        },
        [
            accountName,
            connectionOnly,
            fetch,
            finishAndClose,
            integrationId,
            newConnection,
            onConnected,
            onReauthorized,
            reauthorizeTargetConnectionId,
            reauthorizingInstance,
        ]
    );

    const saveConnection = useCallback(
        async (parameters: object, failureLogMessage: string) => {
            setSaveError(undefined);

            let completeSave: (() => void) | undefined;

            try {
                completeSave = await persistConnection(parameters);
            } catch (error) {
                console.error(failureLogMessage, error);

                setSaveError(SAVE_ERROR_MESSAGE);

                return;
            }

            completeSave?.();
        },
        [persistConnection]
    );

    const saveOAuth2Connection = useCallback(
        (payload: CodePayloadI | TokenPayloadI) => saveConnection(payload, 'Failed to save OAuth2 connection:'),
        [saveConnection]
    );

    const saveNonOAuth2Connection = useCallback(
        (formData: Record<string, string>) => saveConnection(formData, 'Failed to save non-OAuth2 connection:'),
        [saveConnection]
    );

    const handleSubmit = useCallback(() => {
        if (formSubmitRef.current) {
            const submitFunction = formSubmitRef.current((validatedData) =>
                saveNonOAuth2Connection(
                    Object.fromEntries(
                        Object.entries(validatedData as Record<string, string>).filter(([, value]) => value !== '')
                    )
                )
            );

            submitFunction();
        }
    }, [saveNonOAuth2Connection]);

    const handleWorkflowToggle = useCallback(
        async (workflowUuid: string, pressed: boolean) => {
            if (!currentIntegrationInstanceId || isNaN(currentIntegrationInstanceId)) {
                console.error('Invalid integration instance ID');

                return;
            }

            try {
                setEnabledOverrides((previous) => ({...previous, [workflowUuid]: pressed}));

                const method = pressed ? 'POST' : 'DELETE';

                await fetch(
                    `/api/embedded/v1/integration-instances/${currentIntegrationInstanceId}/workflows/${workflowUuid}/enable`,
                    {
                        method,
                    }
                );
            } catch (error) {
                setEnabledOverrides((previous) => ({
                    ...previous,
                    [workflowUuid]: !pressed,
                }));

                console.error('Failed to toggle workflow:', error);

                return;
            }

            if (!pressed) {
                return;
            }

            try {
                const integrationData: IntegrationType = await fetch(`/api/embedded/v1/integrations/${integrationId}`);

                setIntegration(integrationData);
            } catch (error) {
                console.error('Enabled the workflow but failed to reload the integration:', error);
            }
        },
        [fetch, currentIntegrationInstanceId, integrationId]
    );

    const handleMcpToolToggle = useCallback(
        async (mcpToolId: number, pressed: boolean) => {
            if (!currentIntegrationInstanceId || isNaN(currentIntegrationInstanceId)) {
                console.error('Invalid integration instance ID');

                return;
            }

            try {
                setMcpToolEnabledOverrides((previous) => ({...previous, [mcpToolId]: pressed}));

                const method = pressed ? 'POST' : 'DELETE';

                await fetch(
                    `/api/embedded/v1/integration-instances/${currentIntegrationInstanceId}/mcp-tools/${mcpToolId}/enable`,
                    {
                        method,
                    }
                );
            } catch (error) {
                setMcpToolEnabledOverrides((previous) => ({
                    ...previous,
                    [mcpToolId]: !pressed,
                }));

                console.error('Failed to toggle MCP tool:', error);
            }
        },
        [fetch, currentIntegrationInstanceId]
    );

    const handleMcpWorkflowToggle = useCallback(
        async (workflowUuid: string, pressed: boolean) => {
            if (!currentIntegrationInstanceId || isNaN(currentIntegrationInstanceId)) {
                console.error('Invalid integration instance ID');

                return;
            }

            try {
                setMcpWorkflowEnabledOverrides((previous) => ({...previous, [workflowUuid]: pressed}));

                const method = pressed ? 'POST' : 'DELETE';

                await fetch(
                    `/api/embedded/v1/integration-instances/${currentIntegrationInstanceId}/mcp-workflows/${workflowUuid}/enable`,
                    {
                        method,
                    }
                );
            } catch (error) {
                setMcpWorkflowEnabledOverrides((previous) => ({
                    ...previous,
                    [workflowUuid]: !pressed,
                }));

                console.error('Failed to toggle MCP workflow:', error);
            }
        },
        [fetch, currentIntegrationInstanceId]
    );

    const isOAuth2AuthorizationType = useMemo(
        () =>
            activeConnectionConfig?.authorizationType &&
            OAUTH2_TYPES.includes(activeConnectionConfig?.authorizationType),
        [activeConnectionConfig]
    );

    const isOAuth2 = !!isOAuth2AuthorizationType;

    const handleOnCodeSuccess = useCallback(
        (payload: CodePayloadI) => {
            if (payload.code) {
                saveOAuth2Connection(payload);
            }
        },
        [saveOAuth2Connection]
    );

    const handleOnTokenSuccess = useCallback(
        (payload: TokenPayloadI) => {
            if (payload.access_token) {
                saveOAuth2Connection(payload);
            }
        },
        [saveOAuth2Connection]
    );

    const oauth2Scope = useMemo(() => {
        const scopes = activeConnectionConfig?.oauth2?.scopes;

        if (Array.isArray(scopes)) {
            return scopes.join(' ');
        }

        if (scopes && typeof scopes === 'object') {
            return Object.entries(scopes)
                .filter(([, enabled]) => String(enabled) === 'true')
                .map(([scopeName]) => scopeName)
                .join(' ');
        }

        return typeof scopes === 'string' ? scopes : '';
    }, [activeConnectionConfig?.oauth2?.scopes]);

    const {getAuth} = useOAuth2({
        ...activeConnectionConfig?.oauth2,
        authorizationUrl: activeConnectionConfig?.oauth2?.authorizationUrl || '',
        clientId: activeConnectionConfig?.oauth2?.clientId || '',
        redirectUri: activeConnectionConfig?.oauth2?.redirectUri || '',
        onCodeSuccess: handleOnCodeSuccess,
        onError: (error: string) => {
            console.error(error);

            setSaveError(OAUTH2_ERROR_MESSAGE);
        },
        onTokenSuccess: handleOnTokenSuccess,
        responseType: isOAuth2AuthorizationType ? 'code' : 'token',
        scope: oauth2Scope,
    });

    const createValidationRules = useCallback((properties: PropertyType[]): Record<string, ValidationRuleType> => {
        if (!properties || properties.length === 0) {
            return {};
        }

        const rules: Record<string, ValidationRuleType> = {};

        properties.forEach((property) => {
            rules[property.name] = {
                required: !!property.required,
                requiredMessage: property.required ? `${property.label} is required` : undefined,
            };
        });

        return rules;
    }, []);

    const validationRules = useMemo(
        () => createValidationRules(activeConnectionConfig?.inputs || []),
        [createValidationRules, activeConnectionConfig?.inputs]
    );

    const validateForm = useCallback((data: Record<string, string>, rules: Record<string, ValidationRuleType>) => {
        const errors: Record<string, {message: string}> = {};
        const validatedData: Record<string, string> = {};

        Object.keys(rules).forEach((fieldName) => {
            const rule = rules[fieldName];
            const value = data[fieldName] || '';

            if (rule.required && value.trim() === '') {
                errors[fieldName] = {message: rule.requiredMessage || 'This field is required'};
            } else {
                validatedData[fieldName] = value;
            }
        });

        return {
            isValid: Object.keys(errors).length === 0,
            errors,
            validatedData,
        };
    }, []);

    const form: FormType = useMemo(() => {
        return {
            register: (name: string) => ({
                name,
                defaultValue: formValues?.[name],
                ref: (element: HTMLInputElement) => {
                    if (element) {
                        inputRefs.current[name] = element;
                    }
                },
                onInput: (event: FormEvent<HTMLInputElement | HTMLSelectElement>) => {
                    const value = event.currentTarget.value;

                    setFormValues((previous: Record<string, string>) => ({...previous, [name]: value}));
                },
            }),
            handleSubmit: (callback: (data: {[key: string]: unknown}) => void) => (event?: FormEvent) => {
                if (event) {
                    event.preventDefault();
                }

                const currentValues = Object.entries(inputRefs.current).reduce(
                    (values, [name, ref]) => {
                        values[name] = ref.value;

                        return values;
                    },
                    {} as Record<string, string>
                );

                const {isValid, errors, validatedData} = validateForm(currentValues, validationRules);

                if (isValid) {
                    setFormErrors({});

                    callback(validatedData);

                    return true;
                } else {
                    setFormErrors(errors);

                    return false;
                }
            },
            formState: {
                errors: formErrors,
            },
        };
    }, [formErrors, formValues, validateForm, validationRules]);

    const openDialog = async () => {
        setIntegration(undefined);
        setEnabledOverrides({});
        setInputOverrides({});
        setMcpToolEnabledOverrides({});
        setMcpWorkflowEnabledOverrides({});
        setMcpWorkflowInputOverrides({});
        setReauthorizingInstance(undefined);
        setSaveError(undefined);
        setAccountName('');
        setIsLoading(true);
        setIsOpen(true);

        try {
            const integrationData: IntegrationType = await fetch(`/api/embedded/v1/integrations/${integrationId}`);

            if (reauthorizeConnectionId !== undefined) {
                setCurrentIntegrationInstanceId(undefined);
                setWorkflowsView(false);
                setIntegration(integrationData);

                return;
            }

            if (connectionOnly) {
                const existingInstance = integrationData.integrationInstances?.find(
                    (instance) => instance.connectionId !== undefined
                );

                if (existingInstance && existingInstance.credentialStatus !== 'INVALID' && !newConnection) {
                    setIsOpen(false);

                    try {
                        onConnected?.(existingInstance.id, existingInstance.connectionId);
                    } catch (error) {
                        console.error('The onConnected callback failed:', error);
                    } finally {
                        onClose?.();
                    }

                    return;
                }

                setReauthorizingInstance(
                    !newConnection && existingInstance?.credentialStatus === 'INVALID' ? existingInstance : undefined
                );
                setCurrentIntegrationInstanceId(undefined);
                setWorkflowsView(false);
                setIntegration(integrationData);

                return;
            }

            if (newConnection) {
                setCurrentIntegrationInstanceId(undefined);
                setWorkflowsView(false);
                setIntegration(integrationData);

                return;
            }

            let targetInstance: IntegrationInstanceType | undefined;

            if (integrationInstanceId && integrationData.integrationInstances) {
                targetInstance = integrationData.integrationInstances.find(
                    (instance) => instance.id === Number(integrationInstanceId)
                );
            }

            if (!targetInstance) {
                targetInstance = integrationData.integrationInstances?.[0];
            }

            if (targetInstance) {
                setCurrentIntegrationInstanceId(targetInstance.id);
                setWorkflowsView(true);
            } else if (integrationInstanceId) {
                setCurrentIntegrationInstanceId(Number(integrationInstanceId));
                setWorkflowsView(true);
            } else {
                setCurrentIntegrationInstanceId(undefined);
                setWorkflowsView(false);
            }

            setIntegration(integrationData);
        } catch (error) {
            console.error('Failed to load integration data:', error);
        } finally {
            setIsLoading(false);
        }
    };

    const closeDialog = useCallback(() => {
        setWorkflowsView(false);

        setIsOpen(false);

        onClose?.();
    }, [onClose]);

    const handleDisconnect = useCallback(async () => {
        if (!currentIntegrationInstanceId || isNaN(currentIntegrationInstanceId)) {
            console.error('Invalid integration instance ID');

            return;
        }

        try {
            await fetch(`/api/embedded/v1/integration-instances/${currentIntegrationInstanceId}`, {
                method: 'DELETE',
            });

            setCurrentIntegrationInstanceId(undefined);
            setFormValues({});
            setInputOverrides({});
            setEnabledOverrides({});
            setMcpToolEnabledOverrides({});
            setMcpWorkflowEnabledOverrides({});
            setMcpWorkflowInputOverrides({});
            debouncedFetchesRef.current = {};
            setWorkflowsView(false);
        } catch (error) {
            console.error('Failed to disconnect integration instance:', error);
        }
    }, [fetch, currentIntegrationInstanceId]);

    const handleClick = useCallback(
        (event: MouseEvent<HTMLButtonElement>) => {
            if ((event.target as HTMLButtonElement).name === 'disconnectButton') {
                handleDisconnect()
                    .then(() => closeDialog())
                    .catch((error) => console.error('Failed to disconnect:', error));

                return;
            }

            if (isOAuth2) {
                getAuth();
            } else {
                handleSubmit();
            }
        },
        [closeDialog, isOAuth2, handleDisconnect, getAuth, handleSubmit]
    );

    const debouncedFetchesRef = useRef<Record<string, (...args: unknown[]) => void>>(undefined);

    const currentIntegrationInstanceIdRef = useRef(currentIntegrationInstanceId);
    const inputOverridesRef = useRef(inputOverrides);
    const integrationRef = useRef(integration);
    const mcpWorkflowInputOverridesRef = useRef(mcpWorkflowInputOverrides);

    const scheduleWorkflowInputsSave = useCallback(
        (workflowUuid: string) => {
            if (!currentIntegrationInstanceIdRef.current || isNaN(currentIntegrationInstanceIdRef.current)) {
                console.error('Invalid integration instance ID');

                return;
            }

            const debouncedFetchKey = workflowUuid;

            const debouncedFetches = (debouncedFetchesRef.current ??= {});

            if (!debouncedFetches[debouncedFetchKey]) {
                const debouncedFetch = debounce(() => {
                    const instanceId = currentIntegrationInstanceIdRef.current;

                    if (!instanceId) {
                        return;
                    }

                    const currentIntegration = integrationRef.current;
                    const currentInstance = currentIntegration?.integrationInstances?.find(
                        (instance: IntegrationInstanceType) => instance.id === instanceId
                    );
                    const serverInputs =
                        (currentInstance?.workflows?.find(
                            (workflow: IntegrationInstanceWorkflowType) => workflow.workflowUuid === workflowUuid
                        )?.inputs as Record<string, unknown> | undefined) || {};

                    const mergedInputs = mergeWorkflowInputs(serverInputs, inputOverridesRef.current[workflowUuid]);

                    void fetch(`/api/embedded/v1/integration-instances/${instanceId}/workflows/${workflowUuid}`, {
                        body: {
                            inputs: mergedInputs,
                        },
                        method: 'PUT',
                    }).catch((error) => console.error('Failed to save workflow inputs:', error));
                }, 600);

                debouncedFetches[debouncedFetchKey] = debouncedFetch;
            }

            debouncedFetches[debouncedFetchKey]();
        },
        [fetch]
    );

    const handleWorkflowInputChange = useCallback(
        (workflowUuid: string, inputName: string, value: unknown) => {
            setInputOverrides((previous) => {
                const updated = {
                    ...previous,
                    [workflowUuid]: {
                        ...previous[workflowUuid],
                        [inputName]: value,
                    },
                };

                inputOverridesRef.current = updated;

                return updated;
            });

            scheduleWorkflowInputsSave(workflowUuid);
        },
        [scheduleWorkflowInputsSave]
    );

    const handleWorkflowGroupInputChange = useCallback(
        (workflowUuid: string, inputName: string, memberName: string, value: string) => {
            setInputOverrides((previous) => {
                const existingGroupValue =
                    (previous[workflowUuid]?.[inputName] as Record<string, unknown> | undefined) ?? {};

                const updated = {
                    ...previous,
                    [workflowUuid]: {
                        ...previous[workflowUuid],
                        [inputName]: {
                            ...existingGroupValue,
                            [memberName]: value,
                        },
                    },
                };

                inputOverridesRef.current = updated;

                return updated;
            });

            scheduleWorkflowInputsSave(workflowUuid);
        },
        [scheduleWorkflowInputsSave]
    );

    const scheduleMcpWorkflowInputsSave = useCallback(
        (workflowUuid: string) => {
            if (!currentIntegrationInstanceIdRef.current || isNaN(currentIntegrationInstanceIdRef.current)) {
                console.error('Invalid integration instance ID');

                return;
            }

            const debouncedFetchKey = `mcp-${workflowUuid}`;

            const debouncedFetches = (debouncedFetchesRef.current ??= {});

            if (!debouncedFetches[debouncedFetchKey]) {
                const debouncedFetch = debounce(() => {
                    const instanceId = currentIntegrationInstanceIdRef.current;

                    if (!instanceId) {
                        return;
                    }

                    const currentIntegration = integrationRef.current;
                    const currentInstance = currentIntegration?.integrationInstances?.find(
                        (instance: IntegrationInstanceType) => instance.id === instanceId
                    );
                    const serverInputs =
                        (currentInstance?.mcpWorkflows?.find(
                            (workflow: IntegrationInstanceWorkflowType) => workflow.workflowUuid === workflowUuid
                        )?.inputs as Record<string, unknown> | undefined) || {};

                    const mergedInputs = mergeWorkflowInputs(
                        serverInputs,
                        mcpWorkflowInputOverridesRef.current[workflowUuid]
                    );

                    void fetch(`/api/embedded/v1/integration-instances/${instanceId}/mcp-workflows/${workflowUuid}`, {
                        body: {
                            inputs: mergedInputs,
                        },
                        method: 'PUT',
                    }).catch((error) => console.error('Failed to save MCP workflow inputs:', error));
                }, 600);

                debouncedFetches[debouncedFetchKey] = debouncedFetch;
            }

            debouncedFetches[debouncedFetchKey]();
        },
        [fetch]
    );

    const handleMcpWorkflowInputChange = useCallback(
        (workflowUuid: string, inputName: string, value: unknown) => {
            setMcpWorkflowInputOverrides((previous) => {
                const updated = {
                    ...previous,
                    [workflowUuid]: {
                        ...previous[workflowUuid],
                        [inputName]: value,
                    },
                };

                mcpWorkflowInputOverridesRef.current = updated;

                return updated;
            });

            scheduleMcpWorkflowInputsSave(workflowUuid);
        },
        [scheduleMcpWorkflowInputsSave]
    );

    const handleMcpWorkflowGroupInputChange = useCallback(
        (workflowUuid: string, inputName: string, memberName: string, value: string) => {
            setMcpWorkflowInputOverrides((previous) => {
                const existingGroupValue =
                    (previous[workflowUuid]?.[inputName] as Record<string, unknown> | undefined) ?? {};

                const updated = {
                    ...previous,
                    [workflowUuid]: {
                        ...previous[workflowUuid],
                        [inputName]: {
                            ...existingGroupValue,
                            [memberName]: value,
                        },
                    },
                };

                mcpWorkflowInputOverridesRef.current = updated;

                return updated;
            });

            scheduleMcpWorkflowInputsSave(workflowUuid);
        },
        [scheduleMcpWorkflowInputsSave]
    );

    // Create portal container only once
    useEffect(() => {
        let container = document.getElementById('connect-dialog-portal');

        if (!container) {
            container = document.createElement('div');

            container.id = 'connect-dialog-portal';

            document.body.appendChild(container);
            portalContainerRef.current = container;
        }

        // Cleanup on unmount
        return () => {
            const root = rootRef.current;

            rootRef.current = null;

            // Defer the unmount to a microtask so it never runs synchronously while React is still
            // rendering/committing the host tree, which would trigger React 19's
            // synchronous-unmount-during-render warning.
            if (root) {
                queueMicrotask(() => root.unmount());
            }

            if (portalContainerRef.current) {
                document.body.removeChild(portalContainerRef.current);
            }
        };
    }, []);

    // Render the dialog into a nested React root.
    //
    // The root is created lazily on first open and kept for the lifetime of the hook. We
    // intentionally never unmount it on close: ConnectDialog renders null when isOpen is false, so
    // toggling isOpen is enough. Unmounting the nested root here would run synchronously inside the
    // host tree's render/commit (closeDialog is dispatched from within the nested root's own event
    // handler), which triggers React 19's "Attempted to synchronously unmount a root while React was
    // already rendering" warning. The root is unmounted once, deferred, on host unmount above.
    useEffect(() => {
        if (!rootRef.current) {
            if (!isOpen || !portalContainerRef.current) {
                return;
            }

            rootRef.current = createRoot(portalContainerRef.current);
        }

        rootRef.current.render(
            <ConnectDialog
                accountName={accountName}
                apiFetch={fetch}
                closeDialog={closeDialog}
                executeAction={executeAction}
                form={form}
                handleClick={handleClick}
                handleMcpToolToggle={handleMcpToolToggle}
                handleMcpWorkflowToggle={handleMcpWorkflowToggle}
                handleMcpWorkflowGroupInputChange={handleMcpWorkflowGroupInputChange}
                handleMcpWorkflowInputChange={handleMcpWorkflowInputChange}
                handleWorkflowGroupInputChange={handleWorkflowGroupInputChange}
                handleWorkflowToggle={handleWorkflowToggle}
                handleWorkflowInputChange={handleWorkflowInputChange}
                integration={integration}
                integrationInstanceId={currentIntegrationInstanceId}
                isOAuth2={isOAuth2}
                isOpen={isOpen}
                loading={isLoading}
                mapObjectFields={mapObjectFields}
                mergedMcpTools={mergedMcpTools}
                mergedMcpWorkflows={mergedMcpWorkflows}
                mergedWorkflows={mergedWorkflows}
                mode={mode}
                onAccountNameChange={
                    newConnection && reauthorizeTargetConnectionId === undefined ? setAccountName : undefined
                }
                properties={activeConnectionConfig?.inputs}
                registerFormSubmit={registerFormSubmit}
                saveError={saveError}
                title={
                    reauthorizeTargetConnectionId !== undefined
                        ? `Reconnect ${integration?.name ?? ''}`.trim()
                        : undefined
                }
                toolsOnly={toolsOnly}
                workflowsView={workflowsView}
            />
        );
    }, [
        accountName,
        isOpen,
        closeDialog,
        executeAction,
        fetch,
        form,
        formValues,
        handleClick,
        handleMcpToolToggle,
        handleMcpWorkflowGroupInputChange,
        handleMcpWorkflowToggle,
        handleMcpWorkflowInputChange,
        handleWorkflowGroupInputChange,
        handleWorkflowToggle,
        handleWorkflowInputChange,
        integration,
        integrationInstanceId,
        isLoading,
        isOAuth2,
        mapObjectFields,
        mergedMcpTools,
        mergedMcpWorkflows,
        mergedWorkflows,
        mode,
        newConnection,
        reauthorizeTargetConnectionId,
        registerFormSubmit,
        saveError,
        toolsOnly,
        workflowsView,
        currentIntegrationInstanceId,
    ]);

    useEffect(() => {
        currentIntegrationInstanceIdRef.current = currentIntegrationInstanceId;
        inputOverridesRef.current = inputOverrides;
        integrationRef.current = integration;
        mcpWorkflowInputOverridesRef.current = mcpWorkflowInputOverrides;
    });

    return {
        openDialog,
        closeDialog,
    };
}

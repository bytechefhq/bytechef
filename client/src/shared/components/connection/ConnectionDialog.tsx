import Button from '@/components/Button/Button';
import {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import CopyButton from '@/components/CopyButton/CopyButton';
import CreatableSelect from '@/components/CreatableSelect/CreatableSelect';
import {
    Dialog,
    DialogBody,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
    DialogTrigger,
} from '@/components/Dialog';
import {Input} from '@/components/Input/Input';
import RequiredMark from '@/components/RequiredMark';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Alert, AlertDescription, AlertTitle} from '@/components/ui/alert';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import {Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import {Label} from '@/components/ui/label';
import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import pickChangedValues from '@/pages/platform/mcp-servers/utils/pickChangedValues';
import Properties from '@/pages/platform/workflow-editor/components/properties/Properties';
import {ConnectionI, WorkflowMockProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import {COMMAND_INTENT_KEYS} from '@/shared/command-bar/types';
import {useCommandIntent} from '@/shared/command-bar/useCommandIntent';
import BetaBadge from '@/shared/components/BetaBadge';
import EnvironmentBadge from '@/shared/components/EnvironmentBadge';
import ConnectionParameters from '@/shared/components/connection/ConnectionParameters';
import {CodePayloadI, TokenPayloadI} from '@/shared/components/connection/oauth2/useOAuth2';
import {
    AuthorizationType as GraphQlAuthorizationType,
    ConnectionCredentialStoreType,
    useConnectionCredentialStoresQuery,
} from '@/shared/middleware/graphql';
import {
    Authorization,
    AuthorizationType,
    ComponentDefinition,
    ComponentDefinitionBasic,
    GetOAuth2AuthorizationParametersRequestTypeEnum,
    Tag,
} from '@/shared/middleware/platform/configuration';
import {useRegisterExistingConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {ComponentDefinitionKeys} from '@/shared/queries/platform/componentDefinitions.queries';
import {
    useGetConnectionDefinitionQuery,
    useGetConnectionDefinitionsQuery,
} from '@/shared/queries/platform/connectionDefinitions.queries';
import {
    OAuth2Keys,
    useGetOAuth2AuthorizationParametersQuery,
    useGetOAuth2PropertiesQuery,
} from '@/shared/queries/platform/oauth2.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {QueryKey, UseMutationResult, UseQueryResult, useQueryClient} from '@tanstack/react-query';
import {ChevronRightIcon, ExternalLinkIcon, InfoIcon, KeyRoundIcon, RocketIcon} from 'lucide-react';
import {ReactNode, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useForm} from 'react-hook-form';
import {Link} from 'react-router-dom';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

import ComponentSelectionInput from './ComponentSelectionInput';
import OAuth2Button from './OAuth2Button';
import Scopes from './Scopes';
import ConnectionPrefillPicker from './connection-prefill/ConnectionPrefillPicker';
import {MCP_CLIENT_COMPONENT_NAME} from './connection-prefill/mcp-client/mcpServerCatalogPrefill';
import {ConnectionPrefillOptionI} from './connection-prefill/types';
import useConnectionPrefillOptions from './connection-prefill/useConnectionPrefillOptions';
import {connectionCredentialStoreLabels} from './connectionCredentialStoreLabels';

export interface ConnectionDialogFormProps {
    additionalScopes?: string;
    authorizationType?: string;
    componentName: string;
    credentialRef?: string;
    credentialStoreType?: ConnectionCredentialStoreType;
    environmentId: number;
    id?: number;
    name: string;
    parameters: {[key: string]: object};
    registeringExisting?: boolean;
    selectedScopes?: {[key: string]: boolean};
    shared: boolean;
    tags: Array<Tag | {label: string; value: string}>;
}

const NO_AUTHORIZATION_OPTION_VALUE = 'NONE';

function mergeAdditionalScopes(scopes: {[key: string]: boolean} | undefined, additionalScopes: string | undefined) {
    const additionalScopeNames = (additionalScopes || '').split(/[\s,]+/).filter((scopeName) => scopeName);

    return {
        ...scopes,
        ...Object.fromEntries(additionalScopeNames.map((scopeName) => [scopeName, true])),
    };
}

const PREFILL_RESET_PARAMETER_NAMES = [
    'authorizationUrl',
    'clientId',
    'clientSecret',
    'headerPrefix',
    'key',
    'scopes',
    'token',
    'tokenUrl',
    'transportType',
    'value',
];

interface ConnectionDialogProps {
    claimsCreateIntent?: boolean;
    componentDefinition?: ComponentDefinition;
    componentDefinitions: ComponentDefinitionBasic[];
    connection?: ConnectionI | undefined;
    connectionPropertiesEditable?: boolean;
    connectionTagsQueryKey: QueryKey;
    connectionsQueryKey: QueryKey;
    description?: string;
    initialPrefillValue?: string;
    onClose?: () => void;
    onConnectionCreate?: (connectionId: number, connectionName: string) => void;
    showSharedOption?: boolean;
    startInCredentialsMode?: boolean;
    title?: string;
    triggerNode?: ReactNode;
    useCreateConnectionMutation?: (mutationProps: {
        onSuccess?: (result: number, variables: ConnectionI) => void;
        onError?: (error: Error, variables: ConnectionI) => void;
    }) => UseMutationResult<number, Error, ConnectionI, unknown>;
    useGetConnectionTagsQuery: () => UseQueryResult<Tag[], Error>;
    useUpdateConnectionCredentialsMutation?: (mutationProps: {
        onSuccess?: (result: void, variables: ConnectionI) => void;
        onError?: (error: Error, variables: ConnectionI) => void;
    }) => UseMutationResult<void, Error, ConnectionI, unknown>;
    useUpdateConnectionMutation?: (mutationProps: {
        onSuccess?: (result: void, variables: ConnectionI) => void;
        onError?: (error: Error, variables: ConnectionI) => void;
    }) => UseMutationResult<void, Error, ConnectionI, unknown>;
}

const ConnectionDialog = ({
    claimsCreateIntent = false,
    componentDefinition,
    componentDefinitions,
    connection,
    connectionPropertiesEditable,
    connectionTagsQueryKey,
    connectionsQueryKey,
    description,
    initialPrefillValue,
    onClose,
    onConnectionCreate,
    showSharedOption,
    startInCredentialsMode,
    title,
    triggerNode,
    useCreateConnectionMutation,
    useGetConnectionTagsQuery,
    useUpdateConnectionCredentialsMutation,
    useUpdateConnectionMutation,
}: ConnectionDialogProps) => {
    const [authorizationType, setAuthorizationType] = useState<string>();
    const [connectionVersion, setConnectionVersion] = useState(connection?.connectionVersion || 1);
    const [isOpen, setIsOpen] = useState(!triggerNode);
    const [isUpdatingCredentials, setIsUpdatingCredentials] = useState(false);
    const [automaticSignInServerLabel, setAutomaticSignInServerLabel] = useState<string>();
    const [connectionPrefillValue, setConnectionPrefillValue] = useState<string>();
    const [ownOAuthAppOpen, setOwnOAuthAppOpen] = useState(false);
    const [ownOAuthAppServerLabel, setOwnOAuthAppServerLabel] = useState<string>();
    const [oAuth2Error, setOAuth2Error] = useState<string>();
    const [wizardStep, setWizardStep] = useState<'configuration_step' | 'oauth_step'>('configuration_step');
    const [selectedComponentDefinition, setSelectedComponentDefinition] = useState<
        ComponentDefinitionBasic | undefined
    >(componentDefinition);
    const [usePredefinedOAuthApp, setUsePredefinedOAuthApp] = useState(true);

    const applyConnectionPrefillRef = useRef<(option: ConnectionPrefillOptionI) => void>(undefined);
    const connectionPrefillAppliedRef = useRef(false);
    const initialPrefillAppliedRef = useRef(false);
    const prefilledConnectionNameRef = useRef<string>(undefined);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentType = usePlatformTypeStore((state) => state.currentType);

    useCommandIntent(COMMAND_INTENT_KEYS.connectionCreate, () => setIsOpen(true), claimsCreateIntent);

    const form = useForm<ConnectionDialogFormProps>({
        defaultValues: {
            authorizationType: undefined,
            componentName: componentDefinition?.name || connection?.componentName,
            credentialRef: '',
            credentialStoreType:
                (connection?.credentialStoreType as ConnectionCredentialStoreType | undefined) ||
                ConnectionCredentialStoreType.Database,
            environmentId: connection?.environmentId || currentEnvironmentId,
            id: connection?.id,
            name: connection?.name || componentDefinition?.title || '',
            parameters: connectionPropertiesEditable ? {...connection?.connectionParameters} : undefined,
            registeringExisting: false,
            shared: connection?.shared ?? false,
            tags:
                connection?.tags?.map((tag) => ({
                    ...tag,
                    label: tag.name,
                })) || [],
        },
        mode: 'onTouched',
    });

    const {control, formState, getValues, handleSubmit, reset: formReset, setValue, unregister, watch} = form;

    const {
        data: connectionDefinition,
        error: connectionDefinitionError,
        isLoading: connectionDefinitionLoading,
    } = useGetConnectionDefinitionQuery(
        {
            componentName: (selectedComponentDefinition?.name as string) || (connection?.componentName as string),
        },
        !!selectedComponentDefinition?.name || !!connection?.componentName
    );

    const {data: connectionDefinitions} = useGetConnectionDefinitionsQuery(
        {
            componentName: selectedComponentDefinition?.name as string,
        },
        !!selectedComponentDefinition?.name
    );

    const {
        data: oAuth2AuthorizationParameters,
        error: oAuth2AuthorizationParametersError,
        isLoading: oAuth2AuthorizationParametersLoading,
    } = useGetOAuth2AuthorizationParametersQuery(
        getNewOAuth2AuthorizationParameters(),
        isOpen && wizardStep === 'oauth_step'
    );

    const {data: tags, error: tagsError, isLoading: tagsLoading} = useGetConnectionTagsQuery();

    const {
        data: oAuth2Properties,
        error: oAuth2PropertiesError,
        isLoading: oAuth2PropertiesLoading,
    } = useGetOAuth2PropertiesQuery();

    const connectionPrefillOptions = useConnectionPrefillOptions(
        selectedComponentDefinition?.name,
        isOpen && !connection?.id && currentType !== PlatformType.EMBEDDED,
        oAuth2Properties?.predefinedApps,
        !!oAuth2Properties?.clientIdMetadataDocumentUrl
    );

    const queryClient = useQueryClient();

    const {data: storesData} = useConnectionCredentialStoresQuery();

    const isEmbedded = currentType === PlatformType.EMBEDDED;

    const stores = (storesData?.connectionCredentialStores || []).filter((store) => !isEmbedded || !store.readOnly);

    const showPicker = stores.length > 1;

    const isEdit = !!connection?.id;

    const selectedComponentName = selectedComponentDefinition?.name || connection?.componentName;

    const connectionStore = storesData?.connectionCredentialStores?.find(
        (store) => store.type === connection?.credentialStoreType
    );

    const reloadsCredentials = isEdit && !!connectionStore?.readOnly;

    const updateCredentialsLabel = reloadsCredentials ? 'Reload credentials' : 'Update credentials';

    const canUpdateCredentials = isEdit && !!useUpdateConnectionCredentialsMutation && !connection?.managed;

    const canEditConnectionProperties = isEdit && !!connectionPropertiesEditable;

    const canSaveConnectionProperties =
        canEditConnectionProperties &&
        !!connectionDefinition &&
        !connectionDefinitionLoading &&
        !connectionDefinitionError;

    const handleConnectionSuccess = (connectionId: number | void) => {
        void queryClient.invalidateQueries({
            queryKey: ComponentDefinitionKeys.componentDefinitions,
        });

        void queryClient.invalidateQueries({
            queryKey: connectionsQueryKey,
        });

        void queryClient.invalidateQueries({
            queryKey: connectionTagsQueryKey,
        });

        if (!isEdit) {
            const {name: connectionName} = getValues();

            toast('Connection created', {description: `${connectionName} connection was successfully created`});

            if (connectionId && onConnectionCreate) {
                onConnectionCreate(connectionId, connectionName);
            }
        }

        closeDialog();
    };

    const connectionMutation = (useUpdateConnectionMutation || useCreateConnectionMutation)!({
        onSuccess: handleConnectionSuccess,
    });

    const credentialsMutation = useUpdateConnectionCredentialsMutation?.({
        onSuccess: () => {
            if (reloadsCredentials) {
                toast('Credentials reloaded', {
                    description: 'They are verified the next time the connection runs.',
                });
            } else {
                toast('Credentials updated', {
                    description: 'The new credentials were saved. They are verified the next time the connection runs.',
                });
            }

            handleConnectionSuccess();
        },
    });

    const registerExistingMutation = useRegisterExistingConnectionMutation({
        onSuccess: handleConnectionSuccess,
    });

    const authorizationsExists = connectionDefinition && !!connectionDefinition?.authorizations?.length;

    const authorizationOptions = useMemo(
        () =>
            connectionDefinition?.authorizations
                ? [
                      ...(connectionDefinition.authorizationRequired === false
                          ? [{label: 'None', value: undefined}]
                          : []),
                      ...connectionDefinition.authorizations.map((authorization) => ({
                          label: authorization?.title as string,
                          value: authorization.type as string,
                      })),
                  ]
                : [],
        [connectionDefinition]
    );

    const authorizations = connectionDefinition?.authorizations?.filter(
        (authorization) => authorization.type === (authorizationType || authorizationOptions[0].value)
    );

    const errors = getErrors();

    const isOAuth2AuthorizationType = ['OAUTH2_AUTHORIZATION_CODE', 'OAUTH2_AUTHORIZATION_CODE_PKCE'].includes(
        getAuthorizationType()
    );

    const isOAuth2ImplicitCodeType = 'OAUTH2_IMPLICIT_CODE' === getAuthorizationType();

    const scopes = oAuth2AuthorizationParameters?.scopes;

    const showAuthorizations = authorizationsExists && authorizationOptions.length > 1;

    const isEnteringCredentials = !connection?.id || (isUpdatingCredentials && !reloadsCredentials);

    const registeringExisting = !!watch('registeringExisting');

    const showOAuth2AppPredefined =
        !registeringExisting &&
        (isOAuth2AuthorizationType || isOAuth2ImplicitCodeType) &&
        isEnteringCredentials &&
        !oAuth2PropertiesLoading &&
        oAuth2Properties?.predefinedApps?.includes(selectedComponentName || '');

    const showAuthorizationProperties =
        !showOAuth2AppPredefined || !(isOAuth2AuthorizationType || isOAuth2ImplicitCodeType) || !usePredefinedOAuthApp;

    const showConnectionProperties = !connectionDefinitionLoading && !!connectionDefinition?.properties?.length;

    const showOAuth2Step =
        !registeringExisting && (isOAuth2AuthorizationType || isOAuth2ImplicitCodeType) && isEnteringCredentials;

    const showOAuthStepContent = wizardStep === 'oauth_step' && !oAuth2AuthorizationParametersLoading;

    const requiresManualOAuth2Endpoints =
        !registeringExisting &&
        currentType === PlatformType.EMBEDDED &&
        selectedComponentName === MCP_CLIENT_COMPONENT_NAME &&
        getAuthorizationType() === 'OAUTH2_AUTHORIZATION_CODE_PKCE' &&
        isEnteringCredentials;

    const offersAutomaticSignIn =
        currentType !== PlatformType.EMBEDDED &&
        selectedComponentName === MCP_CLIENT_COMPONENT_NAME &&
        getAuthorizationType() === 'OAUTH2_AUTHORIZATION_CODE_PKCE' &&
        isEnteringCredentials;

    const authorizationProperties = authorizations?.[0]?.properties;

    const ownOAuthAppProperties = authorizationProperties?.filter((property) => property.name !== 'scopes') || [];

    const selectedScopesValue = watch('selectedScopes');
    const additionalScopesValue = watch('additionalScopes');

    const requestedScopes = useMemo(() => {
        const selectedScopes = selectedScopesValue ?? oAuth2AuthorizationParameters?.scopes;

        return offersAutomaticSignIn ? mergeAdditionalScopes(selectedScopes, additionalScopesValue) : selectedScopes;
    }, [additionalScopesValue, oAuth2AuthorizationParameters?.scopes, offersAutomaticSignIn, selectedScopesValue]);

    const authorizationUrlValue = watch('parameters.authorizationUrl') as unknown as string | undefined;
    const tokenUrlValue = watch('parameters.tokenUrl') as unknown as string | undefined;

    const clientIdValue = watch('parameters.clientId') as unknown as string | undefined;

    const manualOAuth2EndpointsMissing =
        requiresManualOAuth2Endpoints && (!authorizationUrlValue?.trim() || !tokenUrlValue?.trim());

    const optionalClientIdProperty = authorizations?.[0]?.properties?.find(
        (property) => property.name === 'clientId' && !property.required
    );

    const selectedConnectionPrefill = connectionPrefillOptions.find(
        (connectionPrefillOption) => connectionPrefillOption.value === connectionPrefillValue
    )?.prefill;

    const usesPredefinedAppEndpoints =
        selectedConnectionPrefill?.credentialsRequired === false &&
        authorizationUrlValue === selectedConnectionPrefill.parameters.authorizationUrl &&
        tokenUrlValue === selectedConnectionPrefill.parameters.tokenUrl;

    const manualOAuth2ClientIdMissing =
        !registeringExisting &&
        !usesPredefinedAppEndpoints &&
        isOAuth2AuthorizationType &&
        isEnteringCredentials &&
        showAuthorizationProperties &&
        !!optionalClientIdProperty &&
        !!authorizationUrlValue?.trim() &&
        !!tokenUrlValue?.trim() &&
        !clientIdValue?.trim();

    const showRedirectUriInput =
        (isOAuth2AuthorizationType || isOAuth2ImplicitCodeType) &&
        isEnteringCredentials &&
        !usePredefinedOAuthApp &&
        oAuth2Properties?.redirectUri;

    const authorizationTypeField =
        !connection?.id && showAuthorizations ? (
            <FormField
                control={control}
                name="authorizationType"
                render={({field}) => (
                    <FormItem>
                        <FormLabel>Authorization</FormLabel>

                        <Select
                            onValueChange={(value) => {
                                const selectedAuthorizationType =
                                    value === NO_AUTHORIZATION_OPTION_VALUE ? undefined : value;

                                setAuthorizationType(selectedAuthorizationType);
                                setUsePredefinedOAuthApp(false);
                                setValue('authorizationType', selectedAuthorizationType);
                            }}
                            {...field}
                            value={
                                field.value ||
                                (connectionDefinition?.authorizationRequired === false
                                    ? NO_AUTHORIZATION_OPTION_VALUE
                                    : undefined)
                            }
                        >
                            <SelectTrigger className="mt-1">
                                <FormControl>
                                    <SelectValue placeholder="Select..." />
                                </FormControl>
                            </SelectTrigger>

                            <SelectContent>
                                {authorizationOptions.map((authorizationOption) => (
                                    <SelectItem
                                        key={authorizationOption.value || NO_AUTHORIZATION_OPTION_VALUE}
                                        value={authorizationOption.value || NO_AUTHORIZATION_OPTION_VALUE}
                                    >
                                        {authorizationOption.label!}
                                    </SelectItem>
                                ))}
                            </SelectContent>
                        </Select>

                        <FormMessage />
                    </FormItem>
                )}
            />
        ) : null;

    const redirectUriField =
        showRedirectUriInput && oAuth2Properties?.redirectUri ? (
            <div className="space-y-2">
                <Label>Redirect URI</Label>

                <RedirectUriInput redirectUri={oAuth2Properties.redirectUri} />
            </div>
        ) : null;

    const tagNames = connection?.tags?.map((tag) => tag.name);

    const remainingTags = tags?.filter((tag) => !tagNames?.includes(tag.name));

    function applyConnectionPrefill({label, prefill, value}: ConnectionPrefillOptionI) {
        connectionPrefillAppliedRef.current = true;

        setConnectionPrefillValue(value);

        const componentTitle = selectedComponentDefinition?.title || componentDefinition?.title;
        const currentConnectionName = getValues('name');

        if (
            !currentConnectionName ||
            currentConnectionName === componentTitle ||
            currentConnectionName === prefilledConnectionNameRef.current
        ) {
            const prefilledConnectionName = componentTitle ? `${componentTitle} ${label}` : label;

            prefilledConnectionNameRef.current = prefilledConnectionName;

            setValue('name', prefilledConnectionName, {shouldValidate: true});
        }

        const authorizationTypeValues = authorizationOptions.map((authorizationOption) => authorizationOption.value);

        const prefillAuthorizationType = authorizationTypeValues.includes(prefill.authorizationType)
            ? prefill.authorizationType
            : authorizationOptions[0]?.value;

        setAuthorizationType(prefillAuthorizationType);
        setAutomaticSignInServerLabel(prefill.credentialsRequired === false ? label : undefined);
        setOwnOAuthAppOpen(prefill.credentialsRequired === true);
        setOwnOAuthAppServerLabel(prefill.credentialsRequired === true ? label : undefined);
        setUsePredefinedOAuthApp(false);
        setValue('authorizationType', prefillAuthorizationType as string);

        const prefillAuthorization = connectionDefinition?.authorizations?.find(
            (authorization) => authorization.type === prefillAuthorizationType
        );

        const defaultValueProperties = [
            ...(connectionDefinition?.properties || []),
            ...(prefillAuthorization?.properties || []),
        ];

        for (const parameterName of PREFILL_RESET_PARAMETER_NAMES) {
            const defaultValueProperty = defaultValueProperties.find((property) => property.name === parameterName) as
                {defaultValue?: unknown} | undefined;

            setValue(`parameters.${parameterName}`, defaultValueProperty?.defaultValue as never);
        }

        for (const [parameterName, parameterValue] of Object.entries(prefill.parameters)) {
            setValue(`parameters.${parameterName}`, parameterValue as never, {shouldValidate: true});
        }
    }

    applyConnectionPrefillRef.current = applyConnectionPrefill;

    function closeDialog() {
        setIsOpen(false);

        removeOAuth2AuthorizationParameters();

        setTimeout(() => {
            formReset();

            setIsUpdatingCredentials(false);
            setOAuth2Error(undefined);
            setWizardStep('configuration_step');
            setConnectionPrefillValue(undefined);
            setAutomaticSignInServerLabel(undefined);
            setOwnOAuthAppServerLabel(undefined);

            connectionPrefillAppliedRef.current = false;

            if (!componentDefinition) {
                setAuthorizationType(undefined);
                setSelectedComponentDefinition(undefined);
            }

            connectionMutation.reset();
            credentialsMutation?.reset();
            registerExistingMutation.reset();

            if (onClose) {
                onClose();
            }
        }, 300);
    }

    function getRequestedScopesParameters() {
        if (!offersAutomaticSignIn) {
            return {};
        }

        const requestedScopeNames = Object.keys(requestedScopes || {}).filter(
            (scopeName) => requestedScopes?.[scopeName]
        );

        return {scopes: requestedScopeNames.length ? requestedScopeNames.join(',') : undefined};
    }

    async function handleCodeSuccess(payload: CodePayloadI) {
        if (payload.code) {
            try {
                await saveConnection({...payload, ...getRequestedScopesParameters()});
            } catch (error) {
                removeOAuth2AuthorizationParameters();

                throw error;
            }
        }
    }

    function handleUsePredefinedOAuthAppToggle() {
        if (!usePredefinedOAuthApp) {
            authorizations?.[0]?.properties?.forEach((property) => {
                if (property.name) {
                    unregister(`parameters.${property.name}`);
                }
            });
        }

        setUsePredefinedOAuthApp(!usePredefinedOAuthApp);
    }

    async function handleTokenSuccess(payload: TokenPayloadI) {
        if (payload.access_token) {
            await saveConnection({...payload, ...getRequestedScopesParameters()});
        }
    }

    function removeOAuth2AuthorizationParameters() {
        queryClient.removeQueries({queryKey: OAuth2Keys.oAuth2AuthorizationParametersPrefix});
    }

    function getAuthorizationType() {
        let curAuthorizationType = '';

        if (connectionDefinition?.authorizations) {
            const authorization: Authorization = connectionDefinition.authorizations.filter(
                (authorization) => authorization.type === authorizationType
            )[0];

            if (authorization) {
                curAuthorizationType = authorization.type!;
            }
        }

        return curAuthorizationType;
    }

    function getNewConnection(additionalParameters?: object) {
        const {componentName, credentialStoreType, name, parameters, shared, tags} = getValues();

        return {
            authorizationType,
            componentName,
            connectionVersion,
            ...(credentialStoreType && credentialStoreType !== ConnectionCredentialStoreType.Database
                ? {credentialStoreType}
                : {}),
            environmentId: currentEnvironmentId,
            name,
            parameters: {
                ...parameters,
                ...additionalParameters,
            },
            tags: tags,
            ...(showSharedOption ? {shared} : {}),
        } as ConnectionI;
    }

    function getNewOAuth2AuthorizationParameters() {
        const {componentName, parameters} = getValues();

        return {
            authorizationType: authorizationType as AuthorizationType,
            componentName: componentName || (connection?.componentName as string),
            connectionId: isUpdatingCredentials ? connection?.id : undefined,
            connectionVersion,
            parameters: {
                ...parameters,
            },
            type:
                currentType === PlatformType.EMBEDDED
                    ? GetOAuth2AuthorizationParametersRequestTypeEnum.Embedded
                    : GetOAuth2AuthorizationParametersRequestTypeEnum.Automation,
        };
    }

    function getErrors() {
        const errors: string[] = [];

        if (connectionDefinitionError && !connectionDefinitionLoading) {
            errors.push(connectionDefinitionError.message);
        }

        if (connectionMutation.error && !connectionMutation.isPending) {
            errors.push(connectionMutation.error?.message);
        }

        if (credentialsMutation?.error && !credentialsMutation.isPending) {
            errors.push(credentialsMutation.error.message);
        }

        if (registerExistingMutation.error && !registerExistingMutation.isPending) {
            errors.push(registerExistingMutation.error.message);
        }

        if (tagsError && !tagsLoading) {
            errors.push(tagsError.message);
        }

        if (oAuth2AuthorizationParametersError && !oAuth2AuthorizationParametersLoading) {
            errors.push(oAuth2AuthorizationParametersError.message);
        }

        if (oAuth2Error) {
            errors.push(oAuth2Error);
        }

        if (oAuth2PropertiesError && !oAuth2PropertiesLoading) {
            errors.push(oAuth2PropertiesError.message);
        }

        return errors;
    }

    function getConnectionPropertyValues(parameters?: {[key: string]: object}) {
        const connectionPropertyNames = (connectionDefinition?.properties || []).map((property) => property.name);

        return Object.fromEntries(
            Object.entries(parameters || {}).filter(([name]) => connectionPropertyNames.includes(name))
        );
    }

    function saveConnection(additionalParameters?: object) {
        if (isUpdatingCredentials && credentialsMutation && reloadsCredentials) {
            return credentialsMutation.mutateAsync({
                id: connection!.id,
                parameters: {},
                version: connection!.version,
            } as ConnectionI);
        }

        if (isUpdatingCredentials && credentialsMutation) {
            const {parameters} = getValues();

            const connectionPropertyNames = (connectionDefinition?.properties || []).map((property) => property.name);

            const authorizationParameters = Object.fromEntries(
                Object.entries(parameters || {}).filter(([name]) => !connectionPropertyNames.includes(name))
            );

            return credentialsMutation.mutateAsync({
                id: connection!.id,
                parameters: {
                    ...authorizationParameters,
                    ...additionalParameters,
                },
                version: connection!.version,
            } as ConnectionI);
        }

        if (connection?.id) {
            const {name, parameters, shared, tags} = getValues();

            const connectionPropertyValues = getConnectionPropertyValues(parameters);

            const changedConnectionPropertyValues = pickChangedValues(
                connectionPropertyValues,
                getConnectionPropertyValues(connection.connectionParameters as {[key: string]: object} | undefined),
                () => false
            );

            const connectionPropertiesChanged = Object.keys(changedConnectionPropertyValues).length > 0;

            connectionMutation.mutate({
                id: connection?.id,
                name,
                tags,
                version: connection.version,
                ...(canSaveConnectionProperties && connectionPropertiesChanged
                    ? {parameters: connectionPropertyValues}
                    : {}),
                ...(showSharedOption ? {shared} : {}),
            } as ConnectionI);
        } else {
            const {componentName, credentialRef, credentialStoreType, registeringExisting, tags} = getValues();

            if (
                !isEmbedded &&
                registeringExisting &&
                credentialStoreType &&
                credentialStoreType !== ConnectionCredentialStoreType.Database
            ) {
                return registerExistingMutation.mutateAsync({
                    authorizationType: authorizationType as GraphQlAuthorizationType | undefined,
                    componentName: componentName!,
                    connectionVersion,
                    credentialRef: credentialRef!,
                    credentialStoreType,
                    environmentId: String(currentEnvironmentId),
                    name: getValues('name')!,
                    tags: (tags || []).map((tag) =>
                        'name' in tag
                            ? {id: tag.id == null ? undefined : String(tag.id), name: tag.name}
                            : {name: tag.label}
                    ),
                });
            }

            return connectionMutation.mutateAsync(getNewConnection(additionalParameters));
        }
    }

    const handleComponentDefinitionChange = useCallback(
        (componentDefinition?: ComponentDefinitionBasic) => {
            if (componentDefinition) {
                connectionPrefillAppliedRef.current = false;

                setValue('componentName', componentDefinition.name, {shouldValidate: true});
                setAuthorizationType(undefined);
                setSelectedComponentDefinition(componentDefinition);

                if (oAuth2Properties?.predefinedApps) {
                    setUsePredefinedOAuthApp(
                        oAuth2Properties?.predefinedApps?.includes(componentDefinition?.name || '')
                    );
                }

                if (!getValues('name') && componentDefinition.title) {
                    setValue('name', componentDefinition.title);
                }

                setWizardStep('configuration_step');
            }
        },
        [getValues, oAuth2Properties?.predefinedApps, setValue]
    );

    // Initialize selectedScopes with required scopes pre-selected when OAuth2 parameters load
    useEffect(() => {
        if (oAuth2AuthorizationParameters?.scopes && wizardStep === 'oauth_step') {
            const currentSelectedScopes = getValues('selectedScopes');

            if (!currentSelectedScopes || Object.keys(currentSelectedScopes).length === 0) {
                setValue('selectedScopes', {...oAuth2AuthorizationParameters.scopes});
            }
        }
    }, [oAuth2AuthorizationParameters?.scopes, wizardStep, getValues, setValue]);

    useEffect(() => {
        if (connectionPrefillAppliedRef.current) {
            return;
        }

        const initialAuthorizationType =
            (isEdit && connection?.authorizationType) ||
            (authorizationOptions && authorizationOptions.length > 0 ? authorizationOptions[0].value : undefined);

        setAuthorizationType(initialAuthorizationType);

        if (initialAuthorizationType) {
            setValue('authorizationType', initialAuthorizationType);
        }
    }, [
        authorizationsExists,
        authorizationOptions,
        connection?.authorizationType,
        isEdit,
        selectedComponentDefinition,
        setValue,
    ]);

    useEffect(() => {
        if (!initialPrefillValue || initialPrefillAppliedRef.current || !authorizationOptions?.length) {
            return;
        }

        const initialPrefillOption = connectionPrefillOptions.find(
            (connectionPrefillOption) => connectionPrefillOption.value === initialPrefillValue
        );

        if (!initialPrefillOption) {
            return;
        }

        initialPrefillAppliedRef.current = true;

        applyConnectionPrefillRef.current?.(initialPrefillOption);
    }, [authorizationOptions, connectionPrefillOptions, initialPrefillValue]);

    useEffect(() => {
        if (!isEdit) {
            return;
        }

        if (connection?.authorizationType) {
            setAuthorizationType(connection.authorizationType);
            setValue('authorizationType', connection.authorizationType);
        }

        if (canUpdateCredentials && (startInCredentialsMode || connection?.credentialStatus === 'INVALID')) {
            setIsUpdatingCredentials(true);
        }
    }, [
        canUpdateCredentials,
        connection?.authorizationType,
        connection?.credentialStatus,
        isEdit,
        setValue,
        startInCredentialsMode,
    ]);

    return (
        <Dialog
            onOpenChange={(isOpen) => {
                if (isOpen) {
                    setIsOpen(isOpen);
                } else {
                    closeDialog();
                }
            }}
            open={isOpen}
        >
            {triggerNode && <DialogTrigger asChild>{triggerNode}</DialogTrigger>}

            <DialogContent onInteractOutside={(event) => event.preventDefault()} size="sm">
                <DialogMain>
                    <Form {...form}>
                        <DialogHeader
                            description={
                                connection?.id
                                    ? undefined
                                    : description || 'Create your connection to connect to the chosen service'
                            }
                            title={title || `${connection?.id ? 'Edit' : 'Create'} Connection`}
                        />

                        <DialogBody className="flex min-w-0 flex-col">
                            {errors?.length > 0 && <Errors errors={errors} />}

                            {!showOAuthStepContent && (
                                <>
                                    {isUpdatingCredentials && connection?.credentialStatus === 'INVALID' && (
                                        <Alert variant="destructive">
                                            <AlertTitle>These credentials were rejected</AlertTitle>

                                            <AlertDescription>
                                                {reloadsCredentials
                                                    ? 'Workflows using this connection are blocked until its credentials are reloaded.'
                                                    : 'Workflows using this connection are blocked until new credentials are saved.'}
                                            </AlertDescription>
                                        </Alert>
                                    )}

                                    {isUpdatingCredentials && reloadsCredentials && connectionStore && (
                                        <p className="text-sm text-muted-foreground">
                                            {`Change the secret in ${connectionCredentialStoreLabels[connectionStore.type]}, then reload the credentials here.`}
                                        </p>
                                    )}

                                    {!connection?.id && (
                                        <FormField
                                            control={control}
                                            name="componentName"
                                            render={({field}) => {
                                                let items: Array<ComboBoxItemType> | undefined;

                                                if (!componentDefinition && componentDefinitions) {
                                                    items = componentDefinitions.map((componentDefinitionItem) => ({
                                                        ...componentDefinitionItem,
                                                        componentDefinition: componentDefinitionItem,
                                                        icon: componentDefinitionItem.icon,
                                                        label: componentDefinitionItem.title,
                                                        value: componentDefinitionItem.name,
                                                    }));
                                                } else if (connectionDefinitions?.length) {
                                                    items = connectionDefinitions.map((connectionDefinitionItem) => ({
                                                        ...connectionDefinitionItem,
                                                        componentDefinition: selectedComponentDefinition,
                                                        icon: selectedComponentDefinition?.icon,
                                                        label: connectionDefinitionItem.componentTitle,
                                                        value: connectionDefinitionItem.componentName,
                                                    }));
                                                }

                                                return (
                                                    <ComponentSelectionInput
                                                        componentDefinition={componentDefinition}
                                                        field={field}
                                                        handleComponentDefinitionChange={
                                                            handleComponentDefinitionChange
                                                        }
                                                        items={items}
                                                        selectedComponentDefinition={selectedComponentDefinition}
                                                    />
                                                );
                                            }}
                                            rules={{required: true}}
                                        />
                                    )}

                                    {!connection?.id && (
                                        <ConnectionPrefillPicker
                                            onSelect={applyConnectionPrefill}
                                            options={connectionPrefillOptions}
                                            value={connectionPrefillValue}
                                        />
                                    )}

                                    <FormField
                                        control={form.control}
                                        name="name"
                                        render={({field}) => (
                                            <FormItem className={twMerge(isUpdatingCredentials && 'hidden')}>
                                                <FormLabel className="gap-0">
                                                    Name
                                                    <RequiredMark />
                                                </FormLabel>

                                                <FormControl>
                                                    <Input placeholder="My Connection" {...field} />
                                                </FormControl>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                        rules={{required: true}}
                                    />

                                    {showPicker && !isEdit && (
                                        <FormField
                                            control={form.control}
                                            name="credentialStoreType"
                                            render={({field}) => (
                                                <FormItem>
                                                    <div className="flex items-center gap-2">
                                                        <FormLabel>Credential storage</FormLabel>

                                                        <BetaBadge />
                                                    </div>

                                                    <Select
                                                        onValueChange={(value) => {
                                                            field.onChange(value);

                                                            const selected = stores.find(
                                                                (store) => store.type === value
                                                            );

                                                            if (selected?.readOnly) {
                                                                form.setValue('registeringExisting', true);
                                                            } else if (
                                                                value === ConnectionCredentialStoreType.Database
                                                            ) {
                                                                form.setValue('registeringExisting', false);
                                                            }
                                                        }}
                                                        value={field.value}
                                                    >
                                                        <FormControl>
                                                            <SelectTrigger>
                                                                <SelectValue />
                                                            </SelectTrigger>
                                                        </FormControl>

                                                        <SelectContent>
                                                            {stores.map((store) => (
                                                                <SelectItem key={store.type} value={store.type}>
                                                                    {connectionCredentialStoreLabels[store.type]}
                                                                </SelectItem>
                                                            ))}
                                                        </SelectContent>
                                                    </Select>

                                                    <FormMessage />
                                                </FormItem>
                                            )}
                                        />
                                    )}

                                    {showPicker && isEdit && (
                                        <FormItem>
                                            <div className="flex items-center gap-2">
                                                <FormLabel>Credential storage</FormLabel>

                                                <BetaBadge />
                                            </div>

                                            <Input
                                                disabled
                                                value={
                                                    connectionCredentialStoreLabels[
                                                        form.watch('credentialStoreType') ||
                                                            ConnectionCredentialStoreType.Database
                                                    ]
                                                }
                                            />

                                            <p className="text-xs text-muted-foreground">
                                                Credential storage cannot be changed after creation.
                                            </p>
                                        </FormItem>
                                    )}

                                    {showPicker &&
                                        !isEdit &&
                                        !isEmbedded &&
                                        form.watch('credentialStoreType') !==
                                            ConnectionCredentialStoreType.Database && (
                                            <>
                                                {stores.find(
                                                    (store) => store.type === form.watch('credentialStoreType')
                                                )?.readOnly && (
                                                    <Alert>
                                                        <AlertDescription>
                                                            This credential store is configured read-only by your
                                                            administrator. Provision the secret externally, then
                                                            reference it here.
                                                        </AlertDescription>
                                                    </Alert>
                                                )}

                                                <FormField
                                                    control={form.control}
                                                    name="registeringExisting"
                                                    render={({field}) => (
                                                        <FormItem className="flex items-center gap-2">
                                                            <FormControl>
                                                                <Switch
                                                                    checked={field.value}
                                                                    disabled={
                                                                        stores.find(
                                                                            (store) =>
                                                                                store.type ===
                                                                                form.watch('credentialStoreType')
                                                                        )?.readOnly
                                                                    }
                                                                    onCheckedChange={field.onChange}
                                                                />
                                                            </FormControl>

                                                            <FormLabel className="!mt-0">
                                                                Register existing credential
                                                            </FormLabel>
                                                        </FormItem>
                                                    )}
                                                />
                                            </>
                                        )}

                                    <FormField
                                        control={control}
                                        name="environmentId"
                                        render={() => (
                                            <FormItem className="space-x-2">
                                                <FormLabel>Environment</FormLabel>

                                                <FormControl>
                                                    <EnvironmentBadge environmentId={currentEnvironmentId} />
                                                </FormControl>

                                                <FormMessage />
                                            </FormItem>
                                        )}
                                    />

                                    {showSharedOption && !isUpdatingCredentials && (
                                        <FormField
                                            control={control}
                                            name="shared"
                                            render={({field}) => (
                                                <FormItem>
                                                    <div className="flex items-center gap-1.5">
                                                        <FormLabel>Shared Connection</FormLabel>

                                                        <Tooltip>
                                                            <TooltipTrigger asChild>
                                                                <InfoIcon
                                                                    aria-label="About Shared Connection"
                                                                    className="size-4 text-content-neutral-secondary"
                                                                />
                                                            </TooltipTrigger>

                                                            <TooltipContent>
                                                                Every connected user in this environment will be able to
                                                                use this connection.
                                                            </TooltipContent>
                                                        </Tooltip>
                                                    </div>

                                                    <FormControl>
                                                        <Switch
                                                            aria-label="Shared Connection"
                                                            checked={field.value}
                                                            onCheckedChange={field.onChange}
                                                        />
                                                    </FormControl>
                                                </FormItem>
                                            )}
                                        />
                                    )}

                                    {registeringExisting ? (
                                        <>
                                            <FormField
                                                control={form.control}
                                                name="credentialRef"
                                                render={({field}) => (
                                                    <FormItem>
                                                        <FormLabel>Credential reference</FormLabel>

                                                        <FormControl>
                                                            <Input {...field} placeholder="salesforce-production" />
                                                        </FormControl>

                                                        <p className="text-xs text-muted-foreground">
                                                            The key of an existing secret. It replaces {'{ref}'} in your
                                                            operator&apos;s credential path template. Deleting this
                                                            connection does not delete the secret.
                                                        </p>

                                                        <FormMessage />
                                                    </FormItem>
                                                )}
                                                rules={{required: true}}
                                            />

                                            {authorizationTypeField}
                                        </>
                                    ) : (
                                        <>
                                            {(!connection?.id ||
                                                (canEditConnectionProperties && !isUpdatingCredentials)) &&
                                                showConnectionProperties &&
                                                !!connectionDefinition.properties && (
                                                    <WorkflowMockProvider>
                                                        <Properties
                                                            control={control}
                                                            formState={formState}
                                                            hideFromAi={true}
                                                            properties={connectionDefinition?.properties}
                                                        />
                                                    </WorkflowMockProvider>
                                                )}

                                            {authorizationTypeField}

                                            {!offersAutomaticSignIn && redirectUriField}

                                            {isEnteringCredentials &&
                                                showAuthorizationProperties &&
                                                !!authorizationProperties &&
                                                !offersAutomaticSignIn && (
                                                    <WorkflowMockProvider>
                                                        <Properties
                                                            control={control}
                                                            formState={formState}
                                                            hideFromAi={true}
                                                            properties={authorizationProperties}
                                                        />
                                                    </WorkflowMockProvider>
                                                )}

                                            {showAuthorizationProperties &&
                                                !!authorizationProperties &&
                                                offersAutomaticSignIn && (
                                                    <>
                                                        <Collapsible
                                                            onOpenChange={setOwnOAuthAppOpen}
                                                            open={ownOAuthAppOpen}
                                                        >
                                                            <fieldset className="space-y-4 border-0">
                                                                <div className="space-y-1">
                                                                    <CollapsibleTrigger asChild>
                                                                        <Button
                                                                            className="gap-1 text-sm"
                                                                            size="inline"
                                                                            type="button"
                                                                            variant="link"
                                                                        >
                                                                            Use your own OAuth app
                                                                            <ChevronRightIcon
                                                                                className={twMerge(
                                                                                    'transition-transform',
                                                                                    ownOAuthAppOpen && 'rotate-90'
                                                                                )}
                                                                            />
                                                                        </Button>
                                                                    </CollapsibleTrigger>

                                                                    <p className="text-sm text-content-neutral-secondary">
                                                                        {automaticSignInServerLabel
                                                                            ? `${automaticSignInServerLabel} supports automatic sign-in, so you don't need your own OAuth app.`
                                                                            : ownOAuthAppServerLabel
                                                                              ? `${ownOAuthAppServerLabel} needs your own OAuth app.`
                                                                              : 'Leave these empty to sign in automatically.'}
                                                                    </p>
                                                                </div>

                                                                <CollapsibleContent className="space-y-4">
                                                                    {redirectUriField}

                                                                    <WorkflowMockProvider>
                                                                        <Properties
                                                                            control={control}
                                                                            formState={formState}
                                                                            hideFromAi={true}
                                                                            properties={ownOAuthAppProperties}
                                                                        />
                                                                    </WorkflowMockProvider>
                                                                </CollapsibleContent>
                                                            </fieldset>
                                                        </Collapsible>
                                                    </>
                                                )}

                                            {requiresManualOAuth2Endpoints && (
                                                <Alert>
                                                    <InfoIcon className="size-4" />

                                                    <AlertTitle>
                                                        Authorization URL and Token URL are required
                                                    </AlertTitle>

                                                    <AlertDescription>
                                                        Automatic OAuth2 discovery isn&apos;t available for embedded
                                                        integrations yet. Enter the Authorization URL and Token URL of
                                                        the MCP server&apos;s OAuth app.
                                                    </AlertDescription>
                                                </Alert>
                                            )}

                                            {manualOAuth2ClientIdMissing && (
                                                <Alert>
                                                    <InfoIcon className="size-4" />

                                                    <AlertTitle>Client Id is required</AlertTitle>

                                                    <AlertDescription>
                                                        Enter the Client Id of the OAuth app registered with the server.
                                                        It is required when the Authorization URL and Token URL are set;
                                                        leave both empty to sign in automatically.
                                                    </AlertDescription>
                                                </Alert>
                                            )}
                                        </>
                                    )}

                                    {showOAuth2AppPredefined && (
                                        <div>
                                            <a
                                                className="text-sm text-content-brand-primary"
                                                href="#"
                                                onClick={handleUsePredefinedOAuthAppToggle}
                                            >
                                                <span>
                                                    I want to use {usePredefinedOAuthApp ? 'my own' : 'predefined'} app
                                                    credentials
                                                </span>
                                            </a>
                                        </div>
                                    )}

                                    {!tagsLoading && !isUpdatingCredentials && (
                                        <FormField
                                            control={control}
                                            name="tags"
                                            render={({field}) => (
                                                <FormItem className="pb-2">
                                                    <FormLabel>Tags</FormLabel>

                                                    <FormControl>
                                                        <CreatableSelect
                                                            field={field}
                                                            isMulti
                                                            menuPlacement="top"
                                                            onCreateOption={(inputValue: string) => {
                                                                setValue('tags', [
                                                                    ...getValues().tags!,
                                                                    {
                                                                        label: inputValue,
                                                                        name: inputValue,
                                                                        value: inputValue,
                                                                    },
                                                                ]);
                                                            }}
                                                            options={
                                                                remainingTags?.map((tag: Tag) => ({
                                                                    label: tag.name,
                                                                    value: tag.name.toLowerCase().replace(/\W/g, ''),
                                                                    ...tag,
                                                                })) ?? []
                                                            }
                                                            placeholder="Select or type to create tags..."
                                                        />
                                                    </FormControl>

                                                    <FormMessage />
                                                </FormItem>
                                            )}
                                        />
                                    )}
                                </>
                            )}

                            {showOAuthStepContent && (
                                <>
                                    <Alert className="border-surface-brand-secondary bg-surface-brand-secondary text-content-brand-primary">
                                        <RocketIcon className="size-4" />

                                        <AlertTitle>Heads up!</AlertTitle>

                                        <AlertDescription className="block wrap-anywhere">
                                            <>
                                                Excellent! You can connect and create the{' '}
                                                <span className="font-semibold">
                                                    {selectedComponentDefinition?.title}
                                                </span>{' '}
                                                connection under name{' '}
                                                <span className="font-semibold">{`'${getValues()?.name}'`}</span>.
                                            </>
                                        </AlertDescription>
                                    </Alert>

                                    {scopes && Object.keys(scopes).length > 0 && (
                                        <FormField
                                            control={control}
                                            name="selectedScopes"
                                            render={({field}) => {
                                                const hasSelectedScopes =
                                                    field.value &&
                                                    Object.keys(field.value).length === Object.keys(scopes).length;

                                                return (
                                                    <Scopes
                                                        onSelectedScopesChange={field.onChange}
                                                        scopeDefinitions={scopes}
                                                        selectedScopes={hasSelectedScopes ? field.value : scopes}
                                                    />
                                                );
                                            }}
                                        />
                                    )}

                                    {offersAutomaticSignIn && (
                                        <FormField
                                            control={control}
                                            name="additionalScopes"
                                            render={({field}) => (
                                                <FormItem>
                                                    <FormLabel>
                                                        {scopes && Object.keys(scopes).length > 0
                                                            ? 'Additional scopes'
                                                            : 'Scopes'}
                                                    </FormLabel>

                                                    <FormControl>
                                                        <Input
                                                            placeholder="scope1, scope2"
                                                            {...field}
                                                            value={field.value || ''}
                                                        />
                                                    </FormControl>

                                                    <FormDescription>
                                                        Comma-separated scopes to request from the server.
                                                    </FormDescription>
                                                </FormItem>
                                            )}
                                        />
                                    )}
                                </>
                            )}

                            {connection?.id && connectionDefinition && (
                                <div className="min-w-0 pt-4">
                                    <ConnectionParameters
                                        authorizationParameters={connection.authorizationParameters}
                                        authorizationType={connection.authorizationType}
                                        baseUri={canEditConnectionProperties ? undefined : connection.baseUri}
                                        connectionDefinition={connectionDefinition}
                                        connectionParameters={
                                            canEditConnectionProperties ? undefined : connection.connectionParameters
                                        }
                                    />
                                </div>
                            )}
                        </DialogBody>

                        <DialogFooter
                            startContent={
                                connectionDefinition?.help?.learnMoreUrl && (
                                    <Link target="_blank" to={connectionDefinition.help.learnMoreUrl}>
                                        <Button size="sm" variant="ghost">
                                            Documentation <ExternalLinkIcon />
                                        </Button>
                                    </Link>
                                )
                            }
                        >
                            <div className="flex flex-wrap items-center justify-end gap-2">
                                <Select
                                    defaultValue={String(connectionDefinition?.version ?? 1)}
                                    onValueChange={(value) => setConnectionVersion(Number(value))}
                                >
                                    <SelectTrigger className="w-auto border-none shadow-none">
                                        <SelectValue placeholder="Choose version..." />
                                    </SelectTrigger>

                                    <SelectContent align="start" position="popper">
                                        <SelectItem value={String(connectionDefinition?.version ?? 1)}>
                                            v{connectionDefinition?.version ?? 1}
                                        </SelectItem>
                                    </SelectContent>
                                </Select>

                                {showOAuthStepContent && (
                                    <Button
                                        label="Previous"
                                        onClick={() => {
                                            connectionMutation.reset();

                                            setOAuth2Error(undefined);
                                            setValue('selectedScopes', undefined);

                                            setWizardStep('configuration_step');
                                        }}
                                        type="button"
                                        variant="outline"
                                    />
                                )}

                                {!showOAuthStepContent && (
                                    <Button label="Cancel" onClick={closeDialog} type="button" variant="outline" />
                                )}

                                {showOAuth2Step && (
                                    <>
                                        {!showOAuthStepContent && (
                                            <Button
                                                disabled={
                                                    wizardStep === 'oauth_step' ||
                                                    !formState.isValid ||
                                                    manualOAuth2EndpointsMissing ||
                                                    manualOAuth2ClientIdMissing
                                                }
                                                label="Next"
                                                onClick={handleSubmit(() => {
                                                    setWizardStep('oauth_step');
                                                })}
                                                type="submit"
                                            />
                                        )}

                                        {showOAuthStepContent &&
                                            oAuth2AuthorizationParameters?.authorizationUrl &&
                                            oAuth2AuthorizationParameters?.clientId && (
                                                <OAuth2Button
                                                    authorizationContext={
                                                        oAuth2AuthorizationParameters.authorizationContext
                                                    }
                                                    authorizationUrl={oAuth2AuthorizationParameters.authorizationUrl}
                                                    clientId={oAuth2AuthorizationParameters.clientId}
                                                    componentName={selectedComponentName}
                                                    extraQueryParameters={
                                                        oAuth2AuthorizationParameters?.extraQueryParameters
                                                    }
                                                    onClick={(getAuth: () => void) => {
                                                        getAuth();
                                                    }}
                                                    onCodeSuccess={handleCodeSuccess}
                                                    onError={(error: string) => setOAuth2Error(error)}
                                                    onTokenSuccess={handleTokenSuccess}
                                                    redirectUri={oAuth2Properties?.redirectUri ?? ''}
                                                    responseType={isOAuth2AuthorizationType ? 'code' : 'token'}
                                                    scopes={requestedScopes}
                                                />
                                            )}
                                    </>
                                )}

                                {canUpdateCredentials && !isUpdatingCredentials && (
                                    <Button
                                        onClick={() => setIsUpdatingCredentials(true)}
                                        type="button"
                                        variant="outline"
                                    >
                                        <KeyRoundIcon /> {updateCredentialsLabel}
                                    </Button>
                                )}

                                {isUpdatingCredentials && !startInCredentialsMode && (
                                    <Button
                                        label="Back"
                                        onClick={() => setIsUpdatingCredentials(false)}
                                        type="button"
                                        variant="outline"
                                    />
                                )}

                                {!showOAuth2Step && (
                                    <Button
                                        disabled={!formState.isValid}
                                        label={isUpdatingCredentials ? updateCredentialsLabel : 'Save'}
                                        onClick={handleSubmit(() => saveConnection())}
                                        type="submit"
                                    />
                                )}
                            </div>
                        </DialogFooter>
                    </Form>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

const Errors = ({errors}: {errors: string[]}) => (
    <ul>
        {errors.map((error, index) => (
            <li
                className="my-4 rounded-md bg-surface-destructive-secondary p-4 text-sm text-content-destructive"
                key={`error_${index}`}
            >
                An error has occurred: {error}
            </li>
        ))}
    </ul>
);

const RedirectUriInput = ({redirectUri}: {redirectUri?: string}) => (
    <div className="flex">
        <div className="relative flex grow items-stretch focus-within:z-10">
            <Input className="rounded-r-none" name="redirectUri" readOnly value={redirectUri} />
        </div>

        <CopyButton
            aria-label="Copy redirect URI"
            className="-ml-px rounded-l-none rounded-r-md border border-stroke-neutral-secondary bg-surface-neutral-primary shadow-xs hover:bg-surface-neutral-primary-hover"
            iconClassName="text-content-neutral-tertiary"
            value={redirectUri ?? ''}
            variant="ghost"
        />
    </div>
);

export default ConnectionDialog;

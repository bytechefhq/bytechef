import {DEVELOPMENT_ENVIRONMENT, PRODUCTION_ENVIRONMENT, STAGING_ENVIRONMENT} from '@/shared/constants';
import {
    AppDataTableBinding,
    AppDataTableOperation,
    AppDeploymentProviderType,
    AppDeploymentStatus,
    AppHostingTarget,
    AppInstance,
    AppKind,
    AppNeedKind,
    AppServerSetValueType,
    AppStatus,
    AppUserAuthMode,
    ColumnType,
    EnvironmentEnum,
} from '@/shared/middleware/graphql';

export const APP_KIND_LABELS: Record<AppKind, string> = {
    [AppKind.Bytechef]: 'Runs in ByteChef',
    [AppKind.Standalone]: 'Runs on its own host',
};

export const APP_KIND_DESCRIPTIONS: Record<AppKind, string> = {
    [AppKind.Bytechef]: 'ByteChef serves the app and runs its source. It can use workflows and data tables.',
    [AppKind.Standalone]:
        'You host the app yourself. It calls ByteChef with a key and can use workflows, data tables, connections and API collections.',
};

export const HOSTING_TARGET_LABELS: Record<AppHostingTarget, string> = {
    [AppHostingTarget.Bytechef]: 'ByteChef',
    [AppHostingTarget.SelfHosted]: 'Self-hosted',
    [AppHostingTarget.Vercel]: 'Vercel',
};

export const APP_STATUS_LABELS: Record<AppStatus, string> = {
    [AppStatus.Active]: 'Active',
    [AppStatus.Archived]: 'Archived',
    [AppStatus.Draft]: 'Draft',
    [AppStatus.Suspended]: 'Suspended',
};

export const getAppInstanceStateLabel = (appInstance: Pick<AppInstance, 'enabled' | 'inVersion'>) => {
    if (!appInstance.inVersion) {
        return 'Not in version';
    }

    return appInstance.enabled ? 'On' : 'Off';
};

export const APP_DEPLOYMENT_STATUS_LABELS: Record<AppDeploymentStatus, string> = {
    [AppDeploymentStatus.Building]: 'Building',
    [AppDeploymentStatus.Canceled]: 'Canceled',
    [AppDeploymentStatus.Failed]: 'Failed',
    [AppDeploymentStatus.Queued]: 'Queued',
    [AppDeploymentStatus.Ready]: 'Ready',
};

export const APP_DEPLOYMENT_STATUS_STYLES: Record<
    AppDeploymentStatus,
    'destructive-filled' | 'outline-outline' | 'primary-outline' | 'secondary-filled' | 'success-filled'
> = {
    [AppDeploymentStatus.Building]: 'primary-outline',
    [AppDeploymentStatus.Canceled]: 'outline-outline',
    [AppDeploymentStatus.Failed]: 'destructive-filled',
    [AppDeploymentStatus.Queued]: 'secondary-filled',
    [AppDeploymentStatus.Ready]: 'success-filled',
};

export const APP_DEPLOYMENT_PROVIDER_LABELS: Record<AppDeploymentProviderType, string> = {
    [AppDeploymentProviderType.Bytechef]: 'ByteChef',
    [AppDeploymentProviderType.DeployHook]: 'Deploy hook',
    [AppDeploymentProviderType.External]: 'External',
    [AppDeploymentProviderType.Vercel]: 'Vercel',
};

export const APP_USER_AUTH_MODE_LABELS: Record<AppUserAuthMode, string> = {
    [AppUserAuthMode.None]: 'None',
    [AppUserAuthMode.Optional]: 'Optional',
    [AppUserAuthMode.Required]: 'Required',
};

export const APP_NEED_LIST_ERRORS: Record<AppNeedKind, string> = {
    [AppNeedKind.Agent]: 'The projects and their deployments could not be loaded.',
    [AppNeedKind.ApiCollection]: 'The API collections could not be loaded.',
    [AppNeedKind.Connection]: 'The connections could not be loaded.',
    [AppNeedKind.Table]: 'The data tables could not be loaded.',
    [AppNeedKind.Workflow]: 'The projects and their deployments could not be loaded.',
};

export const APP_ENVIRONMENT_IDS = [DEVELOPMENT_ENVIRONMENT, STAGING_ENVIRONMENT, PRODUCTION_ENVIRONMENT];

export const APP_ENVIRONMENT_ENUMS: Record<number, EnvironmentEnum> = {
    [DEVELOPMENT_ENVIRONMENT]: EnvironmentEnum.Development,
    [PRODUCTION_ENVIRONMENT]: EnvironmentEnum.Production,
    [STAGING_ENVIRONMENT]: EnvironmentEnum.Staging,
};

export const APP_DEPLOY_SCOPE = 'APP_DEPLOY';

export const APP_MANAGE_SCOPE = 'APP_MANAGE';

export const APP_VIEW_SCOPE = 'APP_VIEW';

export const DATA_TABLE_EDIT_SCOPE = 'DATA_TABLE_EDIT';

export const DATA_TABLE_VIEW_SCOPE = 'DATA_TABLE_VIEW';

export const APP_DEPLOYMENT_POLL_INTERVAL_MILLIS = 5000;

export const APP_DEPLOYMENT_IN_PROGRESS_STATUSES: AppDeploymentStatus[] = [
    AppDeploymentStatus.Building,
    AppDeploymentStatus.Queued,
];

export const isAppDeploymentInProgress = (status: AppDeploymentStatus) =>
    APP_DEPLOYMENT_IN_PROGRESS_STATUSES.includes(status);

export const DEPLOYMENT_CONNECTION_COMPONENTS: Partial<
    Record<AppHostingTarget, {componentName: string; label: string}>
> = {
    [AppHostingTarget.SelfHosted]: {componentName: 'httpClient', label: 'HTTP Client'},
    [AppHostingTarget.Vercel]: {componentName: 'vercel', label: 'Vercel'},
};

export const APP_DATA_TABLE_OPERATIONS: AppDataTableOperation[] = [
    AppDataTableOperation.Read,
    AppDataTableOperation.Create,
    AppDataTableOperation.Update,
    AppDataTableOperation.Delete,
];

export const APP_DATA_TABLE_OPERATION_LABELS: Record<AppDataTableOperation, string> = {
    [AppDataTableOperation.Create]: 'Create',
    [AppDataTableOperation.Delete]: 'Delete',
    [AppDataTableOperation.Read]: 'Read',
    [AppDataTableOperation.Update]: 'Update',
};

export const APP_COLUMN_TYPE_LABELS: Record<ColumnType, string> = {
    [ColumnType.Boolean]: 'Boolean',
    [ColumnType.Date]: 'Date',
    [ColumnType.DateTime]: 'Date and time',
    [ColumnType.File]: 'File',
    [ColumnType.Integer]: 'Integer',
    [ColumnType.Link]: 'Link',
    [ColumnType.Number]: 'Number',
    [ColumnType.String]: 'Text',
};

export const APP_SERVER_SET_VALUE_TYPE_LABELS: Record<AppServerSetValueType, string> = {
    [AppServerSetValueType.CallerId]: "Caller's user id",
    [AppServerSetValueType.Constant]: 'Fixed value',
    [AppServerSetValueType.Now]: 'Time of the call',
};

export const formatAppDataTableOperations = (operations: AppDataTableOperation[]) =>
    APP_DATA_TABLE_OPERATIONS.filter((operation) => operations.includes(operation))
        .map((operation) => APP_DATA_TABLE_OPERATION_LABELS[operation])
        .join(', ');

export const formatAppServerSetValues = (serverSetValues: AppDataTableBinding['serverSetValues']) =>
    serverSetValues
        .map((serverSetValue) =>
            serverSetValue.type === AppServerSetValueType.Constant
                ? `${serverSetValue.column}: ${JSON.stringify(serverSetValue.value)}`
                : `${serverSetValue.column}: ${APP_SERVER_SET_VALUE_TYPE_LABELS[serverSetValue.type].toLowerCase()}`
        )
        .join(', ');

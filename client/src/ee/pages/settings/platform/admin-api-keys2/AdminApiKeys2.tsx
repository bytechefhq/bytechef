import {ADMIN_API_KEYS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import {ApiKeysProvider} from '@/shared/components/api-keys/providers/apiKeysProvider';
import {getApiKeyMutationHooks} from '@/shared/components/api-keys/utils/getApiKeyMutationHooks';
import ApiKeysContent2 from '@/shared/components/api-keys2/ApiKeysContent2';
import {ApiKey, useAdminApiKeysQuery} from '@/shared/middleware/graphql';
import {UseQueryResult, useQueryClient} from '@tanstack/react-query';

const useAdminApiKeys = () => {
    const {data, error, isLoading} = useAdminApiKeysQuery();

    return {data: data?.adminApiKeys, error, isLoading} as UseQueryResult<ApiKey[], Error>;
};

const AdminApiKeys2 = () => {
    const queryClient = useQueryClient();

    return (
        <ApiKeysProvider
            value={{
                ...getApiKeyMutationHooks({queryClient, queryKey: ['adminApiKeys']}),
                useApiKeysQuery: useAdminApiKeys,
            }}
        >
            <ApiKeysContent2
                description="Keys for scripts that administer this account."
                docsLink={{href: ADMIN_API_KEYS_DOCUMENTATION_URL, label: 'How admin API keys work'}}
                emptyDescription="Administration scripts and CI pipelines use an admin API key to administer this account without signing in. Coding agents should sign in with OAuth2 or use your own workspace API key instead."
                note="An admin key works in every workspace and environment. Do not share it or give it to a coding agent."
                title="Admin API Keys"
            />
        </ApiKeysProvider>
    );
};

export default AdminApiKeys2;

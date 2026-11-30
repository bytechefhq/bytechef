import {ADMIN_API_KEYS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import ApiKeysContent from '@/shared/components/api-keys/ApiKeysContent';
import {ApiKeysProvider} from '@/shared/components/api-keys/providers/apiKeysProvider';
import {getApiKeyMutationHooks} from '@/shared/components/api-keys/utils/getApiKeyMutationHooks';
import {ApiKey, useAdminApiKeysQuery} from '@/shared/middleware/graphql';
import {UseQueryResult, useQueryClient} from '@tanstack/react-query';

const AdminApiKeys = () => {
    const queryClient = useQueryClient();

    return (
        <ApiKeysProvider
            value={{
                ...getApiKeyMutationHooks({queryClient, queryKey: ['adminApiKeys']}),
                useApiKeysQuery: () => {
                    const {data: {adminApiKeys} = {}, error, isLoading} = useAdminApiKeysQuery();

                    return {
                        data: adminApiKeys,
                        error,
                        isLoading,
                    } as UseQueryResult<ApiKey[], Error>;
                },
            }}
        >
            <ApiKeysContent
                description="Use admin keys for scripts that administer your account across workspaces and environments. An admin key works in every environment. Do not share it or give it to a coding agent."
                docsLink={{href: ADMIN_API_KEYS_DOCUMENTATION_URL, label: 'How admin API keys work'}}
                emptyDescription="Administration scripts and CI pipelines use an admin API key to administer this account without signing in. Coding agents should sign in with OAuth2 or use your own workspace API key instead."
                title="Admin API Keys"
            />
        </ApiKeysProvider>
    );
};

export default AdminApiKeys;

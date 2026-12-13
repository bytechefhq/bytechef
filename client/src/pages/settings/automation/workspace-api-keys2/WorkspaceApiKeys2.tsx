import {WORKSPACE_API_KEYS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import {ApiKeysProvider} from '@/shared/components/api-keys/providers/apiKeysProvider';
import ApiKeysContent2 from '@/shared/components/api-keys2/ApiKeysContent2';

import useWorkspaceApiKeysProviderValue from './hooks/useWorkspaceApiKeysProviderValue';

const WorkspaceApiKeys2 = () => {
    const apiKeysProviderValue = useWorkspaceApiKeysProviderValue();

    return (
        <ApiKeysProvider value={apiKeysProviderValue}>
            <ApiKeysContent2
                description="Call this workspace's workflows and the ByteChef API."
                docsLink={{href: WORKSPACE_API_KEYS_DOCUMENTATION_URL, label: 'How API keys work'}}
                emptyDescription="An API key lets your scripts and services call this workspace's workflows and the ByteChef API."
                note="Do not share an API key or expose it in the browser or other client-side code."
                title="API Keys"
            />
        </ApiKeysProvider>
    );
};

export default WorkspaceApiKeys2;

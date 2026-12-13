import {EMBEDDED_API_KEYS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import useEmbeddedApiKeysProviderValue from '@/ee/pages/settings/embedded/api-keys/hooks/useEmbeddedApiKeysProviderValue';
import {ApiKeysProvider} from '@/shared/components/api-keys/providers/apiKeysProvider';
import ApiKeysContent2 from '@/shared/components/api-keys2/ApiKeysContent2';

const ApiKeys2 = () => {
    const apiKeysProviderValue = useEmbeddedApiKeysProviderValue();

    return (
        <ApiKeysProvider value={apiKeysProviderValue}>
            <ApiKeysContent2
                description="Authenticate your backend's calls to the Embedded API."
                docsLink={{href: EMBEDDED_API_KEYS_DOCUMENTATION_URL, label: 'How API keys work'}}
                emptyDescription="Your backend sends an API key with every call to the Embedded API, such as listing a user's integrations or running an action."
                note="Do not share an API key or expose it in the browser or other client-side code."
                title="API Keys"
            />
        </ApiKeysProvider>
    );
};

export default ApiKeys2;

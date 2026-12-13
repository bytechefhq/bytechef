import {App} from '@modelcontextprotocol/ext-apps';
import {useEffect, useState} from 'react';

import ApiCollectionView from './ApiCollectionView';
import {ApiCollectionDataI, extractApiCollectionData} from './extractApiCollectionData';
import {SAMPLE_API_COLLECTION} from './fixtures/sampleApiCollection';

type ViewerStatusType = 'connecting' | 'waiting' | 'ready' | 'error';

interface ApiCollectionWidgetProps {
    fixtureMode: boolean;
}

function CenteredMessage({children}: {children: string}) {
    return (
        <div className="flex h-full items-center justify-center bg-surface-neutral-primary text-sm text-content-neutral-secondary">
            {children}
        </div>
    );
}

export default function ApiCollectionWidget({fixtureMode}: ApiCollectionWidgetProps) {
    const [apiCollection, setApiCollection] = useState<ApiCollectionDataI | undefined>(
        fixtureMode ? SAMPLE_API_COLLECTION : undefined
    );
    const [status, setStatus] = useState<ViewerStatusType>(fixtureMode ? 'ready' : 'connecting');

    useEffect(() => {
        const handleToolResult = (result: {structuredContent?: unknown}) => {
            const extractedApiCollection = extractApiCollectionData(result.structuredContent);

            if (extractedApiCollection) {
                setApiCollection(extractedApiCollection);
                setStatus('ready');
            }
        };

        window.__pushToolResult = handleToolResult;

        if (fixtureMode) {
            return;
        }

        const app = new App({name: 'ByteChef API Collection Viewer', title: 'API Collection', version: '0.1.0'}, {});

        app.ontoolresult = handleToolResult;

        app.connect()
            .then(() => setStatus((currentStatus) => (currentStatus === 'connecting' ? 'waiting' : currentStatus)))
            .catch(() => setStatus('error'));
    }, [fixtureMode]);

    if (status === 'error') {
        return <CenteredMessage>Could not connect to the MCP host.</CenteredMessage>;
    }

    if (!apiCollection) {
        return (
            <CenteredMessage>
                {status === 'connecting' ? 'Connecting to the host…' : 'Waiting for an API collection…'}
            </CenteredMessage>
        );
    }

    return <ApiCollectionView data={apiCollection} />;
}

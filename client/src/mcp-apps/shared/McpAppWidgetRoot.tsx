import {App} from '@modelcontextprotocol/ext-apps';
import {type ReactNode, useEffect, useState} from 'react';

import CenteredMessage from './CenteredMessage';
import ToolErrorMessage from './ToolErrorMessage';

type ViewerStatusType = 'connecting' | 'waiting' | 'ready' | 'error';

export interface ToolResultI {
    content?: Array<{text?: string; type: string}>;
    isError?: boolean;
    structuredContent?: unknown;
}

interface McpAppWidgetRootProps<T> {
    appName: string;
    appTitle: string;
    extractData: (structuredContent: unknown) => T | undefined;
    fixtureData: T;
    fixtureMode: boolean;
    renderData: (data: T) => ReactNode;
    waitingMessage: string;
}

function toResultText(result: ToolResultI): string | undefined {
    const texts = (result.content ?? []).flatMap((contentBlock) =>
        contentBlock.type === 'text' && contentBlock.text?.trim() ? [contentBlock.text.trim()] : []
    );

    return texts.length > 0 ? texts.join('\n') : undefined;
}

export default function McpAppWidgetRoot<T>({
    appName,
    appTitle,
    extractData,
    fixtureData,
    fixtureMode,
    renderData,
    waitingMessage,
}: McpAppWidgetRootProps<T>) {
    const [status, setStatus] = useState<ViewerStatusType>(fixtureMode ? 'ready' : 'connecting');
    const [data, setData] = useState<T | undefined>(fixtureMode ? fixtureData : undefined);
    const [toolError, setToolError] = useState<{details?: string; title: string} | undefined>();

    useEffect(() => {
        const handleToolResult = (result: ToolResultI) => {
            const extractedData = result.isError ? undefined : extractData(result.structuredContent);

            if (extractedData === undefined) {
                setData(undefined);
                setToolError({
                    details: toResultText(result),
                    title: result.isError
                        ? 'The tool call failed.'
                        : 'The tool returned a result this viewer cannot show.',
                });
            } else {
                setData(extractedData);
                setToolError(undefined);
            }

            setStatus('ready');
        };

        window.__pushToolResult = handleToolResult;

        if (fixtureMode) {
            return;
        }

        const app = new App({name: appName, title: appTitle, version: '0.1.0'}, {});

        app.ontoolresult = handleToolResult;

        app.connect()
            .then(() => setStatus((currentStatus) => (currentStatus === 'connecting' ? 'waiting' : currentStatus)))
            .catch(() => setStatus('error'));
    }, [appName, appTitle, extractData, fixtureMode]);

    if (status === 'error') {
        return <CenteredMessage>Could not connect to the MCP host.</CenteredMessage>;
    }

    if (toolError) {
        return <ToolErrorMessage details={toolError.details} title={toolError.title} />;
    }

    if (data === undefined) {
        return (
            <CenteredMessage>{status === 'connecting' ? 'Connecting to the host…' : waitingMessage}</CenteredMessage>
        );
    }

    return <>{renderData(data)}</>;
}

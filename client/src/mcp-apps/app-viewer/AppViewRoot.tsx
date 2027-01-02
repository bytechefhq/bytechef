import CenteredMessage from '@/mcp-apps/shared/CenteredMessage';
import ToolErrorMessage from '@/mcp-apps/shared/ToolErrorMessage';
import {App} from '@modelcontextprotocol/ext-apps';
import {useEffect, useState} from 'react';

import {AppView} from './AppView';
import {readText} from './appTools';
import {type OpenedAppI, readOpenedApp} from './readOpenedApp';

import type {SampleDataI} from './viewBackend';

interface AppViewRootProps {
    frameDocument: string;
    runtimeScript: string;
    sampleData: SampleDataI;
}

type OpeningType =
    | {details?: string; title: string; type: 'failed'}
    | {openedApp: OpenedAppI; type: 'opened'}
    | {message: string; type: 'waiting'};

const VIEW_HEIGHT = 600;

const createHost = () =>
    new App({name: 'ByteChef App Viewer', title: 'App', version: '0.1.0'}, {}, {autoResize: false});

export const AppViewRoot = ({frameDocument, runtimeScript, sampleData}: AppViewRootProps) => {
    const [host] = useState(createHost);
    const [isDark, setIsDark] = useState(false);
    const [opening, setOpening] = useState<OpeningType>({message: 'Connecting…', type: 'waiting'});

    useEffect(() => {
        const followTheme = () => {
            const hostContext = host.getHostContext();

            setIsDark(hostContext?.theme === 'dark');
        };

        host.ontoolresult = (result) => {
            const openedApp = result.isError ? undefined : readOpenedApp(result);

            setOpening(
                openedApp
                    ? {openedApp, type: 'opened'}
                    : {details: readText(result) || undefined, title: 'The app could not be opened.', type: 'failed'}
            );
        };

        host.onhostcontextchanged = followTheme;

        host.connect()
            .then(() => {
                followTheme();

                setOpening((currentOpening) =>
                    currentOpening.type === 'waiting'
                        ? {message: 'Waiting for the app…', type: 'waiting'}
                        : currentOpening
                );

                return host.sendSizeChanged({height: VIEW_HEIGHT});
            })
            .catch(() => setOpening({title: 'The view could not connect to Claude.', type: 'failed'}));
    }, [host]);

    if (opening.type === 'waiting') {
        return <CenteredMessage>{opening.message}</CenteredMessage>;
    }

    if (opening.type === 'failed') {
        return <ToolErrorMessage details={opening.details} title={opening.title} />;
    }

    return (
        <AppView
            frameDocument={frameDocument}
            host={host}
            isDark={isDark}
            key={opening.openedApp.appId}
            openedApp={opening.openedApp}
            runtimeScript={runtimeScript}
            sampleData={sampleData}
        />
    );
};

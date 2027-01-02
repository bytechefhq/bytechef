import {Viewer} from '@/app-runtime/viewer/Viewer';
import {useMemo, useState} from 'react';

import {AppViewBar} from './AppViewBar';
import {AppViewSelectionBar} from './AppViewSelectionBar';
import {type SampleDataI, createViewBackend, describeForClaude, openAddress} from './viewBackend';

import type {SelectedPartI} from '@/app-runtime/viewer/selection';

import type {HostType} from './appTools';
import type {OpenedAppI} from './readOpenedApp';

interface AppViewProps {
    frameDocument: string;
    host: HostType;
    isDark: boolean;
    openedApp: OpenedAppI;
    runtimeScript: string;
    sampleData: SampleDataI;
}

const NO_COLUMNS = new Set<string>();

export const AppView = ({
    frameDocument,
    host,
    isDark,
    openedApp: {appId, name, previewAddress},
    runtimeScript,
    sampleData,
}: AppViewProps) => {
    const [isFollowing, setIsFollowing] = useState(true);
    const [problem, setProblem] = useState<string | undefined>(undefined);

    const backend = useMemo(
        () =>
            createViewBackend({
                appId,
                host,
                onFollowingChange: (isFollowingNow) => {
                    setIsFollowing(isFollowingNow);

                    if (isFollowingNow) {
                        setProblem(undefined);
                    }
                },
                onProblem: setProblem,
                sampleData,
            }),
        [appId, host, sampleData]
    );

    const askForChange = async (part: SelectedPartI) => {
        const text =
            `I selected a part of the ByteChef app ${JSON.stringify(name)} (id ${appId}): ` +
            `${describeForClaude(part, NO_COLUMNS)}. Ask me what should change there.`;

        try {
            const {isError} = await host.sendMessage({content: [{text, type: 'text'}], role: 'user'});

            setProblem(isError ? 'The message was not sent. Write in the chat what should change.' : undefined);
        } catch {
            setProblem('The message could not be sent. Write in the chat what should change.');
        }
    };

    const themeClassName = isDark ? 'dark' : undefined;

    return (
        <Viewer
            backend={backend}
            frameDocument={frameDocument}
            isDark={isDark}
            isInPanel={false}
            mode="preview"
            renderBar={(barProps) => (
                <AppViewBar
                    {...barProps}
                    appName={barProps.appName ?? name}
                    isFollowing={isFollowing}
                    onOpenPreview={
                        previewAddress ? () => void openAddress(host, previewAddress, setProblem) : undefined
                    }
                    problem={problem}
                    themeClassName={themeClassName}
                />
            )}
            renderSelectionBar={({selectedPart}) =>
                selectedPart && (
                    <AppViewSelectionBar onChange={() => void askForChange(selectedPart)} part={selectedPart} />
                )
            }
            runtimeScript={runtimeScript}
        />
    );
};

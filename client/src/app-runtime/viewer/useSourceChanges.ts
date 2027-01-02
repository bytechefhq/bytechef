import {useEffect, useRef} from 'react';

import type {SourceStateI} from './loadApp';

interface UseSourceChangesProps {
    isWatching: boolean;
    loadSourceState: () => Promise<SourceStateI>;
    onChange: () => void;
    sha256?: string;
}

const CHECK_INTERVAL = 3000;

export const useSourceChanges = ({isWatching, loadSourceState, onChange, sha256}: UseSourceChangesProps) => {
    const knownSha256Ref = useRef<string | null | undefined>(undefined);

    useEffect(() => {
        knownSha256Ref.current = sha256;
    }, [sha256]);

    useEffect(() => {
        if (!isWatching) {
            return;
        }

        let isActive = true;
        let timeoutId: ReturnType<typeof setTimeout>;

        const check = async () => {
            let sourceState: SourceStateI = {isRefused: false};

            if (document.visibilityState === 'visible') {
                try {
                    sourceState = await loadSourceState();
                } catch {
                    sourceState = {isRefused: false};
                }
            }

            if (!isActive || sourceState.isRefused) {
                return;
            }

            const knownSha256 = knownSha256Ref.current;

            if (sourceState.sha256 !== undefined) {
                knownSha256Ref.current = sourceState.sha256;
            }

            if (knownSha256 !== undefined && sourceState.sha256 && sourceState.sha256 !== knownSha256) {
                onChange();
            }

            schedule();
        };

        const schedule = () => {
            timeoutId = setTimeout(() => void check(), CHECK_INTERVAL);
        };

        schedule();

        return () => {
            isActive = false;

            clearTimeout(timeoutId);
        };
    }, [isWatching, loadSourceState, onChange]);
};

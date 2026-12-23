import {useState} from 'react';

export const formatChangeCount = (changeCount: number) => (changeCount > 1 ? ` (${changeCount} times)` : '');

const useShownRevisionChanges = (revision: string | undefined) => {
    const [shownRevision, setShownRevision] = useState({changeCount: 0, revision});

    if (revision !== shownRevision.revision) {
        const replaced = revision !== undefined && shownRevision.revision !== undefined;

        setShownRevision({changeCount: replaced ? shownRevision.changeCount + 1 : 0, revision});
    }

    return shownRevision.changeCount;
};

export default useShownRevisionChanges;

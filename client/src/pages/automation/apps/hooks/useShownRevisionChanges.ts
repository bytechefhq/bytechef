import {useState} from 'react';

export interface OwnRevisionI {
    revision: string;
}

export const formatChangeCount = (changeCount: number) => (changeCount > 1 ? ` (${changeCount} times)` : '');

const useShownRevisionChanges = (revision: string | undefined, subject?: string, ownRevision?: OwnRevisionI) => {
    const [shownRevision, setShownRevision] = useState({
        changeCount: 0,
        handledOwnRevision: undefined as OwnRevisionI | undefined,
        replacedBy: undefined as string | undefined,
        revision,
        subject,
    });

    if (subject !== shownRevision.subject) {
        setShownRevision({
            changeCount: 0,
            handledOwnRevision: shownRevision.handledOwnRevision,
            replacedBy: undefined,
            revision,
            subject,
        });
    } else if (revision !== undefined && revision !== shownRevision.revision) {
        const savedHere = ownRevision !== shownRevision.handledOwnRevision && ownRevision?.revision === revision;
        const replaced = shownRevision.revision !== undefined && !savedHere;

        setShownRevision({
            changeCount: shownRevision.changeCount + (replaced ? 1 : 0),
            handledOwnRevision: ownRevision,
            replacedBy: replaced ? revision : shownRevision.replacedBy,
            revision,
            subject,
        });
    }

    return {changeCount: shownRevision.changeCount, replacedBy: shownRevision.replacedBy};
};

export default useShownRevisionChanges;

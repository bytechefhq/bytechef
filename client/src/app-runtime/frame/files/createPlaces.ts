import type {ElementNodeI} from '../nodes';

export interface PlacesI<DescriptionType> {
    forget: (elementNode: ElementNodeI) => void;
    showWaiting: () => void;
    take: (elementNode: ElementNodeI, description: DescriptionType) => boolean;
}

interface PlacesOptionsI<DescriptionType> {
    reportFull: () => void;
    show: (elementNode: ElementNodeI, description: DescriptionType) => void;
    takePlace: (elementNode: ElementNodeI) => boolean;
}

export function createPlaces<DescriptionType>({
    reportFull,
    show,
    takePlace,
}: PlacesOptionsI<DescriptionType>): PlacesI<DescriptionType> {
    const waitingDescriptions = new Map<ElementNodeI, DescriptionType>();

    let hasNewWaiting = false;

    return {
        forget: (elementNode) => {
            waitingDescriptions.delete(elementNode);
        },
        showWaiting: () => {
            for (const [elementNode, description] of waitingDescriptions) {
                if (!takePlace(elementNode)) {
                    break;
                }

                waitingDescriptions.delete(elementNode);

                show(elementNode, description);
            }

            if (hasNewWaiting && waitingDescriptions.size > 0) {
                reportFull();
            }

            hasNewWaiting = false;
        },
        take: (elementNode, description) => {
            const isTaken = takePlace(elementNode);

            if (isTaken) {
                waitingDescriptions.delete(elementNode);
            } else {
                hasNewWaiting ||= !waitingDescriptions.has(elementNode);

                waitingDescriptions.set(elementNode, description);
            }

            return isTaken;
        },
    };
}

export interface ChatHostI {
    attach: (slot: HTMLElement) => void;
    element: HTMLElement;
    focus: () => void;
    rememberPlace: () => void;
}

export function createChatHost(): ChatHostI {
    const element = document.createElement('div');

    element.className = 'h-full';

    let focusedElement: HTMLElement | undefined;
    let scrolledElements: {element: Element; top: number}[] = [];

    return {
        attach: (slot) => {
            slot.append(element);

            for (const {element: scrolledElement, top} of scrolledElements) {
                scrolledElement.scrollTop = top;
            }

            focusedElement?.focus({preventScroll: true});

            focusedElement = undefined;
            scrolledElements = [];
        },
        element,
        focus: () => (element.querySelector<HTMLElement>('textarea') ?? element.querySelector('button'))?.focus(),
        rememberPlace: () => {
            const {activeElement} = document;

            focusedElement =
                activeElement instanceof HTMLElement && element.contains(activeElement) ? activeElement : undefined;

            scrolledElements = Array.from(element.querySelectorAll('*'))
                .filter(({scrollTop}) => scrollTop > 0)
                .map((scrolledElement) => ({element: scrolledElement, top: scrolledElement.scrollTop}));
        },
    };
}

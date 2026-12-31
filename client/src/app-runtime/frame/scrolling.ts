import type {DomFunctionsType} from './domFunctions';

type PositionType = 'nearest' | 'start';

const SCROLLING_OVERFLOWS = ['auto', 'scroll'];

export function scrollInsideFrame(dom: DomFunctionsType, element: Element, position: PositionType) {
    let container = dom.parentNode.read(element);

    while (container instanceof Element) {
        const {bottom, left, right, top} = dom.getBoundingClientRect(element);

        const area =
            container === dom.pageElement
                ? {bottom: window.innerHeight, left: 0, right: window.innerWidth, top: 0}
                : dom.getBoundingClientRect(container);

        const verticalDistance = getDistance(position, top, bottom, area.top, area.bottom);
        const horizontalDistance = getDistance('nearest', left, right, area.left, area.right);

        if (verticalDistance !== 0) {
            dom.scrollTop.write(container, dom.scrollTop.read(container) + verticalDistance);
        }

        if (horizontalDistance !== 0) {
            dom.scrollLeft.write(container, dom.scrollLeft.read(container) + horizontalDistance);
        }

        container = dom.parentNode.read(container);
    }
}

function getDistance(position: PositionType, start: number, end: number, areaStart: number, areaEnd: number) {
    if (position === 'start' || start < areaStart) {
        return start - areaStart;
    }

    return end > areaEnd ? Math.min(end - areaEnd, start - areaStart) : 0;
}

export function scrollAtPoint(dom: DomFunctionsType, element: Element | null, deltaX: number, deltaY: number) {
    let remainingX = deltaX;
    let remainingY = deltaY;

    for (
        let container: Node | null = element;
        container instanceof Element && (remainingX !== 0 || remainingY !== 0);
        container = dom.parentNode.read(container)
    ) {
        const {overflowX, overflowY} = getComputedStyle(container);

        const isPage = container === dom.pageElement;

        if (remainingX !== 0 && (isPage || SCROLLING_OVERFLOWS.includes(overflowX))) {
            remainingX = moveScroll(dom.scrollLeft, container, remainingX);
        }

        if (remainingY !== 0 && (isPage || SCROLLING_OVERFLOWS.includes(overflowY))) {
            remainingY = moveScroll(dom.scrollTop, container, remainingY);
        }
    }
}

function moveScroll(position: DomFunctionsType['scrollTop'], container: Element, delta: number) {
    const previousPosition = position.read(container);

    position.write(container, previousPosition + delta);

    return position.read(container) === previousPosition ? delta : 0;
}

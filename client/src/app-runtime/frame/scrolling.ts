import type {DomFunctionsType} from './domFunctions';

type PositionType = 'nearest' | 'start';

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

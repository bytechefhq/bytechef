import {isDrawnChart, layoutChart} from './chartLayout';
import {type ChartValuesI, createChartValues} from './chartValues';
import {type ChartPartsI, createChartParts, drawLayout, drawTexts} from './drawChart';

import type {ChartDescriptionType} from '../../worker/protocol';
import type {DomFunctionsType} from '../domFunctions';

export interface ChartI {
    draw: () => void;
    remove: () => void;
    show: (description: ChartDescriptionType) => void;
}

const REFUSED_DELAY = 250;
const STILL_DELAY = 100;

export function createChart(
    dom: DomFunctionsType,
    container: HTMLElement,
    askToRedraw: (chart: ChartI) => boolean
): ChartI {
    const observer = dom.createResizeObserver(followWidth);

    let description: ChartDescriptionType | undefined;
    let drawnWidth = 0;
    let isObserved = false;
    let isRemoved = false;
    let isWaitingForWidth = false;
    let parts: ChartPartsI | undefined;
    let shownDescription: ChartDescriptionType | undefined;
    let timer: ReturnType<typeof setTimeout> | undefined;
    let values: ChartValuesI | undefined;

    const chart: ChartI = {
        draw,
        remove: () => {
            isRemoved = true;

            clearTimeout(timer);

            values?.remove();

            if (isObserved) {
                dom.unobserve(observer, container);
            }
        },
        show: (nextDescription) => {
            description = nextDescription;
        },
    };

    dom.setAttribute(container, 'class', 'chart');

    return chart;

    function dependsOnWidth() {
        return isWaitingForWidth || (shownDescription !== undefined && isDrawnChart(shownDescription));
    }

    function draw() {
        if (isRemoved || !description) {
            return;
        }

        clearTimeout(timer);

        isWaitingForWidth = false;

        if (!isDrawnChart(description)) {
            values?.clear();

            showTexts(description);

            return;
        }

        const width = readWidth();

        observeAgain();

        if (width === 0) {
            isWaitingForWidth = true;

            return;
        }

        const layout = layoutChart(description, width);
        const shownParts = showTexts(description);

        drawLayout(dom, shownParts, layout);

        values ??= createChartValues(dom, shownParts.plot);

        values.update(description, layout);

        drawnWidth = width;
    }

    function followWidth() {
        if (isRemoved || !dependsOnWidth()) {
            return;
        }

        clearTimeout(timer);

        if (!hasNewWidth()) {
            return;
        }

        if (isWaitingForWidth) {
            redraw();
        } else {
            timer = setTimeout(redraw, STILL_DELAY);
        }
    }

    function hasNewWidth() {
        const width = readWidth();

        return width > 0 && (isWaitingForWidth || Math.abs(width - drawnWidth) >= 1);
    }

    function observeAgain() {
        if (isObserved) {
            dom.unobserve(observer, container);
        }

        isObserved = true;

        dom.observe(observer, container);
    }

    function readWidth() {
        return dom.getBoundingClientRect(container).width;
    }

    function redraw() {
        if (!hasNewWidth()) {
            observeAgain();

            return;
        }

        if (askToRedraw(chart)) {
            draw();
        } else {
            timer = setTimeout(redraw, REFUSED_DELAY);
        }
    }

    function showTexts(nextDescription: ChartDescriptionType) {
        parts ??= createChartParts(dom);

        if (shownDescription !== nextDescription) {
            shownDescription = nextDescription;

            drawTexts(dom, container, parts, nextDescription);
        }

        return parts;
    }
}

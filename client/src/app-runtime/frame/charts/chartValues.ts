import {
    type ChartLayoutI,
    type ChartPieI,
    type DrawnChartType,
    type PointI,
    getCategoryCenter,
    getShares,
} from './chartLayout';
import {type ChartFormatsI, createFormats} from './chartScale';
import {createElement, createSwatch, createTextElement, formatValue, replaceContent, writeStyle} from './drawChart';

import type {DomFunctionsType} from '../domFunctions';

interface ShownChartI {
    description: DrawnChartType;
    formats: ChartFormatsI;
    layout: ChartLayoutI;
}

interface SliceValueI {
    color: number;
    label: string;
    text: string;
}

export interface ChartValuesI {
    clear: () => void;
    remove: () => void;
    update: (description: DrawnChartType, layout: ChartLayoutI) => void;
}

const BOX_GAP = 8;
const MAXIMUM_BOX_WIDTH = 240;
const SPEECH_DELAY = 200;

export function createChartValues(dom: DomFunctionsType, plot: HTMLElement): ChartValuesI {
    const listeners = new AbortController();
    const region = createTextElement(dom, 'div', '', 'chart-values');

    let box: HTMLElement | undefined;
    let category: number | undefined;
    let chart: ShownChartI | undefined;
    let isShownByKey = false;
    let pointerPlace: PointI | undefined;
    let timer: ReturnType<typeof setTimeout> | undefined;

    dom.setAttribute(region.element, 'aria-live', 'polite');

    dom.insertBefore(plot, region.element, null);

    listen(plot, 'blur', hide);
    listen(plot, 'click', (event) => showAt(event as MouseEvent));
    listen(plot, 'focus', () => {
        if (dom.matches(plot, ':focus-visible')) {
            show(category ?? 0);
        }
    });
    listen(plot, 'keydown', (event) => moveByKey(event as KeyboardEvent));
    listen(plot, 'pointerleave', (event) => {
        if (!isTouch(event) && !isShownByKey) {
            hide();
        }
    });
    listen(plot, 'pointermove', (event) => {
        if (!isTouch(event) && !(isShownByKey && isWithoutMovement(event as PointerEvent))) {
            showAt(event as MouseEvent);
        }
    });

    listen(document, 'keydown', (event) => {
        if ((event as KeyboardEvent).key === 'Escape') {
            hide();
        }
    });
    listen(document, 'pointerdown', (event) => {
        if (!event.composedPath().includes(plot)) {
            hide();
        }
    });

    return {
        clear,
        remove: () => {
            listeners.abort();

            clear();
        },
        update: (description, layout) => {
            if (chart?.layout.width !== layout.width) {
                pointerPlace = undefined;
            }

            if (chart?.description !== description) {
                dom.textData.write(region.text, '');
            }

            chart = {
                description,
                formats: chart?.description === description ? chart.formats : createFormats(description.format),
                layout,
            };

            if (pointerPlace) {
                const nextCategory = findCategory(layout, pointerPlace.x, pointerPlace.y);

                if (nextCategory === undefined) {
                    hide();
                } else {
                    category = nextCategory;
                }
            }

            if (category !== undefined) {
                category = Math.min(category, getLastCategory(layout));
            }

            if (box) {
                drawBox();
            }
        },
    };

    function clear() {
        hide();

        category = undefined;
        chart = undefined;
    }

    function drawBox() {
        if (!chart || category === undefined) {
            return;
        }

        if (!box) {
            box = createElement(dom, 'div', 'chart-box-place');

            dom.setAttribute(box, 'aria-hidden', 'true');

            dom.insertBefore(plot, box, null);
        }

        writeStyle(dom, box, placeBox(chart.layout, category));

        replaceContent(dom, box, [createElement(dom, 'div', 'chart-box', createBoxContent(dom, chart, category))]);
    }

    function hide() {
        silence();

        isShownByKey = false;
        pointerPlace = undefined;

        if (box) {
            dom.removeChild(plot, box);

            box = undefined;
        }
    }

    function listen(target: EventTarget, type: string, handle: (event: Event) => void) {
        dom.addEventListener(target, type, handle, {capture: target === document, signal: listeners.signal});
    }

    function moveByKey(event: KeyboardEvent) {
        const {altKey, ctrlKey, key, metaKey, shiftKey} = event;

        const nextCategory = chart && findNextCategory(chart.layout, category, key);

        if (nextCategory === undefined || altKey || ctrlKey || metaKey || shiftKey) {
            return;
        }

        event.preventDefault();
        event.stopPropagation();

        show(nextCategory);
    }

    function show(nextCategory: number, nextPlace?: PointI) {
        if (!chart) {
            return;
        }

        if (box && category === nextCategory && (nextPlace || isShownByKey)) {
            if (!isShownByKey) {
                pointerPlace = nextPlace;
            }

            return;
        }

        silence();

        category = nextCategory;
        isShownByKey = !nextPlace;
        pointerPlace = nextPlace;

        drawBox();

        if (isShownByKey) {
            timer = setTimeout(speak, SPEECH_DELAY);
        }
    }

    function showAt({clientX, clientY}: MouseEvent) {
        if (!chart) {
            return;
        }

        const {left, top} = dom.getBoundingClientRect(plot);

        const place = {x: clientX - left, y: clientY - top};

        const nextCategory = findCategory(chart.layout, place.x, place.y);

        if (nextCategory !== undefined) {
            show(nextCategory, place);
        } else if (!isShownByKey) {
            hide();
        }
    }

    function silence() {
        clearTimeout(timer);

        dom.textData.write(region.text, '');
    }

    function speak() {
        if (chart && category !== undefined) {
            dom.textData.write(region.text, describeCategory(chart, category));
        }
    }
}

export function findCategory(layout: ChartLayoutI, x: number, y: number): number | undefined {
    const {area, categoryWidth, pie} = layout;

    if (pie) {
        return findSlice(layout, pie, x, y);
    }

    return Math.min(getLastCategory(layout), Math.max(0, Math.floor((x - area.left) / categoryWidth)));
}

function createBoxContent(dom: DomFunctionsType, chart: ShownChartI, category: number) {
    const {description, formats, layout} = chart;

    const createText = (text: string, className: string) => createTextElement(dom, 'div', text, className).element;

    const createItem = (color: number, children: Node[]) =>
        createElement(dom, 'div', 'chart-box-item', [createSwatch(dom, color), ...children]);

    if (layout.pie) {
        const {color, label, text} = readSlice(chart, category);

        return [createItem(color, [createText(label, 'chart-box-title')]), createText(text, 'chart-box-value')];
    }

    return [
        createText(description.categories[category], 'chart-box-title'),
        ...description.series.map(({color, label, values}) =>
            createItem(color, [
                createText(label, 'chart-box-label'),
                createText(formatValue(values[category], formats), 'chart-box-value'),
            ])
        ),
    ];
}

function describeCategory(chart: ShownChartI, category: number) {
    const {description, formats, layout} = chart;

    if (layout.pie) {
        const {label, text} = readSlice(chart, category);

        return `${label}: ${text}`;
    }

    const texts = description.series.map(({label, values}) => `${label} ${formatValue(values[category], formats)}`);

    return `${description.categories[category]}: ${texts.join(', ')}`;
}

function findNextCategory(layout: ChartLayoutI, category: number | undefined, key: string) {
    const lastCategory = getLastCategory(layout);

    switch (key) {
        case 'ArrowLeft':
            return Math.max(0, (category ?? 0) - 1);
        case 'ArrowRight':
            return category === undefined ? 0 : Math.min(lastCategory, category + 1);
        case 'End':
            return lastCategory;
        case 'Home':
            return 0;
        default:
            return undefined;
    }
}

function findSlice(layout: ChartLayoutI, pie: ChartPieI, x: number, y: number) {
    const horizontalDistance = x - pie.x;
    const verticalDistance = pie.y - y;

    if (Math.hypot(horizontalDistance, verticalDistance) > pie.radius) {
        return undefined;
    }

    const turn = Math.atan2(horizontalDistance, verticalDistance) / (2 * Math.PI);

    const share = turn < 0 ? turn + 1 : turn;

    const slice = layout.slices.findIndex(({end}) => share < end);

    return slice < 0 ? getLastCategory(layout) : slice;
}

function getLastCategory({categoryCount, pie, slices}: ChartLayoutI) {
    return (pie ? slices.length : categoryCount) - 1;
}

function isTouch(event: Event) {
    return (event as PointerEvent).pointerType === 'touch';
}

function isWithoutMovement({movementX, movementY}: PointerEvent) {
    return movementX === 0 && movementY === 0;
}

function placeBox(layout: ChartLayoutI, category: number) {
    const {categoryWidth, pie, slices, width} = layout;

    const boxWidth = Math.min(MAXIMUM_BOX_WIDTH, width);

    const center = pie ? pie.x : getCategoryCenter(layout, category);
    const isLeft = pie ? slices[category].start + slices[category].end > 1 : center > width / 2;
    const reach = (pie ? pie.radius : categoryWidth / 2) + BOX_GAP;

    const leftPlace = {'justify-content': 'flex-end', left: center - reach - boxWidth};
    const rightPlace = {'justify-content': 'flex-start', left: center + reach};

    const places = (isLeft && pie ? [leftPlace, rightPlace] : [rightPlace, leftPlace]).filter(
        ({left}) => left >= 0 && left + boxWidth <= width
    );

    const place =
        places[0] ||
        (isLeft ? {'justify-content': 'flex-start', left: 0} : {'justify-content': 'flex-end', left: width - boxWidth});

    return {...place, left: `${place.left}px`, width: `${boxWidth}px`};
}

function readSlice({description, formats, layout}: ShownChartI, sliceIndex: number): SliceValueI {
    const {color, series} = layout.slices[sliceIndex];

    const {label, values} = description.series[series];

    const share = createFormats('percent').value(getShares(description)[series]);

    return {color, label, text: `${formatValue(values[0], formats)}, ${share}`};
}

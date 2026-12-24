import {
    type ChartBarI,
    type ChartLayoutI,
    type ChartPieI,
    type ChartSliceI,
    DOT_RADIUS,
    type DrawnChartType,
    PLOT_HEIGHT,
    TICK_GAP,
    isDrawnChart,
} from './chartLayout';
import {type ChartFormatsI, createFormats} from './chartScale';

import type {ChartDescriptionType} from '../../worker/protocol';
import type {DomFunctionsType} from '../domFunctions';

interface ChartTextI {
    element: HTMLElement;
    text: Text;
}

export interface ChartPartsI {
    drawing: HTMLElement;
    legend: HTMLElement;
    message: ChartTextI;
    note: ChartTextI;
    plot: HTMLElement;
    shownElements: Set<HTMLElement>;
    table: HTMLElement;
    title: ChartTextI;
}

const COLORS = ['#2563eb', '#851973', '#ce7761', '#416413', '#f32eb3', '#630ec6', '#ca0e4a', '#9f7ae4', '#6b7280'];

const CORNER_RADIUS = 4;
const GRID_COLOR = '#e3e6ea';
const LINE_WIDTH = 2;
const MINIMUM_SPACED_ARC = 4;
const NO_VALUE = 'No value';
const SLICE_GAP = 2;
const SMALL_SLICE_BORDER = 1;
const SURFACE_COLOR = '#fff';
const SVG_NAMESPACE = 'http://www.w3.org/2000/svg';

export function createChartParts(dom: DomFunctionsType): ChartPartsI {
    const drawing = createElement(dom, 'div', 'chart-drawing');
    const plot = createElement(dom, 'div', 'chart-plot');
    const table = createElement(dom, 'table');

    replaceContent(dom, plot, [drawing, createElement(dom, 'div', 'chart-values', [table])]);

    return {
        drawing,
        legend: createElement(dom, 'div'),
        message: createTextElement(dom, 'div', '', 'chart-message'),
        note: createTextElement(dom, 'div', '', 'chart-note'),
        plot,
        shownElements: new Set(),
        table,
        title: createTextElement(dom, 'div', '', 'chart-title'),
    };
}

export function drawLayout(dom: DomFunctionsType, {drawing}: ChartPartsI, layout: ChartLayoutI) {
    const {area, bars, dots, labels, lines, pie, slices, ticks, width} = layout;

    const shapes = [
        ...ticks.map(({y}) =>
            createShape(dom, 'line', {
                'shape-rendering': 'crispEdges',
                stroke: GRID_COLOR,
                x1: area.left,
                x2: area.right,
                y1: Math.round(y) + 0.5,
                y2: Math.round(y) + 0.5,
            })
        ),
        ...bars.map((bar) => createShape(dom, 'path', {d: toBarPath(bar), fill: COLORS[bar.color]})),
        ...lines.map(({color, points}) =>
            createShape(dom, 'path', {
                d: `M${points.map(({x, y}) => toPoint(x, y)).join('L')}`,
                fill: 'none',
                stroke: COLORS[color],
                'stroke-linecap': 'round',
                'stroke-linejoin': 'round',
                'stroke-width': LINE_WIDTH,
            })
        ),
        ...dots.map(({color, x, y}) => createShape(dom, 'circle', {cx: x, cy: y, fill: COLORS[color], r: DOT_RADIUS})),
        ...(pie ? createSlices(dom, slices, pie) : []),
    ];

    const image = createShape(dom, 'svg', {height: PLOT_HEIGHT, width}, shapes);

    const tickElements = ticks.map(({text, y}) => {
        const {element} = createTextElement(dom, 'span', text, 'chart-tick');

        writeStyle(dom, element, {top: `${y}px`, width: `${Math.max(0, area.left - TICK_GAP)}px`});

        return element;
    });

    const labelElements = labels
        .filter(({text}) => text !== '')
        .map(({left, text, width: labelWidth}) => {
            const {element} = createTextElement(dom, 'span', text, 'chart-label');

            writeStyle(dom, element, {left: `${left}px`, width: `${labelWidth}px`});

            return element;
        });

    replaceContent(dom, drawing, [image, ...tickElements, ...labelElements]);
}

export function drawTexts(
    dom: DomFunctionsType,
    container: HTMLElement,
    parts: ChartPartsI,
    description: ChartDescriptionType
) {
    const {legend, message, note, plot, table, title} = parts;

    const isChart = isDrawnChart(description);
    const messageText = isChart ? '' : description.message;
    const noteText = description.note || '';

    const hasLegend = isChart && (description.type === 'pie' || description.series.length > 1);

    dom.textData.write(message.text, messageText);
    dom.textData.write(note.text, noteText);
    dom.textData.write(title.text, description.title);

    dom.setAttribute(
        legend,
        'class',
        isChart && description.type === 'pie' ? 'chart-legend chart-legend-centered' : 'chart-legend'
    );

    replaceContent(dom, legend, hasLegend ? createLegendItems(dom, description) : []);
    replaceContent(dom, table, isChart ? createTableContent(dom, description, createFormats(description.format)) : []);

    if (!isChart) {
        replaceContent(dom, parts.drawing, []);
    }

    showElements(dom, container, parts, [
        [title.element, description.title !== ''],
        [message.element, messageText !== ''],
        [plot, isChart],
        [legend, hasLegend],
        [note.element, noteText !== ''],
    ]);
}

function createElement(dom: DomFunctionsType, tag: string, className = '', children: Node[] = []) {
    const element = dom.createElement(document, tag);

    if (className) {
        dom.setAttribute(element, 'class', className);
    }

    children.forEach((child) => dom.insertBefore(element, child, null));

    return element;
}

function createLegendItems(dom: DomFunctionsType, {series}: DrawnChartType) {
    return series.map(({color, label}) => {
        const swatch = createElement(dom, 'span', 'chart-swatch');

        writeStyle(dom, swatch, {'background-color': COLORS[color]});

        const {element} = createTextElement(dom, 'span', label, 'chart-legend-label');

        return createElement(dom, 'div', 'chart-legend-item', [swatch, element]);
    });
}

function createShape(
    dom: DomFunctionsType,
    name: string,
    attributes: Record<string, number | string>,
    children: Node[] = []
) {
    const shape = dom.createElementNS(document, SVG_NAMESPACE, name);

    for (const [attributeName, value] of Object.entries(attributes)) {
        dom.setAttribute(shape, attributeName, typeof value === 'number' ? toText(value) : value);
    }

    children.forEach((child) => dom.insertBefore(shape, child, null));

    return shape;
}

function createSlice(
    dom: DomFunctionsType,
    {color, end, start}: ChartSliceI,
    {radius, x, y}: ChartPieI,
    isSmall: boolean
) {
    const toEdge = (share: number) => {
        const angle = share * 2 * Math.PI;

        return toPoint(x + radius * Math.sin(angle), y - radius * Math.cos(angle));
    };

    const arc = `A${toText(radius)},${toText(radius)} 0 0 1 `;

    return createShape(dom, 'path', {
        d: `M${toPoint(x, y)}L${toEdge(start)}${arc}${toEdge((start + end) / 2)}${arc}${toEdge(end)}Z`,
        fill: COLORS[color],
        stroke: isSmall ? COLORS[color] : SURFACE_COLOR,
        'stroke-linejoin': 'round',
        'stroke-width': isSmall ? SMALL_SLICE_BORDER : SLICE_GAP,
    });
}

function createSlices(dom: DomFunctionsType, slices: ChartSliceI[], pie: ChartPieI) {
    const {radius, x, y} = pie;

    if (slices.length === 1) {
        return [createShape(dom, 'circle', {cx: x, cy: y, fill: COLORS[slices[0].color], r: radius})];
    }

    const getArc = ({end, start}: ChartSliceI) => (end - start) * 2 * Math.PI * radius;
    const isSmall = (slice: ChartSliceI) => getArc(slice) < MINIMUM_SPACED_ARC;

    const smallSlices = slices.filter(isSmall).sort((first, second) => getArc(second) - getArc(first));
    const largeSlices = slices.filter((slice) => !isSmall(slice));

    return [
        ...largeSlices.map((slice) => createSlice(dom, slice, pie, false)),
        ...smallSlices.map((slice) => createSlice(dom, slice, pie, true)),
    ];
}

function createTableContent(dom: DomFunctionsType, {categories, series, type}: DrawnChartType, formats: ChartFormatsI) {
    const createCell = (tag: string, text: string) => createTextElement(dom, tag, text).element;

    const createRow = (label: string, values: (number | null)[]) =>
        createElement(dom, 'tr', '', [
            createCell('th', label),
            ...values.map((value) => createCell('td', value === null ? NO_VALUE : formats.value(value))),
        ]);

    const isPie = type === 'pie';

    const columnLabels = isPie ? categories : series.map(({label}) => label);

    const rows = isPie
        ? series.map(({label, values}) => createRow(label, values))
        : categories.map((category, index) =>
              createRow(
                  category,
                  series.map(({values}) => values[index])
              )
          );

    const headerCells = ['', ...columnLabels].map((label) => createCell('th', label));

    return [
        createElement(dom, 'thead', '', [createElement(dom, 'tr', '', headerCells)]),
        createElement(dom, 'tbody', '', rows),
    ];
}

function createTextElement(dom: DomFunctionsType, tag: string, content: string, className = ''): ChartTextI {
    const text = dom.createTextNode(document, content);

    const element = createElement(dom, tag, className, [text]);

    dom.setAttribute(element, 'dir', 'auto');

    return {element, text};
}

function replaceContent(dom: DomFunctionsType, parent: Element, children: Node[]) {
    for (let child = dom.firstChild.read(parent); child; child = dom.firstChild.read(parent)) {
        dom.removeChild(parent, child);
    }

    children.forEach((child) => dom.insertBefore(parent, child, null));
}

function showElements(
    dom: DomFunctionsType,
    container: HTMLElement,
    {shownElements}: ChartPartsI,
    elements: [element: HTMLElement, isWanted: boolean][]
) {
    let nextElement: HTMLElement | null = null;

    for (const [element, isWanted] of elements.toReversed()) {
        const isShown = shownElements.has(element);

        if (isWanted && !isShown) {
            dom.insertBefore(container, element, nextElement);

            shownElements.add(element);
        } else if (!isWanted && isShown) {
            dom.removeChild(container, element);

            shownElements.delete(element);
        }

        if (isWanted) {
            nextElement = element;
        }
    }
}

function toBarPath({height, isBelowZero, width, x, y}: ChartBarI) {
    const radius = Math.min(CORNER_RADIUS, width / 2, height / 2);

    const base = isBelowZero ? y : y + height;
    const end = isBelowZero ? y + height : y;
    const cornerY = isBelowZero ? end - radius : end + radius;
    const right = x + width;

    const arc = `A${toText(radius)},${toText(radius)} 0 0 ${isBelowZero ? 0 : 1} `;

    return (
        `M${toPoint(x, base)}L${toPoint(x, cornerY)}${arc}${toPoint(x + radius, end)}` +
        `L${toPoint(right - radius, end)}${arc}${toPoint(right, cornerY)}L${toPoint(right, base)}Z`
    );
}

function toPoint(x: number, y: number) {
    return `${toText(x)},${toText(y)}`;
}

function toText(value: number) {
    return String(Math.round(value * 100) / 100);
}

function writeStyle(dom: DomFunctionsType, element: HTMLElement, properties: Record<string, string>) {
    const style = dom.style.read(element);

    for (const [name, value] of Object.entries(properties)) {
        dom.setProperty(style, name, value);
    }
}

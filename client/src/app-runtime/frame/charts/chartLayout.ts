import {type ChartScaleI, createFormats, createScale, getPosition} from './chartScale';

import type {ChartDescriptionType, ChartSeriesI, ChartTypeType} from '../../worker/protocol';

export type DrawnChartType = Extract<ChartDescriptionType, {type: ChartTypeType}>;

export interface PointI {
    x: number;
    y: number;
}

interface ChartAreaI {
    bottom: number;
    left: number;
    right: number;
    top: number;
}

export interface ChartBarI extends PointI {
    category: number;
    color: number;
    height: number;
    isBelowZero: boolean;
    width: number;
}

export interface ChartDotI extends PointI {
    color: number;
}

export interface ChartGapI {
    left: number;
    right: number;
    y: number;
}

export interface ChartLabelI {
    left: number;
    text: string;
    width: number;
}

export interface ChartLineI {
    color: number;
    points: PointI[];
}

export interface ChartPieI extends PointI {
    radius: number;
}

export interface ChartSliceI {
    color: number;
    end: number;
    series: number;
    start: number;
}

export interface ChartTickI {
    text: string;
    y: number;
}

export interface ChartLayoutI {
    area: ChartAreaI;
    bars: ChartBarI[];
    categoryCount: number;
    categoryWidth: number;
    dots: ChartDotI[];
    gaps: ChartGapI[];
    labels: ChartLabelI[];
    lines: ChartLineI[];
    pie?: ChartPieI;
    slices: ChartSliceI[];
    ticks: ChartTickI[];
    width: number;
}

export const DOT_RADIUS = 4;
export const PLOT_HEIGHT = 240;
export const TICK_GAP = 8;

const BAR_GAP = 2;
const BOTTOM_SPACE = 28;
const CHARACTER_WIDTH = 7;
const GROUP_SHARE = 0.8;
const LABEL_GAP = 8;
const LABEL_SPARE_WIDTH = 4;
const MAXIMUM_BAR_WIDTH = 24;
const MAXIMUM_LABEL_WIDTH = 144;
const MINIMUM_BAR_HEIGHT = 2;
const MINIMUM_GAP_WIDTH = 6;
const MINIMUM_SPACED_BAR_WIDTH = 4;
const MINIMUM_SPACED_CATEGORY_WIDTH = 4;
const PIE_SPACE = 12;
const TICK_CHARACTER_WIDTH = 8;
const TOP_SPACE = 10;
const WIDE_CHARACTER_PATTERN =
    /[\u1100-\u115f\u2e80-\ua4cf\uac00-\ud7a3\uf900-\ufaff\ufe30-\ufe6f\uff00-\uff60\uffe0-\uffe6\u{1f000}-\u{3ffff}]/u;

export function getCategoryCenter({area, categoryWidth}: ChartLayoutI, category: number) {
    return area.left + (category + 0.5) * categoryWidth;
}

export function getMarkCount(description: ChartDescriptionType) {
    return isDrawnChart(description) ? description.categories.length * description.series.length : 0;
}

export function getShares({series}: DrawnChartType) {
    const {parts, sum} = getParts(series);

    return parts.map((part) => part / sum);
}

export function isDrawnChart(description: ChartDescriptionType): description is DrawnChartType {
    return 'type' in description;
}

export function layoutChart(description: DrawnChartType, width: number): ChartLayoutI {
    return description.type === 'pie' ? layoutPie(description, width) : layoutPlot(description, width);
}

export function measureLabel(text: string, characterWidth = CHARACTER_WIDTH) {
    let width = 0;

    for (const character of text) {
        width += WIDE_CHARACTER_PATTERN.test(character) ? characterWidth * 2 : characterWidth;
    }

    return width;
}

function createGap(x: number, width: number, y: number, area: ChartAreaI): ChartGapI {
    const extraWidth = Math.max(0, MINIMUM_GAP_WIDTH - width) / 2;

    return {left: Math.max(area.left, x - extraWidth), right: Math.min(area.right, x + width + extraWidth), y};
}

function createLabels(categories: string[], centers: number[], width: number): ChartLabelI[] {
    const labelWidths = categories.map((category) =>
        Math.min(MAXIMUM_LABEL_WIDTH, width, measureLabel(category) + LABEL_SPARE_WIDTH)
    );

    for (let step = 1; ; step++) {
        const labels: ChartLabelI[] = [];

        let end = -LABEL_GAP;

        for (let index = 0; index < categories.length; index += step) {
            const labelWidth = labelWidths[index];

            const left = Math.max(0, Math.min(width - labelWidth, centers[index] - labelWidth / 2));

            if (left < end + LABEL_GAP) {
                break;
            }

            labels.push({left, text: categories[index], width: labelWidth});

            end = left + labelWidth;
        }

        if (labels.length === Math.ceil(categories.length / step)) {
            return widenLabels(labels, width);
        }
    }
}

function createLines(description: DrawnChartType, layout: ChartLayoutI, getY: (value: number) => number) {
    for (const {color, values} of description.series) {
        let points: PointI[] = [];

        const endLine = () => {
            if (points.length === 1) {
                const [{x, y}] = points;

                layout.dots.push({color, x: Math.min(x, layout.area.right - DOT_RADIUS), y});
            } else if (points.length > 1) {
                layout.lines.push({color, points});
            }

            points = [];
        };

        values.forEach((value, category) => {
            if (value === null) {
                endLine();
            } else {
                points.push({x: getCategoryCenter(layout, category), y: getY(value)});
            }
        });

        endLine();
    }
}

function createBars({series}: DrawnChartType, layout: ChartLayoutI, getY: (value: number) => number) {
    const groupWidth = layout.categoryWidth * (layout.categoryWidth < MINIMUM_SPACED_CATEGORY_WIDTH ? 1 : GROUP_SHARE);

    const spacedWidth = (groupWidth - BAR_GAP * (series.length - 1)) / series.length;

    const gap = spacedWidth < MINIMUM_SPACED_BAR_WIDTH ? 0 : BAR_GAP;

    const width = Math.min(MAXIMUM_BAR_WIDTH, gap === 0 ? groupWidth / series.length : spacedWidth);

    const usedWidth = width * series.length + gap * (series.length - 1);

    const baseline = getY(0);

    series.forEach(({color, values}, seriesIndex) => {
        values.forEach((value, category) => {
            const x = getCategoryCenter(layout, category) - usedWidth / 2 + seriesIndex * (width + gap);

            if (value === null) {
                layout.gaps.push(createGap(x, width, baseline, layout.area));
            } else if (value !== 0) {
                const height = Math.max(MINIMUM_BAR_HEIGHT, Math.abs(baseline - getY(value)));
                const isBelowZero = value < 0;

                layout.bars.push({
                    category,
                    color,
                    height,
                    isBelowZero,
                    width,
                    x,
                    y: isBelowZero ? baseline : baseline - height,
                });
            }
        });
    });
}

function createSlices({series}: DrawnChartType): ChartSliceI[] {
    const {parts, sum} = getParts(series);

    let reached = 0;

    return parts.flatMap((part, index) => {
        if (part === 0) {
            return [];
        }

        const start = reached / sum;

        reached += part;

        return [{color: series[index].color, end: reached / sum, series: index, start}];
    });
}

function getParts(series: ChartSeriesI[]) {
    const values = series.map((entry) => entry.values[0] ?? 0);

    const largest = Math.max(...values);

    const parts = values.map((value) => value / largest);

    return {parts, sum: parts.reduce((first, second) => first + second, 0)};
}

function layoutPie(description: DrawnChartType, width: number): ChartLayoutI {
    const size = Math.min(width, PLOT_HEIGHT);

    return {
        area: {bottom: PLOT_HEIGHT, left: 0, right: width, top: 0},
        bars: [],
        categoryCount: description.categories.length,
        categoryWidth: width,
        dots: [],
        gaps: [],
        labels: [],
        lines: [],
        pie: {radius: Math.max(size / 4, size / 2 - PIE_SPACE), x: width / 2, y: PLOT_HEIGHT / 2},
        slices: createSlices(description),
        ticks: [],
        width,
    };
}

function layoutPlot(description: DrawnChartType, width: number): ChartLayoutI {
    const {categories, format, series, type} = description;

    const formats = createFormats(format);
    const scale: ChartScaleI = createScale(series.flatMap(({values}) => values));

    const getY = (value: number) => TOP_SPACE + (1 - getPosition(value, scale)) * (bottom - TOP_SPACE);

    const bottom = PLOT_HEIGHT - BOTTOM_SPACE;

    const ticks = scale.ticks.map((tick) => ({text: formats.tick(tick), y: getY(tick)}));

    const tickWidth = Math.max(...ticks.map(({text}) => measureLabel(text, TICK_CHARACTER_WIDTH)));

    const left = Math.min(width / 2, tickWidth + TICK_GAP);

    const layout: ChartLayoutI = {
        area: {bottom, left, right: width, top: TOP_SPACE},
        bars: [],
        categoryCount: categories.length,
        categoryWidth: (width - left) / categories.length,
        dots: [],
        gaps: [],
        labels: [],
        lines: [],
        slices: [],
        ticks,
        width,
    };

    if (type === 'bar') {
        createBars(description, layout, getY);
    } else {
        createLines(description, layout, getY);
    }

    layout.labels = createLabels(
        categories,
        categories.map((_, category) => getCategoryCenter(layout, category)),
        width
    );

    return layout;
}

function widenLabels(labels: ChartLabelI[], width: number) {
    return labels.map((label, index) => {
        const previous = labels[index - 1];
        const next = labels[index + 1];

        const end = label.left + label.width;

        const leftSpace = previous ? (label.left - previous.left - previous.width - LABEL_GAP) / 2 : label.left;
        const rightSpace = next ? (next.left - end - LABEL_GAP) / 2 : width - end;

        const space = Math.max(0, Math.min(leftSpace, rightSpace, (MAXIMUM_LABEL_WIDTH - label.width) / 2));

        return {...label, left: label.left - space, width: label.width + space * 2};
    });
}

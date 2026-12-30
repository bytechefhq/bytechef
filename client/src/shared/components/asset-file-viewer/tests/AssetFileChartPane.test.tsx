import {render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AssetFileChartPane from '../AssetFileChartPane';

const CSS_LABEL = 'red;} body {background: url(https://attacker.example/a.png)} </style><img src=x>';

const renderChart = (chart: unknown) => render(<AssetFileChartPane content={JSON.stringify(chart)} />);

const styleText = () => Array.from(document.querySelectorAll('style'), (style) => style.textContent).join('\n');

const configKeys = () => new Set(Array.from(styleText().matchAll(/--color-([^:]+):/g), ([, key]) => key));

describe('AssetFileChartPane', () => {
    beforeEach(() => {
        vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
            return this.classList.contains('recharts-responsive-container')
                ? new DOMRect(0, 0, 600, 400)
                : new DOMRect(0, 0, 40, 12);
        });
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it.each([
        ['area', '.recharts-area', 'Area chart: Sales'],
        ['bar', '.recharts-bar', 'Bar chart: Sales'],
        ['line', '.recharts-line', 'Line chart: Sales'],
    ])('draws one %s series per column with a legend', (type, selector, name) => {
        const {container} = renderChart({
            data: [
                {costs: 4, month: 'Jan', revenue: 10},
                {costs: 5, month: 'Feb', revenue: 12},
            ],
            title: 'Sales',
            type,
            xKey: 'month',
            yKeys: ['revenue', 'costs'],
        });

        expect(container.querySelectorAll(selector)).toHaveLength(2);
        expect(screen.getByRole('heading', {name: 'Sales'})).toBeInTheDocument();
        expect(screen.getByRole('application', {name})).toBeInTheDocument();
        expect(screen.getByText('Feb')).toBeInTheDocument();
        expect(screen.getByText('revenue')).toBeInTheDocument();
        expect(screen.getByText('costs')).toBeInTheDocument();
    });

    it('draws one pie slice per row with a legend', () => {
        const {container} = renderChart({
            data: [
                {name: 'Direct', share: 3},
                {name: 'Partner', share: 1},
            ],
            labelKey: 'name',
            type: 'pie',
            valueKey: 'share',
        });

        expect(container.querySelectorAll('.recharts-pie-sector')).toHaveLength(2);
        expect(screen.getByRole('application', {name: 'Pie chart: Direct, Partner'})).toBeInTheDocument();
        expect(screen.getByText('Direct')).toBeInTheDocument();
        expect(screen.getByText('Partner')).toBeInTheDocument();
    });

    it.each(['area', 'line'])('marks a lone value of a long %s chart with a dot', (type) => {
        const {container} = renderChart({
            data: Array.from({length: 60}, (_value, index) => ({
                month: index,
                revenue: index === 0 || (index > 28 && index !== 30 && index !== 32) ? index : null,
            })),
            type,
            xKey: 'month',
            yKeys: ['revenue'],
        });

        expect(container.querySelectorAll('circle[r="3"]')).toHaveLength(3);
    });

    it('lists the slices of a pie chart in their own order', () => {
        const labels = Array.from({length: 12}, (_value, index) => `Slice ${index}`);

        renderChart({
            data: labels.map((name) => ({name, share: 1})),
            labelKey: 'name',
            type: 'pie',
            valueKey: 'share',
        });

        expect(screen.getAllByTitle(/^Slice/).map((label) => label.textContent)).toEqual(labels);
    });

    it('keeps a long legend small and shows its full labels as titles', () => {
        const label = 'A very long label '.repeat(20).trim();

        renderChart({
            data: [{name: label, share: 3}],
            labelKey: 'name',
            type: 'pie',
            valueKey: 'share',
        });

        expect(screen.getByTitle(label)).toHaveClass('truncate');
        expect(screen.getByTitle(label).parentElement?.parentElement).toHaveClass('max-h-20', 'overflow-y-auto');
    });

    it('keeps column names out of the style sheet', () => {
        renderChart({
            data: [{[CSS_LABEL]: 1, 'net.total': 2, [`x${CSS_LABEL}`]: CSS_LABEL}],
            title: CSS_LABEL,
            type: 'bar',
            xKey: `x${CSS_LABEL}`,
            yKeys: [CSS_LABEL, 'net.total'],
        });

        expect(configKeys()).toEqual(new Set(['series0', 'series1']));
        expect(styleText()).not.toMatch(/url\(|attacker|body/);
        expect(document.querySelector('img')).toBeNull();
        expect(screen.getByText('net.total')).toBeInTheDocument();
    });

    it('keeps slice names out of the style sheet', () => {
        renderChart({
            data: [
                {name: CSS_LABEL, share: 3},
                {name: 'constructor', share: 1},
            ],
            labelKey: 'name',
            type: 'pie',
            valueKey: 'share',
        });

        expect(configKeys()).toEqual(new Set(['series0', 'series1']));
        expect(styleText()).not.toMatch(/url\(|attacker|body/);
        expect(screen.getByText(CSS_LABEL)).toBeInTheDocument();
        expect(screen.getByText('constructor')).toBeInTheDocument();
    });

    it('explains why a chart cannot be drawn', () => {
        render(<AssetFileChartPane content="{" />);

        expect(screen.getByTestId('asset-file-chart-error')).toHaveTextContent('The file is not valid JSON.');
        expect(document.querySelector('style')).toBeNull();
    });
});

import {createEvent, fireEvent} from '@testing-library/dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {captureDomFunctions} from '../../domFunctions';
import {layoutChart} from '../chartLayout';
import {findCategory} from '../chartValues';
import {type ChartI, createChart} from '../createChart';
import {createTestChart, createTestPie} from './testCharts';
import {installTestResizeObserver} from './testResizeObserver';

import type {ChartDescriptionType} from '../../../worker/protocol';

const MONTHS = ['Oct 2026', 'Nov 2026', 'Dec 2026'];

const COSTS = createTestChart({
    categories: MONTHS,
    series: [
        {color: 0, label: 'Total', values: [1234567, null, 12]},
        {color: 1, label: 'Cost', values: [1, 2, 40]},
    ],
});

function firePointerMove(plot: HTMLElement, init: PointerEventInit, movement: number) {
    const event = createEvent.pointerMove(plot, init);

    Object.defineProperties(event, {movementX: {value: movement}, movementY: {value: 0}});

    return fireEvent(plot, event);
}

describe('findCategory', () => {
    it('finds the nearest category, also beside the bars and outside the area', () => {
        const layout = layoutChart(createTestChart({categoryCount: 4}), 600);

        const {area, categoryWidth} = layout;

        for (let category = 0; category < 4; category++) {
            expect(findCategory(layout, area.left + (category + 0.05) * categoryWidth, 0)).toBe(category);
            expect(findCategory(layout, area.left + (category + 0.95) * categoryWidth, 240)).toBe(category);
        }

        expect(findCategory(layout, 0, 100)).toBe(0);
        expect(findCategory(layout, 600, 100)).toBe(3);
        expect(findCategory(layout, 700, 100)).toBe(3);
    });

    it('finds a slice by its place in the circle', () => {
        const layout = layoutChart(createTestPie([2, 0, 1, 1]), 600);

        expect(findCategory(layout, 301, 20)).toBe(0);
        expect(findCategory(layout, 340, 120)).toBe(0);
        expect(findCategory(layout, 280, 160)).toBe(1);
        expect(findCategory(layout, 280, 80)).toBe(2);
        expect(findCategory(layout, 299.999999, 20)).toBe(2);
        expect(findCategory(layout, 300, 120)).toBe(0);
    });

    it('finds no slice outside the circle', () => {
        const layout = layoutChart(createTestPie([2, 1]), 600);

        expect(findCategory(layout, 100, 120)).toBeUndefined();
        expect(findCategory(layout, 300, 5)).toBeUndefined();
    });

    it('finds a small slice between large ones', () => {
        const layout = layoutChart(createTestPie([100, 1, 100]), 600);

        expect(findCategory(layout, 300, 220)).toBe(1);
        expect(findCategory(layout, 310, 220)).toBe(0);
        expect(findCategory(layout, 290, 220)).toBe(2);
    });
});

describe('the values of a chart', () => {
    let charts: ChartI[] = [];
    let sizes: ReturnType<typeof installTestResizeObserver>;

    beforeEach(() => {
        vi.useFakeTimers();

        sizes = installTestResizeObserver();
    });

    afterEach(() => {
        charts.forEach((chart) => chart.remove());

        charts = [];

        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();

        document.body.replaceChildren();
    });

    const createTestedValues = (description: ChartDescriptionType = COSTS, width = 600) => {
        const container = document.createElement('div');

        document.body.appendChild(container);

        const chart = createChart(captureDomFunctions(), container, () => true);

        charts.push(chart);

        const show = (nextDescription: ChartDescriptionType) => {
            chart.show(nextDescription);
            chart.draw();
        };

        const setWidth = (nextWidth: number) => {
            sizes.setWidth(container, nextWidth);
            sizes.changeWidth(container.querySelector('.chart-plot')!, nextWidth);
        };

        show(description);

        if ('type' in description) {
            setWidth(width);
        }

        const plot = container.querySelector<HTMLElement>('.chart-plot')!;

        return {
            chart,
            container,
            moveTo: (x: number, y = 100, pointerType = 'mouse') =>
                firePointerMove(plot, {clientX: x, clientY: y, pointerType}, 1),
            plot,
            press: (key: string, init: KeyboardEventInit = {}) => fireEvent.keyDown(plot, {key, ...init}),
            readBox: () =>
                [...(container.querySelector('.chart-box')?.children || [])].map(({textContent}) => textContent),
            readRegion: () => container.querySelector('[aria-live]')?.textContent,
            readSpoken: () => {
                vi.advanceTimersByTime(1000);

                return container.querySelector('[aria-live]')?.textContent;
            },
            setWidth,
            show,
        };
    };

    describe('under the pointer', () => {
        it('are shown in a box with the category and color, label and full value of each series', () => {
            const {container, moveTo, readBox, readSpoken} = createTestedValues();

            expect(container.querySelector('.chart-box')).toBeNull();

            moveTo(100);

            expect(readBox()).toEqual(['Oct 2026', 'Total1,234,567', 'Cost1']);
            expect(
                [...container.querySelectorAll<HTMLElement>('.chart-box .chart-swatch')].map(
                    ({style}) => style.backgroundColor
                )
            ).toEqual(['rgb(37, 99, 235)', 'rgb(133, 25, 115)']);

            moveTo(590);

            expect(readBox()).toEqual(['Dec 2026', 'Total12', 'Cost40']);
            expect(container.querySelectorAll('.chart-box')).toHaveLength(1);
            expect(readSpoken()).toBe('');
        });

        it('say when there is none', () => {
            const {moveTo, readBox} = createTestedValues();

            moveTo(330);

            expect(readBox()).toEqual(['Nov 2026', 'TotalNo value', 'Cost2']);
        });

        it('are the value and the share of a slice, without an infinite sum', () => {
            const {container, moveTo, readBox, show} = createTestedValues(createTestPie([12, 0, 18]));

            moveTo(310);

            expect(readBox()).toEqual(['Slice 0', '12, 40%']);

            moveTo(290);

            expect(readBox()).toEqual(['Slice 2', '18, 60%']);

            moveTo(20);

            expect(container.querySelector('.chart-box')).toBeNull();

            show(createTestPie(Array(4).fill(1e308)));

            moveTo(310);

            expect(readBox()).toEqual(['Slice 0', '1E308, 25%']);
        });

        it('leave the page alone while the category stays the same', () => {
            const {container, moveTo} = createTestedValues();

            moveTo(100);

            const box = container.querySelector('.chart-box');

            moveTo(101);

            expect(container.querySelector('.chart-box')).toBe(box);
        });

        it.each([900, 600, 480, 320, 280, 150])('are in a box inside a plot of %s px', (width) => {
            const {container, moveTo} = createTestedValues(createTestChart({categoryCount: 12}), width);

            for (let x = 0; x <= width; x += 5) {
                moveTo(x);

                const {style} = container.querySelector<HTMLElement>('.chart-box-place')!;

                const left = parseFloat(style.left);
                const boxWidth = parseFloat(style.width);

                expect(boxWidth).toBe(Math.min(240, width));
                expect(left).toBeGreaterThanOrEqual(0);
                expect(left + boxWidth).toBeLessThanOrEqual(width);
            }
        });

        it('are beside the category where there is room, else at the far edge', () => {
            const {container, moveTo, setWidth} = createTestedValues(createTestChart({categoryCount: 2}), 900);

            const readPlace = () => {
                const {justifyContent, left, width} = container.querySelector<HTMLElement>('.chart-box-place')!.style;

                return {end: parseFloat(left) + parseFloat(width), justifyContent, start: parseFloat(left)};
            };

            const {categoryWidth} = layoutChart(createTestChart({categoryCount: 2}), 900);

            moveTo(100);

            expect(readPlace().start).toBeGreaterThanOrEqual(categoryWidth);
            expect(readPlace().justifyContent).toBe('flex-start');

            moveTo(890);

            expect(readPlace().end).toBeLessThanOrEqual(900 - categoryWidth);
            expect(readPlace().justifyContent).toBe('flex-end');

            setWidth(320);

            vi.advanceTimersByTime(100);

            expect(readPlace()).toEqual({end: 240, justifyContent: 'flex-start', start: 0});

            moveTo(50);

            expect(readPlace()).toEqual({end: 320, justifyContent: 'flex-end', start: 80});
        });

        it('leave a wide circle visible', () => {
            const {container, moveTo} = createTestedValues(createTestPie([1, 1]), 900);

            const readLeft = () => parseFloat(container.querySelector<HTMLElement>('.chart-box-place')!.style.left);

            moveTo(460);

            expect(readLeft()).toBeGreaterThan(558);

            moveTo(440);

            expect(readLeft() + 240).toBeLessThan(342);
        });

        it.each([
            ['bars', createTestChart({categoryCount: 4}), 590, 100, '3'],
            ['a pie', createTestPie([12, 18]), 290, 200, 'Slice 1'],
        ])('belong to the place in the plot, wherever the plot of %s is on the page', (_, description, x, y, name) => {
            const {moveTo, plot, readBox} = createTestedValues(description);

            vi.mocked(Element.prototype.getBoundingClientRect).mockImplementation(function (this: Element) {
                return this === plot ? new DOMRect(200, 300, 600, 240) : new DOMRect(0, 0, 600, 0);
            });

            moveTo(200 + x, 300 + y);

            expect(readBox()[0]).toBe(name);

            moveTo(200 + 310, 300 + 60);

            expect(readBox()[0]).toBe(name === '3' ? '2' : 'Slice 0');
        });

        it('go away when the pointer leaves', () => {
            const {container, moveTo, plot} = createTestedValues();

            moveTo(100);

            fireEvent.pointerLeave(plot, {pointerType: 'mouse'});

            expect(container.querySelector('.chart-box-place')).toBeNull();
        });

        it('go away with Escape, wherever the focus is', () => {
            const {container, moveTo} = createTestedValues();

            moveTo(100);

            const listener = vi.fn();

            document.body.addEventListener('keydown', listener);

            expect(fireEvent.keyDown(document.body, {key: 'Escape'})).toBe(true);

            expect(container.querySelector('.chart-box-place')).toBeNull();
            expect(listener).toHaveBeenCalledTimes(1);

            document.body.removeEventListener('keydown', listener);
        });
    });

    describe('on a touch screen', () => {
        const tap = (plot: HTMLElement, x: number) => {
            fireEvent.pointerDown(plot, {clientX: x, clientY: 100, pointerType: 'touch'});
            fireEvent.pointerUp(plot, {clientX: x, clientY: 100, pointerType: 'touch'});
            fireEvent.pointerLeave(plot, {clientX: x, clientY: 100, pointerType: 'touch'});
            fireEvent.click(plot, {clientX: x, clientY: 100});
        };

        it('are shown by a tap and stay until a tap elsewhere', () => {
            const {container, plot, readBox} = createTestedValues();

            tap(plot, 590);

            expect(readBox()).toEqual(['Dec 2026', 'Total12', 'Cost40']);

            const box = container.querySelector('.chart-box');

            fireEvent.pointerDown(plot, {pointerType: 'touch'});
            fireEvent.pointerLeave(plot, {pointerType: 'touch'});

            expect(container.querySelector('.chart-box')).toBe(box);

            tap(plot, 100);

            expect(readBox()[0]).toBe('Oct 2026');

            fireEvent.pointerDown(document.body, {pointerType: 'touch'});

            expect(container.querySelector('.chart-box')).toBeNull();
        });

        it('are not shown by a swipe, which the browser may use to scroll', () => {
            const {container, moveTo, plot} = createTestedValues();

            expect(fireEvent.pointerDown(plot, {clientX: 100, pointerType: 'touch'})).toBe(true);
            expect(moveTo(120, 100, 'touch')).toBe(true);
            expect(fireEvent.touchMove(plot)).toBe(true);

            fireEvent.pointerCancel(plot, {pointerType: 'touch'});

            expect(container.querySelector('.chart-box')).toBeNull();
        });
    });

    describe('on the keyboard', () => {
        it('are at one stop for Tab and are shown and said when it is reached', () => {
            const {container, plot, readBox, readRegion, readSpoken} = createTestedValues();

            expect([...container.querySelectorAll('[tabindex]')]).toEqual([plot]);
            expect(plot.tabIndex).toBe(0);

            plot.focus();

            expect(readBox()[0]).toBe('Oct 2026');
            expect(readRegion()).toBe('');
            expect(readSpoken()).toBe('Oct 2026: Total 1,234,567, Cost 1');

            plot.blur();

            expect(readBox()).toEqual([]);
            expect(readRegion()).toBe('');
        });

        it('move by one category and to the ends, and nothing happens at an end', () => {
            const {container, plot, press, readBox, readSpoken} = createTestedValues();

            plot.focus();

            expect(press('ArrowRight')).toBe(false);
            expect(readBox()[0]).toBe('Nov 2026');
            expect(readSpoken()).toBe('Nov 2026: Total No value, Cost 2');

            press('End');

            expect(readSpoken()).toBe('Dec 2026: Total 12, Cost 40');

            const box = container.querySelector('.chart-box');

            expect(press('ArrowRight')).toBe(false);
            expect(press('End')).toBe(false);
            expect(container.querySelector('.chart-box')).toBe(box);
            expect(vi.getTimerCount()).toBe(0);

            press('ArrowLeft');

            expect(readBox()[0]).toBe('Nov 2026');

            press('Home');
            press('ArrowLeft');

            expect(readBox()[0]).toBe('Oct 2026');
        });

        it('move by one slice, in the order of the legend, and leave out a 0', () => {
            const {plot, press, readSpoken} = createTestedValues(createTestPie([12, 0, 0.001, 18]));

            plot.focus();

            expect(readSpoken()).toBe('Slice 0: 12, 40%');

            press('ArrowRight');

            expect(readSpoken()).toBe('Slice 2: 0.001, 0.0033%');

            press('ArrowRight');

            expect(readSpoken()).toBe('Slice 3: 18, 60%');
        });

        it('are said once when many keys follow each other', () => {
            const {plot, press, readRegion, readSpoken} = createTestedValues(createTestChart({categoryCount: 30}));

            plot.focus();

            const texts: unknown[] = [];

            for (let count = 0; count < 20; count++) {
                press('ArrowRight');

                vi.advanceTimersByTime(30);

                texts.push(readRegion());
            }

            expect(new Set(texts)).toEqual(new Set(['']));
            expect(readSpoken()).toBe('20: Series 0 21');
        });

        it('are said again for a category with the same name and values', () => {
            const {container, plot, press, readSpoken} = createTestedValues(
                createTestChart({
                    categories: ['Ann', 'Ann'],
                    series: [{color: 0, label: 'Total', values: [1, 1]}],
                })
            );

            plot.focus();

            expect(readSpoken()).toBe('Ann: Total 1');

            const observer = new MutationObserver(() => undefined);

            observer.observe(container.querySelector('[aria-live]')!, {characterData: true, subtree: true});

            press('ArrowRight');

            expect(readSpoken()).toBe('Ann: Total 1');
            expect(observer.takeRecords()).toHaveLength(2);
        });

        it.each([{altKey: true}, {ctrlKey: true}, {metaKey: true}, {shiftKey: true}])(
            'leave a key with %j to the browser',
            (modifiers) => {
                const {plot, press, readBox} = createTestedValues();

                plot.focus();

                expect(press('ArrowRight', modifiers)).toBe(true);
                expect(readBox()[0]).toBe('Oct 2026');
            }
        );

        it.each(['Tab', 'ArrowDown', 'ArrowUp', 'PageDown', ' ', 'Enter', 'toString'])(
            'leave the key %j to the browser',
            (key) => {
                const {plot, press, readBox} = createTestedValues();

                plot.focus();

                expect(press(key)).toBe(true);
                expect(readBox()[0]).toBe('Oct 2026');
            }
        );

        it('go away with Escape and come back at the next category', () => {
            const {container, plot, press, readBox, readRegion, readSpoken} = createTestedValues();

            plot.focus();

            expect(press('Escape')).toBe(true);
            expect(container.querySelector('.chart-box')).toBeNull();
            expect(readSpoken()).toBe('');

            press('ArrowRight');

            expect(readBox()[0]).toBe('Nov 2026');

            readSpoken();
            press('Escape');

            expect(readRegion()).toBe('');
            expect(document.activeElement).toBe(plot);
        });
    });

    describe('on the keyboard while the mouse is on the plot', () => {
        const moveWithoutMovement = (plot: HTMLElement, x: number) =>
            firePointerMove(plot, {clientX: x, clientY: 100, pointerType: 'mouse'}, 0);

        it('are said when the pointer already shows them', () => {
            const {moveTo, plot, press, readBox, readSpoken} = createTestedValues();

            moveTo(330);

            plot.focus();

            expect(readBox()[0]).toBe('Nov 2026');
            expect(readSpoken()).toBe('Nov 2026: Total No value, Cost 2');

            moveTo(100);
            press('Home');

            expect(readSpoken()).toBe('Oct 2026: Total 1,234,567, Cost 1');
        });

        it('stay and are said when the pointer leaves', () => {
            const {plot, press, readBox, readSpoken} = createTestedValues();

            plot.focus();
            press('ArrowRight');

            fireEvent.pointerLeave(plot, {pointerType: 'mouse'});

            expect(readBox()[0]).toBe('Nov 2026');
            expect(readSpoken()).toBe('Nov 2026: Total No value, Cost 2');
        });

        it.each([
            ['bars', COSTS, 590, 'Oct 2026'],
            ['a pie', createTestPie([12, 18]), 20, 'Slice 0'],
        ])('stay and are said when the page moves %s below the resting pointer', (_, description, x, name) => {
            const {plot, readBox, readSpoken} = createTestedValues(description);

            plot.focus();

            moveWithoutMovement(plot, x);

            expect(readBox()[0]).toBe(name);
            expect(readSpoken()).toContain(`${name}: `);
        });

        it('stay when the mouse moves over the same category or beside the circle', () => {
            const bars = createTestedValues();

            bars.plot.focus();
            bars.moveTo(100);

            expect(bars.readSpoken()).toBe('Oct 2026: Total 1,234,567, Cost 1');

            const pie = createTestedValues(createTestPie([12, 18]));

            pie.plot.focus();
            pie.moveTo(20);

            expect(pie.readBox()[0]).toBe('Slice 0');
            expect(pie.readSpoken()).toBe('Slice 0: 12, 40%');
        });

        it('give way to a mouse that really moves to another category', () => {
            const {container, moveTo, plot, readBox, readSpoken} = createTestedValues();

            plot.focus();

            moveTo(590);

            expect(readBox()[0]).toBe('Dec 2026');
            expect(readSpoken()).toBe('');

            moveWithoutMovement(plot, 100);

            expect(readBox()[0]).toBe('Oct 2026');

            fireEvent.pointerLeave(plot, {pointerType: 'mouse'});

            expect(container.querySelector('.chart-box')).toBeNull();
        });

        it('follow the page below the resting pointer again after the focus has left', () => {
            const {plot, readBox} = createTestedValues();

            plot.focus();
            plot.blur();

            moveWithoutMovement(plot, 590);

            expect(readBox()[0]).toBe('Dec 2026');
        });

        it('are neither shown nor said when the focus is not visible', () => {
            vi.spyOn(Element.prototype, 'matches').mockImplementation((selector) => selector !== ':focus-visible');

            const {plot, press, readBox, readSpoken} = createTestedValues();

            plot.focus();

            expect(readBox()).toEqual([]);
            expect(readSpoken()).toBe('');

            press('ArrowRight');

            expect(readBox()[0]).toBe('Oct 2026');
        });
    });

    describe('when the chart changes', () => {
        it('are those below the resting pointer after new data', () => {
            const {container, moveTo, readBox, show} = createTestedValues(createTestChart({categoryCount: 12}));

            moveTo(560);
            moveTo(590);

            show(createTestChart({categoryCount: 24}));

            expect(readBox()[0]).toBe('23');

            show(createTestChart({categoryCount: 3}));

            expect(readBox()[0]).toBe('2');

            show(createTestPie([1, 3]));

            expect(container.querySelector('.chart-box')).toBeNull();
        });

        it('keep their number after new data when a key showed them', () => {
            const {moveTo, plot, press, readBox, show} = createTestedValues(createTestChart({categoryCount: 12}));

            moveTo(590);

            plot.focus();
            press('ArrowLeft');

            moveTo(530);

            show(createTestChart({categoryCount: 24}));

            expect(readBox()[0]).toBe('10');
        });

        it('keep their number when the width has changed since the pointer moved', () => {
            const {moveTo, readBox, setWidth, show} = createTestedValues(createTestChart({categoryCount: 12}));

            moveTo(300);

            const [name] = readBox();

            setWidth(300);

            vi.advanceTimersByTime(100);

            expect(readBox()[0]).toBe(name);

            show(createTestChart({categoryCount: 24}));

            expect(readBox()[0]).toBe(name);
        });

        it('stay at a category that exists, keep the focus and are not said again', () => {
            const {container, plot, press, readBox, readSpoken, show} = createTestedValues();

            plot.focus();
            press('End');

            expect(readSpoken()).toBe('Dec 2026: Total 12, Cost 40');

            show(createTestChart({categories: ['Jan', 'Feb']}));

            expect(document.activeElement).toBe(plot);
            expect(readBox()).toEqual(['Feb', 'Series 02']);
            expect(container.querySelectorAll('.chart-box')).toHaveLength(1);
            expect(readSpoken()).toBe('');

            press('ArrowLeft');

            expect(readBox()[0]).toBe('Jan');

            show(createTestPie([1, 3]));

            expect(readBox()).toEqual(['Slice 0', '1, 25%']);
        });

        it('are still said when the data changed right after the key', () => {
            const {plot, press, readSpoken, show} = createTestedValues();

            plot.focus();
            press('ArrowRight');

            show(createTestChart({categories: ['Jan', 'Feb']}));

            expect(readSpoken()).toBe('Feb: Series 0 2');
        });

        it('are drawn again only with the chart itself', () => {
            const {chart, container, moveTo, readBox} = createTestedValues();

            moveTo(100);

            const box = container.querySelector('.chart-box');

            for (let count = 0; count < 60; count++) {
                chart.show(createTestChart({title: `${count}`}));
            }

            expect(container.querySelector('.chart-box')).toBe(box);

            chart.draw();

            expect(readBox()).toEqual(['0', 'Series 01']);
        });

        it('are not shown when nobody asked for them', () => {
            const {container, show} = createTestedValues();

            show(createTestChart());

            expect(container.querySelector('.chart-box')).toBeNull();
        });

        it('keep their box at the category after a new width', () => {
            const {moveTo, readBox, setWidth} = createTestedValues();

            moveTo(590);

            setWidth(300);

            vi.advanceTimersByTime(100);

            expect(readBox()[0]).toBe('Dec 2026');
        });

        it('leave nothing behind when it becomes a message and a chart again', () => {
            const {container, plot, press, readBox, show} = createTestedValues();

            plot.focus();
            press('End');

            vi.advanceTimersByTime(1);

            expect(vi.getTimerCount()).toBe(1);

            show({message: 'Loading\u2026', title: 'Costs'});

            expect(vi.getTimerCount()).toBe(0);
            expect(container.querySelector('.chart-plot, .chart-box, [aria-live], table')).toBeNull();
            expect(container.textContent).toBe('CostsLoading\u2026');

            show(COSTS);

            expect(container.querySelector('.chart-plot')).toBe(plot);
            expect(container.querySelector('.chart-box')).toBeNull();
            expect(container.querySelector('[aria-live]')?.textContent).toBe('');

            plot.focus();

            expect(readBox()[0]).toBe('Oct 2026');
        });

        it('leave nothing behind when it is removed', () => {
            const {chart, container, moveTo, plot, press} = createTestedValues();

            plot.focus();

            vi.advanceTimersByTime(1);

            expect(vi.getTimerCount()).toBe(1);

            chart.remove();

            expect(container.querySelector('.chart-box')).toBeNull();
            expect(vi.getTimerCount()).toBe(0);

            moveTo(100);

            expect(press('ArrowRight')).toBe(true);

            fireEvent.click(plot, {clientX: 100});

            const readPath = vi.spyOn(Event.prototype, 'composedPath');

            fireEvent.pointerDown(document.body);

            expect(readPath).not.toHaveBeenCalled();

            expect(container.querySelector('.chart-box')).toBeNull();
            expect(vi.getTimerCount()).toBe(0);
        });
    });

    describe('for screen readers', () => {
        it('are in a named group without the drawing and the box', () => {
            const {container, moveTo, plot} = createTestedValues();

            const other = createTestedValues();

            moveTo(100);

            const titleId = plot.getAttribute('aria-labelledby')!;

            expect(plot).toHaveAttribute('role', 'group');
            expect(plot).toHaveAttribute('aria-roledescription', 'chart');
            expect(document.getElementById(titleId)).toBe(container.querySelector('.chart-title'));
            expect(other.plot.getAttribute('aria-labelledby')).not.toBe(titleId);

            for (const selector of ['svg', '.chart-label', '.chart-tick', '.chart-box']) {
                expect(container.querySelector(selector)?.closest('[aria-hidden=true]')).not.toBeNull();
            }

            expect(container.querySelector('table')?.closest('[aria-hidden]')).toBeNull();
            expect(container.querySelector('[aria-live=polite]')?.closest('[aria-hidden]')).toBeNull();
        });

        const readTable = (container: Element) => ({
            columns: [...container.querySelectorAll('thead th[scope=col]')].map(({textContent}) => textContent),
            rows: [...container.querySelectorAll('tbody tr')].map((row) => [
                row.querySelector('th[scope=row]')?.textContent,
                ...[...row.querySelectorAll('td')].map(({textContent}) => textContent),
            ]),
        });

        it('are in a table with headers and without a caption', () => {
            const {container, plot} = createTestedValues();

            expect(plot.contains(container.querySelector('table'))).toBe(true);
            expect(container.querySelector('caption')).toBeNull();
            expect(readTable(container)).toEqual({
                columns: ['Total', 'Cost'],
                rows: [
                    ['Oct 2026', '1,234,567', '1'],
                    ['Nov 2026', 'No value', '2'],
                    ['Dec 2026', '12', '40'],
                ],
            });
        });

        it('are in a table with a row per slice with its value and share', () => {
            const {container} = createTestedValues(createTestPie([1e308, 1e308, 0, null]));

            expect(readTable(container)).toEqual({
                columns: ['Total', 'Share'],
                rows: [
                    ['Slice 0', '1E308', '50%'],
                    ['Slice 1', '1E308', '50%'],
                    ['Slice 2', '0', '0%'],
                    ['Slice 3', 'No value', 'No value'],
                ],
            });
        });
    });
});

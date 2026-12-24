import type {DrawnChartType} from '../chartLayout';

export function createTestChart({
    categoryCount = 3,
    seriesCount = 1,
    ...changes
}: Partial<DrawnChartType> & {categoryCount?: number; seriesCount?: number} = {}): DrawnChartType {
    return {
        categories: Array.from({length: categoryCount}, (_, index) => `${index}`),
        format: 'number',
        series: Array.from({length: seriesCount}, (_, color) => ({
            color,
            label: `Series ${color}`,
            values: Array.from({length: categoryCount}, (_, index) => index + 1),
        })),
        title: 'Requests',
        type: 'bar',
        ...changes,
    };
}

export function createTestPie(values: (number | null)[], label = 'Slice'): DrawnChartType {
    return createTestChart({
        categories: ['Total'],
        series: values.map((value, color) => ({color, label: `${label} ${color}`, values: [value]})),
        type: 'pie',
    });
}

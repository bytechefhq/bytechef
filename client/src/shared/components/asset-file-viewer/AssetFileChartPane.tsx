import {
    type ChartConfig as ChartConfigType,
    ChartContainer,
    ChartLegend,
    ChartLegendContent,
    ChartTooltip,
    ChartTooltipContent,
} from '@/components/ui/chart';
import {useMemo} from 'react';
import {
    Area,
    AreaChart,
    Bar,
    BarChart,
    CartesianGrid,
    Line,
    LineChart,
    Pie,
    PieChart,
    type TooltipPayload as TooltipPayloadType,
    XAxis,
    YAxis,
} from 'recharts';

import {type ChartType, parseChart} from './chartFile';

const CHART_COLORS = [
    {dark: '#338ced', light: '#257de0'},
    {dark: '#e76624', light: '#f47230'},
    {dark: '#00a888', light: '#00b894'},
    {dark: '#d28e05', light: '#f2a600'},
    {dark: '#e24d8b', light: '#ee7fac'},
    {dark: '#0aac23', light: '#008a17'},
    {dark: '#9887ef', light: '#6a4ce2'},
    {dark: '#eb6263', light: '#ec4647'},
];

const MAX_ROWS_WITH_DOTS = 50;
const MAX_TICK_LENGTH = 20;

const toChartConfig = (labels: string[]): ChartConfigType =>
    Object.fromEntries(
        labels.map((label, index) => [`series${index}`, {label, theme: CHART_COLORS[index % CHART_COLORS.length]}])
    );

const formatTick = (category: string): string =>
    category.length > MAX_TICK_LENGTH ? `${category.slice(0, MAX_TICK_LENGTH)}…` : category;

const formatTooltipLabel = (_label: unknown, payload: TooltipPayloadType) => payload[0]?.payload?.category;

const renderChart = (chart: ChartType) => {
    if (chart.type === 'pie') {
        const slices = chart.slices.map(({value}, index) => ({
            fill: `var(--color-series${index})`,
            slice: `series${index}`,
            value,
        }));

        return (
            <PieChart>
                <Pie
                    data={slices}
                    dataKey="value"
                    isAnimationActive={false}
                    nameKey="slice"
                    outerRadius="80%"
                    stroke="hsl(var(--surface-neutral-primary))"
                    strokeWidth={2}
                />

                <ChartTooltip content={<ChartTooltipContent hideLabel nameKey="slice" />} />

                <ChartLegend content={<ChartLegendContent className="flex-wrap gap-y-1" nameKey="slice" />} />
            </PieChart>
        );
    }

    const {rows, seriesLabels, type} = chart;

    const showDots = rows.length <= MAX_ROWS_WITH_DOTS;

    const sharedElements = (
        <>
            <CartesianGrid vertical={false} />

            <XAxis dataKey="category" tickFormatter={formatTick} tickLine={false} />

            <YAxis axisLine={false} tickLine={false} width="auto" />

            <ChartTooltip content={<ChartTooltipContent labelFormatter={formatTooltipLabel} />} />

            <ChartLegend content={<ChartLegendContent className="flex-wrap gap-y-1" />} />
        </>
    );

    if (type === 'bar') {
        return (
            <BarChart data={rows}>
                {sharedElements}

                {seriesLabels.map((_seriesLabel, index) => (
                    <Bar
                        dataKey={`series${index}`}
                        fill={`var(--color-series${index})`}
                        isAnimationActive={false}
                        key={index}
                        maxBarSize={64}
                    />
                ))}
            </BarChart>
        );
    }

    if (type === 'line') {
        return (
            <LineChart data={rows}>
                {sharedElements}

                {seriesLabels.map((_seriesLabel, index) => (
                    <Line
                        dataKey={`series${index}`}
                        dot={showDots}
                        isAnimationActive={false}
                        key={index}
                        stroke={`var(--color-series${index})`}
                        strokeWidth={2}
                    />
                ))}
            </LineChart>
        );
    }

    return (
        <AreaChart data={rows}>
            {sharedElements}

            {seriesLabels.map((_seriesLabel, index) => (
                <Area
                    dataKey={`series${index}`}
                    dot={showDots}
                    fill={`var(--color-series${index})`}
                    fillOpacity={0.2}
                    isAnimationActive={false}
                    key={index}
                    stroke={`var(--color-series${index})`}
                    strokeWidth={2}
                />
            ))}
        </AreaChart>
    );
};

const AssetFileChartPane = ({content}: {content: string}) => {
    const result = useMemo(() => parseChart(content), [content]);

    if ('error' in result) {
        return (
            <div
                className="flex size-full flex-col items-center justify-center gap-2 p-8 text-center"
                data-testid="asset-file-chart-error"
            >
                <p className="text-sm font-medium">This chart cannot be drawn.</p>

                <p className="text-xs break-words text-muted-foreground">{result.error}</p>

                <p className="text-xs text-muted-foreground">Select Edit to see and correct its JSON.</p>
            </div>
        );
    }

    const {chart} = result;

    const labels = chart.type === 'pie' ? chart.slices.map((slice) => slice.label) : chart.seriesLabels;

    return (
        <div className="flex size-full flex-col gap-4 p-4" data-testid="asset-file-chart">
            {chart.title && <h3 className="text-sm font-semibold break-words">{chart.title}</h3>}

            <ChartContainer className="aspect-auto min-h-0 w-full flex-1" config={toChartConfig(labels)}>
                {renderChart(chart)}
            </ChartContainer>
        </div>
    );
};

export default AssetFileChartPane;

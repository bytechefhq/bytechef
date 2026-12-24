import {
    type ColumnValueI,
    NO_VALUE,
    isWithoutValue,
    listColumnValues,
    readField,
    readLinkId,
    toPeriodValue,
} from './chartColumns';
import {type ChartRowType, isSameName, isSortedByMeasure} from './chartOptions';
import {countPeriods, formatPeriod, isPeriod, listPeriods, toFirstDay} from './chartPeriods';
import {NOT_ALL_GROUPS_NOTE, type RememberedSummaryI} from './summaries';

import type {SummaryUnitType} from './protocol';

interface CategoriesI {
    categories: ColumnValueI[];
    notes: string[];
}

export const MAXIMUM_CATEGORIES = 500;
export const MAXIMUM_MARKS = 2000;

export function findUnit(
    groups: ChartRowType[],
    columnName: string,
    {query}: RememberedSummaryI
): SummaryUnitType | undefined {
    const unit = query.groupBy?.find(({column}) => column === columnName)?.unit;

    if (unit) {
        return unit;
    }

    const values = groups.map((group) => readField(group, columnName)).filter((value) => !isWithoutValue(value));

    const areLinks = groups.some((group) => readLinkId(group, columnName) !== undefined);
    const areDays = !areLinks && values.length > 0 && values.every(isDay);

    return areDays ? 'DAY' : undefined;
}

export function isMissingPairEmpty(groups: ChartRowType[], {isTruncated, query}: RememberedSummaryI) {
    if (!isTruncated) {
        return true;
    }

    const {groupBy = [], sorts = []} = query;

    const [{column: firstColumn}] = groupBy;

    const isInFirstOrder = sorts.length === 0 || isSameName(sorts[0].column, firstColumn);

    return isInFirstOrder && listColumnValues(groups, firstColumn).length > 1;
}

export function listCategories(
    values: ColumnValueI[],
    seriesCount: number,
    x: string,
    unit: SummaryUnitType | undefined,
    rememberedSummary: RememberedSummaryI,
    locale?: string
): CategoriesI {
    const orderedValues = sortColumnValues(values, x, rememberedSummary);

    const isMeasureOrder = isSortedByMeasure(rememberedSummary.query);

    const periods = orderedValues.flatMap(({period}) => (period ? [period] : []));

    if (!unit || isMeasureOrder || periods.length === 0) {
        return {categories: orderedValues, notes: []};
    }

    const isDescending = isSortedDescending(x, rememberedSummary);

    const first = isDescending ? periods.at(-1)! : periods[0];
    const last = isDescending ? periods[0] : periods.at(-1)!;

    const datelessValues = orderedValues.filter(({period}) => !period);

    const maximum =
        Math.min(MAXIMUM_CATEGORIES, Math.floor(MAXIMUM_MARKS / Math.max(seriesCount, 1))) - datelessValues.length;

    const shownPeriods = listPeriods(first, last, unit, maximum);

    if (isDescending) {
        shownPeriods.reverse();
    }

    const rangeUnit = unit === 'WEEK' ? 'DAY' : unit;

    const firstLabel = formatPeriod(first, rangeUnit, locale);
    const lastLabel = formatPeriod(last, rangeUnit, locale);

    return {
        categories: [...shownPeriods.map((period) => toPeriodValue(period, unit, locale)), ...datelessValues],
        notes:
            countPeriods(first, last, unit) > maximum
                ? [NOT_ALL_GROUPS_NOTE, `The groups go from ${firstLabel} to ${lastLabel}`]
                : [],
    };
}

export function sortColumnValues(
    values: ColumnValueI[],
    columnName: string,
    rememberedSummary: RememberedSummaryI
): ColumnValueI[] {
    const namedValues = values.filter((value) => value !== NO_VALUE);
    const isMeasureOrder = isSortedByMeasure(rememberedSummary.query);

    if (!isMeasureOrder && namedValues.every(({period}) => period)) {
        const sign = isSortedDescending(columnName, rememberedSummary) ? -1 : 1;

        namedValues.sort((first, second) => sign * (countPeriods(second.period!, first.period!, 'DAY') - 1));
    }

    return [...namedValues, ...values.filter((value) => value === NO_VALUE)];
}

function isDay(value: unknown) {
    return typeof value === 'string' && isPeriod(value) && toFirstDay(value, 'DAY') === value;
}

function isSortedDescending(columnName: string, {query}: RememberedSummaryI) {
    return !!query.sorts?.some(({column, direction}) => isSameName(column, columnName) && direction === 'DESC');
}

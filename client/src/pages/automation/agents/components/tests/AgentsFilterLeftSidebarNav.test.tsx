import {render, screen} from '@testing-library/react';
import {MemoryRouter} from 'react-router-dom';
import {describe, expect, it} from 'vitest';

import AgentsFilterLeftSidebarNav, {AgentsFilterType, getAgentsFilter} from '../AgentsFilterLeftSidebarNav';

const renderNav = (search: string, currentAgentsFilter?: AgentsFilterType) =>
    render(
        <MemoryRouter initialEntries={[`/automation/agents${search}`]}>
            <AgentsFilterLeftSidebarNav currentAgentsFilter={currentAgentsFilter} />
        </MemoryRouter>
    );

const getHref = (name: string) => screen.getByRole('link', {name}).getAttribute('href');

describe('getAgentsFilter', () => {
    it.each([
        ['agents=all', 'all'],
        ['agents=scheduled', 'scheduled'],
        ['agents=other', undefined],
        ['', undefined],
    ])('reads %j as %j', (search, expected) => {
        expect(getAgentsFilter(new URLSearchParams(search))).toBe(expected);
    });
});

describe('AgentsFilterLeftSidebarNav', () => {
    it('lists the All Agents and Scheduled filters under the Agents heading', () => {
        renderNav('');

        expect(screen.getByText('Agents')).toBeInTheDocument();
        expect(getHref('All Agents')).toBe('/automation/agents?agents=all');
        expect(getHref('Scheduled')).toBe('/automation/agents?agents=scheduled');
    });

    it('keeps the other search parameters but drops the data syncs filter', () => {
        renderNav('?dataSyncs=active&environment=2');

        expect(getHref('Scheduled')).toBe('/automation/agents?environment=2&agents=scheduled');
    });

    it('clears the filter when the current one is picked again', () => {
        renderNav('?agents=scheduled&environment=2', 'scheduled');

        expect(getHref('Scheduled')).toBe('/automation/agents?environment=2');
        expect(getHref('All Agents')).toBe('/automation/agents?agents=all&environment=2');
    });

    it('links back to no search at all when clearing the only filter', () => {
        renderNav('?agents=all', 'all');

        expect(getHref('All Agents')).toBe('/');
    });
});

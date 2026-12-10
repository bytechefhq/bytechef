import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {describe, expect, it, vi} from 'vitest';

import ProjectTemplateCard from '../ProjectTemplateCard';
import {getVisibleAppCount} from '../ProjectTemplateCardParts';

import type {GalleryProjectTemplateI} from '@/pages/automation/templates/project-templates/utils/projectTemplateGallery';

vi.mock('@/components/LazyLoadSVG/LazyLoadSVG', () => ({
    default: ({src}: {src: string}) => <span data-src={src} />,
}));

const app = (name: string) => ({icon: `${name}.svg`, name, title: name.toUpperCase()});

const makeTemplate = (overrides: Partial<GalleryProjectTemplateI> = {}): GalleryProjectTemplateI => ({
    apps: [app('http'), app('logger')],
    categoryIds: ['support', 'ai'],
    categoryLabels: ['Support', 'AI'],
    description: 'Drafts a first reply to every new ticket.',
    featured: false,
    id: 'template-1',
    name: 'Support triage',
    requiredConnections: [],
    workflowCount: 3,
    workflowLabels: ['Triage', 'Draft reply', 'Escalate'],
    ...overrides,
});

const renderCard = (template: GalleryProjectTemplateI, existingProjectCount = 0) =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <ProjectTemplateCard existingProjectCount={existingProjectCount} template={template} />
            </TooltipProvider>
        </MemoryRouter>
    );

describe('ProjectTemplateCard', () => {
    it('is a link named by its title and described by its description and details', () => {
        renderCard(makeTemplate());

        const link = screen.getByRole('link', {name: 'Support triage'});

        expect(link).toHaveAttribute('href', '/template-1');
        expect(link).toHaveAccessibleDescription(/Drafts a first reply to every new ticket\..*Uses HTTP, LOGGER\./);
    });

    it('shows the workflow count and up to two categories', () => {
        renderCard(makeTemplate({categoryLabels: ['Support', 'AI', 'Sales']}));

        expect(screen.getByText('3 workflows · Support, AI +1')).toBeInTheDocument();
    });

    it('leaves out a category that repeats the template name', () => {
        renderCard(makeTemplate({categoryLabels: ['Getting started'], name: 'Getting started', workflowCount: 1}));

        expect(screen.getByText('1 workflow')).toBeInTheDocument();
    });

    it('folds the apps that do not fit into a badge whose tooltip names them', async () => {
        const apps = ['a', 'b', 'c', 'd', 'e', 'f', 'g'].map(app);

        renderCard(makeTemplate({apps}));

        await userEvent.hover(screen.getByText('+2'));

        expect(await screen.findByRole('tooltip')).toHaveTextContent('F, G');
    });

    it('names an app in a tooltip when its icon is hovered', async () => {
        const {container} = renderCard(makeTemplate());

        await userEvent.hover(container.querySelector('[data-src="logger.svg"]')!.parentElement!);

        expect(await screen.findByRole('tooltip')).toHaveTextContent('LOGGER');
    });

    it('says when no connection is needed', () => {
        renderCard(makeTemplate());

        expect(screen.getByText('No connections needed')).toBeInTheDocument();
    });

    it('lists the connections the template requires, naming two and counting the rest', () => {
        renderCard(
            makeTemplate({
                requiredConnections: [
                    {componentName: 'zendesk', title: 'Zendesk'},
                    {componentName: 'slack', title: 'Slack'},
                    {componentName: 'jira', title: 'Jira'},
                ],
            })
        );

        expect(screen.getByText('Needs: Zendesk, Slack +1')).toHaveAttribute('title', 'Zendesk, Slack, Jira');
    });

    it('says how many required connections are not set up in the current environment', () => {
        render(
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectTemplateCard
                        environmentName="Development"
                        existingProjectCount={0}
                        missingConnectionCount={1}
                        template={makeTemplate({requiredConnections: [{componentName: 'slack', title: 'Slack'}]})}
                    />
                </TooltipProvider>
            </MemoryRouter>
        );

        expect(screen.getByText('Needs: Slack · 1 not set up in Development')).toBeInTheDocument();
    });

    it('says when every required connection is already set up', () => {
        render(
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectTemplateCard
                        environmentName="Development"
                        existingProjectCount={0}
                        missingConnectionCount={0}
                        template={makeTemplate({requiredConnections: [{componentName: 'slack', title: 'Slack'}]})}
                    />
                </TooltipProvider>
            </MemoryRouter>
        );

        expect(screen.getByText('Needs: Slack · all set up in Development')).toBeInTheDocument();
    });

    it('names how many workspace projects share the template name', () => {
        renderCard(makeTemplate(), 3);

        expect(screen.getByText('3 projects named “Support triage”')).toBeInTheDocument();
    });
});

describe('getVisibleAppCount', () => {
    it('shows every app when they all fit on the row', () => {
        expect(getVisibleAppCount(7, 400, 6)).toBe(7);
    });

    it('keeps room for the badge when they do not fit', () => {
        expect(getVisibleAppCount(7, 120, 6)).toBe(3);
    });

    it('falls back to the given limit until the row has been measured', () => {
        expect(getVisibleAppCount(7, 0, 6)).toBe(5);
        expect(getVisibleAppCount(4, 0, 6)).toBe(4);
    });
});

import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {describe, expect, it, vi} from 'vitest';

import ProjectTemplateCard from '../ProjectTemplateCard';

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
    id: 'template-1',
    name: 'Support triage',
    requiredConnections: [],
    workflowCount: 3,
    ...overrides,
});

const renderCard = (template: GalleryProjectTemplateI, existingProjectCount = 0) =>
    render(
        <MemoryRouter>
            <ProjectTemplateCard existingProjectCount={existingProjectCount} template={template} />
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

    it('shows five apps and the number of the rest when there are more than six', () => {
        const apps = ['a', 'b', 'c', 'd', 'e', 'f', 'g'].map(app);

        renderCard(makeTemplate({apps}));

        expect(screen.getByText('+2')).toHaveAttribute('title', 'F, G');
    });

    it('says when no connection is needed', () => {
        renderCard(makeTemplate());

        expect(screen.getByText('No connections needed')).toBeInTheDocument();
    });

    it('lists the connections the template requires', () => {
        renderCard(makeTemplate({requiredConnections: ['Zendesk', 'Slack']}));

        expect(screen.getByText('Needs: Zendesk, Slack')).toBeInTheDocument();
    });

    it('names how many workspace projects share the template name', () => {
        renderCard(makeTemplate(), 3);

        expect(screen.getByText('3 projects named “Support triage”')).toBeInTheDocument();
    });
});

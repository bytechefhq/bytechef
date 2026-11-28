import PrebuiltTemplatesRoute from '@/pages/automation/templates/components/PrebuiltTemplatesRoute';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@testing-library/react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it} from 'vitest';

const renderRoute = () =>
    render(
        <MemoryRouter initialEntries={['/automation/projects/templates']}>
            <Routes>
                <Route element={<span>Projects page</span>} path="/automation/projects" />

                <Route
                    element={
                        <PrebuiltTemplatesRoute>
                            <span>Templates page</span>
                        </PrebuiltTemplatesRoute>
                    }
                    path="/automation/projects/templates"
                />
            </Routes>
        </MemoryRouter>
    );

describe('PrebuiltTemplatesRoute', () => {
    beforeEach(() => {
        applicationInfoStore.setState({workflowTemplates: {enabled: true}});
    });

    it('renders the template page when workflow templates are enabled', () => {
        renderRoute();

        expect(screen.getByText('Templates page')).toBeInTheDocument();
    });

    it('redirects to the projects page when workflow templates are turned off', () => {
        applicationInfoStore.setState({workflowTemplates: {enabled: false}});

        renderRoute();

        expect(screen.getByText('Projects page')).toBeInTheDocument();
        expect(screen.queryByText('Templates page')).not.toBeInTheDocument();
    });
});

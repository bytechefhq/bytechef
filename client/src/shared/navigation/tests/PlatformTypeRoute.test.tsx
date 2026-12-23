import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import PlatformTypeRoute from '@/shared/navigation/PlatformTypeRoute';
import {redirectWhenPlatformTypeDisabled} from '@/shared/navigation/platformMode';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter, Route, RouterProvider, Routes, createMemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it} from 'vitest';

const renderAt = (initialEntry: string) =>
    render(
        <MemoryRouter initialEntries={[initialEntry]}>
            <Routes>
                <Route element={<PlatformTypeRoute type={PlatformType.AUTOMATION} />} path="/automation">
                    <Route element={<div>Automation page</div>} path="*" />

                    <Route element={<div>Automation page</div>} index />
                </Route>

                <Route element={<PlatformTypeRoute type={PlatformType.EMBEDDED} />} path="/embedded">
                    <Route element={<div>Embedded page</div>} path="*" />

                    <Route element={<div>Embedded page</div>} index />
                </Route>
            </Routes>
        </MemoryRouter>
    );

describe('PlatformTypeRoute', () => {
    beforeEach(() => {
        applicationInfoStore.setState({platformType: {automationEnabled: true, embeddedEnabled: true}});
    });

    it('shows the pages of both parts when both are enabled', () => {
        renderAt('/embedded/integrations');

        expect(screen.getByText('Embedded page')).toBeInTheDocument();
    });

    it('sends Automation pages to Embedded when Automation is disabled', () => {
        applicationInfoStore.setState({platformType: {automationEnabled: false, embeddedEnabled: true}});

        renderAt('/automation/projects');

        expect(screen.getByText('Embedded page')).toBeInTheDocument();
    });

    it('sends Embedded pages to Automation when Embedded is disabled', () => {
        applicationInfoStore.setState({platformType: {automationEnabled: true, embeddedEnabled: false}});

        renderAt('/embedded/integrations');

        expect(screen.getByText('Automation page')).toBeInTheDocument();
    });

    it('keeps Approval Tasks reachable when Automation is disabled', () => {
        applicationInfoStore.setState({platformType: {automationEnabled: false, embeddedEnabled: true}});

        renderAt('/automation/approval-tasks');

        expect(screen.getByText('Automation page')).toBeInTheDocument();
    });

    it('redirects a disabled page whose own loader fails', async () => {
        applicationInfoStore.setState({platformType: {automationEnabled: true, embeddedEnabled: false}});

        const router = createMemoryRouter(
            [
                {element: <div>Automation page</div>, path: '/automation'},
                {
                    children: [
                        {
                            element: <div>Embedded page</div>,
                            loader: () => {
                                throw new Error('404');
                            },
                            path: 'integrations/:integrationId',
                        },
                    ],
                    element: <PlatformTypeRoute type={PlatformType.EMBEDDED} />,
                    errorElement: <div>Error page</div>,
                    loader: ({request}) => redirectWhenPlatformTypeDisabled(PlatformType.EMBEDDED, request),
                    path: '/embedded',
                },
            ],
            {initialEntries: ['/embedded/integrations/1']}
        );

        render(<RouterProvider router={router} />);

        expect(await screen.findByText('Automation page')).toBeInTheDocument();
    });
});

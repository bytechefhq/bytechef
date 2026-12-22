import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import PlatformTypeRoute from '@/shared/navigation/PlatformTypeRoute';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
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
});

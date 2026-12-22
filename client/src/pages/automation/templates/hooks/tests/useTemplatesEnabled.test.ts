import {useTemplatesEnabled} from '@/pages/automation/templates/hooks/useTemplatesEnabled';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

describe('useTemplatesEnabled', () => {
    beforeEach(() => {
        applicationInfoStore.setState({application: null, workflowTemplates: {enabled: true}});
    });

    it.each([
        {catalogEnabled: true, edition: EditionType.EE, templatesEnabled: true},
        {catalogEnabled: false, edition: EditionType.EE, templatesEnabled: true},
        {catalogEnabled: true, edition: EditionType.CE, templatesEnabled: true},
        {catalogEnabled: false, edition: EditionType.CE, templatesEnabled: false},
    ])(
        'answers $templatesEnabled in $edition with the catalog enabled: $catalogEnabled',
        ({catalogEnabled, edition, templatesEnabled}) => {
            applicationInfoStore.setState({application: {edition}, workflowTemplates: {enabled: catalogEnabled}});

            const {result} = renderHook(() => useTemplatesEnabled());

            expect(result.current).toEqual({catalogEnabled, templatesEnabled});
        }
    );

    it('follows the catalog while the edition is unknown', () => {
        applicationInfoStore.setState({workflowTemplates: {enabled: false}});

        const {result} = renderHook(() => useTemplatesEnabled());

        expect(result.current).toEqual({catalogEnabled: false, templatesEnabled: false});
    });
});

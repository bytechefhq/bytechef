import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

import AiHubPageSkeleton from '../AiHubPageSkeleton';

const renderSkeleton = () =>
    render(
        <TooltipProvider>
            <AiHubPageSkeleton />
        </TooltipProvider>
    );

describe('AiHubPageSkeleton', () => {
    beforeEach(() => {
        aiHubTabsStore.setState({chatsSidebarCollapsed: false, chatsSidebarPeeking: false});
    });

    it('shows the chats sidebar and the home screen skeleton', () => {
        renderSkeleton();

        expect(screen.getByTestId('ai-hub-page-skeleton-sidebar')).toBeInTheDocument();
        expect(screen.getByText('AI Hub')).toBeInTheDocument();
        expect(screen.getByText('New Chat')).toBeInTheDocument();
        expect(screen.getByText('Chats')).toBeInTheDocument();
        expect(screen.getByPlaceholderText('Search chats...')).toBeInTheDocument();
        expect(screen.getByTestId('ai-hub-page-skeleton')).toBeInTheDocument();
        expect(screen.getByTestId('ai-hub-home-skeleton')).toBeInTheDocument();
        expect(screen.getByTestId('ai-hub-composer-skeleton')).toBeInTheDocument();
    });

    it('shows the hide chats toggle in the sidebar header while the sidebar is open', () => {
        renderSkeleton();

        expect(screen.getByRole('button', {name: 'Hide chats'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Show chats'})).not.toBeInTheDocument();
    });

    it('shows the show chats toggle in the content header while the sidebar is collapsed', () => {
        aiHubTabsStore.setState({chatsSidebarCollapsed: true});

        renderSkeleton();

        expect(screen.getByRole('button', {name: 'Show chats'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Hide chats'})).not.toBeInTheDocument();
    });
});

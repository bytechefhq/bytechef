import AccountProfileDeleteOrganization from '@/pages/account/settings/AccountProfileDeleteOrganization';
import AccountProfileDetails from '@/pages/account/settings/AccountProfileDetails';
import AccountProfileLinkedAccounts from '@/pages/account/settings/AccountProfileLinkedAccounts';
import AccountProfileMfa from '@/pages/account/settings/AccountProfileMfa';
import AccountProfilePassword from '@/pages/account/settings/AccountProfilePassword';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import React from 'react';

const AccountProfile = () => {
    const isFeatureFlagEnabled = useFeatureFlagsStore();

    const identityProvidersEnabled = isFeatureFlagEnabled('ff-1040');

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    description="Manage your name, email address, and password, and the security options that protect your account."
                    position="main"
                    title="Your profile"
                />
            }
            leftSidebarOpen={false}
        >
            <div className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
                <div className="max-w-xl divide-y divide-muted">
                    <AccountProfileDetails />

                    <AccountProfilePassword />

                    {identityProvidersEnabled && <AccountProfileMfa />}

                    {identityProvidersEnabled && <AccountProfileLinkedAccounts />}

                    <AccountProfileDeleteOrganization />
                </div>
            </div>
        </LayoutContainer>
    );
};

export default AccountProfile;

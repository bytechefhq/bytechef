import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import {EMBEDDED_TRUSTED_LOGINS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import TrustedLoginDeleteDialog from '@/ee/pages/settings/embedded/trusted-logins/components/TrustedLoginDeleteDialog';
import TrustedLoginDialog from '@/ee/pages/settings/embedded/trusted-logins/components/TrustedLoginDialog';
import {TrustedLogin} from '@/ee/shared/middleware/embedded/security';
import {useGetTrustedLoginsQuery} from '@/ee/shared/queries/embedded/trustedLogins.queries';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {EditIcon, LogInIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';

const COLUMN_LABELS = ['Name', 'Issuer URL', 'External user ID claim'];

const TrustedLogins = () => {
    const [currentTrustedLogin, setCurrentTrustedLogin] = useState<TrustedLogin>();
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);

    const {
        data: trustedLogins,
        error: trustedLoginsError,
        isLoading: trustedLoginsLoading,
    } = useGetTrustedLoginsQuery();

    const openEditDialog = (trustedLogin?: TrustedLogin) => {
        setCurrentTrustedLogin(trustedLogin);
        setShowEditDialog(true);
    };

    const hasTrustedLogins = !!trustedLogins && trustedLogins.length > 0;

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle
                    description="Let AI agents sign in to your embedded MCP servers through your own login."
                    position="main"
                    right={hasTrustedLogins && <Button onClick={() => openEditDialog()}>New Trusted Login</Button>}
                    title="Trusted Logins"
                />
            }
            leftSidebarOpen={false}
        >
            <PageLoader errors={[trustedLoginsError]} loading={trustedLoginsLoading}>
                {hasTrustedLogins ? (
                    <div className="w-full px-4 3xl:mx-auto 3xl:w-4/5">
                        <Table>
                            <TableHeader>
                                <TableRow className="border-b-border/50">
                                    {COLUMN_LABELS.map((columnLabel) => (
                                        <TableHead
                                            className="p-3 text-left text-xs font-medium text-content-neutral-secondary"
                                            key={columnLabel}
                                        >
                                            {columnLabel}
                                        </TableHead>
                                    ))}

                                    <TableHead>
                                        <span className="sr-only">Actions</span>
                                    </TableHead>
                                </TableRow>
                            </TableHeader>

                            <TableBody>
                                {trustedLogins.map((trustedLogin) => (
                                    <TableRow className="border-b-border/50" key={trustedLogin.id}>
                                        <TableCell>{trustedLogin.name}</TableCell>

                                        <TableCell className="break-all">{trustedLogin.issuerUri}</TableCell>

                                        <TableCell>{trustedLogin.externalUserIdClaim}</TableCell>

                                        <TableCell className="flex justify-end">
                                            <Button
                                                aria-label={`Edit ${trustedLogin.name}`}
                                                icon={<EditIcon className="size-4" />}
                                                onClick={() => openEditDialog(trustedLogin)}
                                                size="icon"
                                                variant="ghost"
                                            />

                                            <Button
                                                aria-label={`Delete ${trustedLogin.name}`}
                                                icon={<Trash2Icon className="h-4 text-destructive" />}
                                                onClick={() => {
                                                    setCurrentTrustedLogin(trustedLogin);
                                                    setShowDeleteDialog(true);
                                                }}
                                                size="icon"
                                                variant="ghost"
                                            />
                                        </TableCell>
                                    </TableRow>
                                ))}
                            </TableBody>
                        </Table>
                    </div>
                ) : (
                    <EmptyState
                        actions={<Button onClick={() => openEditDialog()}>New Trusted Login</Button>}
                        description="AI agents that your users connect themselves, such as Claude, can sign in to your embedded MCP servers through your own login, without a token from your backend."
                        docsLink={{href: EMBEDDED_TRUSTED_LOGINS_DOCUMENTATION_URL, label: 'How trusted logins work'}}
                        icon={<LogInIcon />}
                        title="No Trusted Logins"
                    />
                )}
            </PageLoader>

            {showDeleteDialog && currentTrustedLogin?.id !== undefined && (
                <TrustedLoginDeleteDialog
                    onClose={() => setShowDeleteDialog(false)}
                    trustedLoginId={currentTrustedLogin.id}
                />
            )}

            {showEditDialog && (
                <TrustedLoginDialog onClose={() => setShowEditDialog(false)} trustedLogin={currentTrustedLogin} />
            )}
        </LayoutContainer>
    );
};

export default TrustedLogins;

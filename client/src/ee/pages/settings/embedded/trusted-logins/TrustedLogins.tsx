import Button from '@/components/Button/Button';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import {EMBEDDED_TRUSTED_LOGINS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import TrustedLoginDeleteDialog from '@/ee/pages/settings/embedded/trusted-logins/components/TrustedLoginDeleteDialog';
import TrustedLoginDialog from '@/ee/pages/settings/embedded/trusted-logins/components/TrustedLoginDialog';
import {TrustedLogin} from '@/ee/shared/middleware/embedded/security';
import {useGetTrustedLoginsQuery} from '@/ee/shared/queries/embedded/trustedLogins.queries';
import {EditIcon, Trash2Icon} from 'lucide-react';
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

    return (
        <section aria-labelledby="trusted-logins-title" className="w-full p-4 text-sm 3xl:mx-auto 3xl:w-4/5">
            <div className="flex items-start justify-between gap-4 pb-4">
                <div className="max-w-2xl space-y-1">
                    <h2 className="text-base font-semibold" id="trusted-logins-title">
                        Trusted Logins
                    </h2>

                    <p className="text-pretty text-content-neutral-secondary">
                        Let AI agents such as Claude sign in to your embedded MCP servers through your own login,
                        without a token from your backend.
                    </p>

                    <a
                        className="font-medium text-content-brand-primary hover:underline"
                        href={EMBEDDED_TRUSTED_LOGINS_DOCUMENTATION_URL}
                        rel="noopener noreferrer"
                        target="_blank"
                    >
                        How trusted logins work
                    </a>
                </div>

                <Button onClick={() => openEditDialog()} variant="outline">
                    New Trusted Login
                </Button>
            </div>

            {trustedLoginsError && (
                <p role="alert">Trusted logins could not be loaded. Reload the page to try again.</p>
            )}

            {!trustedLoginsError && !trustedLoginsLoading && trustedLogins?.length === 0 && (
                <p className="text-content-neutral-secondary">No trusted logins in this environment.</p>
            )}

            {trustedLogins && trustedLogins.length > 0 && (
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
            )}

            {showDeleteDialog && currentTrustedLogin?.id !== undefined && (
                <TrustedLoginDeleteDialog
                    onClose={() => setShowDeleteDialog(false)}
                    trustedLoginId={currentTrustedLogin.id}
                />
            )}

            {showEditDialog && (
                <TrustedLoginDialog onClose={() => setShowEditDialog(false)} trustedLogin={currentTrustedLogin} />
            )}
        </section>
    );
};

export default TrustedLogins;

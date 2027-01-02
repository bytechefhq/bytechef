/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.atlas.workflow.repository.git;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.exception.WorkflowErrorType;
import com.bytechef.atlas.configuration.repository.git.operations.JGitWorkflowOperations;
import com.bytechef.exception.ConfigurationException;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.errors.NotSupportedException;
import org.eclipse.jgit.errors.TransportException;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.transport.ReceivePack;
import org.eclipse.jgit.transport.TestProtocol;
import org.eclipse.jgit.transport.Transport;
import org.eclipse.jgit.transport.URIish;
import org.eclipse.jgit.transport.UploadPack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class JGitWorkflowOperationsTimeoutTest {

    private static final String BRANCH = "main";

    private Git git;
    private JGitWorkflowOperations jGitWorkflowOperations;
    private final RecordingProtocol recordingProtocol = new RecordingProtocol();

    @TempDir
    private Path tempDirectory;

    @BeforeEach
    void beforeEach() throws Exception {
        git = Git.init()
            .setInitialBranch(BRANCH)
            .setDirectory(tempDirectory.toFile())
            .call();

        Files.writeString(tempDirectory.resolve("README.md"), "seed");

        git.add()
            .addFilepattern(".")
            .call();
        git.commit()
            .setMessage("seed")
            .setSign(false)
            .call();

        Transport.register(recordingProtocol);

        URIish uri = recordingProtocol.register(new Object(), git.getRepository());

        jGitWorkflowOperations = new JGitWorkflowOperations(
            uri.toString(), BRANCH, List.of("json"), List.of(), "user", "password");
    }

    @AfterEach
    void afterEach() {
        Transport.unregister(recordingProtocol);

        git.close();
    }

    @Test
    void testEveryConnectionHasATimeout() {
        jGitWorkflowOperations.getHeadFiles();

        assertThat(recordingProtocol.getTimeouts()).isNotEmpty()
            .containsOnly(60);

        int connectionCount = recordingProtocol.getTimeouts()
            .size();

        jGitWorkflowOperations.write(List.of(), "push");

        assertThat(recordingProtocol.getTimeouts()).hasSizeGreaterThan(connectionCount + 1)
            .containsOnly(60);

        recordingProtocol.transports.clear();
        jGitWorkflowOperations.getRemoteBranches();

        assertThat(recordingProtocol.getTimeouts()).containsOnly(60);
    }

    @Test
    void testTimeoutIsReportedClearly() {
        recordingProtocol.timedOut = true;

        List<ThrowingCallable> throwingCallables = List.of(
            jGitWorkflowOperations::getHeadFiles, () -> jGitWorkflowOperations.write(List.of(), "push"),
            jGitWorkflowOperations::getRemoteBranches);

        for (ThrowingCallable throwingCallable : throwingCallables) {
            assertThatThrownBy(throwingCallable).isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> {
                    assertThat(configurationException.getErrorKey())
                        .isEqualTo(WorkflowErrorType.GIT_SERVER_TIMEOUT.getErrorKey());
                    assertThat(configurationException).hasMessage("The Git server did not answer within 60 seconds")
                        .hasNoCause();
                });
        }
    }

    private class RecordingProtocol extends TestProtocol<Object> {

        private boolean timedOut;
        private final List<Transport> transports = new ArrayList<>();

        private RecordingProtocol() {
            super((request, repository) -> new UploadPack(repository), (request, repository) -> {
                ReceivePack receivePack = new ReceivePack(repository);

                receivePack.setAllowNonFastForwards(true);

                return receivePack;
            });
        }

        @Override
        public Transport open(URIish uri) throws NotSupportedException, TransportException {
            return open(uri, git.getRepository(), null);
        }

        @Override
        public Transport open(URIish uri, Repository local, String remoteName)
            throws NotSupportedException, TransportException {

            if (timedOut) {
                throw new TransportException("Read timed out", new SocketTimeoutException("Read timed out"));
            }

            Transport transport = super.open(uri, local, remoteName);

            transports.add(transport);

            return transport;
        }

        private List<Integer> getTimeouts() {
            return transports.stream()
                .map(Transport::getTimeout)
                .toList();
        }
    }
}

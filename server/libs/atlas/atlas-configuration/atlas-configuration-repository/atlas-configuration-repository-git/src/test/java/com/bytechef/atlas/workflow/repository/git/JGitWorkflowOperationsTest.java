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

import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.repository.git.operations.GitWorkflowOperations.GitAuthor;
import com.bytechef.atlas.configuration.repository.git.operations.GitWorkflowOperations.HeadFiles;
import com.bytechef.atlas.configuration.repository.git.operations.JGitWorkflowOperations;
import com.bytechef.atlas.configuration.workflow.mapper.WorkflowResource;
import java.io.File;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.transport.Daemon;
import org.eclipse.jgit.transport.ReceiveCommand;
import org.eclipse.jgit.transport.ReceivePack;
import org.eclipse.jgit.transport.RefSpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ByteArrayResource;

/**
 * @author Ivica Cardic
 */
class JGitWorkflowOperationsTest {

    private static final String BRANCH = "main";

    @TempDir
    private Path tempDirectory;

    private JGitWorkflowOperations jGitWorkflowOperations;

    @BeforeEach
    void beforeEach() throws Exception {
        File originDirectory = getOriginDirectory();

        Git.init()
            .setBare(true)
            .setInitialBranch(BRANCH)
            .setDirectory(originDirectory)
            .call()
            .close();

        File seedDirectory = tempDirectory.resolve("seed")
            .toFile();

        try (Git seed = Git.cloneRepository()
            .setURI(originDirectory.toURI()
                .toString())
            .setDirectory(seedDirectory)
            .call()) {

            Files.writeString(seedDirectory.toPath()
                .resolve("README.md"), "seed");

            seed.add()
                .addFilepattern(".")
                .call();
            seed.commit()
                .setMessage("seed")
                .call();
            seed.push()
                .setRefSpecs(new RefSpec("HEAD:refs/heads/" + BRANCH))
                .call();
        }

        jGitWorkflowOperations = new JGitWorkflowOperations(
            originDirectory.toURI()
                .toString(),
            BRANCH, List.of("json", "yaml", "yml"), List.of(), List.of("agents/"), "user", "password");
    }

    @Test
    void testWriteAndReadContentFilesNextToWorkflows() {
        byte[] agentFile = "{\"title\":\"Support Bot\"}".getBytes(StandardCharsets.UTF_8);

        jGitWorkflowOperations.write(
            List.of(workflowResource("Ordinary", "{\"label\":\"Ordinary\",\"tasks\":[]}")),
            Map.of("agents/support-bot.json", agentFile), "push", null);

        HeadFiles headFiles = jGitWorkflowOperations.getHeadFiles();

        assertThat(headFiles.workflowResources())
            .as("the agent file is not read as a workflow")
            .hasSize(1);
        assertThat(headFiles.contentFiles()).containsOnlyKeys("agents/support-bot.json");
        assertThat(headFiles.contentFiles()
            .get("agents/support-bot.json")).isEqualTo(agentFile);
    }

    @Test
    void testWriteRefusesAContentFileOutsideTheContentDirectories() {
        Map<String, byte[]> contentFiles = Map.of("agents/../escape.json", new byte[0]);

        assertThatThrownBy(() -> jGitWorkflowOperations.write(List.of(), contentFiles, "push", null))
            .hasRootCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testWriteFailsWhenTheRemoteRejectsThePush() throws Exception {
        try (Git origin = Git.open(getOriginDirectory())) {
            ObjectId headObjectId = origin.getRepository()
                .resolve(BRANCH);

            Daemon daemon = startDaemonRejectingPushes(origin);

            try {
                JGitWorkflowOperations rejectedJGitWorkflowOperations = new JGitWorkflowOperations(
                    "git://localhost:" + daemon.getAddress()
                        .getPort() + "/origin.git",
                    BRANCH, List.of("json"), List.of(), "user", "password");

                assertThatThrownBy(() -> rejectedJGitWorkflowOperations.write(
                    List.of(workflowResource("Ordinary", "{\"label\":\"Ordinary\",\"tasks\":[]}")), "push"))
                        .rootCause()
                        .hasMessageContaining("refs/heads/" + BRANCH)
                        .hasMessageContaining("protected branch hook declined")
                        .hasMessageContaining("Changes must be made through a pull request");
            } finally {
                daemon.stopAndWait();
            }

            assertThat(origin.getRepository()
                .resolve(BRANCH)).isEqualTo(headObjectId);
        }
    }

    @Test
    void testWriteCommitsAsTheAuthor() throws Exception {
        jGitWorkflowOperations.write(List.of(), Map.of(), "push", new GitAuthor("Ada Lovelace", "ada@example.com"));

        PersonIdent authorPersonIdent = getLastOriginCommit().getAuthorIdent();

        assertThat(authorPersonIdent.getName()).isEqualTo("Ada Lovelace");
        assertThat(authorPersonIdent.getEmailAddress()).isEqualTo("ada@example.com");
    }

    @Test
    void testWriteCommitsAsTheServerWithoutAnAuthor() throws Exception {
        jGitWorkflowOperations.write(List.of(), "push");

        RevCommit revCommit = getLastOriginCommit();

        assertThat(revCommit.getAuthorIdent()).isEqualTo(revCommit.getCommitterIdent());
    }

    private RevCommit getLastOriginCommit() throws Exception {
        try (Git origin = Git.open(getOriginDirectory())) {
            return origin.log()
                .add(origin.getRepository()
                    .resolve(BRANCH))
                .setMaxCount(1)
                .call()
                .iterator()
                .next();
        }
    }

    private File getOriginDirectory() {
        return tempDirectory.resolve("origin.git")
            .toFile();
    }

    private static Daemon startDaemonRejectingPushes(Git origin) throws Exception {
        Daemon daemon = new Daemon(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));

        daemon.setRepositoryResolver((client, name) -> {
            origin.getRepository()
                .incrementOpen();

            return origin.getRepository();
        });
        daemon.setReceivePackFactory((client, repository) -> {
            ReceivePack receivePack = new ReceivePack(repository);

            receivePack.setPreReceiveHook((currentReceivePack, receiveCommands) -> {
                currentReceivePack.sendMessage("Changes must be made through a pull request");

                for (ReceiveCommand receiveCommand : receiveCommands) {
                    receiveCommand.setResult(
                        ReceiveCommand.Result.REJECTED_OTHER_REASON, "protected branch hook declined");
                }
            });

            return receivePack;
        });
        daemon.getService("git-receive-pack")
            .setEnabled(true);
        daemon.start();

        return daemon;
    }

    private static WorkflowResource workflowResource(String label, String definition) {
        ByteArrayResource resource = new ByteArrayResource(definition.getBytes(StandardCharsets.UTF_8)) {

            @Override
            public String getFilename() {
                return label + ".json";
            }
        };

        return new WorkflowResource(label, Map.of(), resource, Format.JSON);
    }
}

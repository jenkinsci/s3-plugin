package hudson.plugins.s3;

import hudson.model.FreeStyleBuild;
import hudson.model.FreeStyleProject;
import hudson.model.User;
import jenkins.model.experimentalflags.UserExperimentalFlagsProperty;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

/**
 * The new job page leaves the deployed artifacts to the build, like the artifacts archived by Jenkins.
 */
@WithJenkins
class NewJobPageTest {

    private JenkinsRule j;

    @BeforeEach
    void setUp(JenkinsRule rule) throws Exception {
        j = rule;
        j.jenkins.setSecurityRealm(j.createDummySecurityRealm());
        User.getById("classic", true);
        User.getById("alice", true)
                .addProperty(new UserExperimentalFlagsProperty(Map.of("new-job-page.flag", "true")));
    }

    @Test
    void newJobPageLeavesDeployedArtifactsToTheBuild() throws Exception {
        FreeStyleProject project = projectWithDeployedArtifact();

        try (JenkinsRule.WebClient wc = j.createWebClient().withJavaScriptEnabled(false).login("alice")) {
            HtmlPage page = wc.goTo(project.getUrl());
            assertThat(page.asNormalizedText(), not(containsString("Last Successful Deployed Artifacts")));
        }
    }

    @Test
    void classicJobPageListsDeployedArtifacts() throws Exception {
        FreeStyleProject project = projectWithDeployedArtifact();

        try (JenkinsRule.WebClient wc = j.createWebClient().withJavaScriptEnabled(false).login("classic")) {
            HtmlPage page = wc.goTo(project.getUrl());
            assertThat(page.asNormalizedText(), containsString("Last Successful Deployed Artifacts"));
            assertThat(page.getAnchorByHref("1/s3/download/app.jar"), notNullValue());
        }
    }

    private FreeStyleProject projectWithDeployedArtifact() throws Exception {
        S3Profile profile = new S3Profile("profile", null, null, true, 0, "0", "0", "0", "0", true);
        ((S3BucketPublisher.DescriptorImpl) j.jenkins.getDescriptor(S3BucketPublisher.class))
                .replaceProfiles(List.of(profile));
        FreeStyleProject project = j.createFreeStyleProject("p");
        FreeStyleBuild b = j.buildAndAssertSuccess(project);
        b.addAction(new S3ArtifactsAction(b, profile,
                List.of(new FingerprintRecord(true, "bucket", "app.jar", "us-east-1", "d41d8cd98f00b204e9800998ecf8427e"))));
        b.save();
        project.getPublishersList().add(new S3BucketPublisher("profile",
                List.of(new Entry("bucket", "app.jar", "", "", "", false, false, true, false, false, false, false, false, null)),
                Collections.emptyList(), true, "INFO", "SUCCESS", false));
        return project;
    }
}

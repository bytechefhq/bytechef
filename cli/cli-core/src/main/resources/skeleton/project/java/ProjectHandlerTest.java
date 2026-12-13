package __PACKAGE__;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.automation.project.ProjectHandler;
import com.bytechef.automation.project.definition.ProjectDefinition;
import java.util.Optional;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;

class __CLASS_NAME__ProjectHandlerTest {

    @Test
    void testTheHandlerIsRegisteredAndNamed() {
        ServiceLoader<ProjectHandler> serviceLoader = ServiceLoader.load(ProjectHandler.class);

        Optional<ProjectHandler> projectHandlerOptional = serviceLoader.findFirst();

        ProjectHandler projectHandler = projectHandlerOptional.orElseThrow();

        ProjectDefinition projectDefinition = projectHandler.getDefinition();

        assertEquals("__NAME__", projectDefinition.getName());
    }
}

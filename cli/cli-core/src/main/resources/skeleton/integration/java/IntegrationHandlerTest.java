package __PACKAGE__;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.embedded.integration.IntegrationHandler;
import com.bytechef.embedded.integration.definition.IntegrationDefinition;
import java.util.Optional;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;

class __CLASS_NAME__IntegrationHandlerTest {

    @Test
    void testTheHandlerIsRegisteredAndNamed() {
        ServiceLoader<IntegrationHandler> serviceLoader = ServiceLoader.load(IntegrationHandler.class);

        Optional<IntegrationHandler> integrationHandlerOptional = serviceLoader.findFirst();

        IntegrationHandler integrationHandler = integrationHandlerOptional.orElseThrow();

        IntegrationDefinition integrationDefinition = integrationHandler.getDefinition();

        assertEquals("__NAME__", integrationDefinition.getComponentName());
    }
}

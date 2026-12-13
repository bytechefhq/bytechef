package __PACKAGE__;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentDefinition;
import java.util.Optional;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;

class __CLASS_NAME__ComponentHandlerTest {

    @Test
    void testTheHandlerIsRegisteredAndNamed() {
        ServiceLoader<ComponentHandler> serviceLoader = ServiceLoader.load(ComponentHandler.class);

        Optional<ComponentHandler> componentHandlerOptional = serviceLoader.findFirst();

        ComponentHandler componentHandler = componentHandlerOptional.orElseThrow();

        ComponentDefinition componentDefinition = componentHandler.getDefinition();

        assertEquals("__NAME__", componentDefinition.getName());
    }
}

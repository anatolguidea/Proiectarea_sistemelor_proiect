package md.routebridge;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlanningPrototypeTest {
    @Test void buildsSolverInputWithoutChangingThePlanningSnapshot() {
        ObjectNode snapshot=JsonNodeFactory.instance.objectNode();
        snapshot.putObject("review").put("dispatch_note","internal");
        ObjectNode stop=snapshot.putArray("stops").addObject();
        stop.put("id","stop-1").put("lat",47.0).put("lon",28.8);
        stop.putObject("window").put("start",32400);
        ObjectNode matrix=JsonNodeFactory.instance.objectNode();
        ArrayNode distanceRow=matrix.putArray("distances").addArray().add(125);

        ObjectNode problem=Planning.solverInput(snapshot,matrix);
        ObjectNode solverStop=(ObjectNode)problem.path("stops").get(0);

        assertFalse(problem.has("review"));
        assertFalse(solverStop.has("lat"));
        assertFalse(solverStop.has("lon"));
        ((ObjectNode)solverStop.path("window")).put("start",36000);
        assertEquals(32400,stop.path("window").path("start").asInt());
        assertEquals(47.0,stop.path("lat").asDouble());
        assertEquals(28.8,stop.path("lon").asDouble());
        assertEquals("internal",snapshot.path("review").path("dispatch_note").asText());
        assertEquals("stop-1",solverStop.path("id").asText());

        distanceRow.set(0,150);
        assertEquals(150,problem.path("distances").get(0).get(0).asInt());
    }
}

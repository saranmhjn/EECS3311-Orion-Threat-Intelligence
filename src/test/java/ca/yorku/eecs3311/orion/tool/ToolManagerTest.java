package ca.yorku.eecs3311.orion.tool;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ToolManagerTest {
    @Test void registersReplacesAndDispatchesStrategies() throws Exception {
        ToolManager manager = new ToolManager();
        manager.registerTool(new Tool() {
            public String getName() { return "echo"; }
            public Object execute(Map<String, Object> args) { return args.get("value"); }
        });
        assertEquals("ok", manager.executeTool("echo", Map.of("value", "ok")));
        assertThrows(IllegalArgumentException.class, () -> manager.executeTool("missing", Map.of()));
    }

    @Test void rejectsInvalidNamesToolsAndArgumentMaps() {
        ToolManager manager = new ToolManager();
        assertThrows(IllegalArgumentException.class, () -> manager.registerTool(null));
        assertThrows(IllegalArgumentException.class, () -> manager.registerTool(new Tool() {
            public String getName() { return " "; }
            public Object execute(Map<String, Object> args) { return null; }
        }));
        assertThrows(IllegalArgumentException.class, () -> manager.executeTool(null, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> manager.executeTool("x", null));
    }
}

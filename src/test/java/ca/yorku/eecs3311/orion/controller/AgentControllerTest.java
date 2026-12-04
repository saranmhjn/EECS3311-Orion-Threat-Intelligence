package ca.yorku.eecs3311.orion.controller;

import ca.yorku.eecs3311.orion.command.BlockIpCommand;
import ca.yorku.eecs3311.orion.database.DatabaseManager;
import ca.yorku.eecs3311.orion.llm.LLMClient;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AgentControllerTest {
    @Test void routesQueriesToInjectedFakeAndExecutesUndoableCommands() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:sqlite::memory:")) {
            LLMClient fake = prompt -> "stubbed response";
            AgentController controller = new AgentController(db, fake);
            assertEquals("stubbed response", controller.handleNaturalQuery("test query"));
            assertTrue(controller.executeCommand(new BlockIpCommand("203.0.113.5")));
            assertTrue(controller.undoLastCommand());
            assertFalse(controller.undoLastCommand());
        }
    }

    @Test void rejectsMissingDependenciesAndHandlesInvalidAdvisoryLookup() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> new AgentController(null, prompt -> "unused"));
        try (DatabaseManager db = new DatabaseManager("jdbc:sqlite::memory:")) {
            AgentController controller = new AgentController(db, prompt -> "unused");
            assertTrue(controller.summarizeAdvisory("not-an-existing-cve").contains("not found"));
        }
    }
}

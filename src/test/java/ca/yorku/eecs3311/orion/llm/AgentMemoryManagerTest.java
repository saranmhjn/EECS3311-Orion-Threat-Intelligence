package ca.yorku.eecs3311.orion.llm;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AgentMemoryManagerTest {
    @Test void appendsInOrderAndCanBeCleared() {
        AgentMemoryManager memory = new AgentMemoryManager();
        assertEquals("", memory.retrieveContext());
        memory.appendContext("User Query: first");
        memory.appendContext("Agent Response: answer");
        assertEquals("User Query: first\nAgent Response: answer", memory.retrieveContext());
        memory.clear();
        assertEquals("", memory.retrieveContext());
    }

    @Test void rejectsNullMessages() {
        assertThrows(IllegalArgumentException.class, () -> new AgentMemoryManager().appendContext(null));
    }

    @Test void facadeFeedsPreviousTurnsToFakeLlmWithoutNetworkCalls() {
        List<String> prompts = new ArrayList<>();
        LLMClient fake = prompt -> { prompts.add(prompt); return "stub answer " + prompts.size(); };
        AgentFacade facade = new AgentFacade(fake);
        assertEquals("stub answer 1", facade.processGoal("first question"));
        assertEquals("stub answer 2", facade.processGoal("second question"));
        assertTrue(prompts.get(1).contains("User Query: first question"));
        assertTrue(prompts.get(1).contains("Agent Response: stub answer 1"));
    }

    @Test void facadeRejectsNullAndBlankQueries() {
        AgentFacade facade = new AgentFacade(prompt -> "unused");
        assertThrows(IllegalArgumentException.class, () -> facade.processGoal(null));
        assertThrows(IllegalArgumentException.class, () -> facade.processGoal("  "));
    }
}

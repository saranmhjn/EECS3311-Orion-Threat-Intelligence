package ca.yorku.eecs3311.orion.command;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommandManagerTest {
    private static final class FakeCommand implements SecurityCommand {
        boolean executeResult;
        boolean undoResult;
        int executions;
        int undos;
        FakeCommand(boolean executeResult, boolean undoResult) { this.executeResult = executeResult; this.undoResult = undoResult; }
        public boolean execute() { executions++; return executeResult; }
        public boolean undo() { undos++; return undoResult; }
        public String getDescription() { return "fake"; }
    }

    @Test void recordsOnlySuccessfulCommandsAndUndoesMostRecent() {
        CommandManager manager = new CommandManager();
        FakeCommand failed = new FakeCommand(false, true);
        FakeCommand first = new FakeCommand(true, true);
        FakeCommand second = new FakeCommand(true, true);
        assertFalse(manager.invoke(failed));
        assertTrue(manager.invoke(first));
        assertTrue(manager.invoke(second));
        assertTrue(manager.undoLast());
        assertEquals(0, first.undos);
        assertEquals(1, second.undos);
        assertTrue(manager.undoLast());
        assertEquals(1, first.undos);
        assertFalse(manager.undoLast());
    }

    @Test void validatesNullCommandAndBlockIpArguments() {
        assertThrows(IllegalArgumentException.class, () -> new CommandManager().invoke(null));
        assertThrows(IllegalArgumentException.class, () -> new BlockIpCommand(null));
        assertThrows(IllegalArgumentException.class, () -> new BlockIpCommand("999.1.1.1"));
        BlockIpCommand command = new BlockIpCommand("192.168.1.100");
        assertTrue(command.execute());
        assertTrue(command.undo());
        assertEquals("Block IP: 192.168.1.100", command.getDescription());
    }

    @Test void keepsFailedUndoOnHistorySoItCanBeRetried() {
        CommandManager manager = new CommandManager();
        FakeCommand command = new FakeCommand(true, false);
        assertTrue(manager.invoke(command));
        assertFalse(manager.undoLast());
        command.undoResult = true;
        assertTrue(manager.undoLast());
        assertEquals(2, command.undos);
        assertFalse(manager.undoLast());
    }
}

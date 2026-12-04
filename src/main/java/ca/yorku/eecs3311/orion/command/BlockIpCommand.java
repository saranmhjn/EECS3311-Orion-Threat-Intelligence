package ca.yorku.eecs3311.orion.command;

/**
 * Concrete command to block a malicious IP address.
 */
public class BlockIpCommand implements SecurityCommand {

    private static final java.util.regex.Pattern IPV4 = java.util.regex.Pattern.compile(
            "^(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$");
    
    private String ipAddress;

    /*@ public invariant ipAddress != null && ipAddress.length() > 0; @*/

    /*@
      @ requires ipAddress != null && ipAddress.length() > 0;
      @ ensures this.ipAddress == ipAddress;
      @*/
    public BlockIpCommand(String ipAddress) {
        if (ipAddress == null || !IPV4.matcher(ipAddress).matches()) {
            throw new IllegalArgumentException("A valid IPv4 address is required");
        }
        this.ipAddress = ipAddress;
    }

    @Override
    public boolean execute() {
        // In a live production environment, this would interface with OS firewalls.
        System.out.println("EXECUTED: Blocking IP Address -> " + ipAddress);
        return true;
    }

    @Override
    public boolean undo() {
        System.out.println("ROLLED BACK: Unblocking IP Address -> " + ipAddress);
        return true;
    }

    @Override
    public String getDescription() {
        return "Block IP: " + ipAddress;
    }
}

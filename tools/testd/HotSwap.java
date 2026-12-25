import com.sun.jdi.Bootstrap;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.AttachingConnector;
import com.sun.jdi.connect.Connector;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pushes recompiled classes into the warm test daemon over JDWP (docs/FAST_TEST_PROMPT.md).
 * Usage: HotSwap <port> <classesRoot>=<file.class> ...
 * Exit 0: swapped (or nothing loaded to swap). Exit 3: the JVM refused (a structural change): restart the daemon.
 * Exit 2: could not attach.
 */
public final class HotSwap {
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(args[0]);
        AttachingConnector socket = null;
        for (AttachingConnector c : Bootstrap.virtualMachineManager().attachingConnectors()) {
            if (c.name().equals("com.sun.jdi.SocketAttach")) socket = c;
        }
        Map<String, Connector.Argument> a = socket.defaultArguments();
        a.get("hostname").setValue("127.0.0.1");
        a.get("port").setValue(Integer.toString(port));
        a.get("timeout").setValue("3000");
        VirtualMachine vm;
        try {
            vm = socket.attach(a);
        } catch (Exception e) {
            System.out.println("hotswap: cannot attach: " + e.getMessage());
            System.exit(2);
            return;
        }
        int code = 0;
        try {
            Map<ReferenceType, byte[]> swap = new HashMap<>();
            int skipped = 0;
            for (int i = 1; i < args.length; i++) {
                String[] rootAndFile = args[i].split("=", 2);
                Path root = Path.of(rootAndFile[0]);
                Path file = Path.of(rootAndFile[1]);
                String rel = root.relativize(file).toString();
                String name = rel.substring(0, rel.length() - ".class".length()).replace('/', '.');
                List<ReferenceType> loaded = vm.classesByName(name);
                if (loaded.isEmpty()) { skipped++; continue; }
                byte[] bytes = Files.readAllBytes(file);
                for (ReferenceType t : loaded) swap.put(t, bytes);
            }
            if (!swap.isEmpty()) vm.redefineClasses(swap);
            System.out.println("hotswap: " + swap.size() + " class(es) swapped, " + skipped + " not loaded yet (read fresh)");
        } catch (Throwable t) {
            System.out.println("hotswap: refused (" + t.getClass().getSimpleName() + ": " + t.getMessage() + ")");
            code = 3;
        } finally {
            vm.dispose();
        }
        System.exit(code);
    }
}

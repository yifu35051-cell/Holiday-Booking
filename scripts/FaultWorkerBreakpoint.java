import com.sun.jdi.Bootstrap;
import com.sun.jdi.BooleanValue;
import com.sun.jdi.ObjectReference;
import com.sun.jdi.StringReference;
import com.sun.jdi.VMDisconnectedException;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.EventSet;
import com.sun.jdi.event.VMDisconnectEvent;
import com.sun.jdi.request.EventRequest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Pauses one payment event in the isolated backend until the PowerShell runner kills it. */
class FaultWorkerBreakpoint {
    private static final String DISPATCHER =
            "com.holidaybooking.backend.payment.infrastructure.SandboxEventDispatcher";

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(args[0]);
        int line = Integer.parseInt(args[1]);
        String phase = args[2];
        String trade = args[3];
        Path armedFile = Path.of(args[4]);
        Path hitFile = Path.of(args[5]);

        VirtualMachine vm = attach(port);
        try {
            var classes = vm.classesByName(DISPATCHER);
            if (classes.size() != 1) {
                throw new IllegalStateException("Expected one loaded worker class in the isolated backend");
            }
            var locations = classes.getFirst().locationsOfLine(line).stream()
                    .filter(location -> location.method().name().equals("dispatch"))
                    .toList();
            if (locations.size() != 1) {
                throw new IllegalStateException("No unique dispatch breakpoint at " + DISPATCHER + ":" + line);
            }
            var breakpoint = vm.eventRequestManager().createBreakpointRequest(locations.getFirst());
            // Authorization can return while this worker alone remains paused for inspection.
            breakpoint.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
            breakpoint.enable();
            publish(armedFile, List.of("phase=" + phase, "trade=" + trade, "line=" + line,
                    "armedUtc=" + Instant.now()));

            var thread = suspendTrade(vm, trade);
            var frame = thread.frame(0);
            var event = (ObjectReference) frame.getValue(frame.visibleVariableByName("event"));
            List<String> evidence = new ArrayList<>(List.of(
                    "phase=" + phase, "trade=" + trade, "hitUtc=" + Instant.now(),
                    "location=" + frame.location().declaringType().name() + ":" + frame.location().lineNumber(),
                    "thread=" + thread.name(), "workerSuspended=" + thread.isSuspended(),
                    "eventId=" + event.getValue(event.referenceType().fieldByName("id"))));
            if (phase.equals("B")) {
                var success = (BooleanValue) frame.getValue(frame.visibleVariableByName("success"));
                evidence.add("success=" + success.booleanValue());
            }
            for (var stackFrame : thread.frames()) {
                var location = stackFrame.location();
                evidence.add("  at " + location.declaringType().name() + "." + location.method().name()
                        + ":" + location.lineNumber());
            }
            publish(hitFile, evidence);
            awaitDisconnect(vm);
        } finally {
            try {
                vm.dispose();
            } catch (VMDisconnectedException ignored) {
                // The runner killed the isolated backend at the recorded breakpoint.
            }
        }
    }

    private static VirtualMachine attach(int port) throws Exception {
        var connector = Bootstrap.virtualMachineManager().attachingConnectors().stream()
                .filter(candidate -> candidate.name().equals("com.sun.jdi.SocketAttach"))
                .findFirst().orElseThrow();
        var args = connector.defaultArguments();
        args.get("hostname").setValue("127.0.0.1");
        args.get("port").setValue(Integer.toString(port));
        args.get("timeout").setValue("10000");
        return connector.attach(args);
    }

    private static com.sun.jdi.ThreadReference suspendTrade(VirtualMachine vm, String trade)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(65);
        while (System.nanoTime() < deadline) {
            EventSet events = vm.eventQueue().remove(1000);
            if (events == null) {
                continue;
            }
            for (var event : events) {
                if (event instanceof BreakpointEvent hit) {
                    var frame = hit.thread().frame(0);
                    var paymentEvent = (ObjectReference) frame.getValue(frame.visibleVariableByName("event"));
                    var outTradeNo = (StringReference) paymentEvent.getValue(
                            paymentEvent.referenceType().fieldByName("outTradeNo"));
                    if (outTradeNo.value().equals(trade)) {
                        return hit.thread();
                    }
                }
            }
            events.resume();
        }
        throw new IllegalStateException("No breakpoint hit for the selected trade before the deadline");
    }

    private static void awaitDisconnect(VirtualMachine vm) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
        try {
            while (System.nanoTime() < deadline) {
                EventSet events = vm.eventQueue().remove(1000);
                if (events != null && events.stream().anyMatch(VMDisconnectEvent.class::isInstance)) {
                    return;
                }
            }
        } catch (VMDisconnectedException ignored) {
            return;
        }
        throw new IllegalStateException("The isolated backend did not disconnect while the worker was suspended");
    }

    private static void publish(Path path, List<String> lines) throws Exception {
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        Files.write(temporary, lines);
        Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE);
    }
}

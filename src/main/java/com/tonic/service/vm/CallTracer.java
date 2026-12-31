package com.tonic.service.vm;

import com.tonic.service.vm.model.MethodCall;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.analysis.execution.vm.FrameView;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.parser.MethodEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import lombok.Getter;

/** Records the calls a run makes on its own thread, with their arguments, results and times. Calls library code makes to other library code are left out. */
public final class CallTracer implements RunListener
{

    private static final int ACC_NATIVE = 0x0100;
    private static final int MOST_CALLS = 10_000;
    private static final int LONGEST_ARRAY = 1_000;

    private final Predicate<String> ownClasses;
    @Getter
    private final List<MethodCall> calls = new ArrayList<>();
    private final List<Activation> open = new ArrayList<>();
    @Getter
    private boolean cut;
    private VmInstance machine;
    private ObjectInstance thread;

    /**
     * Creates a tracer for one run.
     *
     * @param ownClasses tells by internal name which classes are not library code
     */
    public CallTracer(Predicate<String> ownClasses)
    {
        this.ownClasses = ownClasses;
    }

    @Override
    public void onStart(VmInstance machine, MethodEntry method)
    {
        this.machine = machine;
        this.thread = machine.getVm().getCurrentThread();
    }

    @Override
    public void onEnter(MethodEntry method, int depth)
    {
        if (!isWatched(method))
        {
            return;
        }
        boolean own = ownClasses.test(method.getOwnerName());
        Activation caller = open.isEmpty() ? null : open.get(open.size() - 1);
        boolean wanted = own || caller == null || caller.own;
        cut |= wanted && calls.size() == MOST_CALLS;
        open.add(new Activation(own, wanted && !cut ? record(method) : null));
    }

    private MethodCall record(MethodEntry method)
    {
        int nesting = (int) open.stream().filter(activation -> activation.call != null).count();
        MethodCall call = new MethodCall(method.getOwnerName(), method.getName(), method.getDesc(), argumentsOf(machine.getVm().getCallStack().get(0)), VmSupport.isStatic(method), nesting);
        calls.add(call);
        return call;
    }

    private Object[] argumentsOf(FrameView frame)
    {
        List<String> types = DescriptorParser.parameterDescriptors(frame.getMethod().getDesc());
        Object[] arguments = new Object[types.size()];
        int slot = VmSupport.isStatic(frame.getMethod()) ? 0 : 1;
        for (int i = 0; i < arguments.length; i++)
        {
            String type = types.get(i);
            arguments[i] = machine.getConverter().toHost(frame.getLocal(slot, type), LONGEST_ARRAY);
            slot += type.equals("J") || type.equals("D") ? 2 : 1;
        }
        return arguments;
    }

    @Override
    public void onExit(MethodEntry method, int depth, Object value)
    {
        MethodCall call = isWatched(method) ? close() : null;
        if (call != null)
        {
            call.setReturnValue(machine.getConverter().toHost(value, LONGEST_ARRAY));
        }
    }

    @Override
    public void onUnwind(MethodEntry method, int depth, ObjectInstance exception)
    {
        MethodCall call = isWatched(method) ? close() : null;
        if (call != null)
        {
            call.setExceptional(true);
            call.setThrownClass(exception.getClassName());
        }
    }

    @Override
    public void onEnd(VmRun run)
    {
        while (!open.isEmpty())
        {
            MethodCall call = close();
            if (call != null)
            {
                call.setExceptional(true);
            }
        }
    }

    private boolean isWatched(MethodEntry method)
    {
        return (method.getAccess() & ACC_NATIVE) == 0 && machine.getVm().getCurrentThread() == thread;
    }

    private MethodCall close()
    {
        MethodCall call = open.remove(open.size() - 1).call;
        if (call != null)
        {
            call.setEndTimeNanos(System.nanoTime());
        }
        return call;
    }

    /** A method that runs, with its record if it has one. */
    private static final class Activation
    {

        private final boolean own;
        private final MethodCall call;

        Activation(boolean own, MethodCall call)
        {
            this.own = own;
            this.call = call;
        }
    }
}

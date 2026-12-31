package com.tonic.plugin.context;

import com.tonic.live.Deadlocks;
import com.tonic.live.LiveSession;
import com.tonic.live.protocol.CodeResult;
import com.tonic.live.protocol.ContentionEdge;
import com.tonic.live.protocol.FieldPage;
import com.tonic.live.protocol.InstancePage;
import com.tonic.live.protocol.LiveField;
import com.tonic.live.protocol.LiveInstance;
import com.tonic.live.protocol.MetricsSnapshot;
import com.tonic.live.protocol.ThreadStack;
import com.tonic.live.value.TypeNames;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MemberName;
import com.tonic.model.Renames;
import com.tonic.plugin.api.LiveApi;
import com.tonic.service.live.LiveNames;
import com.tonic.service.live.LiveProject;
import com.tonic.service.live.SnippetRunner;
import com.tonic.service.recording.JfrRecording;
import com.tonic.service.debug.ObjectReach;
import com.tonic.service.live.LiveAttachService;
import com.tonic.util.Failures;
import com.tonic.yabr.type.ClassNameMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/** The LiveApi over the attached JVM, looked up on every call so attach and detach show at once. Classes and members have the names they have in the project. */
public class LiveApiImpl implements LiveApi
{

    private static final int MAX_INSTANCES = 100_000;
    private static final int MAX_VISITED = 10_000_000;
    private static final int MAX_ELEMENTS = 100;

    private Found lastFound;

    @Override
    public boolean isAttached()
    {
        return LiveAttachService.getInstance().isAttached();
    }

    @Override
    public String attachInfo()
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        return live == null ? "not attached" : "attached to pid " + live.getSession().getPid();
    }

    private static LiveProject live()
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        if (live == null)
        {
            throw new IllegalStateException("Not attached to a live JVM.");
        }
        return live;
    }

    private static <T> T ask(Callable<T> request)
    {
        try
        {
            return request.call();
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e.getMessage(), e);
        }
        catch (RuntimeException e)
        {
            throw e;
        }
        catch (Exception e)
        {
            throw new IllegalStateException(Failures.describe(e), e);
        }
    }

    @Override
    public Metrics metrics()
    {
        MetricsSnapshot now = ask(live().getSession()::getMetrics);
        List<Gc> collectors = now.getGcStats().stream().map(gc -> new Gc(gc.getName(), gc.getCollectionCount(), gc.getCollectionTimeMs())).collect(Collectors.toList());
        List<Pool> pools = now.getMemoryPools().stream().map(pool -> new Pool(pool.getName(), pool.getUsed(), pool.getMax())).collect(Collectors.toList());
        return new Metrics(now.getUptimeMs(), now.getHeapUsed(), now.getHeapMax(), now.getNonHeapUsed(), now.getNonHeapMax(), now.getProcessCpuLoad(), now.getSystemCpuLoad(), now.getAvailableProcessors(), now.getThreadCount(), now.getDaemonThreadCount(), now.getPeakThreadCount(), now.getLoadedClassCount(), now.getTotalLoadedClassCount(), collectors, pools);
    }

    @Override
    public List<ThreadDump> threads(int maxDepth)
    {
        LiveProject live = live();
        List<ThreadStack> stacks = ask(() -> live.getSession().getThreadStacks(maxDepth));
        return stacks.stream().map(stack -> new ThreadDump(stack.getId(), stack.getName(), stack.getStateEnum().name(), framesOf(stack, live))).collect(Collectors.toList());
    }

    private static List<Frame> framesOf(ThreadStack stack, LiveProject live)
    {
        Renames toProject = live.getNames().toProject();
        return stack.getFrames().stream().map(frame -> new Frame(toProject.classAfter(frame.getDeclaringClass()), live.getNames().methodInProject(frame.getDeclaringClass(), frame.getMethod()), frame.getFile(), frame.getLine())).collect(Collectors.toList());
    }

    @Override
    public List<Deadlock> deadlocks()
    {
        List<ContentionEdge> waiting = ask(live().getSession()::getContention);
        return Deadlocks.find(waiting).stream().map(cycle -> new Deadlock(cycle.stream().map(edge -> edge.getThreadName() + " waits on " + edge.getMonitorClass() + " held by " + edge.getOwnerThreadName()).collect(Collectors.toList()))).collect(Collectors.toList());
    }

    @Override
    public List<StaticField> statics(String className)
    {
        LiveProject live = live();
        Renames toProject = live.getNames().toProject();
        String classInJvm = classInJvm(live, className);
        return ask(() -> live.getSession().getStatics(classInJvm)).stream().map(field ->
        {
            MemberName inProject = toProject.memberAfter(new MemberName(classInJvm, field.getName(), field.getTypeDesc()));
            return new StaticField(inProject.getName(), inProject.getDescriptor(), live.getNames().valueInProject(field.getValue()));
        }).collect(Collectors.toList());
    }

    private static String classInJvm(LiveProject live, String className)
    {
        return live.getNames().toJvm().classAfter(className.replace('.', '/'));
    }

    @Override
    public String jfr(int seconds, int categoryMask)
    {
        LiveProject live = live();
        LiveSession session = live.getSession();
        if (!session.supportsJfr())
        {
            return "JFR is not available on the target JVM.";
        }
        int recorded = Math.max(1, Math.min(30, seconds));
        return ask(() ->
        {
            session.startRecording("profile", categoryMask, 0);
            try
            {
                TimeUnit.SECONDS.sleep(recorded);
            }
            catch (InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }
            Path recording = Path.of(session.stopRecording());
            try
            {
                return JfrSummary.describe(JfrRecording.read(recording.toFile(), live.getNames().toProject()));
            }
            finally
            {
                Files.deleteIfExists(recording);
            }
        });
    }

    @Override
    public synchronized Instances instances(String className, int offset, int limit, boolean refresh)
    {
        LiveProject live = live();
        String classInJvm = classInJvm(live, className);
        if (refresh || lastFound == null || lastFound.live != live || !lastFound.classInJvm.equals(classInJvm))
        {
            InstancePage found = ask(() -> ObjectReach.listInstances(live.getSession(), classInJvm, false, MAX_INSTANCES, MAX_VISITED));
            lastFound = new Found(live, classInJvm, found);
        }
        List<LiveInstance> instances = lastFound.page.getInstances();
        List<InstanceRef> page = instances.stream().skip(Math.max(0, offset)).limit(Math.max(0, limit)).map(instance -> new InstanceRef(hex(instance.getHandleId()), live.getNames().valueInProject(instance.getLabel()))).collect(Collectors.toList());
        return new Instances(className.replace('.', '/'), instances.size(), lastFound.page.getEnd().getNote(), page);
    }

    @Override
    public InstanceInfo instance(String id)
    {
        LiveProject live = live();
        long handle = parseHex(id);
        FieldPage page = ask(() -> live.getSession().instanceFields(handle, 0, MAX_ELEMENTS));
        String type = ClassNameMapper.mapDescriptor(page.getTypeDesc(), live.getNames().toProject()::classAfter);
        String className = type.startsWith("L") ? type.substring(1, type.length() - 1) : TypeNames.simple(type).replace("[]", "[" + page.getTotal() + "]");
        return new InstanceInfo(hex(handle), className, page.getFields().stream().map(field -> describe(field, live.getNames())).collect(Collectors.toList()));
    }

    private static Field describe(LiveField field, LiveNames names)
    {
        MemberName inProject = names.toProject().memberAfter(new MemberName(field.getDeclaringClass().replace('.', '/'), field.getName(), field.getTypeDesc()));
        return new Field(inProject.getName(), TypeNames.simple(inProject.getDescriptor()), names.valueInProject(field.getDisplay()), field.isReference() ? hex(field.getRefHandleId()) : null);
    }

    private static String hex(long id)
    {
        return "0x" + Long.toHexString(id);
    }

    private static long parseHex(String id)
    {
        String digits = id.trim();
        try
        {
            return Long.parseUnsignedLong(digits.regionMatches(true, 0, "0x", 0, 2) ? digits.substring(2) : digits, 16);
        }
        catch (NumberFormatException e)
        {
            throw new IllegalArgumentException("Not a valid instance id: " + id);
        }
    }

    @Override
    public EvalResult eval(String code, String contextClass)
    {
        LiveProject live = live();
        try
        {
            CodeResult result = new SnippetRunner(live).run(code, contextClass == null || contextClass.isBlank() ? firstClass(live) : contextClass.replace('.', '/')).await();
            return new EvalResult(result.isSuccess(), result.describe());
        }
        catch (IOException | IllegalArgumentException e)
        {
            return new EvalResult(false, Failures.describe(e));
        }
    }

    private static String firstClass(LiveProject live)
    {
        return live.getProject().getUserClassNames().stream().sorted().findFirst().orElseThrow(() -> new IllegalArgumentException("The project has no class whose class loader could run the code"));
    }

    @Override
    public String setStatic(String className, String field, boolean setNull, String value)
    {
        LiveProject live = live();
        String text = setNull ? "null" : value;
        ClassEntryModel owner = live.getProject().getClass(className.replace('.', '/'));
        FieldEntryModel known = owner == null ? null : owner.getFields().stream().filter(each -> each.getName().equals(field)).findFirst().orElse(null);
        if (known == null)
        {
            return ask(() -> live.getSession().setStatic(classInJvm(live, className), field, "", text));
        }
        MemberName inJvm = live.getNames().toJvm().memberAfter(new MemberName(owner.getClassName(), field, known.getDescriptor()));
        return ask(() -> live.getSession().setStatic(inJvm.getOwner(), inJvm.getName(), inJvm.getDescriptor(), text));
    }

    @Override
    public String invokeStatic(String className, String method, String descriptor, List<String> args)
    {
        LiveProject live = live();
        MemberName inJvm = live.getNames().toJvm().memberAfter(new MemberName(className.replace('.', '/'), method, descriptor));
        return ask(() -> live.getSession().invokeStatic(inJvm.getOwner(), inJvm.getName(), inJvm.getDescriptor(), args != null ? args : List.of()).await()).describe();
    }

    @Override
    public void redefineClass(String className)
    {
        LiveProject live = live();
        ClassEntryModel entry = live.getProject().getClass(className.replace('.', '/'));
        if (entry == null)
        {
            throw new IllegalArgumentException("Class not in the loaded project: " + className);
        }
        ask(() -> live.redefine(List.of(entry.getClassFile()), Map.of()));
    }

    /** The instances that were listed last, for paging through them. */
    private static final class Found
    {
        private final LiveProject live;
        private final String classInJvm;
        private final InstancePage page;

        private Found(LiveProject live, String classInJvm, InstancePage page)
        {
            this.live = live;
            this.classInJvm = classInJvm;
            this.page = page;
        }
    }
}

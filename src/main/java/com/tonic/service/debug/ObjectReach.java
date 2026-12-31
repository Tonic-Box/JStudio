package com.tonic.service.debug;

import com.tonic.live.LiveSession;
import com.tonic.live.debug.ObjectParking;
import com.tonic.live.protocol.InstancePage;
import com.tonic.live.protocol.ScanPage;
import com.tonic.live.protocol.ScanQuery;

import java.io.IOException;
import java.util.function.ToIntFunction;

/** Finds objects in an attached JVM. With the debugger connected to it as well all of them are found, otherwise those the agent can walk to. */
public final class ObjectReach
{
    private static final String BOX_CLASS = "com.tonic.live.agent.DropBox";
    private static final String BOX_FIELD = "BOX";
    private static final int MOST_PARKED = 200_000;

    private ObjectReach()
    {
    }

    /**
     * Lists live instances of a class; blocks, so call it off the event thread.
     *
     * @param session the connection to the attached JVM
     * @param className the internal name of the class
     * @param withSubclasses whether instances of subclasses count
     * @param most the most instances to return
     * @param mostVisited the most objects the agent may look at
     * @return the instances found
     * @throws IOException if the connection fails
     */
    public static InstancePage listInstances(LiveSession session, String className, boolean withSubclasses, int most, int mostVisited) throws IOException
    {
        boolean parked = park(parking -> parking.parkInstances(BOX_CLASS, BOX_FIELD, className.replace('/', '.'), withSubclasses, most));
        return session.listInstances(className, withSubclasses, most, mostVisited, parked);
    }

    /**
     * Runs a first scan for a value; blocks, so call it off the event thread.
     *
     * @param session the connection to the attached JVM
     * @param query what to look for
     * @param scopeClass the name of a class whose instances alone are looked into, or blank to add the objects on the stacks of the threads
     * @return the first page of matches
     * @throws IOException if the agent refuses the scan or the connection fails
     */
    public static ScanPage scanFirst(LiveSession session, ScanQuery.ScanQueryBuilder query, String scopeClass) throws IOException
    {
        boolean scoped = !scopeClass.isBlank();
        boolean parked = park(parking -> scoped ? parking.parkInstances(BOX_CLASS, BOX_FIELD, scopeClass.trim().replace('/', '.'), false, MOST_PARKED) : parking.parkStackRoots(BOX_CLASS, BOX_FIELD, MOST_PARKED));
        return session.scanFirst(query.fromDropbox(parked).dropboxOnly(scoped && parked).build());
    }

    private static boolean park(ToIntFunction<ObjectParking> parking)
    {
        return DebugService.getInstance().getJvms().stream().anyMatch(jvm -> parking.applyAsInt(jvm.getObjectParking()) != ObjectParking.UNAVAILABLE);
    }
}

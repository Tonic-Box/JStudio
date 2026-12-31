package com.tonic.live.agent;

import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;

/** Carries out one kind of request; what it throws becomes the reply. */
@FunctionalInterface
interface RequestHandler
{

    void handle(WireReader request, WireWriter reply) throws Exception;
}

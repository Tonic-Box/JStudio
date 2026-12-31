package com.tonic.live.debug;

import com.sun.jdi.Bootstrap;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.AttachingConnector;
import com.sun.jdi.connect.Connector;
import com.sun.jdi.connect.IllegalConnectorArgumentsException;
import com.sun.jdi.connect.ListeningConnector;

import java.io.Closeable;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Connections between a debugger and JVMs over sockets. */
public final class DebugConnector
{
    private static final String LOOPBACK = "127.0.0.1";

    private DebugConnector()
    {
    }

    /**
     * Connects to a JVM that waits for a debugger.
     *
     * @param host the host it runs on
     * @param port the port it listens on
     * @return the JVM
     * @throws IOException if no JVM answers there
     */
    public static VirtualMachine attach(String host, int port) throws IOException
    {
        AttachingConnector connector = named("com.sun.jdi.SocketAttach", Bootstrap.virtualMachineManager().attachingConnectors());
        Map<String, Connector.Argument> arguments = connector.defaultArguments();
        arguments.get("hostname").setValue(host);
        arguments.get("port").setValue(Integer.toString(port));
        try
        {
            return connector.attach(arguments);
        }
        catch (IllegalConnectorArgumentsException e)
        {
            throw new IOException(host + ":" + port + " is not an address", e);
        }
    }

    /**
     * Opens a port of this computer for one JVM that connects to its debugger when it starts.
     *
     * @return the open port
     * @throws IOException if no port can be opened
     */
    public static Listening listen() throws IOException
    {
        ListeningConnector connector = named("com.sun.jdi.SocketListen", Bootstrap.virtualMachineManager().listeningConnectors());
        Map<String, Connector.Argument> arguments = connector.defaultArguments();
        arguments.get("localAddress").setValue(LOOPBACK);
        arguments.get("port").setValue("0");
        try
        {
            String address = connector.startListening(arguments);
            return new Listening(connector, arguments, LOOPBACK + address.substring(address.lastIndexOf(':')));
        }
        catch (IllegalConnectorArgumentsException e)
        {
            throw new IOException("No port can be opened for the debugger", e);
        }
    }

    private static <T extends Connector> T named(String name, List<T> connectors) throws IOException
    {
        return connectors.stream().filter(connector -> connector.name().equals(name)).findFirst().orElseThrow(() -> new IOException("This Java has no debugger connection over sockets"));
    }

    /** A port that waits for a JVM. */
    public static final class Listening implements Closeable
    {
        private final ListeningConnector connector;
        private final Map<String, Connector.Argument> arguments;
        private final String address;
        private boolean closed;

        private Listening(ListeningConnector connector, Map<String, Connector.Argument> arguments, String address)
        {
            this.connector = connector;
            this.arguments = arguments;
            this.address = address;
        }

        /**
         * Gives the option that makes a JVM connect here before it runs anything. The JVM waits until the debugger lets it go on.
         *
         * @return the option for its command line
         */
        public String getVmOption()
        {
            return "-agentlib:jdwp=transport=dt_socket,server=n,suspend=y,address=" + address;
        }

        /**
         * Waits for the JVM.
         *
         * @param seconds how long to wait
         * @return the JVM, which has not run anything yet
         * @throws IOException if none connects in time or the port is closed
         */
        public VirtualMachine accept(int seconds) throws IOException
        {
            arguments.get("timeout").setValue(Long.toString(seconds * 1000L));
            try
            {
                return connector.accept(arguments);
            }
            catch (IllegalConnectorArgumentsException e)
            {
                throw new IOException("The port for the debugger is closed", e);
            }
        }

        @Override
        public synchronized void close() throws IOException
        {
            if (closed)
            {
                return;
            }
            closed = true;
            try
            {
                connector.stopListening(arguments);
            }
            catch (IllegalConnectorArgumentsException e)
            {
                throw new IOException("The port for the debugger was not open", e);
            }
        }
    }
}

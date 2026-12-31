package com.tonic.service.debug;

import com.tonic.model.CodePlace;
import com.tonic.yabr.parser.MethodEntry;

import java.util.Collection;
import java.util.List;

/** A program that runs under the debugger, with the names it was started with. One thread moves it and reads from it; pausing, closing and setting breakpoints may come from any thread. */
public interface DebugTarget extends AutoCloseable
{
    /** How far the program goes before it stops again. */
    enum Move
    {
        /** Until a breakpoint, a pause or the end. */
        RUN,
        /** One instruction, into whatever it calls. */
        INSTRUCTION,
        /** One instruction, into the methods of the project it calls. */
        INTO,
        /** One instruction; what it calls runs to its end. */
        OVER,
        /** Until the method has returned. */
        OUT
    }

    /**
     * Says what is debugged.
     *
     * @return a short name for the window
     */
    String getTitle();

    /**
     * Says what closing does to the program.
     *
     * @return true if it ends, false if it goes on without the debugger
     */
    boolean endsWhenClosed();

    /**
     * Lets the program run and waits until it stops. The first call starts it.
     *
     * @param move how far to go
     * @return why it stopped
     * @throws InterruptedException if the waiting thread is interrupted
     */
    DebugStop go(Move move) throws InterruptedException;

    /**
     * Asks to be told when the program ends while it is stopped.
     *
     * @param action what to do then
     */
    default void whenEnded(Runnable action)
    {
    }

    /** Makes a running program stop soon. */
    void pause();

    @Override
    void close();

    /**
     * Sets where the program stops.
     *
     * @param places the instructions, which replace the present ones
     */
    void setBreakpoints(Collection<CodePlace> places);

    /** Tells the debugger that something else replaced code of the program, which can make the program forget where to stop. */
    default void codeReplaced()
    {
    }

    /**
     * Chooses what a breakpoint stops in a program with several threads.
     *
     * @param all true to stop every thread, false for only the one that reached it
     */
    default void setSuspendAll(boolean all)
    {
    }

    /**
     * Lists the threads that stand still.
     *
     * @return the threads, the one that stopped first
     */
    List<DebugThread> getThreads();

    /**
     * Chooses the thread to show and to step.
     *
     * @param id the id of a thread that stands still
     */
    void select(long id);

    /**
     * Reads the call stack of the chosen thread.
     *
     * @return the instruction each activation is at, the innermost first
     */
    List<CodePlace> getCallStack();

    /**
     * Finds the code an activation runs.
     *
     * @param frame its position on the call stack, 0 for the innermost
     * @return the method, or null when its code is not known
     */
    MethodEntry getMethod(int frame);

    /**
     * Gives the bytecode an activation runs, which can be older than that of the project.
     *
     * @param frame its position on the call stack, 0 for the innermost
     * @return the bytecode, or an empty array when it is not known
     */
    byte[] getCode(int frame);

    /**
     * Reads the variables of an activation.
     *
     * @param frame its position on the call stack, 0 for the innermost
     * @return the variables, starting with the object the method was called on
     */
    List<Variable> getVariables(int frame);

    /**
     * Tells whether the values an instruction works with can be shown.
     *
     * @return true if the program has an operand stack the debugger can read
     */
    boolean hasOperandStack();

    /**
     * Reads the operand stack of an activation.
     *
     * @param frame its position on the call stack, 0 for the innermost
     * @return the values, the top of the stack first
     */
    List<Variable> getOperandStack(int frame);

    /**
     * Reads what the program printed, where the debugger is the one that catches it.
     *
     * @return the text so far, or null when it goes somewhere else
     */
    String getOutput();
}

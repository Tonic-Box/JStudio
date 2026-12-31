package com.tonic.script.run;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** How the run of a script ended. */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ScriptOutcome
{

    private final Ending ending;
    private final int changes;
    private final int changedClasses;
    private final int refusals;
    private final String failure;

    /** The ways a run can end. */
    public enum Ending
    {
        FINISHED, FAILED, STOPPED
    }

    /**
     * Gives the outcome of a run that came to its end.
     *
     * @param changes how many changes the handlers made
     * @param changedClasses how many classes they are in
     * @param refusals how many methods could not be read, or not be changed as the handlers wanted
     * @return the outcome
     */
    static ScriptOutcome finished(int changes, int changedClasses, int refusals)
    {
        return new ScriptOutcome(Ending.FINISHED, changes, changedClasses, refusals, null);
    }

    /**
     * Gives the outcome of a run that failed.
     *
     * @param failure why, for the user
     * @return the outcome
     */
    static ScriptOutcome failed(String failure)
    {
        return new ScriptOutcome(Ending.FAILED, 0, 0, 0, failure);
    }

    /**
     * Gives the outcome of a run that was asked to stop.
     *
     * @return the outcome
     */
    static ScriptOutcome stopped()
    {
        return new ScriptOutcome(Ending.STOPPED, 0, 0, 0, null);
    }

    @Override
    public String toString()
    {
        switch (ending)
        {
            case FAILED:
                return "Failed, nothing was changed";
            case STOPPED:
                return "Stopped, nothing was changed";
            default:
                String refused = refusals == 0 ? "" : ", " + count(refusals, "method") + " left out, see the warnings";
                return changes == 0 ? "Done, no changes" + refused : "Done, " + count(changes, "change") + " in " + (changedClasses == 1 ? "1 class" : changedClasses + " classes") + refused;
        }
    }

    private static String count(int number, String noun)
    {
        return number + " " + noun + (number == 1 ? "" : "s");
    }
}

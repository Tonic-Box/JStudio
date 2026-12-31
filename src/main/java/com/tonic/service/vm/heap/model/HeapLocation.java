package com.tonic.service.vm.heap.model;

import com.tonic.util.DescriptorParser;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Where in the program something happened to the heap: the running methods, the innermost first. */
@Getter
@AllArgsConstructor
public final class HeapLocation
{

    private final List<Frame> frames;

    /** @return the method that did it, as Class.method */
    public String getMethod()
    {
        Frame frame = frames.get(0);
        return DescriptorParser.extractSimpleName(frame.className) + "." + frame.methodName;
    }

    /** One running method and where in it control was. */
    @Getter
    @AllArgsConstructor
    public static final class Frame
    {

        private final String className;
        private final String methodName;
        private final String descriptor;
        private final int offset;
        private final int line;

        @Override
        public String toString()
        {
            return className.replace('/', '.') + "." + methodName + "(" + DescriptorParser.formatMethodParams(descriptor) + ") offset " + offset + (line > 0 ? ", line " + line : "");
        }
    }
}

package com.tonic.ui.editor.source;

import com.tonic.model.ClassSource;
import com.tonic.model.LineSpan;
import com.tonic.model.MemberLines;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SourceAssemblerTest
{

    private static final String SOURCE = String.join("\n", "package x;", "public class C {", "  void foo() {", "    a();", "  }", "", "  int bar() {", "    return b;", "  }", "}");

    private static final ClassSource WRITTEN = new ClassSource(SOURCE, new MemberLines(Map.of(), Map.of("foo()V", new LineSpan(3, 5), "bar()I", new LineSpan(7, 9)), Map.of(), null, Map.of()));

    @Test
    void splicesShellAndBodiesKeepingGapsAndFooter()
    {
        Map<String, String> bodies = new HashMap<>();
        bodies.put("foo()V", "  void foo() {\n    doThing();\n  }");
        bodies.put("bar()I", "  int bar() {\n    return cachedSize;\n  }");

        String out = SourceAssembler.assemble(WRITTEN, "package x;\npublic class C {", bodies);

        assertTrue(out.contains("doThing();"), out);
        assertTrue(out.contains("return cachedSize;"), out);
        assertTrue(out.contains("package x;"));
        assertFalse(out.contains("a();"));
        assertFalse(out.contains("return b;"));
        assertTrue(out.endsWith("}"));
        assertTrue(out.contains("  }\n\n  int bar()"), out);
    }

    @Test
    void missingBodyKeepsOriginalSlice()
    {
        Map<String, String> bodies = new HashMap<>();
        bodies.put("foo()V", "  void foo() {\n    doThing();\n  }");

        String out = SourceAssembler.assemble(WRITTEN, "package x;\npublic class C {", bodies);

        assertTrue(out.contains("doThing();"));
        assertTrue(out.contains("return b;"), out);
    }

    @Test
    void headerAndMethodSlices()
    {
        assertEquals("package x;\npublic class C {", SourceAssembler.headerSource(WRITTEN));
        assertEquals("  void foo() {\n    a();\n  }", SourceAssembler.methodSource(WRITTEN, "foo", "()V"));
        assertNull(SourceAssembler.methodSource(WRITTEN, "nope", "()V"));
    }
}

package com.tonic.deobfuscation.detection;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tonic.deobfuscation.model.SuspiciousString;
import com.tonic.yabr.parser.ClassFile;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("strings that look encrypted")
class EncryptedStringDetectorTest
{

    private static String changed(IntUnaryOperator change)
    {
        return "another password".chars().map(change).mapToObj(character -> String.valueOf((char) character)).collect(Collectors.joining());
    }

    @Test
    @DisplayName("are told from texts in any language")
    void tellsScrambledTextsFromOthers() throws IOException
    {
        Set<String> scrambled = Set.of(changed(letter -> letter ^ 0x91), changed(letter -> letter ^ 0x11), changed(letter -> letter * 197 & 0x7FFF), "bG9naW4gZmFpbGVk");
        List<String> texts = List.of("Cannot open file", "\u00dcberpr\u00fcfen", "\u041e\u0448\u0438\u0431\u043a\u0430 \u0441\u0435\u0442\u0438", "\u65e0\u6cd5\u6253\u5f00\u6587\u4ef6", "\u30d5\u30a1\u30a4\u30eb\u3092\u958b\u3051\u307e\u305b\u3093 (OK)");
        ClassFile holder = new ClassFile("a/Texts", 1);
        scrambled.forEach(holder.getConstPool()::findOrAddString);
        texts.forEach(holder.getConstPool()::findOrAddString);

        assertEquals(scrambled, new EncryptedStringDetector().scan(holder).stream().map(SuspiciousString::getValue).collect(Collectors.toSet()));
    }
}

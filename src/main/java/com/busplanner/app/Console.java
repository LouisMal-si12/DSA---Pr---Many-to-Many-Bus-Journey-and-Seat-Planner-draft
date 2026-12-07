package com.busplanner.app;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/** Ép console in UTF-8 để tiếng Việt không bị lỗi font trên mọi hệ điều hành. */
public final class Console {
    private Console() {}

    public static void useUtf8() {
        System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
    }
}

/*
    Copyright 2026 Joacim Breiler

    This file is part of Universal Gcode Sender (UGS).

    UGS is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    UGS is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with UGS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.willwinder.universalgcodesender.fx.service;

import javafx.application.Platform;
import org.apache.commons.lang3.SystemUtils;

import java.io.File;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BOOLEAN;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Opens files that are double-clicked in Finder or dropped on the dock icon. macOS sends these as an
 * event to the application instead of as a program argument.
 * <p>
 * JavaFX has no API for this, it only forwards the event to AWT as a notification. When the
 * application is started by opening a file that happens before AWT is loaded, so a handler registered
 * with {@link java.awt.Desktop} would never be told about it. Instead we listen for the same
 * notification, starting before JavaFX is launched.
 *
 * @author Joacim Breiler
 */
public final class MacOpenFileHandler {
    private static final Logger LOGGER = Logger.getLogger(MacOpenFileHandler.class.getName());

    /**
     * The notification sent by application:openURLs: in GlassApplication.m in JavaFX
     */
    private static final String NOTIFICATION_NAME = "AWTEmbeddedEvent";
    private static final String OBSERVER_CLASS_NAME = "UgsOpenFileObserver";

    private static Consumer<File> fileOpener;
    private static File pendingFile;

    private MacOpenFileHandler() {
    }

    /**
     * Starts to listen for files to open, does nothing on other platforms than macOS. Must be called
     * before JavaFX is launched to get the file that the application was started with.
     */
    public static void register() {
        if (!SystemUtils.IS_OS_MAC) {
            return;
        }

        try {
            ObjectiveC.addObserver();
        } catch (Throwable e) {
            LOGGER.log(Level.WARNING, "Could not register for open file events", e);
        }
    }

    /**
     * Sets what to do with the files. If a file has already been received it is opened directly.
     *
     * @param opener called on the JavaFX application thread with the file to open
     */
    public static synchronized void setFileOpener(Consumer<File> opener) {
        fileOpener = opener;
        if (opener != null && pendingFile != null) {
            openLater(pendingFile);
            pendingFile = null;
        }
    }

    static synchronized void onOpenUrl(String url) {
        toFile(url).ifPresent(file -> {
            LOGGER.info(() -> "Opening file requested by the system: " + file);
            if (fileOpener == null) {
                pendingFile = file;
            } else {
                openLater(file);
            }
        });
    }

    private static void openLater(File file) {
        Consumer<File> opener = fileOpener;
        Platform.runLater(() -> opener.accept(file));
    }

    static Optional<File> toFile(String url) {
        try {
            URI uri = URI.create(url);
            return "file".equalsIgnoreCase(uri.getScheme()) ? Optional.of(Path.of(uri).toFile()) : Optional.empty();
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Could not open " + url, e);
            return Optional.empty();
        }
    }

    /**
     * Called from native code, an exception thrown from here would terminate the JVM
     */
    private static void onNotification(MemorySegment self, MemorySegment selector, MemorySegment notification) {
        try {
            MemorySegment userInfo = ObjectiveC.send(notification, "userInfo");
            MemorySegment url = ObjectiveC.send(userInfo, "objectForKey:", ObjectiveC.string("url"));
            MemorySegment characters = ObjectiveC.send(url, "UTF8String");
            if (characters.address() != 0) {
                onOpenUrl(characters.reinterpret(Long.MAX_VALUE).getString(0));
            }
        } catch (Throwable e) {
            LOGGER.log(Level.WARNING, "Could not handle the open file event", e);
        }
    }

    /**
     * The parts of the Objective-C runtime needed to observe a notification
     */
    private static final class ObjectiveC {
        private static final Linker LINKER = Linker.nativeLinker();
        private static final Arena ARENA = Arena.global();
        private static final SymbolLookup RUNTIME = SymbolLookup.libraryLookup("/usr/lib/libobjc.A.dylib", ARENA);

        private static void addObserver() throws Throwable {
            // Makes the foundation classes available
            SymbolLookup.libraryLookup("/System/Library/Frameworks/Foundation.framework/Foundation", ARENA);

            MemorySegment callback = LINKER.upcallStub(
                    MethodHandles.lookup().findStatic(MacOpenFileHandler.class, "onNotification",
                            MethodType.methodType(void.class, MemorySegment.class, MemorySegment.class, MemorySegment.class)),
                    FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS), ARENA);

            MemorySegment observerClass = (MemorySegment) function("objc_allocateClassPair", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, JAVA_LONG))
                    .invokeExact(classNamed("NSObject"), ARENA.allocateFrom(OBSERVER_CLASS_NAME), 0L);
            if (observerClass.address() == 0) {
                throw new IllegalStateException("The observer is already registered");
            }

            MemorySegment selector = selector("onNotification:");
            boolean added = (boolean) function("class_addMethod", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS, ADDRESS, ADDRESS))
                    .invokeExact(observerClass, selector, callback, ARENA.allocateFrom("v@:@"));
            if (!added) {
                throw new IllegalStateException("Could not add the callback to the observer");
            }
            function("objc_registerClassPair", FunctionDescriptor.ofVoid(ADDRESS)).invokeExact(observerClass);

            // The observer is never released, it is used for as long as the application is running
            MemorySegment observer = send(observerClass, "new");
            MemorySegment center = send(classNamed("NSNotificationCenter"), "defaultCenter");
            function("objc_msgSend", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS))
                    .invokeExact(center, selector("addObserver:selector:name:object:"), observer, selector, string(NOTIFICATION_NAME), MemorySegment.NULL);
        }

        private static MemorySegment send(MemorySegment receiver, String selector) throws Throwable {
            return (MemorySegment) function("objc_msgSend", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS))
                    .invokeExact(receiver, selector(selector));
        }

        private static MemorySegment send(MemorySegment receiver, String selector, MemorySegment argument) throws Throwable {
            return (MemorySegment) function("objc_msgSend", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, ADDRESS))
                    .invokeExact(receiver, selector(selector), argument);
        }

        private static MemorySegment string(String value) throws Throwable {
            try (Arena arena = Arena.ofConfined()) {
                return send(classNamed("NSString"), "stringWithUTF8String:", arena.allocateFrom(value));
            }
        }

        private static MemorySegment classNamed(String name) throws Throwable {
            try (Arena arena = Arena.ofConfined()) {
                return (MemorySegment) function("objc_getClass", FunctionDescriptor.of(ADDRESS, ADDRESS))
                        .invokeExact(arena.allocateFrom(name));
            }
        }

        private static MemorySegment selector(String name) throws Throwable {
            try (Arena arena = Arena.ofConfined()) {
                return (MemorySegment) function("sel_registerName", FunctionDescriptor.of(ADDRESS, ADDRESS))
                        .invokeExact(arena.allocateFrom(name));
            }
        }

        private static MethodHandle function(String name, FunctionDescriptor descriptor) {
            return LINKER.downcallHandle(RUNTIME.find(name).orElseThrow(), descriptor);
        }
    }
}

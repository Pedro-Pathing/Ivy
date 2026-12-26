package com.pedropathing.ivy;

import com.pedropathing.ivy.behaviors.EndCondition;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.concurrent.atomic.AtomicInteger;

import static com.pedropathing.ivy.commands.Commands.instant;
import static com.pedropathing.ivy.groups.Groups.sequential;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoopTest {

    @BeforeEach
    @AfterEach
    void resetScheduler() {
        Scheduler.reset();
    }

    @Test
    void noopWorksWhenCommandBuilderIsInitializedFirst() throws Exception {
        assertNoopWorks(isolatedLoader(), "com.pedropathing.ivy.CommandBuilder");
    }

    @Test
    void noopWorksWhenCommandIsInitializedFirst() throws Exception {
        assertNoopWorks(isolatedLoader(), "com.pedropathing.ivy.Command");
    }

    @Test
    void unlessWithTrueConditionFinishes() {
        AtomicInteger runs = new AtomicInteger();
        Command command = instant(runs::incrementAndGet).unless(() -> true);

        command.schedule();
        Scheduler.execute();

        assertFalse(Scheduler.isScheduled(command));
        assertEquals(0, runs.get());
    }

    @Test
    void unlessWithFalseConditionRunsCommand() {
        AtomicInteger runs = new AtomicInteger();
        Command command = instant(runs::incrementAndGet).unless(() -> false);

        command.schedule();
        Scheduler.execute();

        assertEquals(1, runs.get());
        assertFalse(Scheduler.isScheduled(command));
    }

    @Test
    void sequentialMovesPastSkippedCommand() {
        AtomicInteger skipped = new AtomicInteger();
        AtomicInteger next = new AtomicInteger();
        Command route = sequential(
                instant(skipped::incrementAndGet).unless(() -> true),
                instant(next::incrementAndGet)
        );

        route.schedule();
        for (int i = 0; i < 5 && Scheduler.isScheduled(route); i++) Scheduler.execute();

        assertEquals(0, skipped.get());
        assertEquals(1, next.get());
        assertFalse(Scheduler.isScheduled(route));
    }

    @Test
    void sequentialMovesPastNoop() {
        AtomicInteger runs = new AtomicInteger();
        Command command = sequential(Command.NOOP, instant(runs::incrementAndGet));

        command.schedule();
        for (int i = 0; i < 3; i++) Scheduler.execute();

        assertEquals(1, runs.get());
        assertFalse(Scheduler.isScheduled(command));
    }

    @Test
    void defaultBuilderStillRunsUntilInterrupted() {
        CommandBuilder builder = new CommandBuilder();

        builder.start();
        builder.execute();
        builder.end(EndCondition.INTERRUPTED);

        assertFalse(builder.done());
    }

    /**
     * Class initialization order is per class loader, so each order is tested in a fresh
     * loader that defines the Ivy classes itself instead of delegating to the test's loader.
     */
    private static ClassLoader isolatedLoader() {
        URL classes = Command.class.getProtectionDomain().getCodeSource().getLocation();
        return new URLClassLoader(new URL[]{classes}, ClassLoader.getSystemClassLoader().getParent());
    }

    private static void assertNoopWorks(ClassLoader loader, String initializeFirst) throws Exception {
        Class.forName(initializeFirst, true, loader);

        Class<?> commandClass = Class.forName("com.pedropathing.ivy.Command", true, loader);
        Class<?> endConditionClass = Class.forName("com.pedropathing.ivy.behaviors.EndCondition", true, loader);
        Object noop = commandClass.getField("NOOP").get(null);

        commandClass.getMethod("start").invoke(noop);
        commandClass.getMethod("execute").invoke(noop);
        assertTrue((Boolean) commandClass.getMethod("done").invoke(noop));

        Object naturally = endConditionClass.getField(EndCondition.NATURALLY.name()).get(null);
        Method end = commandClass.getMethod("end", endConditionClass);
        end.invoke(noop, naturally);
    }
}

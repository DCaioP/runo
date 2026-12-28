package runo.playtest;

import runo.book.Page;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** Drawing must give back what it takes: a leak in the lights once ate a gigabyte in twenty seconds, and no other scene noticed. */
final class LeakScene {
    /** Megabytes the whole game holds, Java's and everybody else's; 0 where the system does not say. */
    private static long held() {
        try {
            for (var l : Files.readAllLines(Path.of("/proc/self/status"))) if (l.startsWith("VmRSS")) return Long.parseLong(l.replaceAll("\\D", "")) / 1024;
        } catch (IOException e) {
            return 0;
        }
        return 0;
    }

    static void run() {
        fresh(Page.PLUMB, Page.STAKE);
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        page(Page.PLUMB);
        rest(60);
        long before = held();
        rest(240);
        long more = held() - before;
        check("the lights give their memory back", more < 250, more + " MB more");
    }
}
